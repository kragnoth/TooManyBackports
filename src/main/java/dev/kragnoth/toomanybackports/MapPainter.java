package dev.kragnoth.toomanybackports;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Finds the biomes below an explorer map on other threads, so that the server doesn't stand still for it. The game then paints the map with them, as it always does.
 * Our own idea, not from a later Minecraft. See docs/fixes-and-performance.md. Everything here is only used on the server thread, except {@link Sources#find}.
 */
public final class MapPainter {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int WIDTH = 128;
    private static final Map<MapItemSavedData, Job> JOBS = new IdentityHashMap<>();
    private static @Nullable Job painting;

    private MapPainter() {
    }

    private record Job(ServerLevel level, ItemStack map, Sources sources, CompletableFuture<Void> found) {
    }

    /** Whether the map is painted later. If not, the game has to do it now. */
    public static boolean paintLater(ServerLevel level, ItemStack map) {
        if (painting != null || !Config.isLoaded() || !Config.PAINT_MAPS_IN_BACKGROUND.get() || !level.getServer().isSameThread()) {
            return false;
        }
        MapItemSavedData data = MapItem.getSavedData(map, level);
        if (data == null || data.dimension != level.dimension() || JOBS.containsKey(data)) {
            return false;
        }
        Sources sources = new Sources(level, data);
        Job job = new Job(level, map.copy(), sources, sources.find());
        JOBS.put(data, job);
        job.found.whenComplete((done, error) -> level.getServer().execute(() -> finish(data)));
        return true;
    }

    /** Paints the map now if it still waits for that. */
    public static void finish(MapItemSavedData data) {
        Job job = JOBS.remove(data);
        if (job == null) {
            return;
        }
        try {
            job.found.join();
        } catch (RuntimeException e) {
            // What wasn't found is looked up while painting.
            LOGGER.error("Couldn't find the biomes for a map in the background", e);
        }
        painting = job;
        try {
            MapItem.renderBiomePreviewMap(job.level, job.map);
        } finally {
            painting = null;
        }
    }

    /** Before the world is saved for the last time. */
    public static void finishAll() {
        List.copyOf(JOBS.keySet()).forEach(MapPainter::finish);
    }

    public static boolean isWaiting(MapItemSavedData data) {
        return JOBS.containsKey(data);
    }

    /** The biome that was found for this place on the map being painted, or null. */
    public static @Nullable Holder<Biome> found(ServerLevel level, BlockPos pos) {
        return painting == null || painting.level != level ? null : painting.sources.biomeAt(pos);
    }

    /** Someone may have walked over the map before it was painted. What they saw stays. */
    public static boolean keeps(MapItemSavedData data, int x, int z) {
        return painting != null && data.colors[x + z * WIDTH] != 0;
    }

    /** Where the biome of each point of the map comes from. Biomes are the same in 4x4x4 blocks, and which of those counts for a point depends on the world's seed. */
    private static final class Sources {
        private final ServerLevel level;
        private final Long2ObjectMap<Source> points = new Long2ObjectOpenHashMap<>(WIDTH * WIDTH);
        private final List<Source> unknown = new ArrayList<>();

        private static final class Source {
            private final int x;
            private final int y;
            private final int z;
            private volatile @Nullable Holder<Biome> biome;

            private Source(int x, int y, int z) {
                this.x = x;
                this.y = y;
                this.z = z;
            }
        }

        private Sources(ServerLevel level, MapItemSavedData data) {
            this.level = level;
            Long2ObjectMap<ChunkAccess> chunks = new Long2ObjectOpenHashMap<>();
            Source[] last = new Source[1];
            var places = level.getBiomeManager().withDifferentSource((x, y, z) -> {
                last[0] = new Source(x, y, z);
                long chunkPos = ChunkPos.pack(QuartPos.toSection(x), QuartPos.toSection(z));
                if (!chunks.containsKey(chunkPos)) {
                    chunks.put(chunkPos, level.getChunk(QuartPos.toSection(x), QuartPos.toSection(z), ChunkStatus.BIOMES, false));
                }
                ChunkAccess chunk = chunks.get(chunkPos);
                if (chunk == null) {
                    unknown.add(last[0]);
                } else {
                    last[0].biome = chunk.getNoiseBiome(x, y, z);
                }
                return null;
            });
            int scale = 1 << data.scale;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int z = 0; z < WIDTH; z++) {
                for (int x = 0; x < WIDTH; x++) {
                    places.getBiome(pos.set((data.centerX / scale - WIDTH / 2 + x) * scale, 0, (data.centerZ / scale - WIDTH / 2 + z) * scale));
                    points.put(pos.asLong(), last[0]);
                }
            }
        }

        /** On one thread, in the game's order and every point again: where two biomes fit equally well, the game takes the one that this thread found last. */
        private CompletableFuture<Void> find() {
            return CompletableFuture.runAsync(() -> unknown.forEach(source -> source.biome = level.getUncachedNoiseBiome(source.x, source.y, source.z)), Util.backgroundExecutor());
        }

        private @Nullable Holder<Biome> biomeAt(BlockPos pos) {
            Source source = points.get(pos.asLong());
            return source == null ? null : source.biome;
        }
    }
}
