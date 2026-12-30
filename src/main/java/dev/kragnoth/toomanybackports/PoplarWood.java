package dev.kragnoth.toomanybackports;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BoatDispenseItemBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.HangingSignItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SignItem;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Poplar logs, planks and what is made from them. Stripping is in the neoforge:strippables data map. */
public final class PoplarWood {
    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TooManyBackports.MOD_ID);

    // Sounds like oak, as 26.4's default wood does.
    private static final BlockSetType SET = BlockSetType.OAK;
    private static final WoodType WOOD_TYPE = WoodType.register(new WoodType(TooManyBackports.MOD_ID + ":poplar", SET));
    private static final MapColor PLANK_COLOR = MapColor.COLOR_LIGHT_GRAY;

    public static final DeferredBlock<Block> PLANKS = block("poplar_planks", Block::new, () -> wood().strength(2.0F, 3.0F).sound(SoundType.WOOD));
    public static final DeferredBlock<Block> LOG = log("poplar_log", PLANK_COLOR, MapColor.PODZOL);
    public static final DeferredBlock<Block> STRIPPED_LOG = log("stripped_poplar_log", PLANK_COLOR, PLANK_COLOR);
    public static final DeferredBlock<Block> WOOD = log("poplar_wood", MapColor.PODZOL, MapColor.PODZOL);
    public static final DeferredBlock<Block> STRIPPED_WOOD = log("stripped_poplar_wood", PLANK_COLOR, PLANK_COLOR);
    public static final DeferredBlock<Block> STAIRS = ModBlocks.stairs(Feature.POPLAR_WOOD, "poplar", PLANKS);
    public static final DeferredBlock<Block> SLAB = ModBlocks.slab(Feature.POPLAR_WOOD, "poplar", PLANKS);
    public static final DeferredBlock<Block> FENCE =
        block("poplar_fence", FenceBlock::new, () -> wood().strength(2.0F, 3.0F).sound(SoundType.WOOD));
    public static final DeferredBlock<Block> FENCE_GATE =
        block("poplar_fence_gate", p -> new FenceGateBlock(WOOD_TYPE, p), () -> wood().strength(2.0F, 3.0F).forceSolidOn());
    public static final DeferredBlock<Block> DOOR = blockWithItem("poplar_door", p -> new DoorBlock(SET, p),
        () -> wood().strength(3.0F).noOcclusion().pushReaction(PushReaction.DESTROY), DoubleHighBlockItem::new);
    public static final DeferredBlock<Block> TRAPDOOR = block("poplar_trapdoor", p -> new TrapDoorBlock(SET, p),
        () -> wood().strength(3.0F).noOcclusion().isValidSpawn((state, level, pos, entity) -> false));
    public static final DeferredBlock<Block> PRESSURE_PLATE = block("poplar_pressure_plate", p -> new PressurePlateBlock(SET, p),
        () -> wood().strength(0.5F).forceSolidOn().noCollision().pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<Block> BUTTON = block("poplar_button", p -> new ButtonBlock(SET, 30, p),
        () -> Properties.of().noCollision().strength(0.5F).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<Block> SHELF = blockWithItem("poplar_shelf", ShelfBlock::new,
        () -> wood().strength(2.0F, 3.0F).sound(SoundType.SHELF),
        (block, p) -> new BlockItem(block, p.component(DataComponents.CONTAINER, ItemContainerContents.EMPTY)));

    public static final DeferredBlock<Block> SIGN = ModBlocks.registerWithoutItem(Feature.POPLAR_WOOD, "poplar_sign",
        p -> new StandingSignBlock(WOOD_TYPE, p), PoplarWood::signProperties);
    public static final DeferredBlock<Block> WALL_SIGN = ModBlocks.registerWithoutItem(Feature.POPLAR_WOOD, "poplar_wall_sign",
        p -> new WallSignBlock(WOOD_TYPE, p), () -> onWall(SIGN));
    public static final DeferredBlock<Block> HANGING_SIGN = ModBlocks.registerWithoutItem(Feature.POPLAR_WOOD, "poplar_hanging_sign",
        p -> new CeilingHangingSignBlock(WOOD_TYPE, p), PoplarWood::signProperties);
    public static final DeferredBlock<Block> WALL_HANGING_SIGN = ModBlocks.registerWithoutItem(Feature.POPLAR_WOOD, "poplar_wall_hanging_sign",
        p -> new WallHangingSignBlock(WOOD_TYPE, p), () -> onWall(HANGING_SIGN));

    public static final DeferredHolder<EntityType<?>, EntityType<Boat>> BOAT =
        boat("poplar_boat", (type, level) -> new Boat(type, level, PoplarWood.BOAT_ITEM));
    public static final DeferredHolder<EntityType<?>, EntityType<ChestBoat>> CHEST_BOAT =
        boat("poplar_chest_boat", (type, level) -> new ChestBoat(type, level, PoplarWood.CHEST_BOAT_ITEM));
    public static final DeferredItem<Item> BOAT_ITEM = item("poplar_boat", p -> new BoatItem(BOAT.get(), p.stacksTo(1)));
    public static final DeferredItem<Item> CHEST_BOAT_ITEM = item("poplar_chest_boat", p -> new BoatItem(CHEST_BOAT.get(), p.stacksTo(1)));

    static {
        ModBlocks.ITEMS.registerItem("poplar_sign", p -> new SignItem(SIGN.get(), WALL_SIGN.get(), p.stacksTo(16).useBlockDescriptionPrefix()));
        ModBlocks.ITEMS.registerItem("poplar_hanging_sign",
            p -> new HangingSignItem(HANGING_SIGN.get(), WALL_HANGING_SIGN.get(), p.stacksTo(16).useBlockDescriptionPrefix()));
    }

    /** In creative tab order. */
    static final List<ItemLike> BUILDING_BLOCKS = List.of(LOG, WOOD, STRIPPED_LOG, STRIPPED_WOOD, PLANKS, STAIRS, SLAB, FENCE, FENCE_GATE, DOOR,
        TRAPDOOR, PRESSURE_PLATE, BUTTON);

    private PoplarWood() {
    }

    static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((BlockEntityTypeAddBlocksEvent event) -> {
            event.modify(BlockEntityType.SIGN, SIGN.get(), WALL_SIGN.get());
            event.modify(BlockEntityType.HANGING_SIGN, HANGING_SIGN.get(), WALL_HANGING_SIGN.get());
            event.modify(BlockEntityType.SHELF, SHELF.get());
        });
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            DispenserBlock.registerBehavior(BOAT_ITEM, new BoatDispenseItemBehavior(BOAT.get()));
            DispenserBlock.registerBehavior(CHEST_BOAT_ITEM, new BoatDispenseItemBehavior(CHEST_BOAT.get()));
            FireBlock fire = (FireBlock) Blocks.FIRE;
            List.of(PLANKS, SLAB, FENCE_GATE, FENCE, STAIRS).forEach(block -> fire.setFlammable(block.get(), 5, 20));
            List.of(LOG, STRIPPED_LOG, WOOD, STRIPPED_WOOD).forEach(block -> fire.setFlammable(block.get(), 5, 5));
            fire.setFlammable(SHELF.get(), 30, 20);
        }));
    }

    private static Properties wood() {
        return Properties.of().mapColor(PLANK_COLOR).instrument(NoteBlockInstrument.BASS).ignitedByLava();
    }

    private static Properties signProperties() {
        return wood().forceSolidOn().noCollision().strength(1.0F);
    }

    /** The wall version of a block has the same name and drops. */
    private static Properties onWall(DeferredBlock<Block> standing) {
        return Properties.ofFullCopy(standing.get()).overrideLootTable(standing.get().getLootTable())
            .overrideDescription(standing.get().getDescriptionId());
    }

    private static DeferredBlock<Block> log(String name, MapColor end, MapColor side) {
        return block(name, RotatedPillarBlock::new, () -> wood().strength(2.0F).sound(SoundType.WOOD)
            .mapColor(state -> state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y ? end : side));
    }

    private static DeferredBlock<Block> block(String name, Function<Properties, Block> factory, Supplier<Properties> properties) {
        return ModBlocks.register(Feature.POPLAR_WOOD, name, factory, properties);
    }

    private static DeferredBlock<Block> blockWithItem(String name, Function<Properties, Block> factory, Supplier<Properties> properties,
        java.util.function.BiFunction<Block, Item.Properties, Item> item) {
        DeferredBlock<Block> block = ModBlocks.registerWithoutItem(Feature.POPLAR_WOOD, name, factory, properties);
        ModBlocks.ITEMS.registerItem(name, p -> item.apply(block.get(), p.useBlockDescriptionPrefix()));
        return block;
    }

    private static DeferredItem<Item> item(String name, Function<Item.Properties, Item> factory) {
        DeferredItem<Item> item = ModBlocks.ITEMS.registerItem(name, factory);
        Feature.POPLAR_WOOD.own(item.getId());
        return item;
    }

    private static <T extends net.minecraft.world.entity.Entity> DeferredHolder<EntityType<?>, EntityType<T>> boat(String name,
        EntityType.EntityFactory<T> factory) {
        return ENTITIES.register(name, id -> EntityType.Builder.of(factory, MobCategory.MISC).noLootTable().sized(1.375F, 0.5625F)
            .eyeHeight(0.5625F).clientTrackingRange(10).build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE, id)));
    }
}
