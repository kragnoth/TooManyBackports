package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.block.PotentSulfurBlock;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/** Development only: a client that builds scenes, saves pictures of them in its shots folder, and quits. See tools/shots.sh. */
public final class Shots {
    static final Logger LOG = LogUtils.getLogger();
    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static final List<String> ONLY = List.of(System.getProperty("toomanybackports.shots.only", "").split(","));
    private static boolean started;
    private static boolean planned;

    private Shots() {
    }

    /** One thing to do each tick until it returns true. */
    interface Step {
        boolean tick();
    }

    public static void start(String set) {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick(set));
    }

    private static void tick(String set) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.getOverlay() != null || mc.screen == null) {
                return;
            }
            started = true;
            new File("shots").mkdirs();
            mc.options.pauseOnLostFocus = false;
            boolean flat = set.equals("studio") || set.equals("rides") || set.equals("particles");
            mc.options.renderDistance().set(flat ? 8 : 14);
            var settings = new LevelSettings("shots", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true,
                WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("shots-" + System.currentTimeMillis(), settings, new WorldOptions(26, !flat, false),
                flat ? WorldPresets::createFlatWorldDimensions : WorldPresets::createNormalWorldDimensions, mc.screen);
            return;
        }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) {
            return;
        }
        if (!planned) {
            planned = true;
            pause(60);
            commands("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
                "time set 3000", "weather clear 1000000");
            step(() -> mc.options.hideGui = true);
            switch (set) {
                case "studio" -> StudioShots.plan();
                case "wild" -> WildShots.plan();
                case "rides" -> ClientFixCheck.planRides();
                case "particles" -> ParticleBench.plan();
                default -> CampShots.plan();
            }
            step(() -> {
                LOG.info("[shots] done");
                Runtime.getRuntime().halt(0);
            });
        }
        Step step = STEPS.poll();
        if (step == null) {
            return;
        }
        try {
            if (!step.tick()) {
                STEPS.addFirst(step);
            }
        } catch (Throwable e) {
            LOG.error("[shots] step failed", e);
        }
    }

    static boolean wanted(String part) {
        return ONLY.contains("") || ONLY.contains(part);
    }

    static void step(Runnable run) {
        STEPS.add(() -> {
            run.run();
            return true;
        });
    }

    static void pause(int ticks) {
        STEPS.add(waiting(ticks));
    }

    private static Step waiting(int ticks) {
        int[] left = {ticks};
        return () -> --left[0] <= 0;
    }

    /** Works something out on the server; the steps that {@code then} adds run next, before the ones already planned. */
    static <T> void find(Supplier<T> work, Consumer<T> then) {
        Object[] future = {null};
        STEPS.add(() -> {
            if (future[0] == null) {
                future[0] = server().submit(work);
            }
            @SuppressWarnings("unchecked")
            var result = (java.util.concurrent.CompletableFuture<T>) future[0];
            if (!result.isDone()) {
                return false;
            }
            List<Step> later = new ArrayList<>(STEPS);
            STEPS.clear();
            try {
                then.accept(result.join());
            } catch (Throwable e) {
                LOG.error("[shots] server step failed", e);
            }
            STEPS.addAll(later);
            return true;
        });
    }

    static void onServer(Consumer<ServerPlayer> run) {
        find(() -> {
            run.accept(server().getPlayerList().getPlayers().getFirst());
            return true;
        }, done -> {
        });
    }

    static MinecraftServer server() {
        return Minecraft.getInstance().getSingleplayerServer();
    }

    static ServerLevel level() {
        return server().overworld();
    }

    /** Commands run as the server; one that fails is logged by the game. */
    static void commands(String... lines) {
        onServer(player -> {
            for (String line : lines) {
                server().getCommands().performPrefixedCommand(server().createCommandSourceStack(), line);
            }
        });
    }

    static void set(int x, int y, int z, String block) {
        commands("setblock " + x + " " + y + " " + z + " " + id(block));
    }

    static void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        commands("fill " + x1 + " " + y1 + " " + z1 + " " + x2 + " " + y2 + " " + z2 + " " + id(block));
    }

    /** Our block unless it names another namespace. */
    private static String id(String block) {
        return block.matches("[a-z_]+:.*") ? block : TooManyBackports.MOD_ID + ":" + block;
    }

    /** Puts the camera (not the feet) at the first point, looking at the second. */
    static void look(double x, double y, double z, double atX, double atY, double atZ) {
        double dx = atX - x;
        double dy = atY - y;
        double dz = atZ - z;
        double yaw = Math.toDegrees(Math.atan2(-dx, dz));
        double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        String move = String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", x, y - 1.62, z, yaw, pitch);
        // Flying stops on the ground, so leave it first.
        commands(move);
        pause(3);
        step(() -> {
            var player = Minecraft.getInstance().player;
            if (player.getAbilities().mayfly) {
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            }
        });
        commands(move);
    }

    /** Commands only work on loaded chunks, so go there before building. */
    static void go(int x, int z) {
        commands("tp @p " + x + " 0 " + z);
        generated(new BlockPos(x, 0, z), 32);
        pause(5);
    }

    /** Waits until everything in view is drawn. */
    static void rendered(int least) {
        int[] age = {0};
        STEPS.add(() -> ++age[0] >= 900 || age[0] >= least && Minecraft.getInstance().levelRenderer.hasRenderedAllSections());
    }

    /** Waits until the server has fully generated the chunks this far around, and the client has the middle one. */
    static void generated(BlockPos at, int blocks) {
        int[] age = {0};
        STEPS.add(() -> {
            if (++age[0] > 2400) {
                LOG.warn("[shots] gave up waiting for chunks at {}", at.toShortString());
                return true;
            }
            if (age[0] % 10 != 0) {
                return false;
            }
            // Only the server thread may ask for its chunks.
            boolean ready = server().submit(() -> {
                var chunks = level().getChunkSource();
                for (int x = at.getX() - blocks; x <= at.getX() + blocks; x += 16) {
                    for (int z = at.getZ() - blocks; z <= at.getZ() + blocks; z += 16) {
                        if (chunks.getChunkNow(x >> 4, z >> 4) == null) {
                            return false;
                        }
                    }
                }
                return true;
            }).join();
            if (!ready) {
                return false;
            }
            return Minecraft.getInstance().level.hasChunk(at.getX() >> 4, at.getZ() >> 4);
        });
    }

    /** Waits at most ten seconds. */
    static void until(java.util.function.BooleanSupplier ready) {
        int[] age = {0};
        STEPS.add(() -> ++age[0] > 200 || ready.getAsBoolean());
    }

    static void untilErupting(BlockPos geyser) {
        int[] age = {0};
        STEPS.add(() -> {
            BlockState state = Minecraft.getInstance().level.getBlockState(geyser);
            return ++age[0] > 2400 || state.hasProperty(PotentSulfurBlock.STATE) && state.getValue(PotentSulfurBlock.STATE).isErupting();
        });
    }

    static void shot(String name) {
        step(() -> {
            LOG.info("[shots] {}", name);
            Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget(), image -> {
                try (image) {
                    image.writeToFile(new File("shots", name + ".png"));
                } catch (Exception e) {
                    LOG.error("[shots] {}", name, e);
                }
            });
        });
        pause(3);
    }

    static boolean ours(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(TooManyBackports.MOD_ID);
    }
}
