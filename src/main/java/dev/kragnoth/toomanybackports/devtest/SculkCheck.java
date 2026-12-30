package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SculkCatalystBlockEntity;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Development only: measures what sculk costs, with faster_sculk and without, and compares what every sensor does tick by tick. */
final class SculkCheck {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CHUNKS = 8;
    private static final int LAYERS = 8;
    private static final int APART = 20;
    private static final int WIDTH = CHUNKS * 16;
    private static final int X = 640;
    private static final int Y = 140;
    private static final int Z = 640;
    private static final List<Holder.Reference<GameEvent>> SOUNDS = List.of(GameEvent.STEP, GameEvent.STEP, GameEvent.STEP, GameEvent.HIT_GROUND, GameEvent.EAT,
        GameEvent.BLOCK_PLACE, GameEvent.ENTITY_DAMAGE);

    private final ServerLevel level;
    private final SelfCheck.Expect expect;
    private final List<BlockPos> sculk = new ArrayList<>();
    private final List<BlockState> placed = new ArrayList<>();
    private Entity walker;

    private SculkCheck(ServerLevel level, SelfCheck.Expect expect) {
        this.level = level;
        this.expect = expect;
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        SculkCheck check = new SculkCheck(server.overworld(), expect);
        boolean before = Config.FASTER_SCULK.get();
        for (int x = 0; x < CHUNKS; x++) {
            for (int z = 0; z < CHUNKS; z++) {
                check.level.setChunkForced((X >> 4) + x, (Z >> 4) + z, true);
            }
        }
        long end = System.nanoTime() + 60_000_000_000L;
        server.managedBlock(() -> System.nanoTime() > end || check.isLoaded());
        expect.that("sculk", "chunks load", check.isLoaded());
        check.walker = EntityType.COW.create(check.level, EntitySpawnReason.COMMAND);
        check.walker.setPos(X, Y + 1, Z);
        check.idle("no sculk");
        check.place();
        check.idle(check.sculk.size() + " sculk blocks, all quiet");
        check.steps("steps right next to sculk", 1);
        check.steps("steps 10 blocks above sculk, too far to hear", 10);
        check.same();
        check.catalyst();
        Config.FASTER_SCULK.set(before);
    }

    private boolean isLoaded() {
        for (int x = 0; x < CHUNKS; x++) {
            for (int z = 0; z < CHUNKS; z++) {
                if (!level.isPositionEntityTicking(new BlockPos(X + x * 16, Y, Z + z * 16))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Floating carpets of sculk: sensors on 8 blocks in 100, and catalysts and shriekers as many for each sensor as in a big deep dark. */
    private void place() {
        RandomSource random = RandomSource.create(4);
        for (int layer = 0; layer < LAYERS; layer++) {
            for (int x = 0; x < WIDTH; x++) {
                for (int z = 0; z < WIDTH; z++) {
                    float pick = random.nextFloat();
                    Block block = pick < 0.08F ? Blocks.SCULK_SENSOR : pick < 0.1F ? Blocks.SCULK_CATALYST : pick < 0.108F ? Blocks.SCULK_SHRIEKER : null;
                    if (block != null) {
                        sculk.add(new BlockPos(X + x, Y + layer * APART, Z + z));
                        placed.add(block.defaultBlockState());
                    }
                }
            }
        }
        reset();
    }

    private void reset() {
        for (BlockPos pos : sculk) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        // Long enough for what was scheduled for the old sculk to pass.
        for (int i = 0; i < 100; i++) {
            level.tick(() -> false);
        }
        for (int i = 0; i < sculk.size(); i++) {
            level.setBlock(sculk.get(i), placed.get(i), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        level.tick(() -> false);
    }

    private static double median(List<Long> nanos) {
        return nanos.stream().mapToLong(Long::longValue).sorted().skip(nanos.size() / 2).findFirst().orElse(0) / 1e6;
    }

    private void idle(String what) {
        List<List<Long>> nanos = List.of(new ArrayList<>(), new ArrayList<>());
        for (int i = 0; i < 1200; i++) {
            int on = i / 2 % 2;
            Config.FASTER_SCULK.set(on == 1);
            long start = System.nanoTime();
            level.tickBlockEntities();
            if (i >= 400) {
                nanos.get(on).add(System.nanoTime() - start);
            }
        }
        LOGGER.info(String.format(Locale.ROOT, "SELFCHECK sculk: ticking block entities, %s: %.3f ms without and %.3f ms with less work",
            what, median(nanos.get(0)), median(nanos.get(1))));
    }

    private Vec3 spot(RandomSource random, double above) {
        return new Vec3(X + 8 + random.nextDouble() * (WIDTH - 16), Y + random.nextInt(LAYERS) * APART + above, Z + 8 + random.nextDouble() * (WIDTH - 16));
    }

    /** A hundred steps a tick, then the tick they are heard in. */
    private void steps(String what, double above) {
        List<List<Long>> heard = List.of(new ArrayList<>(), new ArrayList<>());
        List<List<Long>> ticks = List.of(new ArrayList<>(), new ArrayList<>());
        RandomSource random = RandomSource.create(5);
        for (int i = 0; i < 300; i++) {
            int on = i / 25 % 2;
            Config.FASTER_SCULK.set(on == 1);
            // Mobs come in groups: ten of them, ten steps each.
            Vec3[] spots = new Vec3[100];
            for (int group = 0; group < 10; group++) {
                Vec3 middle = spot(random, above);
                for (int k = 0; k < 10; k++) {
                    spots[group * 10 + k] = middle.add(random.nextDouble() * 6 - 3, 0, random.nextDouble() * 6 - 3);
                }
            }
            long start = System.nanoTime();
            for (Vec3 at : spots) {
                level.gameEvent(GameEvent.STEP, at, GameEvent.Context.of(walker, Blocks.STONE.defaultBlockState()));
            }
            long middle = System.nanoTime();
            level.tick(() -> false);
            if (i >= 100) {
                heard.get(on).add(middle - start);
                ticks.get(on).add(System.nanoTime() - middle);
            }
        }
        LOGGER.info(String.format(Locale.ROOT, "SELFCHECK sculk: 100 %s: %.3f ms without and %.3f ms with less work. The tick after: %.2f and %.2f ms",
            what, median(heard.get(0)), median(heard.get(1)), median(ticks.get(0)), median(ticks.get(1))));
    }

    /** The same sounds at the same ticks: does every sensor do the same? Twice without less work first, to show that the test itself is repeatable. */
    private void same() {
        List<List<int[]>> logs = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (int run = 0; run < 3; run++) {
            Config.FASTER_SCULK.set(run == 2);
            reset();
            RandomSource random = RandomSource.create(6);
            // Some wool is in the way.
            for (int i = 0; i < 400; i++) {
                level.setBlock(BlockPos.containing(spot(random, 1)), Blocks.WHITE_WOOL.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            for (int tick = 0; tick < 100; tick++) {
                if (tick % 60 < 40) {
                    for (int i = 0; i < 60; i++) {
                        Vec3 at = spot(random, random.nextInt(24) - 11);
                        for (int again = random.nextInt(3); again >= 0; again--) {
                            level.gameEvent(SOUNDS.get(random.nextInt(SOUNDS.size())), again == 1 ? at.add(1, 0, 0) : at, GameEvent.Context.of(walker));
                        }
                    }
                }
                level.tick(() -> false);
                logs.get(run).add(state());
            }
        }
        long changes = 0;
        for (int tick = 1; tick < logs.get(0).size(); tick++) {
            changes += Arrays.equals(logs.get(0).get(tick), logs.get(0).get(tick - 1)) ? 0 : 1;
        }
        LOGGER.info("SELFCHECK sculk: compared {} blocks for {} ticks, something changed in {}", sculk.size(), logs.get(0).size(), changes);
        expect.that("sculk", "the test repeats itself", changes > 60 && isSame("without, twice", logs.get(0), logs.get(1)));
        expect.that("sculk", "every sensor does the same each tick", isSame("without and with", logs.get(0), logs.get(2)));
    }

    /** What each sensor and shrieker is doing: its look, the last thing it heard, and what is on its way. */
    private int[] state() {
        int[] now = new int[sculk.size()];
        for (int i = 0; i < now.length; i++) {
            if (level.getBlockEntity(sculk.get(i)) instanceof VibrationSystem listener) {
                var heard = listener.getVibrationData().getCurrentVibration();
                now[i] = Arrays.hashCode(new int[] {Block.getId(level.getBlockState(sculk.get(i))), listener.getVibrationData().getTravelTimeInTicks(),
                    listener instanceof SculkSensorBlockEntity sensor ? sensor.getLastVibrationFrequency() : 0,
                    heard == null ? 0 : heard.pos().hashCode() * 31 + heard.gameEvent().getRegisteredName().hashCode()});
            }
        }
        return now;
    }

    private boolean isSame(String what, List<int[]> one, List<int[]> other) {
        for (int tick = 0; tick < one.size(); tick++) {
            int at = Arrays.mismatch(one.get(tick), other.get(tick));
            if (at >= 0) {
                int different = 0;
                for (int i = 0; i < sculk.size(); i++) {
                    different += one.get(tick)[i] == other.get(tick)[i] ? 0 : 1;
                }
                LOGGER.info("SELFCHECK sculk: {}: {} blocks differ from tick {}, the first is {} at {}", what, different, tick, placed.get(at), sculk.get(at));
                return false;
            }
        }
        return true;
    }

    /** Sculk that was asleep still spreads when something dies next to it. */
    private void catalyst() {
        Config.FASTER_SCULK.set(true);
        SculkCatalystBlockEntity catalyst = null;
        for (BlockPos pos : sculk) {
            if (level.getBlockEntity(pos) instanceof SculkCatalystBlockEntity found) {
                catalyst = found;
                break;
            }
        }
        var spreader = catalyst.getListener().getSculkSpreader();
        spreader.addCursors(catalyst.getBlockPos(), 5);
        int before = spreader.getCursors().size();
        for (int i = 0; i < 400 && !spreader.getCursors().isEmpty(); i++) {
            level.tick(() -> false);
        }
        expect.that("sculk", "a catalyst uses up its charge", before == 1 && spreader.getCursors().isEmpty());
    }
}
