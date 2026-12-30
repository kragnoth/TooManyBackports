package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Column;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** A pair of cones of packed ice, one from the ceiling and one from the floor, sometimes leaning. Large dripstone made of ice. */
public class LargeIcicleFeature extends Feature<NoneFeatureConfiguration> {
    private static final int SEARCH_RANGE = 30;
    private static final int LOWEST_CAVE = 4;
    private static final int SMALLEST_RADIUS = 3;
    private static final int LARGEST_RADIUS = 16;
    private static final float RADIUS_PER_CAVE_HEIGHT = 0.33F;
    private static final int SMALLEST_LEANING_RADIUS = 4;
    private static final float SHARPEST_LEANING = 0.6F;
    private static final float STRONGEST_LEANING = 0.3F;

    public LargeIcicleFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        var column = Column.scan(level, origin, SEARCH_RANGE, state -> state.isAir() || state.is(Blocks.WATER),
            state -> state.is(IceCaves.LARGE_ICICLE_REPLACEABLES) || state.is(Blocks.LAVA)).orElse(null);
        if (!(column instanceof Column.Range cave) || cave.height() < LOWEST_CAVE) {
            return false;
        }
        int radius = Mth.randomBetweenInclusive(random, SMALLEST_RADIUS,
            Math.clamp((int) (cave.height() * RADIUS_PER_CAVE_HEIGHT), SMALLEST_RADIUS, LARGEST_RADIUS));
        Cone upper = new Cone(origin.atY(cave.ceiling() - 1), Direction.DOWN, radius, Mth.randomBetween(random, 0.3F, 0.9F), scale(random));
        Cone lower = new Cone(origin.atY(cave.floor() + 1), Direction.UP, radius, Mth.randomBetween(random, 0.4F, 1.0F), scale(random));
        Lean lean = Lean.NONE;
        if (radius >= SMALLEST_LEANING_RADIUS && upper.bluntness >= SHARPEST_LEANING && lower.bluntness >= SHARPEST_LEANING) {
            float strength = Mth.randomBetween(random, 0.0F, STRONGEST_LEANING);
            float angle = Mth.randomBetween(random, 0.0F, Mth.PI);
            lean = new Lean(origin.getY(), Mth.cos(angle) * strength, Mth.sin(angle) * strength, LARGEST_RADIUS - radius);
        }
        // Find both roots before building either: the first cone would count as solid ground for the second.
        boolean upperHolds = upper.sinkIn(level, lean);
        boolean lowerHolds = lower.sinkIn(level, lean);
        if (upperHolds) {
            upper.build(level, random, lean);
        }
        if (lowerHolds) {
            lower.build(level, random, lean);
        }
        return true;
    }

    private static float scale(RandomSource random) {
        return Mth.randomBetween(random, 0.4F, 2.0F);
    }

    private static boolean isOpen(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.LAVA);
    }

    /** Shifts blocks sideways the farther they are from the height the feature started at. */
    private record Lean(int originY, float x, float z, int limit) {
        static final Lean NONE = new Lean(0, 0.0F, 0.0F, 0);

        BlockPos apply(BlockPos pos) {
            int dy = originY - pos.getY();
            return pos.offset(Math.clamp(Mth.floor(x * dy), -limit, limit), 0, Math.clamp(Mth.floor(z * dy), -limit, limit));
        }
    }

    private static class Cone {
        private static final int SINKS_AT_MOST = 10;

        private final Direction tip;
        private final float bluntness;
        private final float scale;
        private BlockPos root;
        private int radius;

        Cone(BlockPos root, Direction tip, int radius, float bluntness, float scale) {
            this.root = root;
            this.tip = tip;
            this.radius = radius;
            this.bluntness = bluntness;
            this.scale = scale;
        }

        /** The curve large dripstone has. */
        int length(float fromCenter) {
            double steepness = 0.384;
            double r = Math.max(fromCenter, bluntness) / radius * steepness;
            double length = scale * (0.75 * Math.pow(r, 4.0 / 3.0) - Math.pow(r, 2.0 / 3.0) - Math.log(r) / 3.0);
            return (int) (Math.max(length, 0.0) / steepness * radius);
        }

        /** Moves the root back until all of its rim is in the ground, with a smaller radius if that doesn't work. */
        boolean sinkIn(WorldGenLevel level, Lean lean) {
            for (; radius > 1; radius /= 2) {
                BlockPos pos = root;
                int tries = Math.min(SINKS_AT_MOST, length(0.0F));
                for (int i = 0; i < tries; i++, pos = pos.relative(tip.getOpposite())) {
                    if (level.getBlockState(pos).is(Blocks.LAVA)) {
                        return false;
                    }
                    if (isEmbedded(level, lean.apply(pos))) {
                        root = pos;
                        return true;
                    }
                }
            }
            return false;
        }

        private boolean isEmbedded(WorldGenLevel level, BlockPos center) {
            if (isOpen(level, center)) {
                return false;
            }
            for (float angle = 0.0F; angle < Mth.TWO_PI; angle += 6.0F / radius) {
                if (isOpen(level, center.offset((int) (Mth.cos(angle) * radius), 0, (int) (Mth.sin(angle) * radius)))) {
                    return false;
                }
            }
            return true;
        }

        void build(WorldGenLevel level, RandomSource random, Lean lean) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    float fromCenter = Mth.sqrt(dx * dx + dz * dz);
                    int length = fromCenter > radius ? 0 : length(fromCenter);
                    if (length <= 0) {
                        continue;
                    }
                    if (random.nextFloat() < 0.2F) {
                        length = (int) (length * Mth.randomBetween(random, 0.8F, 1.0F));
                    }
                    BlockPos.MutableBlockPos pos = root.offset(dx, 0, dz).mutable();
                    int top = tip == Direction.UP ? level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, pos.getX(), pos.getZ()) : Integer.MAX_VALUE;
                    boolean leftGround = false;
                    for (int i = 0; i < length && pos.getY() < top; i++, pos.move(tip)) {
                        BlockPos at = lean.apply(pos);
                        if (isOpen(level, at)) {
                            leftGround = true;
                            level.setBlock(at, Blocks.PACKED_ICE.defaultBlockState(), Block.UPDATE_CLIENTS);
                        } else if (leftGround && level.getBlockState(at).is(BlockTags.BASE_STONE_OVERWORLD)) {
                            break;
                        }
                    }
                }
            }
        }
    }
}
