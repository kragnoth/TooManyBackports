package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import dev.kragnoth.toomanybackports.IceContent;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.jspecify.annotations.Nullable;

/** A winding crack in the cave floor with water at the bottom, hidden under brittle ice. */
public class IceCrevasseFeature extends Feature<NoneFeatureConfiguration> {
    private static final int WIDTH = 4;
    private static final int LENGTH = 16;
    private static final int FEWEST_COLUMNS = 10;
    private static final int SEARCH_RANGE = 8;
    private static final float TWISTINESS = 4.0F;
    private static final float TURN_FACTOR = 0.05F;
    private static final float TAPERING = 0.6F;

    public IceCrevasseFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        int depth = Mth.randomBetweenInclusive(random, 6, 10);
        if (origin.getY() <= level.getMinY() + depth) {
            return false;
        }
        float direction = random.nextFloat() * Mth.TWO_PI;
        int airDepth = Mth.randomBetweenInclusive(random, 4, 6);
        Map<Long, Shaft> shafts = new HashMap<>();
        trace(level, random, origin, direction, depth, shafts);
        trace(level, random, origin, direction + Mth.PI, depth, shafts);
        shafts = connected(shafts, origin);
        if (shafts.size() < FEWEST_COLUMNS) {
            return false;
        }
        int lowest = shafts.values().stream().mapToInt(shaft -> shaft.top.getY()).min().orElseThrow();
        int waterLevel = Math.min(origin.getY() - airDepth, lowest - 1);
        // In a fixed order, so that a seed always gives the same world.
        List<Shaft> ordered = shafts.values().stream()
            .sorted(Comparator.<Shaft>comparingInt(shaft -> shaft.top.getX()).thenComparingInt(shaft -> shaft.top.getZ())).toList();
        for (Shaft shaft : ordered) {
            dig(level, shafts, shaft, waterLevel);
        }
        return true;
    }

    /** Walks half the crack from the middle, turning at random and getting narrower, and marks what to dig. */
    private static void trace(WorldGenLevel level, RandomSource random, BlockPos origin, float direction, int depth, Map<Long, Shaft> shafts) {
        double x = origin.getX();
        double z = origin.getZ();
        int y = origin.getY();
        float turn = 0.0F;
        int steps = LENGTH / 2;
        for (int step = 0; step < steps; step++) {
            x += Math.cos(direction);
            z += Math.sin(direction);
            turn = turn * 0.5F + (float) random.nextGaussian() * random.nextFloat() * TWISTINESS;
            direction += turn * TURN_FACTOR;
            BlockPos center = surface(level, BlockPos.containing(x, y, z));
            if (center == null) {
                continue;
            }
            y = center.getY();
            float narrowing = 1.0F - (float) step / steps * TAPERING;
            float radius = Math.max(WIDTH * 0.5F * narrowing, 0.5F);
            int deepest = Math.max((int) (depth * narrowing), 1);
            int reach = Mth.ceil(radius);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    long key = key(center.offset(dx, 0, dz));
                    if (dx * dx + dz * dz > radius * radius || shafts.containsKey(key)) {
                        continue;
                    }
                    BlockPos top = surface(level, center.offset(dx, 0, dz));
                    if (top != null) {
                        int blocks = 1;
                        while (blocks < deepest && isDiggable(level, top.below(blocks))) {
                            blocks++;
                        }
                        shafts.put(key, new Shaft(top, level.getBlockState(top), top.getY() - blocks + 1));
                    }
                }
            }
        }
    }

    /** The highest diggable block with air above it, near a position. */
    private static @Nullable BlockPos surface(WorldGenLevel level, BlockPos near) {
        BlockPos.MutableBlockPos pos = near.above(SEARCH_RANGE / 2).mutable();
        int bottom = Math.max(level.getMinY(), pos.getY() - SEARCH_RANGE);
        boolean openAbove = level.isEmptyBlock(pos.above());
        for (; pos.getY() >= bottom; pos.move(Direction.DOWN)) {
            if (openAbove && isDiggable(level, pos)) {
                return pos.immutable();
            }
            openAbove = level.isEmptyBlock(pos);
        }
        return null;
    }

    private static boolean isDiggable(WorldGenLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(IceCaves.CREVASSE_REPLACEABLES);
    }

    /** What can be reached from the middle without a step higher than one block. */
    private static Map<Long, Shaft> connected(Map<Long, Shaft> shafts, BlockPos origin) {
        Map<Long, Shaft> reached = new HashMap<>();
        ArrayDeque<Shaft> open = new ArrayDeque<>();
        Shaft first = shafts.get(key(origin));
        if (first != null && !isSteep(shafts, first)) {
            reached.put(key(first.top), first);
            open.add(first);
        }
        while (!open.isEmpty()) {
            Shaft shaft = open.remove();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                long key = key(shaft.top.relative(side));
                Shaft next = shafts.get(key);
                if (next != null && !reached.containsKey(key) && !isSteep(shafts, next)) {
                    reached.put(key, next);
                    open.add(next);
                }
            }
        }
        return reached;
    }

    /** Block columns by position. ChunkPos.pack of a BlockPos would give the chunk instead. */
    private static long key(BlockPos pos) {
        return ChunkPos.pack(pos.getX(), pos.getZ());
    }

    private static boolean isSteep(Map<Long, Shaft> shafts, Shaft shaft) {
        return Direction.Plane.HORIZONTAL.stream().map(side -> shafts.get(key(shaft.top.relative(side))))
            .anyMatch(next -> next != null && Math.abs(next.top.getY() - shaft.top.getY()) > 1);
    }

    private static void dig(WorldGenLevel level, Map<Long, Shaft> shafts, Shaft shaft, int waterLevel) {
        for (int y = shaft.top.getY(); y >= shaft.bottom; y--) {
            BlockPos pos = shaft.top.atY(y);
            boolean water = y <= waterLevel;
            if (!water && Direction.Plane.HORIZONTAL.stream().anyMatch(side -> !level.getFluidState(pos.relative(side)).isEmpty())) {
                if (y == shaft.top.getY()) {
                    return;
                }
                break;
            }
            BlockState filling = water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                Shaft next = shafts.get(key(pos.relative(side)));
                if (next == null || !next.contains(y)) {
                    seal(level, pos.relative(side), filling, shaft.ground);
                }
            }
            level.setBlock(pos, filling, Block.UPDATE_CLIENTS);
            if (water && y == shaft.bottom) {
                seal(level, pos.below(), filling, shaft.ground);
            }
        }
        level.setBlock(shaft.top, IceContent.BRITTLE_ICE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Closes a hole in the wall, so the water stays in and other caves don't open into the crack. */
    private static void seal(WorldGenLevel level, BlockPos pos, BlockState filling, BlockState ground) {
        BlockState state = level.getBlockState(pos);
        if (!state.blocksMotion() && !state.is(BlockTags.ALL_SIGNS) && !state.is(filling.getBlock())) {
            level.setBlock(pos, ground, Block.UPDATE_CLIENTS);
        }
    }

    private record Shaft(BlockPos top, BlockState ground, int bottom) {
        boolean contains(int y) {
            return y >= bottom && y <= top.getY();
        }
    }
}
