package dev.kragnoth.toomanybackports.devtest;

import static dev.kragnoth.toomanybackports.devtest.Shots.commands;
import static dev.kragnoth.toomanybackports.devtest.Shots.find;
import static dev.kragnoth.toomanybackports.devtest.Shots.generated;
import static dev.kragnoth.toomanybackports.devtest.Shots.level;
import static dev.kragnoth.toomanybackports.devtest.Shots.look;
import static dev.kragnoth.toomanybackports.devtest.Shots.rendered;
import static dev.kragnoth.toomanybackports.devtest.Shots.shot;
import static dev.kragnoth.toomanybackports.devtest.Shots.wanted;

import dev.kragnoth.toomanybackports.TooManyBackports;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.phys.Vec3;

/** Every kind of abandoned camp where it generated: once from a distance, for how it sits in the land, and once close by. */
final class CampShots {
    private static final List<String> CAMPS = List.of("bamboo_jungle", "birch_forest", "cherry_grove", "dappled_forest", "flower_forest", "forest", "meadow",
        "old_growth_birch_forest", "old_growth_pine_taiga", "old_growth_spruce_taiga", "pale_garden", "savanna", "snowy_taiga", "sparse_jungle", "swamp", "taiga",
        "windswept_forest", "wooded_badlands");

    private CampShots() {
    }

    static void plan() {
        commands("gamemode spectator @p");
        for (String camp : CAMPS) {
            if (wanted(camp)) find(() -> locate(camp), at -> visit(camp, at));
        }
    }

    private static BlockPos locate(String camp) {
        var structure = level().registryAccess().lookupOrThrow(Registries.STRUCTURE)
            .get(Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, "abandoned_camp_" + camp)).orElseThrow();
        var found = level().getChunkSource().getGenerator().findNearestMapStructure(level(), HolderSet.direct(structure), BlockPos.ZERO, 100, false);
        BlockPos at = found == null ? null : found.getFirst();
        Shots.LOG.info("[shots] camp {} at {}", camp, at);
        return at;
    }

    private static void visit(String camp, BlockPos at) {
        if (at == null) return;
        look(at.getX(), 170, at.getZ(), at.getX() + 1, 60, at.getZ() + 10);
        generated(at, 64);
        find(() -> parts(camp, at), parts -> {
            Shots.LOG.info("[shots] camp {} has parts {}", camp, parts);
            if (parts.isEmpty()) return;
            view(camp + "_camp", BoundingBox.encapsulatingBoxes(parts).orElseThrow(), new double[] {14, 18, 22}, new double[] {4, 7, 10});
            view(camp + "_camp_tent", parts.getFirst(), new double[] {7, 9, 11}, new double[] {2, 3, 4.5});
        });
    }

    /** The tent comes first. The game widens the whole structure's box, so use the parts' own. */
    private static List<BoundingBox> parts(String camp, BlockPos at) {
        var structures = level().registryAccess().lookupOrThrow(Registries.STRUCTURE);
        return level().structureManager().startsForStructure(ChunkPos.containing(at), s -> structures.getKey(s).getPath().equals("abandoned_camp_" + camp))
            .stream().limit(1).flatMap(start -> start.getPieces().stream()).map(StructurePiece::getBoundingBox).toList();
    }

    private static void view(String name, BoundingBox box, double[] distances, double[] heights) {
        find(() -> eye(box, distances, heights), eye -> {
            BlockPos middle = box.getCenter();
            look(eye.x, eye.y, eye.z, middle.getX() + 0.5, floor(box) + 1.5, middle.getZ() + 0.5);
            rendered(80);
            shot(name);
        });
    }

    private static int floor(BoundingBox box) {
        return level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, box.getCenter().getX(), box.getCenter().getZ()) - 1;
    }

    /** The place with the least in the way. */
    private static Vec3 eye(BoundingBox box, double[] distances, double[] heights) {
        BlockPos middle = box.getCenter();
        int floor = floor(box);
        Vec3 best = null;
        double least = Double.MAX_VALUE;
        for (double distance : distances) {
            for (double up : heights) {
                for (int bearing = 0; bearing < 360; bearing += 15) {
                    Vec3 eye = new Vec3(middle.getX() + 0.5 + distance * Math.sin(Math.toRadians(bearing)), floor + up,
                        middle.getZ() + 0.5 + distance * Math.cos(Math.toRadians(bearing)));
                    double cost = distance * 0.3 + (level().getBlockState(BlockPos.containing(eye)).isAir() ? 0 : 1000);
                    for (int side = -4; side <= 4; side++) {
                        for (int rise = 0; rise <= 1; rise++) {
                            Vec3 way = new Vec3(middle.getX() + 0.5 - eye.x, floor + 1 + rise * 3 - eye.y, middle.getZ() + 0.5 - eye.z);
                            for (double t = 0; t < 0.65; t += 0.02) {
                                double s = side * 0.12 * t;
                                BlockPos pos = BlockPos.containing(eye.x + way.x * t - way.z * s, eye.y + way.y * t, eye.z + way.z * t + way.x * s);
                                cost += level().getBlockState(pos).isAir() ? 0 : t < 0.3 ? 4 : 1;
                            }
                        }
                    }
                    if (cost < least) {
                        least = cost;
                        best = eye;
                    }
                }
            }
        }
        return best;
    }
}
