package dev.kragnoth.toomanybackports;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.worldgen.EnabledLootCondition;
import dev.kragnoth.toomanybackports.worldgen.ExplorerMapFunction;
import dev.kragnoth.toomanybackports.worldgen.SwitchedOffPartsProcessor;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Abandoned camps, and the maps in their chests that lead to other structures. The camps are data files: a structure per
 * biome, all in one structure set.
 */
public final class Camps {
    // Not among ModBlocks' items: like filled maps, these are in no creative tab.
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TooManyBackports.MOD_ID);
    private static final DeferredRegister<MapDecorationType> MARKERS =
        DeferredRegister.create(Registries.MAP_DECORATION_TYPE, TooManyBackports.MOD_ID);
    private static final DeferredRegister<StructureProcessorType<?>> PROCESSORS =
        DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, TooManyBackports.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends LootItemCondition>> LOOT_CONDITIONS =
        DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, TooManyBackports.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends LootItemFunction>> LOOT_FUNCTIONS =
        DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, TooManyBackports.MOD_ID);

    public static final List<DeferredItem<Item>> MAPS = List.of(map("abandoned_camp_map"), map("buried_ancient_city_map"),
        map("buried_mineshaft_map"), map("desert_pyramid_map"), map("warm_ocean_ruins_map"));

    public static final Supplier<StructureProcessorType<SwitchedOffPartsProcessor>> SWITCHED_OFF_PARTS =
        PROCESSORS.register("switched_off_parts", () -> () -> SwitchedOffPartsProcessor.CODEC);

    static {
        marker("abandoned_camp", "abandoned_camp");
        marker("ancient_city", "ancient_city");
        marker("mineshaft", "mineshaft");
        marker("desert_pyramid", "desert_pyramid");
        marker("ocean_ruin_warm", "warm_ocean_ruins");
        LOOT_CONDITIONS.register("enabled", () -> EnabledLootCondition.CODEC);
        LOOT_FUNCTIONS.register("explorer_map", () -> ExplorerMapFunction.CODEC);
        Feature.ABANDONED_CAMPS.own(id("abandoned_camp"));
        Feature.DAPPLED_FOREST.own(DappledForest.BIOME.identifier());
    }

    private Camps() {
    }

    static void register(IEventBus modBus) {
        List.of(ITEMS, MARKERS, PROCESSORS, LOOT_CONDITIONS, LOOT_FUNCTIONS).forEach(r -> r.register(modBus));
    }

    private static DeferredItem<Item> map(String name) {
        DeferredItem<Item> item = ITEMS.registerItem(name, p -> new MapItem(p.component(DataComponents.MAP_DECORATIONS, MapDecorations.EMPTY)));
        Feature.EXPLORER_MAPS.own(item.getId());
        return item;
    }

    private static void marker(String name, String texture) {
        // Marked as an exploration element, so the map can't be zoomed out on a crafting table.
        MARKERS.register(name, () -> new MapDecorationType(id(texture), true, MapDecorationType.NO_MAP_COLOR, true, false));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, path);
    }
}
