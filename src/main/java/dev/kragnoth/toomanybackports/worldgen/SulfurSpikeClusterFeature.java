package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ClampedNormalFloat;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Column;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.DripstoneClusterConfiguration;

/** An oval of spikes on the floor and ceiling of a cave, tallest in the middle. Like a dripstone cluster, but always dry. */
public class SulfurSpikeClusterFeature extends Feature<DripstoneClusterConfiguration> {
    public SulfurSpikeClusterFeature(Codec<DripstoneClusterConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<DripstoneClusterConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos center = context.origin();
        DripstoneClusterConfiguration config = context.config();
        RandomSource random = context.random();
        if (!SulfurSpikeFeature.isEmptyOrWater(level.getBlockState(center))) {
            return false;
        }
        int height = config.height.sample(random);
        float density = config.density.sample(random);
        int radiusX = config.radius.sample(random);
        int radiusZ = config.radius.sample(random);
        for (int dx = -radiusX; dx <= radiusX; dx++) {
            for (int dz = -radiusZ; dz <= radiusZ; dz++) {
                int fromEdge = Math.min(radiusX - Math.abs(dx), radiusZ - Math.abs(dz));
                float chance = Mth.clampedMap((float) fromEdge, 0.0F, (float) config.maxDistanceFromEdgeAffectingChanceOfDripstoneColumn,
                    config.chanceOfDripstoneColumnAtMaxDistanceFromCenter, 1.0F);
                placeColumn(level, random, config, center.offset(dx, 0, dz), Math.abs(dx) + Math.abs(dz), chance, height, density);
            }
        }
        return true;
    }

    private static void placeColumn(WorldGenLevel level, RandomSource random, DripstoneClusterConfiguration config, BlockPos pos, int fromCenter,
        float chance, int maxHeight, float density) {
        Column column = Column.scan(level, pos, config.floorToCeilingSearchRange, SulfurSpikeFeature::isEmptyOrWater,
            state -> !SulfurSpikeFeature.isEmptyOrWater(state)).orElse(null);
        if (column == null) {
            return;
        }
        OptionalInt ceiling = column.getCeiling();
        OptionalInt floor = column.getFloor();

        int hanging = 0;
        if (ceiling.isPresent() && random.nextDouble() < chance && prepareBase(level, random, config, pos.atY(ceiling.getAsInt()), Direction.UP)) {
            int room = floor.isPresent() ? Math.min(maxHeight, ceiling.getAsInt() - floor.getAsInt()) : maxHeight;
            hanging = randomLength(random, config, fromCenter, room, density);
        }
        int standing = 0;
        if (floor.isPresent() && random.nextDouble() < chance && prepareBase(level, random, config, pos.atY(floor.getAsInt()), Direction.DOWN)) {
            int difference = config.maxStalagmiteStalactiteHeightDiff;
            standing = ceiling.isPresent() ? Math.max(0, hanging + Mth.randomBetweenInclusive(random, -difference, difference))
                : randomLength(random, config, fromCenter, maxHeight, density);
        }

        boolean meet = false;
        if (ceiling.isPresent() && floor.isPresent()) {
            int gap = ceiling.getAsInt() - floor.getAsInt() - 1;
            if (hanging + standing > gap) {
                // Both together are longer than the cave is high, so they share it, splitting somewhere they could both reach.
                standing = Mth.randomBetweenInclusive(random, Math.max(gap - hanging, 0), Math.min(standing, gap));
                hanging = gap - standing;
            }
            meet = random.nextBoolean() && hanging > 0 && standing > 0 && hanging + standing == gap;
        }
        if (ceiling.isPresent()) {
            SulfurSpikeFeature.placeSpike(level, pos.atY(ceiling.getAsInt() - 1), Direction.DOWN, hanging, meet);
        }
        if (floor.isPresent()) {
            SulfurSpikeFeature.placeSpike(level, pos.atY(floor.getAsInt() + 1), Direction.UP, standing, meet);
        }
    }

    /** Makes the rock behind a spike sulfur, some blocks deep. False if it is lava. */
    private static boolean prepareBase(WorldGenLevel level, RandomSource random, DripstoneClusterConfiguration config, BlockPos pos, Direction into) {
        if (level.getBlockState(pos).is(Blocks.LAVA)) {
            return false;
        }
        int depth = config.dripstoneBlockLayerThickness.sample(random);
        for (int i = 0; i < depth && SulfurSpikeFeature.placeBase(level, pos.relative(into, i)); i++) {
        }
        return true;
    }

    private static int randomLength(RandomSource random, DripstoneClusterConfiguration config, int fromCenter, int max, float density) {
        if (random.nextFloat() > density) {
            return 0;
        }
        float mean = Mth.clampedMap((float) fromCenter, 0.0F, (float) config.maxDistanceFromCenterAffectingHeightBias, max / 2.0F, 0.0F);
        return (int) ClampedNormalFloat.sample(random, mean, config.heightDeviation, 0.0F, max);
    }
}
