package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.PoplarWood;
import dev.kragnoth.toomanybackports.block.BrittleIceBlock;
import dev.kragnoth.toomanybackports.block.PoplarLeavesBlock;
import dev.kragnoth.toomanybackports.TooManyBackports;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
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
        if (System.getProperty("toomanybackports.selfcheck.only", "").equals("fixes")) {
            FixCheck.run(server, SelfCheck::expect);
            LOGGER.info("SELFCHECK only fixes, failures={}", failures);
            server.halt(false);
            return;
        }
        if (System.getProperty("toomanybackports.selfcheck.only", "").equals("sculk")) {
            SculkCheck.run(server, SelfCheck::expect);
            LOGGER.info("SELFCHECK only sculk, failures={}", failures);
            server.halt(false);
            return;
        }
        if (System.getProperty("toomanybackports.selfcheck.only", "").equals("maps")) {
            MapCheck.run(server, SelfCheck::expect);
            LOGGER.info("SELFCHECK only maps, failures={}", failures);
            server.halt(false);
            return;
        }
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
            if (block instanceof BrittleIceBlock) { // needs silk touch, see IceCheck
                continue;
            }
            if (block instanceof PoplarLeavesBlock || block instanceof FlowerPotBlock) {
                var drops = Block.getDrops(state, level, BlockPos.ZERO, null, null, new ItemStack(Items.SHEARS));
                expect(name, "right special drops", block instanceof FlowerPotBlock
                    ? drops.size() == 2 && drops.stream().anyMatch(d -> d.is(DappledForest.SAPLING.get().asItem())) : dropsItself(drops, block, 1));
                continue;
            }
            if (block instanceof BedBlock) { // only the head drops anything
                expect(name, "foot drops nothing", Block.getDrops(state, level, BlockPos.ZERO, null, null, tool).isEmpty());
                state = state.setValue(BedBlock.PART, BedPart.HEAD);
            }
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
        checkPoplarWood(server);
        ItemsCheck.run(server, SelfCheck::expect);
        PlaylistCheck.run(server, SelfCheck::expect);
        CommandCheck.run(server, SelfCheck::expect);
        ForestCheck.run(server, SelfCheck::expect);
        CampCheck.run(server, SelfCheck::expect);
        SulfurCheck.run(server, SelfCheck::expect);
        IceCheck.run(server, SelfCheck::expect);
        TweakCheck.run(server, SelfCheck::expect);
        FixCheck.run(server, SelfCheck::expect);
        int recipes = recipes(server).size();
        long advancements = advancements(server).stream().filter(id -> id.startsWith("recipes/")).count();
        expect("recipes", "all loaded", recipes == Integer.getInteger("toomanybackports.recipes") && advancements == recipes);
        checkSwitches(server);
        LOGGER.info("SELFCHECK blocks={} recipes={} advancements={} failures={}", blocks, recipes, advancements, failures);
        server.halt(false);
    }

    private static void checkPoplarWood(MinecraftServer server) {
        var level = server.overworld();
        BlockPos pos = new BlockPos(0, 100, 0);
        BlockState log = PoplarWood.LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        BlockState stripped = AxeItem.getAxeStrippingState(log);
        expect("poplar_log", "axe strips it and keeps its direction",
            stripped != null && stripped.is(PoplarWood.STRIPPED_LOG.get()) && stripped.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X);
        expect("poplar_wood", "axe strips it", AxeItem.getAxeStrippingState(PoplarWood.WOOD.get().defaultBlockState()) != null);
        for (ItemLike item : List.<ItemLike>of(PoplarWood.LOG, PoplarWood.PLANKS, PoplarWood.SLAB, PoplarWood.SIGN, PoplarWood.DOOR, PoplarWood.BOAT_ITEM)) {
            expect(item.asItem().toString(), "burns as fuel", new ItemStack(item).getBurnTime(null, server.fuelValues()) > 0);
        }
        expect("poplar_planks", "catches fire", PoplarWood.PLANKS.get().defaultBlockState().isFlammable(level, pos, Direction.UP));
        for (var block : List.of(PoplarWood.SIGN, PoplarWood.WALL_SIGN, PoplarWood.HANGING_SIGN, PoplarWood.WALL_HANGING_SIGN, PoplarWood.SHELF)) {
            level.setBlock(pos, block.get().defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            var entity = level.getBlockEntity(pos);
            expect(block.toString(), "has working block data", entity != null && entity.isValidBlockState(block.get().defaultBlockState()));
            level.removeBlock(pos, false);
        }
        for (var type : List.of(PoplarWood.BOAT.get(), PoplarWood.CHEST_BOAT.get())) {
            var boat = type.create(level, EntitySpawnReason.COMMAND);
            expect(type.toString(), "is a boat that drops its item", boat != null && boat.is(EntityTypeTags.BOAT) == (type == PoplarWood.BOAT.get())
                && boat.getPickResult() != null && Feature.of(boat.getPickResult().typeHolder().unwrapKey().orElseThrow().identifier()) == Feature.POPLAR_WOOD);
        }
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
            if (!feature.hasContent()) { // see TweakCheck and FixCheck
                return;
            }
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
            for (var holder : ModBlocks.ITEMS.getEntries()) {
                var stack = new ItemStack(holder.get());
                boolean inTab = CreativeModeTabs.allTabs().stream().anyMatch(tab -> tab.contains(stack));
                shown += inTab ? 1 : 0;
                expect(label, holder.getId().getPath() + " in creative tabs only if on", inTab == stays.test(holder.getId().getPath()));
            }
            LOGGER.info("SELFCHECK {}: {} recipes, {} items in creative tabs", label, left.size(), shown);
            if (value != null) {
                value.set(true);
            }
        });
    }

    /** Recipe files are named after the block they make: dye_X, X_from_Y or X. */
    private static Feature ownerOf(String name) {
        if (name.contains("stew")) {
            return Feature.SHELF_MUSHROOM;
        }
        if (name.endsWith("uh_oh")) {
            return Feature.SULFUR_CUBE;
        }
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
            .filter(id -> id.getNamespace().equals(TooManyBackports.MOD_ID)).map(Identifier::getPath).filter(path -> path.startsWith("recipes/"))
            .collect(Collectors.toSet());
    }

    private static boolean dropsItself(List<ItemStack> drops, Block block, int count) {
        return drops.size() == 1 && drops.getFirst().is(block.asItem()) && drops.getFirst().getCount() == count;
    }

    interface Expect {
        void that(String subject, String what, boolean ok);
    }

    static void expect(String block, String what, boolean ok) {
        if (!ok) {
            failures++;
            LOGGER.error("SELFCHECK FAIL {}: {}", block, what);
        }
    }
}
