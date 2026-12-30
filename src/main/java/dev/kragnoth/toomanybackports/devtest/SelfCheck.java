package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.TooManyBackports;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

/** Development only, left out of the jar. Logs lines starting with SELFCHECK, then stops the server. */
public final class SelfCheck {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static int failures;

    private SelfCheck() {
    }

    public static void start() {
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            ClientCheck.start();
        }
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> run(event.getServer()));
    }

    private static void run(MinecraftServer server) {
        var level = server.overworld();
        var pick = new ItemStack(Items.NETHERITE_PICKAXE);
        var shovel = new ItemStack(Items.NETHERITE_SHOVEL);
        int blocks = 0;
        for (var holder : ModBlocks.BLOCKS.getEntries()) {
            Block block = holder.get();
            String name = holder.getId().getPath();
            BlockState state = block.defaultBlockState();
            blocks++;
            ItemStack tool = state.is(BlockTags.MINEABLE_WITH_SHOVEL) ? shovel : pick;
            expect(name, "drops itself once", dropsItself(Block.getDrops(state, level, BlockPos.ZERO, null, null, tool), block, 1));
            expect(name, "right tool works", !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state));
            if (block instanceof SlabBlock) {
                BlockState two = state.setValue(SlabBlock.TYPE, SlabType.DOUBLE);
                expect(name, "double slab drops two", dropsItself(Block.getDrops(two, level, BlockPos.ZERO, null, null, tool), block, 2));
                expect(name, "in slabs tag", state.is(BlockTags.SLABS));
            }
            expect(name, "in stairs tag", !(block instanceof StairBlock) || state.is(BlockTags.STAIRS));
            expect(name, "in walls tag", !(block instanceof WallBlock) || state.is(BlockTags.WALLS));
        }
        int recipes = recipes(server).size();
        int advancements = advancements(server).size();
        expect("recipes", "all loaded", recipes == 248 && advancements == 248);
        checkSwitches(server);
        LOGGER.info("SELFCHECK blocks={} recipes={} advancements={} failures={}", blocks, recipes, advancements, failures);
        server.halt(false);
    }

    /** Turns off each config switch in turn, reloads, and compares what is left with what should be. */
    private static void checkSwitches(MinecraftServer server) {
        Set<String> allRecipes = recipes(server);
        Set<String> allAdvancements = advancements(server);
        Map<String, BooleanValue> switches = new LinkedHashMap<>();
        Map<String, Predicate<Feature>> covers = new LinkedHashMap<>();
        Config.DROPS.forEach((drop, value) -> {
            switches.put(drop.name(), value);
            covers.put(drop.name(), feature -> feature.drop == drop);
        });
        Config.KINDS.forEach((kind, value) -> {
            switches.put(kind.name(), value);
            covers.put(kind.name(), feature -> feature.kind == kind);
        });
        Config.FEATURES.forEach((feature, value) -> {
            switches.put(feature.name() + " feature", value);
            covers.put(feature.name() + " feature", other -> other == feature);
        });
        switches.put("nothing", null);
        covers.put("nothing", feature -> false);
        switches.forEach((name, value) -> {
            if (value != null) {
                value.set(false);
            }
            var reload = server.reloadResources(List.copyOf(server.getPackRepository().getSelectedIds()));
            server.managedBlock(reload::isDone);
            reload.join();
            // The tabs only rebuild when a parameter changes, so go through both values of the operator one.
            CreativeModeTabs.tryRebuildTabContents(server.getWorldData().enabledFeatures(), false, server.registryAccess());
            CreativeModeTabs.tryRebuildTabContents(server.getWorldData().enabledFeatures(), true, server.registryAccess());
            Predicate<String> stays = id -> !covers.get(name).test(ownerOf(id));
            String label = name + " off";
            Set<String> left = recipes(server);
            expect(label, "right recipes", left.equals(filter(allRecipes, stays)));
            expect(label, "right recipe unlocks", advancements(server).equals(filter(allAdvancements, stays)));
            int shown = 0;
            for (var holder : ModBlocks.BLOCKS.getEntries()) {
                var stack = new ItemStack(holder.get());
                boolean inTab = CreativeModeTabs.allTabs().stream().anyMatch(tab -> tab.contains(stack));
                shown += inTab ? 1 : 0;
                expect(label, holder.getId().getPath() + " in creative tabs only if on", inTab == stays.test(holder.getId().getPath()));
            }
            LOGGER.info("SELFCHECK {}: {} recipes, {} blocks in creative tabs", label, left.size(), shown);
            if (value != null) {
                value.set(true);
            }
        });
    }

    /** Recipe files are named after the block they make: dye_X, X_from_Y or X. */
    private static Feature ownerOf(String name) {
        String block = name.substring(name.lastIndexOf('/') + 1).replaceFirst("^dye_", "").replaceFirst("_from_.*", "");
        return Feature.of(Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, block));
    }

    private static Set<String> filter(Set<String> ids, Predicate<String> keep) {
        return ids.stream().filter(keep).collect(Collectors.toSet());
    }

    private static Set<String> recipes(MinecraftServer server) {
        return server.getRecipeManager().getRecipes().stream().map(r -> r.id().identifier())
            .filter(id -> id.getNamespace().equals(TooManyBackports.MOD_ID)).map(Identifier::getPath).collect(Collectors.toSet());
    }

    private static Set<String> advancements(MinecraftServer server) {
        return server.getAdvancements().getAllAdvancements().stream().map(a -> a.id())
            .filter(id -> id.getNamespace().equals(TooManyBackports.MOD_ID)).map(Identifier::getPath).collect(Collectors.toSet());
    }

    private static boolean dropsItself(List<ItemStack> drops, Block block, int count) {
        return drops.size() == 1 && drops.getFirst().is(block.asItem()) && drops.getFirst().getCount() == count;
    }

    private static void expect(String block, String what, boolean ok) {
        if (!ok) {
            failures++;
            LOGGER.error("SELFCHECK FAIL {}: {}", block, what);
        }
    }
}
