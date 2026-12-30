package dev.kragnoth.toomanybackports.devtest;

import static dev.kragnoth.toomanybackports.devtest.Shots.commands;
import static dev.kragnoth.toomanybackports.devtest.Shots.fill;
import static dev.kragnoth.toomanybackports.devtest.Shots.go;
import static dev.kragnoth.toomanybackports.devtest.Shots.look;
import static dev.kragnoth.toomanybackports.devtest.Shots.onServer;
import static dev.kragnoth.toomanybackports.devtest.Shots.pause;
import static dev.kragnoth.toomanybackports.devtest.Shots.set;
import static dev.kragnoth.toomanybackports.devtest.Shots.shot;
import static dev.kragnoth.toomanybackports.devtest.Shots.step;
import static dev.kragnoth.toomanybackports.devtest.Shots.wanted;

import dev.kragnoth.toomanybackports.IceContent;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.entity.IceBall;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/** Close-ups in a flat world. Each scene has its own stretch along x, and the camera looks south. */
final class StudioShots {
    /** The first free layer above the grass. */
    private static final int Y = -60;
    private static final Minecraft MC = Minecraft.getInstance();

    private StudioShots() {
    }

    static void plan() {
        commands("kill @e[type=slime]");
        if (wanted("items")) items();
        step(() -> MC.options.fov().set(50));
        if (wanted("jukebox")) jukebox();
        if (wanted("config")) config();
        if (wanted("blocks")) blocks();
        if (wanted("wood")) wood();
        if (wanted("plants")) plants();
        if (wanted("furniture")) furniture();
        if (wanted("effects")) effects();
        if (wanted("sulfur")) sulfur();
        if (wanted("ice")) ice();
    }

    // ---- items and screens

    private static void items() {
        List<ItemStack> stacks = new ArrayList<>();
        step(() -> {
            for (Item item : BuiltInRegistries.ITEM) {
                if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(TooManyBackports.MOD_ID)) stacks.add(new ItemStack(item));
            }
            for (Item bottle : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW)) {
                stacks.add(PotionContents.createItemStack(bottle, IceContent.FREEZING_POTION));
            }
            Shots.LOG.info("[shots] {} items", stacks.size());
        });
        step(() -> mouse(0, 0));
        for (int page = 0; page < 4; page++) {
            int from = page * 54;
            step(() -> {
                var box = new SimpleContainer(54);
                for (int i = 0; i < 54 && from + i < stacks.size(); i++) box.setItem(i, stacks.get(from + i));
                MC.setScreen(new ContainerScreen(ChestMenu.sixRows(0, MC.player.getInventory(), box), MC.player.getInventory(), Component.literal("Too Many Backports")));
            });
            pause(10);
            shot("items_" + (page + 1));
        }
        step(() -> MC.setScreen(null));
    }

    private static void config() {
        step(() -> MC.options.hideGui = false);
        step(() -> MC.setScreen(new ConfigurationScreen(ModList.get().getModContainerById(TooManyBackports.MOD_ID).orElseThrow(), null)));
        pause(10);
        shot("config_1");
        step(() -> press(MC.screen));
        pause(10);
        shot("config_2");
        step(() -> {
            MC.setScreen(new ConfigurationScreen(ModList.get().getModContainerById(TooManyBackports.MOD_ID).orElseThrow(), null));
        });
        pause(10);
        step(() -> pressLast(MC.screen));
        pause(10);
        shot("config_3");
        step(() -> {
            MC.setScreen(null);
            MC.options.hideGui = true;
        });
    }

    /** The last section's button; "Done" isn't part of the list. */
    private static void pressLast(ContainerEventHandler screen) {
        for (var child : screen.children()) {
            if (child instanceof net.minecraft.client.gui.components.OptionsList list) {
                press(list.children().getLast());
                return;
            }
        }
    }

    private static boolean press(ContainerEventHandler parent) {
        for (var child : parent.children()) {
            if (child instanceof Button button && button.active) {
                button.onPress(new KeyEvent(257, 0, 0));
                return true;
            }
            if (child instanceof ContainerEventHandler inner && press(inner)) return true;
        }
        return false;
    }

    // ---- blocks

    private static void row(int x, int y, int z, String... blocks) {
        for (int i = 0; i < blocks.length; i++) {
            // West is on the right when looking south.
            set(x - i * 2, y, z, blocks[i]);
        }
    }

    private static String[] shapes(String base, String stem) {
        return new String[] {base, stem + "_stairs[facing=south]", stem + "_slab", stem + "_wall"};
    }

    /** Rows of blocks, each a step higher and further back than the one before. */
    private static void family(String name, int x, String[]... rows) {
        go(x, 0);
        fill(x - 9, Y - 1, -2, x + 3, Y - 1, rows.length * 2 + 2, "minecraft:smooth_stone");
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) fill(x - 9, Y, i * 2, x + 3, Y + i - 1, i * 2 + 1, "minecraft:smooth_stone");
            row(x, Y + i, i * 2, rows[i]);
        }
        double middle = x - 2.5;
        look(middle, Y + 5, -7.5, middle, Y + rows.length / 2.0 - 0.2, rows.length);
        pause(10);
        Shots.rendered(30);
        shot(name);
    }

    private static void blocks() {
        family("blocks_cinnabar", 0, shapes("cinnabar", "cinnabar"), shapes("polished_cinnabar", "polished_cinnabar"), shapes("cinnabar_bricks", "cinnabar_brick"),
            new String[] {"chiseled_cinnabar"});
        family("blocks_sulfur", 40, shapes("sulfur", "sulfur"), shapes("polished_sulfur", "polished_sulfur"), shapes("sulfur_bricks", "sulfur_brick"),
            new String[] {"chiseled_sulfur", "potent_sulfur"});
        family("blocks_calcite", 80, shapes("minecraft:calcite", "calcite"), shapes("polished_calcite", "polished_calcite"),
            shapes("polished_calcite_bricks", "polished_calcite_brick"), new String[] {"calcite_pillar", "calcite_pillar[axis=x]"});
        family("blocks_ice_snow", 120, shapes("snow_bricks", "snow_brick"), shapes("packed_ice_bricks", "packed_ice_brick"),
            new String[] {"chiseled_packed_ice", "chiseled_soulshale"});
        for (String kind : List.of("wool", "concrete")) {
            int x = kind.equals("wool") ? 160 : 200;
            go(x, 0);
            fill(x - 17, Y - 1, -2, x + 2, Y - 1, 8, "minecraft:smooth_stone");
            for (int i = 0; i < 16; i++) {
                String color = DyeColor.byId(i).getName();
                set(x - i, Y, 0, color + "_" + kind + "_slab");
                set(x - i, Y, 2, color + "_" + kind + "_stairs[facing=south]");
                set(x - i, Y, 3, "minecraft:" + color + "_" + kind);
                set(x - i, Y + 1, 3, color + "_" + kind + "_stairs[facing=south]");
            }
            look(x - 7, Y + 5.5, -8, x - 7, Y + 0.3, 2);
            pause(10);
            Shots.rendered(30);
            shot("blocks_" + kind);
        }
    }

    private static void wood() {
        int x = 260;
        go(x, 0);
        fill(x - 14, Y, 6, x + 4, Y + 3, 6, "poplar_planks");
        row(x + 2, Y, 3, "poplar_log", "stripped_poplar_log", "poplar_wood", "stripped_poplar_wood", "poplar_planks", "poplar_stairs[facing=south]", "poplar_slab");
        for (int i = 0; i < 3; i++) set(x - 12 - i, Y, 3, "poplar_fence");
        set(x + 2, Y, 0, "poplar_fence_gate");
        set(x, Y, 0, "poplar_pressure_plate");
        set(x - 2, Y, 0, "poplar_trapdoor[facing=north,open=false,half=bottom]");
        set(x - 4, Y, 0, "poplar_sign[rotation=8]{front_text:{messages:[\"\",\"Too Many\",\"Backports\",\"\"]}}");
        set(x - 6, Y, 0, "poplar_sapling");
        set(x - 8, Y, 0, "potted_poplar_sapling");
        commands("summon toomanybackports:poplar_boat " + (x - 10.5) + " " + Y + " 0.5 {Rotation:[150f,0f]}",
            "summon toomanybackports:poplar_chest_boat " + (x - 13.5) + " " + Y + " 0.5 {Rotation:[150f,0f]}");
        set(x + 2, Y, 5, "poplar_door[half=lower,facing=north]");
        set(x + 2, Y + 1, 5, "poplar_door[half=upper,facing=north]");
        set(x, Y + 2, 5, "poplar_shelf[facing=north]{Items:[{Slot:0b,id:\"minecraft:apple\",count:1},{Slot:1b,id:\"toomanybackports:poplar_boat\",count:1},{Slot:2b,id:\"minecraft:book\",count:1}]}");
        set(x - 2, Y + 2, 5, "poplar_wall_sign[facing=north]{front_text:{messages:[\"\",\"Poplar\",\"\",\"\"]}}");
        set(x - 4, Y + 2, 5, "poplar_wall_hanging_sign[facing=west]{front_text:{messages:[\"\",\"Poplar\",\"\",\"\"]}}");
        set(x - 6, Y + 3, 5, "poplar_slab[type=top]");
        set(x - 6, Y + 2, 5, "poplar_hanging_sign[rotation=8]{front_text:{messages:[\"\",\"Hanging\",\"\",\"\"]}}");
        set(x - 8, Y + 2, 5, "poplar_button[face=wall,facing=north]");
        set(x - 10, Y + 2, 5, "poplar_trapdoor[facing=north,open=true,half=bottom]");
        look(x - 5, Y + 4.5, -10, x - 5, Y + 1, 3);
        pause(20);
        Shots.rendered(30);
        shot("poplar_wood");
        look(x - 2.5, Y + 2.2, 0.5, x - 2.5, Y + 2.2, 5);
        pause(20);
        shot("poplar_wood_wall");
    }

    private static void plants() {
        int x = 320;
        go(x, 0);
        String[] trees = {"yellow_poplar", "orange_poplar", "red_poplar", "fallen_poplar_tree"};
        for (int i = 0; i < trees.length; i++) {
            for (int attempt = 0; attempt < 6; attempt++) {
                commands("execute unless block " + (x - i * 12) + " " + Y + " 14 #minecraft:logs run place feature toomanybackports:" + trees[i] + " " + (x - i * 12) + " " + Y + " 14");
            }
        }
        look(x - 17, Y + 4, -20, x - 17, Y + 7, 14);
        pause(30);
        Shots.rendered(40);
        shot("poplar_trees");
        look(x - 12, Y + 1.7, 0, x - 12, Y + 6.5, 14);
        pause(40);
        Shots.rendered(40);
        shot("poplar_tree_close");

        int p = 380;
        go(p, 0);
        row(p, Y, 2, "red_shrub", "red_shrub", "poplar_sapling", "yellow_poplar_leaves[persistent=true]", "orange_poplar_leaves[persistent=true]", "red_poplar_leaves[persistent=true]");
        fill(p - 14, Y, 2, p - 14, Y + 4, 2, "poplar_log");
        set(p - 14, Y + 1, 1, "shelf_mushroom[facing=north,age=0]");
        set(p - 14, Y + 3, 1, "shelf_mushroom[facing=north,age=1]");
        set(p - 13, Y + 2, 2, "shelf_mushroom[facing=east,age=1]");
        set(p - 15, Y + 3, 2, "shelf_mushroom[facing=west,age=0]");
        look(p - 7, Y + 3, -7, p - 7, Y + 1.5, 2);
        pause(20);
        Shots.rendered(30);
        shot("plants");
        look(p - 12, Y + 2.8, -1.8, p - 13.5, Y + 2.5, 2);
        pause(20);
        shot("shelf_mushrooms");
    }

    // ---- cushions and beds

    private static void furniture() {
        int x = 440;
        go(x, 0);
        fill(x - 17, Y - 1, -2, x + 3, Y - 1, 8, "poplar_planks");
        for (int i = 0; i < 16; i++) {
            commands("summon toomanybackports:cushion " + (x + 0.5 - (i % 8) * 1.5) + " " + Y + " " + (i / 8 * 2 + 0.5) + " {color:\"" + DyeColor.byId(i).getName() + "\"}");
        }
        look(x - 4.7, Y + 4.5, -5.5, x - 4.7, Y, 1.5);
        pause(20);
        Shots.rendered(30);
        shot("cushions");

        set(x - 14, Y, 1, "straw_bed[part=foot,facing=south]");
        set(x - 14, Y, 2, "straw_bed[part=head,facing=south]");
        look(x - 11.2, Y + 2.6, -1.3, x - 13.5, Y + 0.2, 1.8);
        pause(20);
        shot("straw_bed");

        // Sit down, seen from the front.
        commands("summon toomanybackports:cushion " + (x + 0.5) + " " + Y + " 6.5 {color:\"red\",Tags:[\"seat\"]}", "tp @p " + (x + 0.5) + " " + Y + " 6.5 180 -20",
            "ride @p mount @e[tag=seat,limit=1]");
        step(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        pause(20);
        shot("cushion_sitting");
        step(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        commands("ride @p dismount", "time set 14000", "effect give @p minecraft:night_vision 60 0 true", "gamemode survival @p", "tp @p " + (x - 12.5) + " " + Y + " 1.5 90 40");
        pause(10);
        onServer(player -> use(player, new BlockPos(x - 14, Y, 1)));
        pause(25);
        step(() -> {
            MC.setScreen(null);
            MC.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        pause(4);
        shot("straw_bed_sleeping");
        step(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        onServer(player -> {
            if (player.isSleeping()) player.stopSleepInBed(true, true);
        });
        commands("time set 3000", "effect clear @p", "gamemode creative @p");
        pause(10);
    }

    private static void use(net.minecraft.server.level.ServerPlayer player, BlockPos pos) {
        var state = player.level().getBlockState(pos);
        var result = state.useWithoutItem(player.level(), player, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        Shots.LOG.info("[shots] used {}: {}", state, result);
    }

    // ---- sulfur

    private static void sulfur() {
        int x = 500;
        go(x, 0);
        fill(x - 22, Y - 1, -2, x + 4, Y - 1, 12, "minecraft:smooth_stone");
        String[] inside = {"", "minecraft:oak_planks", "minecraft:blue_ice", "minecraft:tnt", "minecraft:magma_block", "minecraft:white_wool", "minecraft:honeycomb_block",
            "minecraft:gold_block", "packed_ice_bricks", "minecraft:soul_sand"};
        for (int i = 0; i < inside.length; i++) {
            String block = inside[i].isEmpty() ? "" : ",equipment:{body:{id:\"" + (inside[i].contains(":") ? "" : "toomanybackports:") + inside[i] + "\"}}";
            commands("summon toomanybackports:sulfur_cube " + (x + 0.5 - (i % 5) * 2.2) + " " + Y + " " + (i / 5 * 3 + 1.5)
                + " {NoAI:1b,Silent:1b,PersistenceRequired:1b,Size:1,Rotation:[180f,0f]" + block + "}");
        }
        for (int i = 0; i < 2; i++) {
            commands("summon toomanybackports:sulfur_cube " + (x - 10.8 - i * 1.3) + " " + Y + " 1.5 {NoAI:1b,Silent:1b,Size:0,Age:-24000,Rotation:[180f,0f]}");
        }
        look(x - 5, Y + 4.2, -7, x - 5, Y + 0.6, 2.5);
        pause(30);
        Shots.rendered(30);
        shot("sulfur_cubes");

        int s = 540;
        go(s, 0);
        fill(s - 10, Y - 1, 0, s + 2, Y - 1, 6, "sulfur");
        fill(s - 10, Y + 5, 0, s + 2, Y + 5, 6, "sulfur");
        fill(s - 10, Y, 6, s + 2, Y + 4, 6, "sulfur");
        spike(s, 2, "sulfur_spike", 1, 1);
        spike(s - 2, 3, "sulfur_spike", 2, 1);
        spike(s - 4, 2, "sulfur_spike", 3, 1);
        spike(s - 6, 3, "sulfur_spike", 2, 2);
        merged(s - 8, 3, "sulfur_spike");
        look(s - 3.5, Y + 2.4, -5, s - 3.5, Y + 2.4, 3);
        pause(20);
        Shots.rendered(30);
        shot("sulfur_spikes");

        int g = 580;
        String[] below = {"minecraft:stone", "minecraft:magma_block", "minecraft:lava"};
        String[] names = {"gas", "geyser_periodic", "geyser_continuous"};
        for (int i = 0; i < 3; i++) {
            int at = g + i * 40;
            go(at, 0);
            fill(at - 3, Y - 2, -3, at + 3, Y - 1, 3, "sulfur");
            fill(at - 2, Y - 1, -2, at + 2, Y - 1, 2, "minecraft:water");
            set(at, Y - 3, 0, below[i]);
            set(at, Y - 2, 0, "potent_sulfur");
            look(at + 1, Y + 5, -14, at + 0.5, Y + (i == 0 ? 0 : 4), 0.5);
            Shots.rendered(30);
            pause(i == 1 ? 5 : 100);
            if (i == 1) {
                Shots.untilErupting(new BlockPos(at, Y - 2, 0));
                pause(30);
            }
            shot("sulfur_" + names[i]);
        }
    }

    /** A spike from the floor and one from the ceiling, five blocks up. */
    private static void spike(int x, int z, String block, int up, int down) {
        String[][] parts = {{"tip"}, {"frustum", "tip"}, {"base", "frustum", "tip"}};
        for (int i = 0; i < up; i++) set(x, Y + i, z, block + "[vertical_direction=up,thickness=" + parts[up - 1][i] + "]");
        for (int i = 0; i < down; i++) set(x, Y + 4 - i, z, block + "[vertical_direction=down,thickness=" + parts[down - 1][i] + "]");
    }

    private static void merged(int x, int z, String block) {
        set(x, Y, z, block + "[vertical_direction=up,thickness=base]");
        set(x, Y + 1, z, block + "[vertical_direction=up,thickness=frustum]");
        set(x, Y + 4, z, block + "[vertical_direction=down,thickness=frustum]");
        set(x, Y + 3, z, block + "[vertical_direction=down,thickness=tip_merge]");
        set(x, Y + 2, z, block + "[vertical_direction=up,thickness=tip_merge]");
    }

    // ---- ice

    private static void ice() {
        int x = 720;
        go(x, 0);
        fill(x - 10, Y - 1, 0, x + 2, Y - 1, 6, "minecraft:packed_ice");
        fill(x - 10, Y + 5, 0, x + 2, Y + 5, 6, "minecraft:packed_ice");
        fill(x - 10, Y, 6, x + 2, Y + 4, 6, "minecraft:blue_ice");
        spike(x, 2, "icicle", 1, 1);
        spike(x - 2, 3, "icicle", 2, 1);
        spike(x - 4, 2, "icicle", 3, 1);
        spike(x - 6, 3, "icicle", 1, 3);
        merged(x - 8, 3, "icicle");
        look(x - 3.5, Y + 2.4, -5, x - 3.5, Y + 2.4, 3);
        pause(20);
        Shots.rendered(30);
        shot("icicles");

        int c = 760;
        go(c, 0);
        fill(c - 9, Y - 1, 0, c + 2, Y - 1, 5, "minecraft:snow_block");
        for (int i = 0; i < 4; i++) set(c - i * 2, Y, 1, "brittle_ice[age=" + i + "]");
        row(c, Y, 4, "ice_crystal", "ice_crystal", "ice_crystal", "chiseled_packed_ice");
        look(c - 3, Y + 3.2, -4.5, c - 3, Y + 0.3, 2.5);
        pause(6);
        Shots.rendered(6);
        shot("brittle_ice_and_crystals");

        int f = 800;
        go(f, 0);
        commands("difficulty normal", "time set 18000", "effect give @p minecraft:night_vision infinite 0 true");
        fill(f - 9, Y - 1, -4, f + 4, Y - 1, 8, "minecraft:snow_block");
        String[] mobs = {"minecraft:zombie", "toomanybackports:frostbite", "toomanybackports:frostbite", "toomanybackports:frostbite"};
        String[] extra = {"", "", ",equipment:{mainhand:{id:\"toomanybackports:ice_ball\"}}", ",IsBaby:1b"};
        for (int i = 0; i < mobs.length; i++) {
            commands("summon " + mobs[i] + " " + (f + 0.5 - i * 1.7) + " " + Y + " 2.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]" + extra[i] + "}");
        }
        look(f - 2, Y + 1.8, -3.5, f - 2, Y + 1, 2.5);
        pause(30);
        Shots.rendered(30);
        shot("frostbites_next_to_zombie");

        int t = 840;
        go(t, 0);
        commands("gamemode survival @p", "effect give @p minecraft:resistance infinite 4 true", "tp @p " + (t + 0.5) + " " + Y + " 0.5 0 0",
            "summon toomanybackports:frostbite " + (t + 0.5) + " " + Y + " 11.5 {PersistenceRequired:1b,Silent:1b,Rotation:[180f,0f],equipment:{mainhand:{id:\"toomanybackports:ice_ball\",count:1}}}");
        for (int i = 1; i <= 3; i++) {
            pause(15);
            Shots.until(() -> {
                for (var entity : MC.level.entitiesForRendering()) {
                    if (entity instanceof IceBall && entity.distanceTo(MC.player) < 7) return true;
                }
                return false;
            });
            shot("frostbite_attack_" + i);
        }
        commands("kill @e[type=toomanybackports:frostbite]", "time set 3000", "effect clear @p");
        step(() -> MC.options.hideGui = false);
        commands("effect give @p toomanybackports:freezing 60 0", "item replace entity @p weapon.mainhand with toomanybackports:ice_ball 16");
        pause(150);
        shot("freezing_effect");
        step(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        pause(10);
        shot("freezing_effect_player");
        step(() -> {
            MC.options.setCameraType(CameraType.FIRST_PERSON);
            MC.options.hideGui = true;
        });
        commands("effect clear @p", "clear @p", "gamemode creative @p");
    }

    // ---- playlists and post effects

    private static void jukebox() {
        int x = 880;
        go(x, 0);
        set(x, Y, 3, "minecraft:jukebox");
        set(x, Y + 1, 3, "minecraft:chest[facing=north]{Items:[{Slot:0b,id:\"toomanybackports:music_disc_bounce\",count:1},{Slot:1b,id:\"toomanybackports:music_disc_flurry\",count:1},{Slot:2b,id:\"minecraft:music_disc_cat\",count:1}]}");
        look(x + 2.3, Y + 2.4, 0, x + 0.5, Y + 0.9, 3.5);
        step(() -> MC.options.hideGui = false);
        pause(25);
        shot("jukebox_playlist");
        onServer(player -> use(player, new BlockPos(x, Y + 1, 3)));
        pause(10);
        // The disc in slot 0 plays, so slot 1 is next.
        step(() -> {
            double scale = MC.getWindow().getGuiScale();
            mouse((MC.screen.width / 2.0 - 88 + 8 + 18 + 8) * scale, (MC.screen.height / 2.0 - 84 + 18 + 8) * scale);
        });
        pause(5);
        shot("jukebox_playlist_screen");
        step(() -> {
            MC.player.closeContainer();
            MC.options.hideGui = true;
        });
        set(x, Y, 3, "minecraft:air");
    }

    /** Moves the game's idea of the mouse, because the hidden display has none. */
    private static void mouse(double x, double y) {
        try {
            for (var axis : java.util.Map.of("xpos", x, "ypos", y).entrySet()) {
                var field = MouseHandler.class.getDeclaredField(axis.getKey());
                field.setAccessible(true);
                field.setDouble(MC.mouseHandler, axis.getValue());
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void effects() {
        look(3, Y + 5, -9, -2.5, Y + 1, 4);
        Shots.rendered(40);
        for (String effect : List.of("invert", "creeper", "spider")) {
            commands("posteffect add @p minecraft:" + effect);
            pause(10);
            shot("posteffect_" + effect);
            commands("posteffect clear @p");
        }
    }
}
