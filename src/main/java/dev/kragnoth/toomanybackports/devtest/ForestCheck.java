package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.PoplarWood;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.block.PoplarLeavesBlock;
import dev.kragnoth.toomanybackports.block.ShelfMushroomBlock;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.levelgen.Heightmap;

/** Development only: grows every poplar, then finds a Dappled Forest in the generated world and counts what is in it. */
final class ForestCheck {
    private static final int TREES = 12;

    private ForestCheck() {
    }

    private static boolean builtinLookupWorks() {
        try {
            VanillaRegistries.createLookup();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        ServerLevel level = server.overworld();
        expect.that("biomes", "leave the built-in registries alone", builtinLookupWorks());
        expect.that("dappled_forest", "is in the overworld", inBiomeTable(server));
        Config.FEATURES.get(Feature.DAPPLED_FOREST).set(false);
        expect.that("dappled_forest", "is left out when off", !inBiomeTable(server));
        Config.FEATURES.get(Feature.DAPPLED_FOREST).set(true);

        growTrees(level, expect);

        var found = level.findClosestBiome3d(biome -> biome.is(DappledForest.BIOME), new BlockPos(0, 80, 0), 6400, 32, 64);
        expect.that("dappled_forest", "exists in a real world", found != null);
        if (found == null) {
            return;
        }
        BlockPos center = found.getFirst();
        Map<Block, Integer> counts = new HashMap<>();
        int columns = 0;
        var cursor = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - 56; x < center.getX() + 56; x++) {
            for (int z = center.getZ() - 56; z < center.getZ() + 56; z++) {
                int top = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                if (!level.getBiome(cursor.set(x, top, z)).is(DappledForest.BIOME)) {
                    continue;
                }
                columns++;
                for (int y = top; y > top - 24; y--) {
                    counts.merge(level.getBlockState(cursor.set(x, y, z)).getBlock(), 1, Integer::sum);
                }
            }
        }
        LogUtils.getLogger().info("SELFCHECK forest at {}: {} columns, logs={} red={} orange={} yellow={} mushrooms={} shrubs={} litter={} coarse={}",
            center.toShortString(), columns, counts.getOrDefault(PoplarWood.LOG.get(), 0), counts.getOrDefault(DappledForest.RED_LEAVES.get(), 0),
            counts.getOrDefault(DappledForest.ORANGE_LEAVES.get(), 0), counts.getOrDefault(DappledForest.YELLOW_LEAVES.get(), 0),
            counts.getOrDefault(DappledForest.SHELF_MUSHROOM.get(), 0), counts.getOrDefault(DappledForest.RED_SHRUB.get(), 0),
            counts.getOrDefault(Blocks.LEAF_LITTER, 0), counts.getOrDefault(Blocks.COARSE_DIRT, 0));
        for (Block block : new Block[] {PoplarWood.LOG.get(), DappledForest.RED_LEAVES.get(), DappledForest.ORANGE_LEAVES.get(),
            DappledForest.SHELF_MUSHROOM.get(), DappledForest.RED_SHRUB.get(), Blocks.COARSE_DIRT}) {
            expect.that("dappled_forest", "generates " + block, counts.getOrDefault(block, 0) > 0);
        }
    }

    private static boolean inBiomeTable(MinecraftServer server) {
        var biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
        return new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD, biomes).parameters().values().stream()
            .anyMatch(entry -> entry.getSecond().is(DappledForest.BIOME));
    }

    /** On a platform high in the air: every tree grows, and none of its leaves is too far from a log to stay. */
    private static void growTrees(ServerLevel level, SelfCheck.Expect expect) {
        var features = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE);
        BlockPos base = new BlockPos(8, 250, 8);
        RandomSource random = RandomSource.create(26);
        for (String name : new String[] {"red_poplar", "orange_poplar_leaf_litter", "yellow_poplar", "poplar", "fallen_poplar_tree"}) {
            int mushrooms = 0;
            int decaying = 0;
            int grown = 0;
            for (int round = 0; round < TREES; round++) {
                BlockPos.betweenClosed(base.offset(-12, -1, -12), base.offset(12, -1, 12))
                    .forEach(pos -> level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS));
                var key = ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, name));
                grown += features.getOrThrow(key).value().place(level, level.getChunkSource().getGenerator(), random, base) ? 1 : 0;
                for (BlockPos pos : BlockPos.betweenClosed(base.offset(-12, -1, -12), base.offset(12, 30, 12))) {
                    var state = level.getBlockState(pos);
                    if (state.getBlock() instanceof PoplarLeavesBlock && state.getValue(LeavesBlock.DISTANCE) >= LeavesBlock.DECAY_DISTANCE) {
                        decaying++;
                    } else if (state.getBlock() instanceof ShelfMushroomBlock) {
                        mushrooms++;
                        expect.that(name, "mushrooms are attached", state.canSurvive(level, pos));
                    }
                }
                BlockPos.betweenClosed(base.offset(-12, -1, -12), base.offset(12, 30, 12)).forEach(
                    pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            }
            LogUtils.getLogger().info("SELFCHECK {}: grew {}, {} mushrooms, {} leaves that would decay", name, grown, mushrooms, decaying);
            expect.that(name, "always grows on open grass", grown == TREES);
            expect.that(name, "keeps its leaves", decaying == 0);
        }
    }
}
