package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.SulfurContent;
import dev.kragnoth.toomanybackports.block.SulfurSpikeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.PointedDripstoneConfiguration;

/** One spike, with a small patch of sulfur around its base. */
public class SulfurSpikeFeature extends Feature<PointedDripstoneConfiguration> {
    private static final TagKey<Block> REPLACEABLE = SulfurContent.blockTag("sulfur_spike_replaceable_blocks");

    public SulfurSpikeFeature(Codec<PointedDripstoneConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<PointedDripstoneConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        PointedDripstoneConfiguration config = context.config();
        BlockPos pos = context.origin();
        boolean above = isBase(level.getBlockState(pos.above()));
        boolean below = isBase(level.getBlockState(pos.below()));
        if (!above && !below) {
            return false;
        }
        Direction tip = above && (!below || random.nextBoolean()) ? Direction.DOWN : Direction.UP;

        BlockPos root = pos.relative(tip.getOpposite());
        placeBase(level, root);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos spread = root.relative(direction);
            if (random.nextFloat() > config.chanceOfDirectionalSpread) {
                continue;
            }
            placeBase(level, spread);
            if (random.nextFloat() > config.chanceOfSpreadRadius2) {
                continue;
            }
            spread = spread.relative(Direction.getRandom(random));
            placeBase(level, spread);
            if (random.nextFloat() <= config.chanceOfSpreadRadius3) {
                placeBase(level, spread.relative(Direction.getRandom(random)));
            }
        }
        boolean tall = random.nextFloat() < config.chanceOfTallerDripstone && isEmptyOrWater(level.getBlockState(pos.relative(tip)));
        placeSpike(level, pos, tip, tall ? 2 : 1, false);
        return true;
    }

    static boolean isBase(BlockState state) {
        return state.is(ModBlocks.SULFUR) || state.is(REPLACEABLE);
    }

    static boolean isEmptyOrWater(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER);
    }

    static boolean placeBase(WorldGenLevel level, BlockPos pos) {
        boolean replaceable = level.getBlockState(pos).is(REPLACEABLE);
        if (replaceable) {
            level.setBlock(pos, ModBlocks.SULFUR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return replaceable;
    }

    static void placeSpike(WorldGenLevel level, BlockPos start, Direction tip, int length, boolean merged) {
        if (!isBase(level.getBlockState(start.relative(tip.getOpposite())))) {
            return;
        }
        for (int i = 0; i < length; i++) {
            BlockPos pos = start.relative(tip, i);
            DripstoneThickness thickness = switch (length - i) {
                case 1 -> merged ? DripstoneThickness.TIP_MERGE : DripstoneThickness.TIP;
                case 2 -> DripstoneThickness.FRUSTUM;
                default -> i == 0 ? DripstoneThickness.BASE : DripstoneThickness.MIDDLE;
            };
            level.setBlock(pos, SulfurContent.SULFUR_SPIKE.get().defaultBlockState().setValue(SulfurSpikeBlock.TIP_DIRECTION, tip)
                .setValue(SulfurSpikeBlock.THICKNESS, thickness).setValue(SulfurSpikeBlock.WATERLOGGED, level.isWaterAt(pos)), Block.UPDATE_CLIENTS);
        }
    }
}
