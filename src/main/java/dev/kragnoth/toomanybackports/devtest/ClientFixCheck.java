package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.waypoints.ClientWaypointManager;
import net.minecraft.core.particles.ParticleLimit;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.waypoints.TrackedWaypoint;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Development only: like FixCheck, for what only a client does. */
final class ClientFixCheck {
    private static final List<Double> STEPS = new ArrayList<>();
    private static float last;
    private static int frames;
    private static boolean mouse;
    private static double behind;

    private ClientFixCheck() {
    }

    private static void expect(String name, String what, boolean ok) {
        LogUtils.getLogger().info("SELFCHECK client {}: {}: {}", ok ? "ok" : "FAIL", name, what);
    }

    /** At the title screen. */
    static void run() {
        Minecraft mc = Minecraft.getInstance();
        FixCheck.onlyWith(ClientFixCheck::expect, Feature.WAYPOINT_UPDATES, "an unknown waypoint is ignored", () -> {
            try {
                new ClientWaypointManager().updateWaypoint(TrackedWaypoint.empty(UUID.randomUUID()));
                return true;
            } catch (NullPointerException e) {
                return false;
            }
        });
        Button button = Button.builder(Component.empty(), pressed -> {
        }).build();
        button.setFocused(true);
        InputType before = mc.getLastInputType();
        mc.setLastInputType(InputType.MOUSE);
        FixCheck.onlyWith(ClientFixCheck::expect, Feature.BUTTON_HIGHLIGHT, "a clicked button isn't lit", () -> !button.isHoveredOrFocused());
        mc.setLastInputType(InputType.KEYBOARD_TAB);
        expect("button", "is lit when chosen with the keyboard", button.isHoveredOrFocused());
        mc.setLastInputType(before);
        FixCheck.onlyWith(ClientFixCheck::expect, Feature.PARTICLE_LIMIT, "a limited kind of particle still appears after a crowd", ClientFixCheck::appearsAfterCrowd);
    }

    /** Puts as many of a limited kind as its limit allows, then a crowd of others. When all are gone, asks for one more of that kind. */
    private static boolean appearsAfterCrowd() {
        ParticleEngine engine = Minecraft.getInstance().particleEngine;
        engine.clearParticles();
        ParticleLimit limit = new ParticleLimit(1000);
        List<Particle> crowd = new ArrayList<>();
        for (int i = 0; i < 18000; i++) {
            crowd.add(new Counted(i < limit.limit() ? Optional.of(limit) : Optional.empty()));
        }
        crowd.forEach(engine::add);
        engine.tick();
        int most = Integer.parseInt(engine.countParticles());
        crowd.forEach(Particle::remove);
        engine.tick();
        engine.add(new Counted(Optional.of(limit)));
        engine.tick();
        int shown = Integer.parseInt(engine.countParticles());
        engine.clearParticles();
        LogUtils.getLogger().info("SELFCHECK client particle limit: {} of 18000 at once, {} after the crowd", most, shown);
        return shown == 1;
    }

    /** A particle that does nothing, of a kind with a limit or without. */
    private static final class Counted extends NoRenderParticle {
        private final Optional<ParticleLimit> limit;

        Counted(Optional<ParticleLimit> limit) {
            super(null, 0, 0, 0);
            this.limit = limit;
        }

        @Override
        public void tick() {
        }

        @Override
        public Optional<ParticleLimit> getParticleLimit() {
            return limit;
        }
    }

    /** In a world: turns the mouse steadily, or lets the boat turn, and measures how evenly the view follows. */
    static void planRides() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> sample());
        for (var type : new EntityType<?>[] {EntityType.PIG, EntityType.OAK_BOAT}) {
            Shots.onServer(player -> {
                var vehicle = type.create(player.level(), EntitySpawnReason.COMMAND);
                vehicle.snapTo(player.position());
                player.level().addFreshEntity(vehicle);
                player.startRiding(vehicle, true, true);
            });
            Shots.pause(20);
            for (boolean on : new boolean[] {false, true}) {
                ride(type + (on ? " with" : " without") + " the fix, mouse", on, true, false);
                if (type == EntityType.OAK_BOAT) {
                    ride(type + (on ? " with" : " without") + " the fix, steering", on, false, true);
                }
            }
            Shots.onServer(player -> {
                var vehicle = player.getVehicle();
                player.stopRiding();
                vehicle.discard();
            });
            Shots.pause(5);
        }
    }

    private static void ride(String name, boolean on, boolean turnMouse, boolean steer) {
        Shots.step(() -> {
            Config.FEATURES.get(Feature.RIDING_CAMERA).set(on);
            Minecraft.getInstance().options.keyLeft.setDown(steer);
        });
        Shots.pause(10);
        Shots.step(() -> {
            var player = Minecraft.getInstance().player;
            player.setYRot(player.getVehicle().getYRot());
            player.yRotO = player.getYRot();
            mouse = turnMouse;
            behind = 0;
            STEPS.clear();
            frames = 0;
        });
        Shots.pause(60);
        Shots.step(() -> {
            mouse = false;
            // An even turn has a tenth of the turning in a tenth of the frames, one that jumps every tick has nearly all of it there.
            Shots.LOG.info("SELFCHECK ride {}: riding={}, turned {} degrees, {} of it in the biggest tenth of the frames, {} degrees behind the mouse",
                name, Minecraft.getInstance().player.isPassenger(), Math.round(STEPS.stream().mapToDouble(d -> d).sum()), String.format("%.2f", share()), String.format("%.2f", behind / frames));
            Minecraft.getInstance().options.keyLeft.setDown(false);
        });
    }

    private static double share() {
        var sorted = STEPS.stream().sorted(Comparator.reverseOrder()).toList();
        double all = sorted.stream().mapToDouble(d -> d).sum();
        return sorted.stream().limit(Math.max(1, sorted.size() / 10)).mapToDouble(d -> d).sum() / all;
    }

    /** Asks for the view ten times between two ticks, as a game with 200 frames a second would. */
    private static void sample() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        for (int frame = 0; frame < 10; frame++) {
            if (mouse) {
                player.turn(frames / 100 % 2 == 0 ? 4 : -4, 0); // six degrees a tick, back and forth
            }
            float view = player.getViewYRot(frame / 10F);
            if (mouse) {
                behind += Math.abs(Mth.wrapDegrees(player.getYRot() - view));
            }
            if (frames++ > 0) {
                STEPS.add((double) Math.abs(Mth.wrapDegrees(view - last)));
            }
            last = view;
        }
    }
}
