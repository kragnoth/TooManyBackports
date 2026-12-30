package dev.kragnoth.toomanybackports;

import dev.kragnoth.toomanybackports.block.PoplarLeavesBlock;
import dev.kragnoth.toomanybackports.block.ShelfMushroomBlock;
import dev.kragnoth.toomanybackports.worldgen.CoarseDirtFeature;
import dev.kragnoth.toomanybackports.worldgen.EnabledFilter;
import dev.kragnoth.toomanybackports.worldgen.PoplarFoliagePlacer;
import dev.kragnoth.toomanybackports.worldgen.PoplarTrunkPlacer;
import dev.kragnoth.toomanybackports.worldgen.ShelfMushroomDecorator;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Dappled Forest and what grows in it. Its trees, plants and biome are data files. */
public final class DappledForest {
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, id("dappled_forest"));

    private static final DeferredRegister<net.minecraft.core.particles.ParticleType<?>> PARTICLES = register(Registries.PARTICLE_TYPE);
    private static final DeferredRegister<FoliagePlacerType<?>> FOLIAGE_PLACERS = register(Registries.FOLIAGE_PLACER_TYPE);
    private static final DeferredRegister<TrunkPlacerType<?>> TRUNK_PLACERS = register(Registries.TRUNK_PLACER_TYPE);
    private static final DeferredRegister<TreeDecoratorType<?>> TREE_DECORATORS = register(Registries.TREE_DECORATOR_TYPE);
    private static final DeferredRegister<PlacementModifierType<?>> PLACEMENT_MODIFIERS = register(Registries.PLACEMENT_MODIFIER_TYPE);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES = register(Registries.FEATURE);

    public static final Supplier<SimpleParticleType> RED_LEAF_PARTICLE = particle("red_poplar_leaves");
    public static final Supplier<SimpleParticleType> ORANGE_LEAF_PARTICLE = particle("orange_poplar_leaves");
    public static final Supplier<SimpleParticleType> YELLOW_LEAF_PARTICLE = particle("yellow_poplar_leaves");

    public static final Supplier<FoliagePlacerType<?>> FOLIAGE_PLACER =
        FOLIAGE_PLACERS.register("poplar_foliage_placer", () -> new FoliagePlacerType<>(PoplarFoliagePlacer.CODEC));
    public static final Supplier<TrunkPlacerType<?>> TRUNK_PLACER =
        TRUNK_PLACERS.register("poplar_trunk_placer", () -> new TrunkPlacerType<>(PoplarTrunkPlacer.CODEC));
    public static final Supplier<TreeDecoratorType<?>> MUSHROOM_DECORATOR =
        TREE_DECORATORS.register("shelf_mushroom", () -> new TreeDecoratorType<>(ShelfMushroomDecorator.CODEC));
    public static final Supplier<PlacementModifierType<?>> ENABLED_FILTER =
        PLACEMENT_MODIFIERS.register("enabled", () -> (PlacementModifierType<EnabledFilter>) () -> EnabledFilter.CODEC);

    static {
        FEATURES.register("dappled_forest_coarse_dirt", () -> new CoarseDirtFeature(NoneFeatureConfiguration.CODEC));
    }

    public static final Supplier<SoundEvent> LEAVES_AMBIENT = ModSounds.sound("poplar_leaves", "ambient");
    public static final Supplier<SoundEvent> SHELF_MUSHROOM_BOUNCE = ModSounds.sound("shelf_mushroom", "bounce");
    private static final SoundType LEAVES_SOUNDS = ModSounds.blockSounds("poplar_leaves");
    // These two have no sounds of their own for every action. 26.4 is silent there; the nearest vanilla ones fill in.
    private static final SoundType SHELF_MUSHROOM_SOUNDS =
        ModSounds.blockSounds("shelf_mushroom", SoundType.WOOD, "break", "step", "place", "fall");
    private static final SoundType RED_SHRUB_SOUNDS = ModSounds.blockSounds("red_shrub", SoundType.GRASS, "break", "place");

    public static final DeferredBlock<Block> RED_LEAVES = leaves("red_poplar_leaves", RED_LEAF_PARTICLE, MapColor.COLOR_RED);
    public static final DeferredBlock<Block> ORANGE_LEAVES = leaves("orange_poplar_leaves", ORANGE_LEAF_PARTICLE, MapColor.COLOR_ORANGE);
    public static final DeferredBlock<Block> YELLOW_LEAVES = leaves("yellow_poplar_leaves", YELLOW_LEAF_PARTICLE, MapColor.COLOR_YELLOW);

    /** The "poplar" feature picks one of the three colors. */
    private static final TreeGrower GROWER = new TreeGrower(TooManyBackports.MOD_ID + ":poplar", Optional.empty(),
        Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, id("poplar"))), Optional.empty());
    public static final DeferredBlock<Block> SAPLING = ModBlocks.register(Feature.POPLAR_TREES, "poplar_sapling",
        p -> new SaplingBlock(GROWER, p), () -> Properties.of().mapColor(MapColor.METAL).noCollision().randomTicks().instabreak()
            .sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<Block> POTTED_SAPLING = ModBlocks.registerWithoutItem(Feature.POPLAR_TREES, "potted_poplar_sapling",
        p -> new FlowerPotBlock(() -> (FlowerPotBlock) Blocks.FLOWER_POT, DappledForest.SAPLING, p),
        () -> Properties.of().instabreak().noOcclusion().pushReaction(PushReaction.DESTROY));

    public static final DeferredBlock<Block> RED_SHRUB = ModBlocks.register(Feature.RED_SHRUB, "red_shrub", BushBlock::new,
        () -> Properties.of().mapColor(MapColor.CRIMSON_NYLIUM).replaceable().noCollision().instabreak().sound(RED_SHRUB_SOUNDS)
            .ignitedByLava().pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<Block> SHELF_MUSHROOM = ModBlocks.register(Feature.SHELF_MUSHROOM, "shelf_mushroom", ShelfMushroomBlock::new,
        () -> Properties.of().mapColor(MapColor.TERRACOTTA_YELLOW).sound(SHELF_MUSHROOM_SOUNDS).noOcclusion().pushReaction(PushReaction.DESTROY));

    private DappledForest() {
    }

    static void register(IEventBus modBus) {
        List.of(PARTICLES, FOLIAGE_PLACERS, TRUNK_PLACERS, TREE_DECORATORS, PLACEMENT_MODIFIERS, FEATURES).forEach(r -> r.register(modBus));
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            ((FlowerPotBlock) Blocks.FLOWER_POT).addPlant(SAPLING.getId(), POTTED_SAPLING);
            FireBlock fire = (FireBlock) Blocks.FIRE;
            List.of(RED_LEAVES, ORANGE_LEAVES, YELLOW_LEAVES).forEach(block -> fire.setFlammable(block.get(), 30, 60));
            fire.setFlammable(RED_SHRUB.get(), 60, 100);
        }));
    }

    private static DeferredBlock<Block> leaves(String name, Supplier<SimpleParticleType> particle, MapColor color) {
        return ModBlocks.register(Feature.POPLAR_TREES, name, p -> new PoplarLeavesBlock(particle, p),
            () -> Properties.of().mapColor(color).strength(0.2F).randomTicks().sound(LEAVES_SOUNDS).noOcclusion()
                .isValidSpawn((state, level, pos, type) -> type == EntityType.OCELOT || type == EntityType.PARROT)
                .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false).ignitedByLava()
                .pushReaction(PushReaction.DESTROY).isRedstoneConductor((state, level, pos) -> false));
    }

    private static Supplier<SimpleParticleType> particle(String name) {
        return PARTICLES.register(name, () -> new SimpleParticleType(false));
    }

    private static <T> DeferredRegister<T> register(ResourceKey<net.minecraft.core.Registry<T>> registry) {
        return DeferredRegister.create(registry, TooManyBackports.MOD_ID);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, path);
    }
}
