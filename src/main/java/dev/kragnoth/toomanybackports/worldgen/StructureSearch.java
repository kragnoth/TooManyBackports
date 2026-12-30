package dev.kragnoth.toomanybackports.worldgen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jspecify.annotations.Nullable;

/**
 * Finds a structure no map leads to yet. Vanilla's own search works out the terrain height at every spot before it looks
 * at the biome, which froze the server for up to six seconds when a camp's chest was opened. This one looks at the biome
 * first. It may pass over a structure right at the edge of its biome.
 */
public final class StructureSearch {
    /** The deep dark is the only underground biome that structures ask for. */
    private static final int DEEP_DARK_HEIGHT = -28;

    private StructureSearch() {
    }

    public static @Nullable BlockPos findUnmapped(ServerLevel level, TagKey<Structure> wanted, BlockPos origin, int radius) {
        var tag = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(wanted);
        if (tag.isEmpty() || !level.getServer().getWorldGenSettings().options().generateStructures()) {
            return null;
        }
        Map<RandomSpreadStructurePlacement, List<Structure>> grids = new LinkedHashMap<>();
        for (Holder<Structure> structure : tag.get()) {
            for (StructurePlacement placement : level.getChunkSource().getGeneratorState().getPlacementsForStructure(structure)) {
                if (!(placement instanceof RandomSpreadStructurePlacement grid)) {
                    return level.findNearestMapStructure(wanted, origin, radius, true);
                }
                grids.computeIfAbsent(grid, g -> new ArrayList<>()).add(structure.value());
            }
        }
        if (grids.isEmpty()) {
            return null;
        }
        for (int ring = 0; ring <= radius; ring++) {
            BlockPos nearest = null;
            for (var grid : grids.entrySet()) {
                BlockPos found = searchRing(level, grid.getKey(), grid.getValue(), ChunkPos.containing(origin), ring);
                if (found != null && (nearest == null || found.distSqr(origin) < nearest.distSqr(origin))) {
                    nearest = found;
                }
            }
            if (nearest != null) {
                return nearest;
            }
        }
        return null;
    }

    private static @Nullable BlockPos searchRing(ServerLevel level, RandomSpreadStructurePlacement grid, List<Structure> structures, ChunkPos origin,
        int ring) {
        for (int x = -ring; x <= ring; x++) {
            int step = Math.abs(x) == ring ? 1 : 2 * ring; // the inside was searched before
            for (int z = -ring; z <= ring; z += step) {
                ChunkPos chunk = grid.getPotentialStructureChunk(level.getSeed(), origin.x() + x * grid.spacing(), origin.z() + z * grid.spacing());
                if (!grid.applyAdditionalChunkRestrictions(chunk.x(), chunk.z(), level.getSeed())) {
                    continue;
                }
                for (Structure structure : structures) {
                    if (hasBiome(level, structure.biomes(), chunk) && claim(level, grid, structure, chunk)) {
                        return grid.getLocatePos(chunk);
                    }
                }
            }
        }
        return null;
    }

    /** Structures start within eight blocks of the chunk's corner, and high up there are only surface biomes. */
    private static boolean hasBiome(ServerLevel level, HolderSet<Biome> biomes, ChunkPos chunk) {
        var source = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().sampler();
        int y = QuartPos.fromBlock(biomes.stream().anyMatch(biome -> biome.is(Biomes.DEEP_DARK)) ? DEEP_DARK_HEIGHT : level.getMaxY());
        for (int x = -8; x <= 8; x += 8) {
            for (int z = -8; z <= 8; z += 8) {
                if (biomes.contains(source.getNoiseBiome(QuartPos.fromBlock(chunk.getBlockX(x)), y, QuartPos.fromBlock(chunk.getBlockZ(z)), sampler))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the structure really is there and has no map yet. If so, it has one now. */
    private static boolean claim(ServerLevel level, StructurePlacement placement, Structure structure, ChunkPos pos) {
        var manager = level.structureManager();
        if (manager.checkStructurePresence(pos, structure, placement, true) == StructureCheckResult.START_NOT_PRESENT) {
            return false;
        }
        var chunk = level.getChunk(pos.x(), pos.z(), ChunkStatus.STRUCTURE_STARTS);
        var start = manager.getStartForStructure(SectionPos.bottomOf(chunk), structure, chunk);
        if (start == null || !start.isValid() || !start.canBeReferenced()) {
            return false;
        }
        manager.addReference(start);
        return true;
    }
}
