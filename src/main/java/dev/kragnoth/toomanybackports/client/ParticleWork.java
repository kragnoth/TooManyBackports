package dev.kragnoth.toomanybackports.client;

import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.ParticleLevel;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What the particle levels of the config do. The mixins in mixin/fixes ask here; without them the game is as it was.
 * Everything runs on the render thread.
 */
public final class ParticleWork {
    private static final byte UNKNOWN = 0;
    private static final byte OPEN = 1;
    private static final byte BLOCKED = 2;
    private static final Long2ByteOpenHashMap SPACE = new Long2ByteOpenHashMap();
    private static final Long2ByteOpenHashMap SECTIONS = new Long2ByteOpenHashMap();
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final Map<ParticleType<?>, Boolean> KEPT = new IdentityHashMap<>();

    private static ParticleLevel level = ParticleLevel.OFF;
    private static List<? extends String> neverReduced = List.of();
    private static int clock;
    private static boolean engineTicking;
    private static Level spaceOf;
    private static int particles;
    private static boolean fromServer;
    /** For the checks: how many decorative particles were asked for and how many were left out. */
    public static long asked;
    public static long leftOut;

    private ParticleWork() {
    }

    /** Before each client tick: reads the config, so a change applies at once. */
    static void beforeTick() {
        clock++;
        level = Config.isLoaded() ? Config.PARTICLE_LEVEL.get() : ParticleLevel.OFF;
        List<? extends String> ids = Config.isLoaded() ? Config.PARTICLES_NEVER_REDUCED.get() : List.of();
        if (ids != neverReduced) {
            neverReduced = ids;
            KEPT.clear();
        }
    }

    public static ParticleLevel level() {
        return level;
    }

    /** Changes every tick. A particle stands still in between, so what was worked out for it stays true that long. */
    public static int clock() {
        return clock;
    }

    public static void engineTicks(boolean ticking, int particlesNow) {
        engineTicking = ticking;
        particles = particlesNow;
        SPACE.clear();
        SECTIONS.clear();
    }

    /**
     * Whether a box moving this way can't touch anything. True when the blocks it passes through have no shape to collide with and
     * none of their neighbours is bigger than its own block, like a fence, or a moving piston. That is what the game looks for
     * too, but the answer for a block is remembered for the rest of the tick: particles come in clouds. Only while the engine ticks
     * its particles, when no block can change in between.
     */
    public static boolean nothingToHit(Level world, AABB box, double xa, double ya, double za) {
        if (!engineTicking || !level.savesWork()) {
            return false;
        }
        if (world != spaceOf) {
            spaceOf = world;
            SPACE.clear();
            SECTIONS.clear();
        }
        int x0 = Mth.floor(Math.min(box.minX, box.minX + xa) - 1.0E-7);
        int x1 = Mth.floor(Math.max(box.maxX, box.maxX + xa) + 1.0E-7);
        int y0 = Mth.floor(Math.min(box.minY, box.minY + ya) - 1.0E-7);
        int y1 = Mth.floor(Math.max(box.maxY, box.maxY + ya) + 1.0E-7);
        int z0 = Mth.floor(Math.min(box.minZ, box.minZ + za) - 1.0E-7);
        int z1 = Mth.floor(Math.max(box.maxZ, box.maxZ + za) + 1.0E-7);
        if (x1 - x0 > 2 || y1 - y0 > 2 || z1 - z0 > 2) {
            return false; // a big or fast one: leave it to the game
        }
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    if (!open(world, x, y, z)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean open(Level world, int x, int y, int z) {
        long key = BlockPos.asLong(x, y, z);
        byte known = SPACE.get(key);
        if (known == UNKNOWN) {
            known = look(world, x, y, z) ? OPEN : BLOCKED;
            SPACE.put(key, known);
        }
        return known == OPEN;
    }

    /** Whether nothing in this block or reaching into it can be hit. */
    private static boolean look(Level world, int x, int y, int z) {
        ChunkAccess chunk = world.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        // Chunks that aren't there collide with nothing, as in the game.
        if (chunk != null) {
            BlockState state = chunk.getBlockState(POS.set(x, y, z));
            if (!state.isAir() && !state.getCollisionShape(world, POS).isEmpty()) {
                return false;
            }
        }
        for (int sx = (x - 1) >> 4; sx <= (x + 1) >> 4; sx++) {
            for (int sy = (y - 1) >> 4; sy <= (y + 1) >> 4; sy++) {
                for (int sz = (z - 1) >> 4; sz <= (z + 1) >> 4; sz++) {
                    if (mayReachOut(world, sx, sy, sz)) {
                        return !reachesIn(world, x, y, z);
                    }
                }
            }
        }
        return true;
    }

    /** Whether this 16 by 16 by 16 part of the world may hold a block that is bigger than its own space. Asks the list of its kinds of blocks. */
    private static boolean mayReachOut(Level world, int sx, int sy, int sz) {
        long key = SectionPos.asLong(sx, sy, sz);
        byte known = SECTIONS.get(key);
        if (known == UNKNOWN) {
            known = OPEN;
            ChunkAccess chunk = sy < world.getMinSectionY() || sy > world.getMaxSectionY() ? null : world.getChunk(sx, sz, ChunkStatus.FULL, false);
            if (chunk != null) {
                LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
                if (!section.hasOnlyAir() && section.maybeHas(ParticleWork::reachesOut)) {
                    known = BLOCKED;
                }
            }
            SECTIONS.put(key, known);
        }
        return known == BLOCKED;
    }

    private static boolean reachesOut(BlockState state) {
        return state.hasLargeCollisionShape() || state.is(Blocks.MOVING_PISTON);
    }

    private static boolean reachesIn(Level world, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkAccess chunk = world.getChunk((x + dx) >> 4, (z + dz) >> 4, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (int dy = -1; dy <= 1; dy++) {
                    if (reachesOut(chunk.getBlockState(POS.set(x + dx, y + dy, z + dz)))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static void fromServer(boolean now) {
        fromServer = now;
    }

    /**
     * Whether to leave out a particle the game was about to add. Only decorative ones: not forced or always visible ones, which
     * don't come here, not those the server sent, and not the kinds the config lists.
     */
    public static boolean leaveOut(ParticleOptions particle, double x, double y, double z) {
        if (!level.reduces() || fromServer || kept(particle.getType())) {
            return false;
        }
        asked++;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        float share = level.share(Math.sqrt(eye.distanceToSqr(x, y, z)), particles);
        if (share >= 1 || RANDOM.nextFloat() < share) {
            particles++;
            return false;
        }
        leftOut++;
        return true;
    }

    private static boolean kept(ParticleType<?> type) {
        Boolean kept = KEPT.get(type);
        if (kept == null) {
            var id = BuiltInRegistries.PARTICLE_TYPE.getKey(type);
            kept = id != null && neverReduced.contains(id.toString());
            KEPT.put(type, kept);
        }
        return kept;
    }
}
