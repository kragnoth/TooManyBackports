package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.TooManyBackports;
import java.util.List;
import net.minecraft.core.BlockPos;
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
        CreativeModeTabs.tryRebuildTabContents(server.getWorldData().enabledFeatures(), true, server.registryAccess());
        for (var holder : ModBlocks.BLOCKS.getEntries()) {
            var stack = new ItemStack(holder.get());
            expect(holder.getId().getPath(), "in a creative tab", CreativeModeTabs.allTabs().stream().anyMatch(tab -> tab.contains(stack)));
        }
        long recipes = server.getRecipeManager().getRecipes().stream()
            .filter(r -> r.id().identifier().getNamespace().equals(TooManyBackports.MOD_ID)).count();
        long advancements = server.getAdvancements().getAllAdvancements().stream()
            .filter(a -> a.id().getNamespace().equals(TooManyBackports.MOD_ID)).count();
        LOGGER.info("SELFCHECK blocks={} recipes={} advancements={} failures={}", blocks, recipes, advancements, failures);
        server.halt(false);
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
