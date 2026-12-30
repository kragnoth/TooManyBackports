package dev.kragnoth.toomanybackports.devtest;

import static dev.kragnoth.toomanybackports.devtest.Shots.commands;
import static dev.kragnoth.toomanybackports.devtest.Shots.find;
import static dev.kragnoth.toomanybackports.devtest.Shots.generated;
import static dev.kragnoth.toomanybackports.devtest.Shots.level;
import static dev.kragnoth.toomanybackports.devtest.Shots.look;
import static dev.kragnoth.toomanybackports.devtest.Shots.pause;
import static dev.kragnoth.toomanybackports.devtest.Shots.rendered;
import static dev.kragnoth.toomanybackports.devtest.Shots.shot;
import static dev.kragnoth.toomanybackports.devtest.Shots.step;
import static dev.kragnoth.toomanybackports.devtest.Shots.wanted;

import dev.kragnoth.toomanybackports.TooManyBackports;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** The three biomes as they generate, and the explorer maps. */
final class WildShots {
    /** Camera and the point it looks at. */
    private record View(Vec3 eye, Vec3 at, double score) {
    }

    private WildShots() {
    }

    static void plan() {
        commands("gamemode spectator @p");
        if (wanted("forest")) {
            find(() -> locate("dappled_forest", 80), WildShots::forest);
        }
        if (wanted("sulfur")) {
            find(() -> locate("sulfur_caves", -10), at -> cave("sulfur_caves", at));
        }
        if (wanted("ice")) {
            find(() -> locate("ice_caves", 0), at -> cave("ice_caves", at));
        }
        if (wanted("maps")) maps();
    }

    private static ResourceKey<Biome> key(String biome) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, biome));
    }

    private static BlockPos locate(String biome, int y) {
        var found = level().findClosestBiome3d(b -> b.is(key(biome)), new BlockPos(0, y, 0), 6400, 32, 16);
        Shots.LOG.info("[shots] {} at {}", biome, found == null ? null : found.getFirst());
        return found == null ? null : found.getFirst();
    }

    private static void forest(BlockPos at) {
        if (at == null) return;
        look(at.getX(), 150, at.getZ(), at.getX() + 1, 80, at.getZ() + 40);
        generated(at, 112);
        find(() -> forestViews(at), views -> {
            for (int i = 0; i < views.size(); i++) {
                View view = views.get(i);
                look(view.eye.x, view.eye.y, view.eye.z, view.at.x, view.at.y, view.at.z);
                rendered(80);
                shot("dappled_forest_" + (i + 1));
            }
        });
    }

    private static int ground(int x, int z) {
        return level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** Two views over the trees and three from the ground. */
    private static List<View> forestViews(BlockPos at) {
        List<View> above = new ArrayList<>();
        List<View> below = new ArrayList<>();
        for (int x = at.getX() - 80; x <= at.getX() + 80; x += 8) {
            for (int z = at.getZ() - 80; z <= at.getZ() + 80; z += 8) {
                int y = ground(x, z);
                if (!level().getBiome(new BlockPos(x, y, z)).is(key("dappled_forest"))) continue;
                for (int turn = 0; turn < 8; turn++) {
                    double dx = Math.sin(turn * Math.PI / 4);
                    double dz = Math.cos(turn * Math.PI / 4);
                    Vec3 high = new Vec3(x + 0.5, y + 24, z + 0.5);
                    Vec3 low = new Vec3(x + 0.5, y + 1.8, z + 0.5);
                    above.add(new View(high, high.add(dx * 30, -13, dz * 30), seen(high, dx, -0.4, dz, 60)));
                    below.add(new View(low, low.add(dx * 30, 5, dz * 30), seen(low, dx, 0.15, dz, 40)));
                }
            }
        }
        List<View> best = new ArrayList<>(apart(above, 2, 40));
        best.addAll(apart(below, 3, 24));
        return best;
    }

    private static List<View> apart(List<View> views, int count, double distance) {
        views.sort(Comparator.comparingDouble(View::score).reversed());
        List<View> best = new ArrayList<>();
        for (View view : views) {
            if (best.size() < count && best.stream().allMatch(other -> other.eye.distanceTo(view.eye) > distance)) best.add(view);
        }
        return best;
    }

    /** How much of a fan of lines of sight ends in our blocks, at a distance that shows them well. */
    private static double seen(Vec3 eye, double dx, double dy, double dz, int reach) {
        double score = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int side = -4; side <= 4; side++) {
            for (int rise = -3; rise <= 3; rise++) {
                Vec3 ray = new Vec3(dx - dz * side * 0.2, dy + rise * 0.17, dz + dx * side * 0.2).normalize();
                double t = 0;
                boolean hit = false;
                for (; t < reach && !hit; t += 0.6) {
                    pos.set(eye.x + ray.x * t, eye.y + ray.y * t, eye.z + ray.z * t);
                    var state = level().getBlockState(pos);
                    if (!state.isAir() && (!state.canBeReplaced() || !state.getFluidState().isEmpty())) {
                        hit = true;
                        score += t < 3 ? -4 : Math.min(t, 20) / 20 + (Shots.ours(state) ? 1.5 : 0);
                    }
                }
            }
        }
        return score;
    }

    private static void cave(String biome, BlockPos at) {
        if (at == null) return;
        look(at.getX(), 120, at.getZ(), at.getX() + 1, 0, at.getZ() + 40);
        generated(at, 112);
        if (biome.equals("sulfur_caves")) {
            find(() -> spring(at), spring -> {
                Shots.LOG.info("[shots] spring at {}", spring);
                if (spring == null) return;
                look(spring.getX() + 13, spring.getY() + 9, spring.getZ() - 13, spring.getX(), spring.getY(), spring.getZ());
                rendered(100);
                shot("sulfur_spring");
            });
        }
        find(() -> caveViews(biome, at), views -> {
            for (int i = 0; i < views.size(); i++) {
                View view = views.get(i);
                commands("effect give @p minecraft:night_vision infinite 0 true");
                look(view.eye.x, view.eye.y, view.eye.z, view.at.x, view.at.y, view.at.z);
                pause(10);
                rendered(80);
                shot(biome + "_" + (i + 1));
                if (i == 0) {
                    commands("effect clear @p");
                    pause(20);
                    shot(biome + "_1_without_night_vision");
                }
            }
            commands("effect clear @p");
        });
    }

    /** The spring nearest to here; if none generated, the first that the game's own feature agrees to make in these caves. */
    private static BlockPos spring(BlockPos at) {
        BlockPos natural = surfaceSulfur(at, 112);
        if (natural != null) return natural;
        var feature = level().registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE)
            .getValue(Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, "rooted_sulfur_spring"));
        for (int x = at.getX() - 72; x <= at.getX() + 72; x += 6) {
            for (int z = at.getZ() - 72; z <= at.getZ() + 72; z += 6) {
                for (int y = 50; y > -50; y -= 4) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (level().getBlockState(pos).isAir() && level().getBiome(pos).is(key("sulfur_caves"))
                        && feature.place(level(), level().getChunkSource().getGenerator(), level().getRandom(), pos)) {
                        // It says yes even when it found no room.
                        BlockPos made = surfaceSulfur(pos, 8);
                        if (made != null) {
                            Shots.LOG.info("[shots] made a spring above {}", pos);
                            return made;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static BlockPos surfaceSulfur(BlockPos at, int reach) {
        BlockPos best = null;
        for (int x = at.getX() - reach; x <= at.getX() + reach; x++) {
            for (int z = at.getZ() - reach; z <= at.getZ() + reach; z++) {
                BlockPos top = new BlockPos(x, ground(x, z) - 1, z);
                // A spring's middle is under water.
                for (int down = 0; down < 5; down++) {
                    if (Shots.ours(level().getBlockState(top.below(down))) && (best == null || top.distSqr(at) < best.distSqr(at))) best = top;
                }
            }
        }
        return best;
    }

    private static List<View> caveViews(String biome, BlockPos at) {
        List<View> views = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = at.getX() - 80; x <= at.getX() + 80; x += 6) {
            for (int z = at.getZ() - 80; z <= at.getZ() + 80; z += 6) {
                for (int y = -56; y < 60; y += 5) {
                    if (!level().getBlockState(pos.set(x, y, z)).isAir() || !level().getBiome(pos).is(key(biome))) continue;
                    for (int turn = 0; turn < 8; turn++) {
                        double dx = Math.sin(turn * Math.PI / 4);
                        double dz = Math.cos(turn * Math.PI / 4);
                        Vec3 eye = new Vec3(x + 0.5, y + 0.5, z + 0.5);
                        views.add(new View(eye, eye.add(dx * 10, -1, dz * 10), seen(eye, dx, -0.1, dz, 40)));
                    }
                }
            }
        }
        Shots.LOG.info("[shots] {} views of {}", views.size(), biome);
        return apart(views, 5, 20);
    }

    private static void maps() {
        String[][] maps = {{"abandoned_camp_map", "on_abandoned_camp_swamp", "abandoned_camp"}, {"abandoned_camp_map", "on_abandoned_camp_dappled_forest", "abandoned_camp"},
            {"buried_ancient_city_map", "on_ancient_city_maps", "ancient_city"}, {"buried_mineshaft_map", "on_mineshaft_maps", "mineshaft"},
            {"desert_pyramid_map", "on_desert_pyramid_maps", "desert_pyramid"}, {"warm_ocean_ruins_map", "on_ocean_ruin_warm_maps", "ocean_ruin_warm"}};
        int y = 200;
        commands("gamemode creative @p", "tp @p 0 201 0 0 0");
        pause(60);
        commands("fill -4 200 -6 8 200 5 toomanybackports:poplar_planks", "fill -4 201 5 8 206 5 toomanybackports:poplar_planks");
        for (int i = 0; i < maps.length; i++) {
            String at = (4 - i % 3) + " " + (203 - i / 3) + " 4";
            commands("item replace entity @p weapon.mainhand with toomanybackports:" + maps[i][0],
                "execute positioned 0 64 0 run item modify entity @p weapon.mainhand {function:\"toomanybackports:explorer_map\",destination:\"toomanybackports:" + maps[i][1]
                    + "\",decoration:\"toomanybackports:" + maps[i][2] + "\"}",
                "summon minecraft:item_frame " + at + " {Facing:2b,Fixed:1b,Tags:[\"map" + i + "\"]}",
                "item replace entity @e[tag=map" + i + ",limit=1] contents from entity @p weapon.mainhand");
            if (i == 0) {
                step(() -> Minecraft.getInstance().options.hideGui = false);
                look(3.5, y + 2.6, -4, 3.5, y - 1, 3);
                pause(160);
                shot("map_in_hand");
                step(() -> Minecraft.getInstance().options.hideGui = true);
            }
        }
        commands("clear @p");
        look(3.5, y + 3, 2.6, 3.5, y + 3, 5);
        pause(80);
        shot("maps_in_frames");
        commands("gamemode spectator @p");
    }
}
