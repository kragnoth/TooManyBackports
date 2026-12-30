package dev.kragnoth.toomanybackports.devtest;

import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.ParticleLevel;
import dev.kragnoth.toomanybackports.client.ParticleWork;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.management.ObjectName;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ContinuousProfiler;
import net.minecraft.util.profiling.ProfileResults;
import net.minecraft.util.profiling.ResultField;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Development only: shows what the particle levels do, then builds boilers of the Create mod with nine blaze burners each
 * and their steam engines and measures what their particles cost. The boilers need Create in build/shots/particles/mods,
 * the rest doesn't. See docs/fixes-and-performance.md.
 */
final class ParticleBench {
    private static final int FLOOR = -60;
    private static final String PART = "\u001e";
    private static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    private static final List<BlockPos> BOILERS = new CopyOnWriteArrayList<>();
    private static final int CROWD = Integer.getInteger("toomanybackports.particles.crowd", 0);
    private static final ParticleOptions CROWD_FLAME = ParticleTypes.SOUL_FIRE_FLAME;
    private static boolean noParticles;
    private static boolean crowding;
    private static boolean counting;
    private static long ticks;
    private static long particles;
    private static long frames;
    private static long quads;
    private static double covered;
    private static long started;
    private static long allocated;
    private static long cpu;
    private static final ParticlesRenderState SCRATCH = new ParticlesRenderState();
    private static long between;
    private static long betweenTicks;
    private static long asked;
    private static long leftOut;

    private ParticleBench() {
    }

    static void plan() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> afterTick());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre event) -> beforeFrame());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> pump(event.getServer().overworld()));
        Shots.commands("difficulty peaceful");
        Shots.go(0, 0);
        if (Shots.wanted("checks")) {
            checks();
        }
        boolean create = BuiltInRegistries.BLOCK.getOptional(Identifier.parse("create:blaze_burner")).isPresent();
        int setups = create ? Integer.getInteger("toomanybackports.particles.setups", 4) : 0;
        if (!create) {
            Shots.LOG.warn("SELFCHECK particles: the Create mod isn't in build/shots/particles/mods, so there are no boilers. Use -Pcrowd=600 for particles like theirs");
        }
        int side = (int) Math.ceil(Math.sqrt(setups));
        // Particles only appear within 32 blocks of the camera, so more than four boilers stand closer together.
        int apart = setups > 4 ? 9 : 14;
        for (int i = 0; i < setups; i++) {
            boiler(i % side * apart, i / side * apart);
        }
        double middle = Math.max(0, side - 1) * apart / 2.0 + 1.5;
        double away = setups > 4 ? 10 : 13;
        Shots.look(middle - away, FLOOR + 10, middle - away, middle, FLOOR + 3, middle);
        Shots.step(() -> crowding = true);
        Shots.pause(300);
        Shots.rendered(20);
        String scene = setups + "-boilers-" + CROWD + "-more";
        Shots.step(() -> Shots.LOG.info("SELFCHECK particles: {}, kinds of particles: {}", scene, census()));
        String[] modes = System.getProperty("toomanybackports.particles.modes", "none,off,identical,balanced,strong").split(",");
        if (Shots.wanted("measure")) {
            for (int round = 0; round < Integer.getInteger("toomanybackports.particles.rounds", 3); round++) {
                for (String mode : modes) {
                    measure(mode, 200);
                }
            }
        }
        if (Shots.wanted("shots")) {
            for (String mode : modes) {
                mode(mode);
                Shots.pause(200);
                Shots.shot("particles-" + scene + "-" + mode);
            }
        }
        Shots.step(ParticleBench::saveRecording);
    }

    /** With -Pjfr=file the game records where its time goes. Shots stops the game too abruptly for that to be saved by itself. */
    private static void saveRecording() {
        String file = System.getProperty("toomanybackports.particles.jfr");
        if (file != null) {
            try {
                ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"), "jfrDump",
                    new Object[] {new String[] {"filename=" + file}}, new String[] {String[].class.getName()});
            } catch (Exception e) {
                Shots.LOG.error("[shots] particles: no recording", e);
            }
        }
    }

    private static void mode(String name) {
        Shots.step(() -> {
            noParticles = name.equals("none");
            Config.PARTICLE_LEVEL.set(noParticles ? ParticleLevel.OFF : ParticleLevel.valueOf(name.toUpperCase(Locale.ROOT)));
        });
    }

    private static void expect(String what, boolean ok) {
        Shots.LOG.info("SELFCHECK particles {}: {}", ok ? "ok" : "FAIL", what);
    }

    /** Shows what each level does, with it and without. Needs no other mod. */
    private static void checks() {
        // Blocks of every sort a particle can bump into, also ones that are taller or wider than their own space.
        String[] course = {"stone", "oak_fence", "cobblestone_wall", "stone_slab", "oak_stairs", "glass_pane", "iron_bars", "snow", "white_carpet",
            "oak_fence_gate", "scaffolding", "short_grass", "chain", "oak_trapdoor"};
        for (int i = 0; i < course.length; i++) {
            Shots.fill(-24 + i, FLOOR, -24 + i % 3, -24 + i, FLOOR + i % 2, -18 - i % 2, "minecraft:" + course[i]);
        }
        Shots.look(-17, FLOOR + 4, -40, -17, FLOOR + 1, -21);
        Shots.pause(40);
        for (ParticleLevel level : ParticleLevel.values()) {
            Shots.step(() -> Config.PARTICLE_LEVEL.set(level));
            Shots.pause(2);
            Shots.step(() -> openAir(level));
            // A thousand flames 20 blocks away, asked for in each of the ways the game has.
            counted(level, "decorative flames", (int) Math.round(expected(level, 20, 1000)), (world, x, y, z) ->
                world.addParticle(ParticleTypes.FLAME, x, y, z, 0, 0, 0));
            counted(level, "forced flames", 1000, (world, x, y, z) -> world.addParticle(ParticleTypes.FLAME, true, false, x, y, z, 0, 0, 0));
            counted(level, "flames that are always visible", 1000, (world, x, y, z) -> world.addAlwaysVisibleParticle(ParticleTypes.FLAME, x, y, z, 0, 0, 0));
            counted(level, "critical hit sparks, which the config lists", 1000, (world, x, y, z) -> world.addParticle(ParticleTypes.CRIT, x, y, z, 0, 0, 0));
            counted(level, "block breaking bits, which go straight to the engine", 1000, (world, x, y, z) -> Minecraft.getInstance().particleEngine.add(
                new TerrainParticle(world, x, y, z, 0, 0, 0, Blocks.STONE.defaultBlockState())));
            Shots.step(() -> Minecraft.getInstance().particleEngine.clearParticles());
            Shots.commands("particle minecraft:flame -17 %d -20 1 1 1 0 1000 normal".formatted(FLOOR + 4));
            Shots.pause(5);
            Shots.step(() -> expect(level + ": 1000 flames from the server's /particle: " + Minecraft.getInstance().particleEngine.countParticles() + " appear",
                Minecraft.getInstance().particleEngine.countParticles().equals("1000")));
        }
        Shots.step(() -> {
            Config.PARTICLE_LEVEL.set(ParticleLevel.OFF);
            Minecraft.getInstance().particleEngine.clearParticles();
        });
    }

    interface Adder {
        void add(ClientLevel world, double x, double y, double z);
    }

    private static void counted(ParticleLevel level, String what, int expected, Adder adder) {
        // The levels count the particles once a tick, so let a tick pass with none.
        Shots.step(() -> Minecraft.getInstance().particleEngine.clearParticles());
        Shots.pause(2);
        Shots.step(() -> {
            Minecraft mc = Minecraft.getInstance();
            Vec3 eye = mc.gameRenderer.getMainCamera().position();
            for (int i = 0; i < 1000; i++) {
                adder.add(mc.level, eye.x, eye.y, eye.z + 20);
            }
        });
        Shots.pause(2);
        Shots.step(() -> {
            int shown = Integer.parseInt(Minecraft.getInstance().particleEngine.countParticles());
            // Chance decides, so allow four times the usual spread.
            expect(level + ": 1000 " + what + ": " + shown + " appear, expected " + expected, Math.abs(shown - expected) <= (expected == 1000 ? 0 : 65));
        });
    }

    /** How many of this many particles a level lets through on average, when each one that appears makes the crowd bigger. */
    private static double expected(ParticleLevel level, double distance, int asked) {
        double shown = 0;
        for (int i = 0; i < asked; i++) {
            shown += level.share(distance, (int) shown);
        }
        return shown;
    }

    /** Asks for a hundred thousand boxes whether they can move freely, and lets the game work out the same. */
    private static void openAir(ParticleLevel level) {
        ClientLevel world = Minecraft.getInstance().level;
        RandomSource random = RandomSource.create(26);
        int free = 0;
        int wrong = 0;
        ParticleWork.engineTicks(true, 0);
        for (int i = 0; i < 100000; i++) {
            double size = 0.02 + random.nextDouble() * (i % 10 == 0 ? 1.5 : 0.4);
            double x = -26 + random.nextDouble() * 18;
            double y = FLOOR - 1 + random.nextDouble() * 5;
            double z = -26 + random.nextDouble() * 12;
            AABB box = new AABB(x, y, z, x + size, y + size, z + size);
            Vec3 movement = new Vec3(i % 3 == 0 ? 0 : random.nextDouble() - 0.5, i % 5 == 0 ? 0 : random.nextDouble() - 0.5, i % 7 == 0 ? 0 : random.nextDouble() - 0.5);
            if (ParticleWork.nothingToHit(world, box, movement.x, movement.y, movement.z)) {
                free++;
                if (!Entity.collideBoundingBox(null, movement, box, world, List.of()).equals(movement)) {
                    wrong++;
                }
            }
        }
        ParticleWork.engineTicks(false, 0);
        expect(level + ": of 100000 boxes among fences, walls, slabs and more, " + free + " move freely without asking the game, " + wrong + " of them wrongly",
            wrong == 0 && (free > 20000) == level.savesWork());
    }

    /** Nine creative blaze burners at the hottest, a boiler of 3 by 3 by 8 on them, and the 18 engines it can drive. */
    private static void boiler(int x, int z) {
        int top = FLOOR + 8;
        Shots.step(() -> BOILERS.add(new BlockPos(x, FLOOR + 1, z)));
        Shots.commands(
            "fill %d %d %d %d %d %d create:blaze_burner[blaze=seething]{isCreative:1b}".formatted(x, FLOOR, z, x + 2, FLOOR, z + 2),
            "fill %d %d %d %d %d %d create:fluid_tank".formatted(x, FLOOR + 1, z, x + 2, top, z + 2),
            "fill %d %d %d %d %d %d create:shaft[axis=y]".formatted(x + 1, FLOOR + 1, z - 3, x + 1, top, z - 3),
            "fill %d %d %d %d %d %d create:shaft[axis=y]".formatted(x + 1, FLOOR + 1, z + 5, x + 1, top, z + 5),
            "fill %d %d %d %d %d %d create:shaft[axis=y]".formatted(x + 5, FLOOR + 1, z + 1, x + 5, FLOOR + 2, z + 1));
        Shots.pause(10);
        Shots.commands(
            "fill %d %d %d %d %d %d create:steam_engine[face=wall,facing=north]".formatted(x + 1, FLOOR + 1, z - 1, x + 1, top, z - 1),
            "fill %d %d %d %d %d %d create:steam_engine[face=wall,facing=south]".formatted(x + 1, FLOOR + 1, z + 3, x + 1, top, z + 3),
            "fill %d %d %d %d %d %d create:steam_engine[face=wall,facing=east]".formatted(x + 3, FLOOR + 1, z + 1, x + 3, FLOOR + 2, z + 1));
    }

    /** Gives each boiler more water than it can use, as pumps would. */
    private static void pump(ServerLevel level) {
        for (BlockPos boiler : BOILERS) {
            var tank = level.getCapability(Capabilities.Fluid.BLOCK, boiler, null);
            if (tank != null) {
                try (Transaction transaction = Transaction.openRoot()) {
                    tank.insert(FluidResource.of(Fluids.WATER), 400, transaction);
                    transaction.commit();
                }
            }
        }
    }

    private static void measure(String name, int forTicks) {
        mode(name);
        Shots.pause(100);
        Shots.step(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.getDebugOverlay().toggleProfilerChart();
            ticks = particles = frames = quads = betweenTicks = 0;
            covered = 0;
            started = System.nanoTime();
            allocated = THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId());
            cpu = THREADS.getCurrentThreadCpuTime();
            asked = ParticleWork.asked;
            leftOut = ParticleWork.leftOut;
            counting = true;
        });
        Shots.pause(forTicks);
        Shots.step(() -> {
            counting = false;
            Minecraft mc = Minecraft.getInstance();
            double ms = (System.nanoTime() - started) / 1e6;
            long bytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId()) - allocated;
            ProfileResults results = profiler().getResults();
            double perFrame = results.getNanoDuration() / 1e6 / Math.max(1, results.getTickDuration());
            results.saveResults(Path.of("shots", "profile-" + name + "-" + System.currentTimeMillis() + ".txt"));
            double thread = (THREADS.getCurrentThreadCpuTime() - cpu) / 1e6;
            String main = String.join(PART, "root", "frame", "render", "world", "level", "executeFrameGraph", "main");
            double perTick = perFrame * results.getTickDuration() / ticks;
            Shots.LOG.info(String.format(Locale.ROOT, "SELFCHECK particles %s: %.0f particles | each tick %.3f ms for particles of %.2f (block entities %.2f) | "
                    + "each frame %.3f ms collecting particles (%.3f when no tick came in between), %.3f ms in the passes that draw them, of %.1f (%.1f on the processor) | %.0f quads covering %.3f screens | "
                    + "%.0f KB a frame | server tick %.2f ms | left out %d of %d | kinds %s",
                name, (double) particles / ticks, share(results, "root" + PART + "tick", "particles") * perTick, share(results, "root", "tick") * perTick,
                share(results, "root" + PART + "tick", "blockEntities") * perTick,
                share(results, String.join(PART, "root", "frame", "extract", "level"), "particles") * perFrame, betweenTicks / 1e6 / frames,
                (share(results, main, "renderSolidFeatures") + share(results, main, "renderTranslucentFeatures")) * perFrame,
                ms / frames, thread / frames, (double) quads / frames, covered / frames, bytes / 1024.0 / frames,
                mc.getSingleplayerServer().getAverageTickTimeNanos() / 1e6, ParticleWork.leftOut - leftOut, ParticleWork.asked - asked, census()));
            mc.getDebugOverlay().toggleProfilerChart();
            mc.debugEntries.setOverlayVisible(false);
        });
        Shots.pause(3);
    }

    /** The part of the whole time that went to a section of the profiler. */
    private static double share(ProfileResults results, String parent, String name) {
        for (ResultField field : results.getTimes(parent)) {
            if (field.name.equals(name)) {
                return field.globalPercentage / 100;
            }
        }
        return 0;
    }

    private static ContinuousProfiler profiler() {
        try {
            Field field = Minecraft.class.getDeclaredField("fpsPieProfiler");
            field.setAccessible(true);
            return (ContinuousProfiler) field.get(Minecraft.getInstance());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Iterable<ParticleGroup<?>> groups() {
        try {
            Field field = ParticleEngine.class.getDeclaredField("particles");
            field.setAccessible(true);
            return ((Map<?, ParticleGroup<?>>) field.get(Minecraft.getInstance().particleEngine)).values();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, Integer> census() {
        Map<String, Integer> kinds = new TreeMap<>();
        for (ParticleGroup<?> group : groups()) {
            for (Particle particle : group.getAll()) {
                kinds.merge(particle.getClass().getSimpleName(), 1, Integer::sum);
            }
        }
        return kinds;
    }

    /** Stands for more burners than fit around the camera: each place gives off what a burner with nothing on top does. */
    private static void crowd() {
        var level = Minecraft.getInstance().level;
        var random = level.getRandom();
        var eye = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        RandomSource places = RandomSource.create(26);
        for (int i = 0; i < CROWD; i++) {
            double angle = places.nextDouble() * Math.PI * 2;
            double far = 3 + Math.sqrt(places.nextDouble()) * 26;
            double x = eye.x + Math.sin(angle) * far;
            double y = FLOOR + 0.5 + places.nextInt(4);
            double z = eye.z + Math.cos(angle) * far;
            if (random.nextInt(4) != 0) {
                continue;
            }
            level.addParticle(ParticleTypes.LARGE_SMOKE, x + (random.nextDouble() - 0.5) / 4, y, z + (random.nextDouble() - 0.5) / 4, 0, 0, 0);
            double turn = random.nextDouble() * Math.PI * 2;
            double out = 0.25 + random.nextDouble() / 8;
            level.addParticle(CROWD_FLAME, x + Math.sin(turn) * out, y + 0.5, z + Math.cos(turn) * out, 0, 0.0625, 0);
        }
    }

    private static void afterTick() {
        if (crowding && Minecraft.getInstance().level != null && !Minecraft.getInstance().isPaused()) {
            crowd();
        }
        if (noParticles) {
            Minecraft.getInstance().particleEngine.clearParticles();
        }
        if (counting) {
            ticks++;
            for (ParticleGroup<?> group : groups()) {
                particles += group.size();
            }
        }
    }

    /** Counts the quads in front of the camera and adds up how much of the screen they would fill if none hid another. */
    private static void beforeFrame() {
        if (!counting) {
            return;
        }
        frames++;
        Minecraft mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        // Here a tick takes longer than a frame. With a real graphics card most frames follow another frame: collect twice more to see what such a frame costs.
        for (int again = 0; again < 2; again++) {
            long before = System.nanoTime();
            mc.particleEngine.extract(SCRATCH, new Frustum(camera.getCullFrustum()).offset(-3), camera, 0.5F);
            between = System.nanoTime() - before;
            SCRATCH.reset();
        }
        betweenTicks += between;
        Vec3 eye = camera.position();
        var forward = camera.forwardVector();
        double height = mc.getWindow().getHeight();
        double width = mc.getWindow().getWidth();
        double focal = height / 2 / Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
        for (ParticleGroup<?> group : groups()) {
            for (Particle particle : group.getAll()) {
                if (!(particle instanceof SingleQuadParticle quad)) {
                    continue;
                }
                Vec3 to = particle.getPos().subtract(eye);
                double depth = to.x * forward.x() + to.y * forward.y() + to.z * forward.z();
                if (depth < 0.05) {
                    continue;
                }
                double across = Math.sqrt(Math.max(0, to.lengthSqr() - depth * depth)) * focal / depth;
                if (across > Math.hypot(width, height) / 2) {
                    continue;
                }
                double pixels = Math.min(height, 2 * quad.getQuadSize(1) * focal / depth);
                quads += particle.getClass().getSimpleName().equals("SteamJetParticle") ? 4 : 1; // it draws four
                covered += pixels * pixels / (width * height);
            }
        }
    }
}
