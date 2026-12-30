package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.waypoints.ClientWaypointManager;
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
