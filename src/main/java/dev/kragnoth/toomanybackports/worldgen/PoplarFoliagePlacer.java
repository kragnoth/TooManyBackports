package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kragnoth.toomanybackports.DappledForest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.IntProviders;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;

/**
 * A tall crown whose layers are diamonds stretched along one diagonal. It narrows over the top three layers and the
 * bottom two, and wide crowns get branches near the top.
 */
public class PoplarFoliagePlacer extends FoliagePlacer {
    public static final MapCodec<PoplarFoliagePlacer> CODEC = RecordCodecBuilder.mapCodec(instance -> foliagePlacerParts(instance)
        .and(instance.group(
            IntProviders.codec(5, 16).fieldOf("height").forGetter(placer -> placer.height),
            Codec.floatRange(0.0F, 1.0F).fieldOf("side_hole_chance").forGetter(placer -> placer.sideHoleChance)))
        .apply(instance, PoplarFoliagePlacer::new));

    private final IntProvider height;
    private final float sideHoleChance;

    public PoplarFoliagePlacer(IntProvider radius, IntProvider offset, IntProvider height, float sideHoleChance) {
        super(radius, offset);
        this.height = height;
        this.sideHoleChance = sideHoleChance;
    }

    @Override
    protected FoliagePlacerType<?> type() {
        return DappledForest.FOLIAGE_PLACER.get();
    }

    @Override
    public int foliageHeight(RandomSource random, int treeHeight, TreeConfiguration config) {
        return height.sample(random);
    }

    @Override
    protected void createFoliage(WorldGenLevel level, FoliageSetter setter, RandomSource random, TreeConfiguration config, int treeHeight,
        FoliageAttachment attachment, int foliageHeight, int leafRadius, int offset) {
        BlockPos base = attachment.pos().above(offset);
        int full = leafRadius + attachment.radiusOffset() - 1;
        boolean mirrored = random.nextBoolean();
        int top = foliageHeight - 1;
        for (int y = top; y >= -1; y--) {
            int radius;
            if (y == top) {
                radius = full - 2;
            } else if (y >= top - 2 || y == 0) {
                radius = full - 1;
            } else if (y == -1) {
                radius = Mth.clamp(full - 2, 1, 2);
            } else {
                radius = full;
            }
            placeLayer(level, setter, random, config, base.above(y), radius, y >= top - 1, mirrored);
        }
        placeBranches(level, setter, random, config, base.above(top - 3), full);
    }

    private void placeLayer(WorldGenLevel level, FoliageSetter setter, RandomSource random, TreeConfiguration config, BlockPos center,
        int radius, boolean trimmed, boolean mirrored) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (trimmed && (Math.abs(dx) == radius || Math.abs(dz) == radius)) {
                    continue;
                }
                int hole = random.nextFloat() <= sideHoleChance ? 1 : 0;
                if (Math.abs(dx) + Math.abs(dz) + hole <= reach(dx, dz, radius, trimmed, mirrored)) {
                    tryPlaceLeaf(level, setter, random, config, center.offset(dx, 0, dz));
                }
            }
        }
    }

    /** How far from the trunk, in steps, leaves go: one further in the two opposite quadrants the diamond stretches to. */
    private static int reach(int dx, int dz, int radius, boolean trimmed, boolean mirrored) {
        boolean stretched = mirrored ? dx * dz > 0 : dx * dz < 0;
        if (stretched) {
            return radius + 1;
        }
        return trimmed ? radius - 1 : radius;
    }

    /** Logs along both axes, up to four blocks short of the edge. They keep the outer leaves of wide crowns alive. */
    private static void placeBranches(WorldGenLevel level, FoliageSetter setter, RandomSource random, TreeConfiguration config, BlockPos center,
        int radius) {
        for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
            for (int step = 4 - radius; step <= radius - 4; step++) {
                BlockPos pos = center.relative(axis, step);
                var leaves = config.foliageProvider.getState(level, random, pos).getBlock();
                if (level.isStateAtPosition(pos, state -> state.is(leaves))) {
                    setter.set(pos, config.trunkProvider.getState(level, random, pos).trySetValue(RotatedPillarBlock.AXIS, axis));
                }
            }
        }
    }

    @Override
    protected boolean shouldSkipLocation(RandomSource random, int dx, int y, int dz, int radius, boolean doubleTrunk) {
        return false; // placeLayer decides
    }
}
