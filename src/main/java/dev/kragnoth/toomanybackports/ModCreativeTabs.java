package dev.kragnoth.toomanybackports;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab.TabVisibility;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/** Puts items in the vanilla creative tabs, in the order 26.4 has them. */
final class ModCreativeTabs {
    private static final List<DyeColor> COLOR_ORDER = List.of(DyeColor.WHITE, DyeColor.LIGHT_GRAY, DyeColor.GRAY, DyeColor.BLACK, DyeColor.BROWN,
        DyeColor.RED, DyeColor.ORANGE, DyeColor.YELLOW, DyeColor.LIME, DyeColor.GREEN, DyeColor.CYAN, DyeColor.LIGHT_BLUE, DyeColor.BLUE,
        DyeColor.PURPLE, DyeColor.MAGENTA, DyeColor.PINK);

    private ModCreativeTabs() {
    }

    static void addItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            List<ItemLike> items = new ArrayList<>();
            items.add(ModBlocks.CINNABAR);
            items.addAll(ModBlocks.CINNABAR_CUTS.all());
            items.add(ModBlocks.CHISELED_CINNABAR);
            items.add(ModBlocks.POLISHED_CINNABAR);
            items.addAll(ModBlocks.POLISHED_CINNABAR_CUTS.all());
            items.add(ModBlocks.CINNABAR_BRICKS);
            items.addAll(ModBlocks.CINNABAR_BRICK_CUTS.all());
            items.add(ModBlocks.SULFUR);
            items.addAll(ModBlocks.SULFUR_CUTS.all());
            items.add(ModBlocks.CHISELED_SULFUR);
            items.add(ModBlocks.POLISHED_SULFUR);
            items.addAll(ModBlocks.POLISHED_SULFUR_CUTS.all());
            items.add(ModBlocks.SULFUR_BRICKS);
            items.addAll(ModBlocks.SULFUR_BRICK_CUTS.all());
            items.add(Items.PACKED_ICE);
            items.add(ModBlocks.PACKED_ICE_BRICKS);
            items.addAll(ModBlocks.PACKED_ICE_BRICK_CUTS.all());
            items.add(ModBlocks.CHISELED_PACKED_ICE);
            items.add(Items.SNOW);
            items.add(Items.SNOW_BLOCK);
            items.add(ModBlocks.SNOW_BRICKS);
            items.addAll(ModBlocks.SNOW_BRICK_CUTS.all());
            items.add(Items.CALCITE);
            items.add(ModBlocks.CALCITE_PILLAR);
            items.addAll(ModBlocks.CALCITE_CUTS.all());
            items.add(ModBlocks.POLISHED_CALCITE);
            items.addAll(ModBlocks.POLISHED_CALCITE_CUTS.all());
            items.add(ModBlocks.POLISHED_CALCITE_BRICKS);
            items.addAll(ModBlocks.POLISHED_CALCITE_BRICK_CUTS.all());
            items.add(ModBlocks.CHISELED_SOULSHALE);
            insertAfter(event, Items.PALE_OAK_BUTTON, PoplarWood.BUILDING_BLOCKS);
            insertAfter(event, Items.CUT_RED_SANDSTONE_SLAB, items);
        } else if (event.getTabKey() == CreativeModeTabs.COLORED_BLOCKS) {
            insertAfter(event, Items.PINK_WOOL, inOrder(ModBlocks.WOOL_STAIRS, ModBlocks.WOOL_SLABS));
            insertAfter(event, Items.PINK_CONCRETE, inOrder(ModBlocks.CONCRETE_STAIRS, ModBlocks.CONCRETE_SLABS));
            insertAfter(event, Items.PINK_BED, inOrder(SmallItems.CUSHIONS));
        } else if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            insertAfter(event, Items.CALCITE, List.of(ModBlocks.CINNABAR, ModBlocks.SULFUR, SulfurContent.SULFUR_SPIKE,
                SulfurContent.POTENT_SULFUR));
            insertAfter(event, Items.PALE_OAK_LOG, List.of(PoplarWood.LOG));
            insertAfter(event, Items.PALE_OAK_LEAVES, List.of(DappledForest.RED_LEAVES, DappledForest.ORANGE_LEAVES, DappledForest.YELLOW_LEAVES));
            insertAfter(event, Items.PALE_OAK_SAPLING, List.of(DappledForest.SAPLING));
            insertAfter(event, Items.RED_MUSHROOM, List.of(DappledForest.SHELF_MUSHROOM));
            insertAfter(event, Items.BUSH, List.of(DappledForest.RED_SHRUB));
            insertAfter(event, Items.BLUE_ICE, List.of(IceContent.BRITTLE_ICE, IceContent.ICICLE, IceContent.ICE_CRYSTAL));
        } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            insertAfter(event, Items.PINK_BED, List.of(SmallItems.STRAW_BED));
            insertAfter(event, Items.PALE_OAK_SHELF, List.of(PoplarWood.SHELF));
            insertAfter(event, Items.PALE_OAK_HANGING_SIGN, List.of(PoplarWood.SIGN, PoplarWood.HANGING_SIGN));
        } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            insertAfter(event, Items.PALE_OAK_CHEST_BOAT, List.of(PoplarWood.BOAT_ITEM, PoplarWood.CHEST_BOAT_ITEM));
            insertAfter(event, Items.TADPOLE_BUCKET, List.of(SulfurCubes.BUCKET));
            insertAfter(event, Items.MUSIC_DISC_LAVA_CHICKEN, List.of(SmallItems.MUSIC_DISC_BOUNCE, SmallItems.MUSIC_DISC_FLURRY));
        } else if (event.getTabKey() == CreativeModeTabs.COMBAT || event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            insertAfter(event, Items.SNOWBALL, List.of(IceContent.ICE_BALL_ITEM));
        } else if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            insertAfter(event, Items.DROWNED_SPAWN_EGG, List.of(IceContent.FROSTBITE_SPAWN_EGG));
            insertAfter(event, Items.SNIFFER_SPAWN_EGG, List.of(SulfurCubes.SPAWN_EGG));
        }
        if (!Feature.FREEZING_POTIONS.isEnabled()) { // the game adds every potion there is
            event.removeIf(IceContent::isFreezingPotion, TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    @SafeVarargs
    private static List<ItemLike> inOrder(Map<DyeColor, ? extends ItemLike>... sets) {
        List<ItemLike> items = new ArrayList<>();
        for (Map<DyeColor, ? extends ItemLike> set : sets) {
            COLOR_ORDER.forEach(color -> items.add(set.get(color)));
        }
        return items;
    }

    private static void insertAfter(BuildCreativeModeTabContentsEvent event, ItemLike anchor, List<? extends ItemLike> items) {
        ItemStack previous = new ItemStack(anchor);
        boolean anchored = event.getParentEntries().contains(previous) && event.getSearchEntries().contains(previous);
        for (ItemLike item : items) {
            ItemStack stack = new ItemStack(item);
            Identifier id = stack.typeHolder().unwrapKey().orElseThrow().identifier();
            if (id.getNamespace().equals(TooManyBackports.MOD_ID) && !Feature.of(id).isEnabled()) {
                continue;
            }
            if (event.getParentEntries().contains(stack) || event.getSearchEntries().contains(stack)) {
                continue;
            }
            if (anchored) {
                event.insertAfter(previous, stack, TabVisibility.PARENT_AND_SEARCH_TABS);
                previous = stack;
            } else {
                event.accept(stack, TabVisibility.PARENT_AND_SEARCH_TABS);
            }
        }
    }
}
