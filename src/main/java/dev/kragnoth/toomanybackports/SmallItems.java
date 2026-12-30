package dev.kragnoth.toomanybackports;

import dev.kragnoth.toomanybackports.block.StrawBedBlock;
import dev.kragnoth.toomanybackports.entity.Cushion;
import dev.kragnoth.toomanybackports.item.CushionItem;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Cushions, the straw bed and music discs. */
public final class SmallItems {
    private static final DeferredRegister<Identifier> STATS = DeferredRegister.create(Registries.CUSTOM_STAT, TooManyBackports.MOD_ID);
    public static final Supplier<Identifier> SLEEP_IN_STRAW_BED = STATS.register("sleep_in_straw_bed", id -> id);

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
        DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, TooManyBackports.MOD_ID);
    /** On cushion items and entities, so commands and data packs can read and set the color. */
    public static final Supplier<DataComponentType<DyeColor>> CUSHION_COLOR = COMPONENTS.register("cushion/color",
        () -> DataComponentType.<DyeColor>builder().persistent(DyeColor.CODEC).networkSynchronized(DyeColor.STREAM_CODEC).build());

    public static final Supplier<SoundEvent> CUSHION_PLACE = ModSounds.event("entity.cushion.place");
    public static final Supplier<SoundEvent> CUSHION_BREAK = ModSounds.event("entity.cushion.break");
    public static final Supplier<SoundEvent> CUSHION_SIT = ModSounds.event("entity.cushion.sit");
    public static final Supplier<SoundEvent> CUSHION_GET_UP = ModSounds.event("entity.cushion.get_up");
    public static final Supplier<SoundEvent> STRAW_BED_BREAK_LEAVE = ModSounds.event("block.straw_bed.break_leave");

    public static final Supplier<EntityType<Cushion>> CUSHION = PoplarWood.ENTITIES.register("cushion",
        id -> EntityType.Builder.<Cushion>of(Cushion::new, MobCategory.MISC).noLootTable().sized(1.0F, 0.25F).clientTrackingRange(10)
            .updateInterval(Integer.MAX_VALUE).setShouldReceiveVelocityUpdates(false).build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
    public static final Map<DyeColor, DeferredItem<Item>> CUSHIONS = new EnumMap<>(DyeColor.class);

    static {
        Feature.CUSHIONS.own(Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, "cushion"));
        for (DyeColor color : DyeColor.values()) {
            CUSHIONS.put(color, item(Feature.CUSHIONS, color.getName() + "_cushion", p -> new CushionItem(p.stacksTo(16).component(CUSHION_COLOR.get(), color))));
        }
    }

    private static final SoundType STRAW_BED_SOUNDS = ModSounds.blockSounds("straw_bed");
    // forceSolidOff: water washes it away
    public static final DeferredBlock<Block> STRAW_BED = ModBlocks.registerWithoutItem(Feature.STRAW_BED, "straw_bed", StrawBedBlock::new,
        () -> Properties.of().mapColor(MapColor.COLOR_YELLOW).sound(STRAW_BED_SOUNDS).strength(0.2F).noOcclusion().ignitedByLava()
            .forceSolidOff().pushReaction(PushReaction.DESTROY));

    static {
        ModBlocks.ITEMS.registerItem("straw_bed", p -> new BlockItem(STRAW_BED.get(), p.stacksTo(16).useBlockDescriptionPrefix()));
    }

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TooManyBackports.MOD_ID);
    public static final Supplier<BlockEntityType<StrawBedBlock.Empty>> STRAW_BED_DATA =
        BLOCK_ENTITIES.register("straw_bed", () -> new BlockEntityType<>(StrawBedBlock.Empty::new, STRAW_BED.get()));

    public static final DeferredItem<Item> MUSIC_DISC_BOUNCE = disc(Feature.MUSIC_DISC_BOUNCE, "bounce");
    public static final DeferredItem<Item> MUSIC_DISC_FLURRY = disc(Feature.MUSIC_DISC_FLURRY, "flurry");

    private SmallItems() {
    }

    static void register(IEventBus modBus) {
        STATS.register(modBus);
        COMPONENTS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> ((FireBlock) Blocks.FIRE).setFlammable(STRAW_BED.get(), 30, 60)));
        NeoForge.EVENT_BUS.addListener((PlayerSetSpawnEvent event) -> {
            // Forced means a command chose the spot.
            if (event.getNewSpawn() != null && !event.isForced() && event.getEntity().level().getBlockState(event.getNewSpawn()).is(STRAW_BED)) {
                event.setCanceled(true);
            }
        });
    }

    private static DeferredItem<Item> disc(Feature feature, String song) {
        ModSounds.event("music_disc." + song);
        var key = ResourceKey.create(Registries.JUKEBOX_SONG, Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, song));
        return item(feature, "music_disc_" + song, p -> new Item(p.stacksTo(1).rarity(Rarity.UNCOMMON).jukeboxPlayable(key)));
    }

    private static DeferredItem<Item> item(Feature feature, String name, Function<Item.Properties, Item> factory) {
        DeferredItem<Item> item = ModBlocks.ITEMS.registerItem(name, factory);
        feature.own(item.getId());
        return item;
    }
}
