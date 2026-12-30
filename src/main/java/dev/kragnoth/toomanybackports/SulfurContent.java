package dev.kragnoth.toomanybackports;

import dev.kragnoth.toomanybackports.block.PotentSulfurBlock;
import dev.kragnoth.toomanybackports.block.PotentSulfurBlockEntity;
import dev.kragnoth.toomanybackports.block.SulfurSpikeBlock;
import dev.kragnoth.toomanybackports.particle.GeyserParticleOptions;
import dev.kragnoth.toomanybackports.worldgen.SulfurBandsFeature;
import dev.kragnoth.toomanybackports.worldgen.SulfurPoolFeature;
import dev.kragnoth.toomanybackports.worldgen.SulfurSpikeClusterFeature;
import dev.kragnoth.toomanybackports.worldgen.SulfurSpikeFeature;
import dev.kragnoth.toomanybackports.worldgen.SulfurSpringFeature;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.levelgen.feature.configurations.DripstoneClusterConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.PointedDripstoneConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Sulfur Caves and their blocks. */
public final class SulfurContent {
    public static final ResourceKey<Biome> CAVES = ResourceKey.create(Registries.BIOME, id("sulfur_caves"));

    public static final TagKey<Block> PERIODIC_GEYSER = blockTag("causes_periodic_geyser_eruptions");
    public static final TagKey<Block> CONTINUOUS_GEYSER = blockTag("causes_continuous_geyser_eruptions");
    public static final TagKey<EntityType<?>> NOT_AFFECTED_BY_GEYSERS = TagKey.create(Registries.ENTITY_TYPE, id("not_affected_by_geysers"));

    static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, TooManyBackports.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TooManyBackports.MOD_ID);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
        DeferredRegister.create(Registries.FEATURE, TooManyBackports.MOD_ID);

    public static final Supplier<SimpleParticleType> BUBBLES = PARTICLES.register("sulfur_bubbles", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> NOXIOUS_GAS = PARTICLES.register("noxious_gas", () -> new SimpleParticleType(false));
    public static final Supplier<SimpleParticleType> NOXIOUS_GAS_CLOUD = PARTICLES.register("noxious_gas_cloud", () -> new SimpleParticleType(false));
    /** Has no picture of its own. It keeps making the other three for as long as it lasts. */
    public static final Supplier<ParticleType<GeyserParticleOptions>> GEYSER = geyser("geyser", false);
    public static final Supplier<ParticleType<GeyserParticleOptions>> GEYSER_BASE = geyser("geyser_base", true);
    public static final Supplier<ParticleType<GeyserParticleOptions>> GEYSER_POOF = geyser("geyser_poof", true);
    public static final Supplier<ParticleType<GeyserParticleOptions>> GEYSER_PLUME = geyser("geyser_plume", false);

    public static final Supplier<SoundEvent> SPIKE_LAND = ModSounds.sound("sulfur_spike", "land");
    public static final Supplier<SoundEvent> NOXIOUS_GAS_SOUND = ModSounds.sound("potent_sulfur", "noxious_gas");
    public static final Supplier<SoundEvent> ERUPTION_START = ModSounds.sound("potent_sulfur", "geyser_eruption");
    public static final Supplier<SoundEvent> ERUPTION_ACTIVE = ModSounds.sound("potent_sulfur", "geyser_eruption_active");
    public static final Supplier<SoundEvent> CONTINUOUS_START = ModSounds.sound("potent_sulfur", "geyser_continuous_eruption");
    public static final Supplier<SoundEvent> CONTINUOUS_ACTIVE = ModSounds.sound("potent_sulfur", "geyser_continuous_eruption_active");
    private static final SoundType POTENT_SULFUR_SOUNDS = ModSounds.blockSounds("potent_sulfur");
    private static final SoundType SULFUR_SPIKE_SOUNDS = ModSounds.blockSounds("sulfur_spike");

    public static final DeferredBlock<Block> POTENT_SULFUR = ModBlocks.register(Feature.POTENT_SULFUR, "potent_sulfur", PotentSulfurBlock::new,
        () -> Properties.ofFullCopy(ModBlocks.SULFUR.get()).sound(POTENT_SULFUR_SOUNDS).mapColor(MapColor.GOLD));
    public static final Supplier<BlockEntityType<PotentSulfurBlockEntity>> POTENT_SULFUR_ENTITY =
        BLOCK_ENTITIES.register("potent_sulfur", () -> new BlockEntityType<>(PotentSulfurBlockEntity::new, POTENT_SULFUR.get()));
    public static final DeferredBlock<Block> SULFUR_SPIKE = ModBlocks.register(Feature.SULFUR_SPIKE, "sulfur_spike", SulfurSpikeBlock::new,
        () -> Properties.of().mapColor(MapColor.COLOR_YELLOW).forceSolidOn().instrument(NoteBlockInstrument.BASEDRUM).noOcclusion()
            .sound(SULFUR_SPIKE_SOUNDS).randomTicks().strength(1.5F, 3.0F).dynamicShape().offsetType(BlockBehaviour.OffsetType.XZ)
            .pushReaction(PushReaction.DESTROY).isRedstoneConductor((state, level, pos) -> false));

    static {
        ModSounds.event("music.overworld.sulfur_caves"); // the biome's file uses it
        FEATURES.register("sulfur_cave_bands", () -> new SulfurBandsFeature(NoneFeatureConfiguration.CODEC));
        FEATURES.register("sulfur_spike", () -> new SulfurSpikeFeature(PointedDripstoneConfiguration.CODEC));
        FEATURES.register("sulfur_spike_cluster", () -> new SulfurSpikeClusterFeature(DripstoneClusterConfiguration.CODEC));
        FEATURES.register("sulfur_pool", () -> new SulfurPoolFeature(NoneFeatureConfiguration.CODEC));
        FEATURES.register("sulfur_spring", () -> new SulfurSpringFeature(NoneFeatureConfiguration.CODEC));
    }

    private SulfurContent() {
    }

    static void register(IEventBus modBus) {
        List.of(PARTICLES, BLOCK_ENTITIES, FEATURES).forEach(register -> register.register(modBus));
    }

    private static Supplier<ParticleType<GeyserParticleOptions>> geyser(String name, boolean hasBurst) {
        return PARTICLES.register(name, () -> new ParticleType<GeyserParticleOptions>(true) {
            @Override
            public com.mojang.serialization.MapCodec<GeyserParticleOptions> codec() {
                return GeyserParticleOptions.codec(this, hasBurst);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, GeyserParticleOptions> streamCodec() {
                return GeyserParticleOptions.streamCodec(this);
            }
        });
    }

    public static TagKey<Block> blockTag(String name) {
        return TagKey.create(Registries.BLOCK, id(name));
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, path);
    }
}
