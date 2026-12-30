package dev.kragnoth.toomanybackports;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TooManyBackports.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TooManyBackports.MOD_ID);

    /** Stairs, slab and wall cut from one block, in creative tab order. */
    public record Cuts(DeferredBlock<Block> stairs, DeferredBlock<Block> slab, DeferredBlock<Block> wall) {
        public List<DeferredBlock<Block>> all() {
            return List.of(stairs, slab, wall);
        }
    }

    public static final Map<DyeColor, DeferredBlock<Block>> WOOL_STAIRS = colored(Feature.WOOL_STAIRS_AND_SLABS, "wool", "stairs");
    public static final Map<DyeColor, DeferredBlock<Block>> WOOL_SLABS = colored(Feature.WOOL_STAIRS_AND_SLABS, "wool", "slab");
    public static final Map<DyeColor, DeferredBlock<Block>> CONCRETE_STAIRS = colored(Feature.CONCRETE_STAIRS_AND_SLABS, "concrete", "stairs");
    public static final Map<DyeColor, DeferredBlock<Block>> CONCRETE_SLABS = colored(Feature.CONCRETE_STAIRS_AND_SLABS, "concrete", "slab");

    public static final DeferredBlock<Block> CINNABAR = block(Feature.CINNABAR, "cinnabar", () -> stone(MapColor.COLOR_RED, ModSounds.CINNABAR));
    public static final Cuts CINNABAR_CUTS = cuts(Feature.CINNABAR, "cinnabar", CINNABAR);
    public static final DeferredBlock<Block> CHISELED_CINNABAR = copy(Feature.CINNABAR, "chiseled_cinnabar", CINNABAR);
    public static final DeferredBlock<Block> POLISHED_CINNABAR = copy(Feature.CINNABAR, "polished_cinnabar", CINNABAR);
    public static final Cuts POLISHED_CINNABAR_CUTS = cuts(Feature.CINNABAR, "polished_cinnabar", POLISHED_CINNABAR);
    public static final DeferredBlock<Block> CINNABAR_BRICKS = copy(Feature.CINNABAR, "cinnabar_bricks", CINNABAR);
    public static final Cuts CINNABAR_BRICK_CUTS = cuts(Feature.CINNABAR, "cinnabar_brick", CINNABAR_BRICKS);

    public static final DeferredBlock<Block> SULFUR = block(Feature.SULFUR, "sulfur", () -> stone(MapColor.COLOR_YELLOW, ModSounds.SULFUR));
    public static final Cuts SULFUR_CUTS = cuts(Feature.SULFUR, "sulfur", SULFUR);
    public static final DeferredBlock<Block> CHISELED_SULFUR = copy(Feature.SULFUR, "chiseled_sulfur", SULFUR);
    public static final DeferredBlock<Block> POLISHED_SULFUR = copy(Feature.SULFUR, "polished_sulfur", SULFUR);
    public static final Cuts POLISHED_SULFUR_CUTS = cuts(Feature.SULFUR, "polished_sulfur", POLISHED_SULFUR);
    public static final DeferredBlock<Block> SULFUR_BRICKS = copy(Feature.SULFUR, "sulfur_bricks", SULFUR);
    public static final Cuts SULFUR_BRICK_CUTS = cuts(Feature.SULFUR, "sulfur_brick", SULFUR_BRICKS);

    public static final DeferredBlock<Block> PACKED_ICE_BRICKS = block(Feature.PACKED_ICE_BRICKS, "packed_ice_bricks", () -> Properties.of().mapColor(MapColor.ICE)
        .instrument(NoteBlockInstrument.CHIME).requiresCorrectToolForDrops().friction(0.6F).strength(0.5F).sound(ModSounds.PACKED_ICE));
    public static final Cuts PACKED_ICE_BRICK_CUTS = cuts(Feature.PACKED_ICE_BRICKS, "packed_ice_brick", PACKED_ICE_BRICKS);
    public static final DeferredBlock<Block> CHISELED_PACKED_ICE = copy(Feature.PACKED_ICE_BRICKS, "chiseled_packed_ice", PACKED_ICE_BRICKS);

    public static final DeferredBlock<Block> SNOW_BRICKS = block(Feature.SNOW_BRICKS, "snow_bricks", () -> Properties.of().mapColor(MapColor.SNOW)
        .friction(0.6F).requiresCorrectToolForDrops().strength(0.6F).sound(SoundType.SNOW));
    public static final Cuts SNOW_BRICK_CUTS = cuts(Feature.SNOW_BRICKS, "snow_brick", SNOW_BRICKS);

    public static final DeferredBlock<Block> CALCITE_PILLAR =
        register(Feature.CALCITE_BLOCKS, "calcite_pillar", RotatedPillarBlock::new, () -> Properties.ofFullCopy(Blocks.CALCITE));
    public static final Cuts CALCITE_CUTS = cuts(Feature.CALCITE_BLOCKS, "calcite", () -> Blocks.CALCITE);
    public static final DeferredBlock<Block> POLISHED_CALCITE = copy(Feature.CALCITE_BLOCKS, "polished_calcite", () -> Blocks.CALCITE);
    public static final Cuts POLISHED_CALCITE_CUTS = cuts(Feature.CALCITE_BLOCKS, "polished_calcite", POLISHED_CALCITE);
    public static final DeferredBlock<Block> POLISHED_CALCITE_BRICKS = copy(Feature.CALCITE_BLOCKS, "polished_calcite_bricks", () -> Blocks.CALCITE);
    public static final Cuts POLISHED_CALCITE_BRICK_CUTS = cuts(Feature.CALCITE_BLOCKS, "polished_calcite_brick", POLISHED_CALCITE_BRICKS);

    public static final DeferredBlock<Block> CHISELED_SOULSHALE = block(Feature.CHISELED_SOULSHALE, "chiseled_soulshale",
        () -> Properties.of().mapColor(MapColor.WARPED_STEM).strength(2.0F, 6.0F).sound(ModSounds.CHISELED_SOULSHALE));

    private ModBlocks() {
    }

    static void setFlammability() {
        FireBlock fire = (FireBlock) Blocks.FIRE;
        WOOL_STAIRS.values().forEach(block -> fire.setFlammable(block.get(), 30, 60));
        WOOL_SLABS.values().forEach(block -> fire.setFlammable(block.get(), 30, 60));
    }

    private static Properties stone(MapColor color, SoundType sound) {
        return Properties.of().sound(sound).mapColor(color).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
            .strength(1.5F, 6.0F);
    }

    private static Map<DyeColor, DeferredBlock<Block>> colored(Feature feature, String material, String shape) {
        Map<DyeColor, DeferredBlock<Block>> blocks = new EnumMap<>(DyeColor.class);
        for (DyeColor color : DyeColor.values()) {
            String base = color.getName() + "_" + material;
            Supplier<Block> baseBlock = () -> BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(base));
            blocks.put(color, shape.equals("stairs") ? stairs(feature, base, baseBlock) : slab(feature, base, baseBlock));
        }
        return blocks;
    }

    private static Cuts cuts(Feature feature, String name, Supplier<? extends Block> base) {
        return new Cuts(stairs(feature, name, base), slab(feature, name, base),
            register(feature, name + "_wall", WallBlock::new, () -> Properties.ofFullCopy(base.get()).forceSolidOn()));
    }

    static DeferredBlock<Block> stairs(Feature feature, String name, Supplier<? extends Block> base) {
        return register(feature, name + "_stairs", p -> new StairBlock(base.get().defaultBlockState(), p), () -> Properties.ofFullCopy(base.get()));
    }

    static DeferredBlock<Block> slab(Feature feature, String name, Supplier<? extends Block> base) {
        return register(feature, name + "_slab", SlabBlock::new, () -> Properties.ofFullCopy(base.get()));
    }

    private static DeferredBlock<Block> copy(Feature feature, String name, Supplier<? extends Block> base) {
        return block(feature, name, () -> Properties.ofFullCopy(base.get()));
    }

    private static DeferredBlock<Block> block(Feature feature, String name, Supplier<Properties> properties) {
        return register(feature, name, Block::new, properties);
    }

    static DeferredBlock<Block> register(Feature feature, String name, Function<Properties, Block> factory, Supplier<Properties> properties) {
        DeferredBlock<Block> block = registerWithoutItem(feature, name, factory, properties);
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    static DeferredBlock<Block> registerWithoutItem(Feature feature, String name, Function<Properties, Block> factory,
        Supplier<Properties> properties) {
        DeferredBlock<Block> block = BLOCKS.registerBlock(name, factory, properties);
        feature.own(block.getId());
        return block;
    }
}
