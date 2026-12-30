package dev.kragnoth.toomanybackports;

import com.mojang.serialization.Codec;
import dev.kragnoth.toomanybackports.block.BrittleIceBlock;
import dev.kragnoth.toomanybackports.block.IceCrystalBlock;
import dev.kragnoth.toomanybackports.block.IcicleBlock;
import dev.kragnoth.toomanybackports.effect.FreezingEffect;
import dev.kragnoth.toomanybackports.entity.Frostbite;
import dev.kragnoth.toomanybackports.entity.IceBall;
import dev.kragnoth.toomanybackports.entity.ZombieConversion;
import dev.kragnoth.toomanybackports.item.IceBallItem;
import dev.kragnoth.toomanybackports.worldgen.IceCaves;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidInteractionRegistry;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The ice update of 26.4: the Ice Caves, what grows in them and what lives there. */
public final class IceContent {
    public static final TagKey<Block> FACE_OCCLUDING_ICE_BLOCKS = TagKey.create(Registries.BLOCK, id("face_occluding_ice_blocks"));
    public static final TagKey<Block> MELTS_ICICLE_ABOVE = TagKey.create(Registries.BLOCK, id("melts_icicle_above"));
    public static final TagKey<Block> SPELEOTHEMS = TagKey.create(Registries.BLOCK, id("speleothems"));
    public static final TagKey<Block> TRIGGERS_AMBIENT_ICE_CRYSTAL_SOUNDS = TagKey.create(Registries.BLOCK, id("triggers_ambient_ice_crystal_sounds"));
    public static final TagKey<EntityType<?>> DOES_NOT_BREAK_BRITTLE_ICE = TagKey.create(Registries.ENTITY_TYPE, id("does_not_break_brittle_ice"));

    private static final SoundType BRITTLE_ICE_SOUNDS = ModSounds.blockSounds("brittle_ice");
    private static final SoundType ICE_CRYSTAL_SOUNDS = ModSounds.blockSounds("ice_crystal");
    private static final SoundType ICICLE_SOUNDS = ModSounds.blockSounds("icicle");
    public static final Supplier<SoundEvent> BRITTLE_ICE_CRACK = ModSounds.sound("brittle_ice", "crack");
    public static final Supplier<SoundEvent> ICE_CRYSTAL_AMBIENT = ModSounds.sound("ice_crystal", "ambient");
    public static final Supplier<SoundEvent> ICICLE_LAND = ModSounds.sound("icicle", "land");

    public static final DeferredBlock<Block> BRITTLE_ICE = ModBlocks.register(Feature.BRITTLE_ICE, "brittle_ice", BrittleIceBlock::new,
        () -> ice().friction(0.98F).strength(0.5F).sound(BRITTLE_ICE_SOUNDS).isValidSpawn((state, level, pos, type) -> type == EntityType.POLAR_BEAR));
    public static final DeferredBlock<Block> ICE_CRYSTAL = ModBlocks.register(Feature.ICE_CRYSTAL, "ice_crystal", IceCrystalBlock::new,
        () -> ice().strength(1.5F).lightLevel(state -> 4).sound(ICE_CRYSTAL_SOUNDS));
    public static final DeferredBlock<Block> ICICLE = ModBlocks.register(Feature.ICICLE, "icicle", IcicleBlock::new,
        () -> ice().forceSolidOn().randomTicks().strength(0.5F).dynamicShape().sound(ICICLE_SOUNDS));

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TooManyBackports.MOD_ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, TooManyBackports.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, TooManyBackports.MOD_ID);
    private static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, TooManyBackports.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
        DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TooManyBackports.MOD_ID);

    public static final TagKey<Item> FROSTBITE_PREFERRED_WEAPONS = TagKey.create(Registries.ITEM, id("frostbite_preferred_weapons"));
    public static final TagKey<Biome> SPAWNS_COLD_VARIANTS_UNDERGROUND = TagKey.create(Registries.BIOME, id("spawns_cold_variants_underground"));

    public static final Supplier<SoundEvent> FROSTBITE_AMBIENT = ModSounds.event("entity.frostbite.ambient");
    public static final Supplier<SoundEvent> FROSTBITE_HURT = ModSounds.event("entity.frostbite.hurt");
    public static final Supplier<SoundEvent> FROSTBITE_DEATH = ModSounds.event("entity.frostbite.death");
    public static final Supplier<SoundEvent> FROSTBITE_STEP = ModSounds.event("entity.frostbite.step");
    public static final Supplier<SoundEvent> FROSTBITE_THROW = ModSounds.event("entity.frostbite.throw");
    public static final Supplier<SoundEvent> FROSTBITE_CONVERTED_TO_ZOMBIE = ModSounds.event("entity.frostbite.converted_to_zombie");
    public static final Supplier<SoundEvent> ZOMBIE_CONVERTED_TO_FROSTBITE = ModSounds.event("entity.zombie.converted_to_frostbite");
    public static final Supplier<SoundEvent> DROWNED_CONVERTED_TO_ZOMBIE = ModSounds.event("entity.drowned.converted_to_zombie");
    public static final Supplier<SoundEvent> ICE_BALL_THROW = ModSounds.event("entity.ice_ball.throw");
    public static final Supplier<SoundEvent> ICE_BALL_BREAK = ModSounds.event("entity.ice_ball.break");
    private static final Supplier<SoundEvent> FREEZING_ADDED = ModSounds.event("event.mob_effect.freezing");

    static {
        // Named only in data files: the parrot_imitations data map and the biome.
        ModSounds.event("entity.parrot.imitate.frostbite");
        ModSounds.event("music.overworld.ice_caves");
    }

    public static final float FREEZING_DAMAGE = 1.5F;
    public static final Supplier<SimpleParticleType> FREEZING_PARTICLE = PARTICLES.register("freezing", () -> new SimpleParticleType(false));
    public static final Holder<MobEffect> FREEZING =
        EFFECTS.register("freezing", () -> new FreezingEffect(FREEZING_PARTICLE.get()).withSoundOnAdded(FREEZING_ADDED.get()));
    public static final Holder<Potion> FREEZING_POTION = potion("freezing", 900);
    public static final Holder<Potion> LONG_FREEZING_POTION = potion("long_freezing", 1800);

    public static final Supplier<EntityType<IceBall>> ICE_BALL = ENTITIES.register("ice_ball",
        id -> EntityType.Builder.<IceBall>of(IceBall::new, MobCategory.MISC).noLootTable().sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
    public static final Supplier<EntityType<Frostbite>> FROSTBITE = ENTITIES.register("frostbite",
        id -> EntityType.Builder.<Frostbite>of(Frostbite::new, MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.74F).passengerAttachments(2.0125F)
            .ridingOffset(-0.7F).clientTrackingRange(8).notInPeaceful().build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
    public static final DeferredItem<Item> ICE_BALL_ITEM = item("ice_ball", p -> new IceBallItem(p.stacksTo(16)));
    public static final DeferredItem<Item> FROSTBITE_SPAWN_EGG = item("frostbite_spawn_egg", p -> new SpawnEggItem(p.spawnEgg(FROSTBITE.get())));

    /** Ticks a zombie has spent in what will change it. */
    public static final Supplier<AttachmentType<Integer>> CONVERSION_TIME = ATTACHMENTS.register("conversion_time",
        () -> AttachmentType.builder(() -> 0).serialize(Codec.INT.fieldOf("ticks")).build());
    /** Players see it shake. */
    public static final Supplier<AttachmentType<Boolean>> IS_CONVERTING = ATTACHMENTS.register("is_converting",
        () -> AttachmentType.builder(() -> false).sync(ByteBufCodecs.BOOL).build());

    static {
        Feature.FROSTBITE.own(id("frostbite"));
    }

    private IceContent() {
    }

    static void register(IEventBus modBus) {
        List.of(ENTITIES, PARTICLES, EFFECTS, POTIONS, ATTACHMENTS).forEach(register -> register.register(modBus));
        IceCaves.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(FROSTBITE.get(), Frostbite.createAttributes().build()));
        modBus.addListener(IceContent::addSpawnRules);
        NeoForge.EVENT_BUS.addListener(ZombieConversion::tick);
        NeoForge.EVENT_BUS.addListener(IceContent::addBrewing);
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Applicable event) -> {
            LivingEntity entity = event.getEntity();
            if (event.getEffectInstance().is(FREEZING) && (entity.is(EntityTypeTags.FREEZE_IMMUNE_ENTITY_TYPES) || entity.is(EntityTypeTags.UNDEAD))) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            }
        });
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> DispenserBlock.registerProjectileBehavior(ICE_BALL_ITEM.get())));
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(IceContent::freezeWaterBesideBlueIce));
    }

    /** Water beside blue ice, whichever of the two comes second. NeoForge checks fluids for this only when a neighbor changes. */
    private static void freezeWaterBesideBlueIce() {
        FluidInteractionRegistry.addInteraction(NeoForgeMod.WATER_TYPE.value(), new FluidInteractionRegistry.InteractionInformation(
            (level, pos, neighbor, fluid) -> neighbor.getY() == pos.getY() && touchesBlueIce(level, pos),
            (level, pos, neighbor, fluid) -> freeze(level, pos)));
        NeoForge.EVENT_BUS.addListener((BlockEvent.NeighborNotifyEvent event) -> {
            if (event.getState().is(Blocks.WATER) && event.getLevel() instanceof ServerLevel level && touchesBlueIce(level, event.getPos())) {
                freeze(level, event.getPos());
            }
        });
    }

    private static boolean touchesBlueIce(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.WATER) && Feature.BRITTLE_ICE.isEnabled()
            && Direction.Plane.HORIZONTAL.stream().anyMatch(side -> level.getBlockState(pos.relative(side)).is(Blocks.BLUE_ICE));
    }

    private static void freeze(Level level, BlockPos pos) {
        level.setBlockAndUpdate(pos, EventHooks.fireFluidPlaceBlockEvent(level, pos, pos, BRITTLE_ICE.get().defaultBlockState()));
    }

    private static void addSpawnRules(RegisterSpawnPlacementsEvent event) {
        event.register(FROSTBITE.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Frostbite::canSpawn,
            RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(EntityType.STRAY, (type, level, reason, pos, random) -> level.getBiome(pos).is(SPAWNS_COLD_VARIANTS_UNDERGROUND)
            && Monster.checkMonsterSpawnRules(type, level, reason, pos, random), RegisterSpawnPlacementsEvent.Operation.OR);
    }

    private static void addBrewing(RegisterBrewingRecipesEvent event) {
        if (Feature.FREEZING_POTIONS.isEnabled()) {
            event.getBuilder().addStartMix(ICE_BALL_ITEM.get(), FREEZING_POTION);
            event.getBuilder().addMix(FREEZING_POTION, Items.REDSTONE, LONG_FREEZING_POTION);
        }
    }

    static boolean isFreezingPotion(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        return contents != null && (contents.is(FREEZING_POTION) || contents.is(LONG_FREEZING_POTION));
    }

    /** Fire keeps the cold away, also while the effect lasts. */
    public static boolean isFreezing(LivingEntity entity) {
        return entity.hasEffect(FREEZING) && !entity.isOnFire();
    }

    public static float throwPitch(RandomSource random) {
        return 0.4F / (random.nextFloat() * 0.4F + 0.8F);
    }

    /** The name is part of the translation key, which has no namespace of its own. */
    private static Holder<Potion> potion(String name, int ticks) {
        return POTIONS.register(name, () -> new Potion(TooManyBackports.MOD_ID + ".freezing", new MobEffectInstance(FREEZING, ticks)));
    }

    private static DeferredItem<Item> item(String name, Function<Item.Properties, Item> factory) {
        DeferredItem<Item> item = ModBlocks.ITEMS.registerItem(name, factory);
        Feature.FROSTBITE.own(item.getId());
        return item;
    }

    private static Properties ice() {
        return Properties.of().mapColor(MapColor.ICE).instrument(NoteBlockInstrument.CHIME).noOcclusion().pushReaction(PushReaction.DESTROY)
            .isRedstoneConductor((state, level, pos) -> false);
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, path);
    }
}
