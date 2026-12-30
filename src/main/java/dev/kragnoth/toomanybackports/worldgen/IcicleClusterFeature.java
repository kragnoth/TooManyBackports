package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import dev.kragnoth.toomanybackports.IceContent;
import dev.kragnoth.toomanybackports.block.IcicleBlock;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ClampedNormalFloat;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.levelgen.Column;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Icicles of many lengths below a ceiling of packed ice, longer and closer together in the middle. */
public class IcicleClusterFeature extends Feature<NoneFeatureConfiguration> {
    private static final int RADIUS = 6;
    private static final int SEARCH_RANGE = 32;
    private static final float CHANCE_AT_EDGE = 0.1F;
    private static final int THINS_OUT_FROM_EDGE = 3;
    private static final int SHORTEST_AT_DISTANCE = 8;
    private static final float LENGTH_DEVIATION = 3.0F;

    public IcicleClusterFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        if (!level.isEmptyBlock(origin) && !level.getBlockState(origin).is(Blocks.WATER)) {
            return false;
        }
        int longest = Mth.randomBetweenInclusive(random, 3, 5);
        float density = Mth.randomBetween(random, 0.3F, 0.7F);
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                int fromEdge = RADIUS - Math.max(Math.abs(dx), Math.abs(dz));
                double chance = Mth.clampedMap(fromEdge, 0.0, THINS_OUT_FROM_EDGE, CHANCE_AT_EDGE, 1.0);
                if (random.nextDouble() < chance && random.nextFloat() <= density) {
                    hang(level, random, origin.offset(dx, 0, dz), Math.abs(dx) + Math.abs(dz), longest);
                }
            }
        }
        return true;
    }

    private static void hang(WorldGenLevel level, RandomSource random, BlockPos pos, int fromCenter, int longest) {
        var column = Column.scan(level, pos, SEARCH_RANGE, BlockStateBase::isAir, state -> !state.isAir() && !state.is(Blocks.WATER));
        OptionalInt ceiling = column.map(Column::getCeiling).orElse(OptionalInt.empty());
        if (ceiling.isEmpty() || !level.getBlockState(pos.atY(ceiling.getAsInt())).is(Blocks.PACKED_ICE)) {
            return;
        }
        int room = Math.min(longest, column.get().getHeight().orElse(longest));
        float usual = (float) Mth.clampedMap(fromCenter, 0.0, SHORTEST_AT_DISTANCE, room / 2.0, 0.0);
        int wanted = (int) ClampedNormalFloat.sample(random, usual, LENGTH_DEVIATION, 0.0F, room);
        BlockPos top = pos.atY(ceiling.getAsInt() - 1);
        int length = 0;
        while (length < wanted && level.isEmptyBlock(top.below(length))) {
            length++;
        }
        for (int i = 0; i < length; i++) {
            int left = length - i;
            DripstoneThickness thickness = left == 1 ? DripstoneThickness.TIP : left == 2 ? DripstoneThickness.FRUSTUM
                : i == 0 ? DripstoneThickness.BASE : DripstoneThickness.MIDDLE;
            level.setBlock(top.below(i), IceContent.ICICLE.get().defaultBlockState().setValue(IcicleBlock.TIP_DIRECTION, Direction.DOWN)
                .setValue(IcicleBlock.THICKNESS, thickness).setValue(IcicleBlock.ATTACHED, i == 0), Block.UPDATE_CLIENTS);
        }
    }
}
