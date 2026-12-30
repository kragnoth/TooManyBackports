package dev.kragnoth.toomanybackports;

import dev.kragnoth.toomanybackports.entity.SulfurCube;
import dev.kragnoth.toomanybackports.entity.SulfurCubeArchetype;
import dev.kragnoth.toomanybackports.item.SulfurCubeBucketItem;
import dev.kragnoth.toomanybackports.item.SulfurCubeContent;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.RegisterTooltipAppendersEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything about the Sulfur Cube except the mob itself. */
public final class SulfurCubes {
    public static final TagKey<Item> SWALLOWABLE = TagKey.create(Registries.ITEM, SulfurContent.id("sulfur_cube_swallowable"));
    public static final TagKey<Item> FOOD = TagKey.create(Registries.ITEM, SulfurContent.id("sulfur_cube_food"));
    public static final TagKey<DamageType> BLOCK_PROTECTS_FROM =
        TagKey.create(Registries.DAMAGE_TYPE, SulfurContent.id("sulfur_cube_with_block_immune_to"));

    private static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, TooManyBackports.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, TooManyBackports.MOD_ID);

    public static final DeferredHolder<Attribute, Attribute> BOUNCINESS = attribute("bounciness", 0.0, 1.0);
    public static final DeferredHolder<Attribute, Attribute> FRICTION_MODIFIER = attribute("friction_modifier", 1.0, 2048.0);
    public static final DeferredHolder<Attribute, Attribute> AIR_DRAG_MODIFIER = attribute("air_drag_modifier", 1.0, 2048.0);

    public static final Supplier<DataComponentType<SulfurCubeContent>> CONTENT = COMPONENTS.registerComponentType("sulfur_cube_content",
        builder -> builder.persistent(SulfurCubeContent.CODEC).networkSynchronized(SulfurCubeContent.STREAM_CODEC).cacheEncoding());
    public static final Supplier<SimpleParticleType> GOO = SulfurContent.PARTICLES.register("sulfur_cube_goo", () -> new SimpleParticleType(false));

    public static final Supplier<SoundEvent> BUCKET_EMPTY_SOUND = ModSounds.event("item.bucket.empty_sulfur_cube");
    public static final Supplier<SoundEvent> BUCKET_FILL_SOUND = ModSounds.event("item.bucket.fill_sulfur_cube");
    public static final Supplier<SoundEvent> ABSORB = big("absorb");
    public static final Supplier<SoundEvent> BOUNCE = big("bounce");
    public static final Supplier<SoundEvent> DEATH = big("death");
    public static final Supplier<SoundEvent> EJECT = big("eject");
    public static final Supplier<SoundEvent> HURT = big("hurt");
    public static final Supplier<SoundEvent> JUMP = big("jump");
    public static final Supplier<SoundEvent> SQUISH = big("squish");
    public static final Supplier<SoundEvent> SMALL_DEATH = small("death");
    public static final Supplier<SoundEvent> SMALL_EAT = small("eat");
    public static final Supplier<SoundEvent> SMALL_HURT = small("hurt");
    public static final Supplier<SoundEvent> SMALL_JUMP = small("jump");
    public static final Supplier<SoundEvent> SMALL_SQUISH = small("squish");
    public static final DeferredHolder<SoundEvent, SoundEvent> REGULAR_HIT = big("regular.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> REGULAR_PUSH = big("regular.push");

    public static final DeferredHolder<EntityType<?>, EntityType<SulfurCube>> SULFUR_CUBE = PoplarWood.ENTITIES.register("sulfur_cube",
        id -> EntityType.Builder.of(SulfurCube::new, MobCategory.MONSTER).sized(0.49F, 0.49F).eyeHeight(0.175F).spawnDimensionsScale(2.0F)
            .clientTrackingRange(10).build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE, id)));
    public static final DeferredItem<Item> BUCKET = ModBlocks.ITEMS.registerItem("sulfur_cube_bucket",
        properties -> new SulfurCubeBucketItem(properties.stacksTo(1).component(DataComponents.BUCKET_ENTITY_DATA, CustomData.EMPTY)));
    public static final DeferredItem<Item> SPAWN_EGG = ModBlocks.ITEMS.registerItem("sulfur_cube_spawn_egg",
        properties -> new SpawnEggItem(properties.spawnEgg(SULFUR_CUBE.get())));

    static {
        // Only the archetype files use these.
        for (String archetype : List.of("bouncy", "slow_bouncy", "slow_flat", "fast_flat", "light", "fast_sliding", "slow_sliding", "sticky",
            "high_resistance", "explosive", "hot")) {
            big(archetype + ".hit");
            big(archetype + ".push");
        }
        Feature.SULFUR_CUBE.own(SULFUR_CUBE.getId());
        Feature.SULFUR_CUBE.own(BUCKET.getId());
        Feature.SULFUR_CUBE.own(SPAWN_EGG.getId());
    }

    private SulfurCubes() {
    }

    static void register(IEventBus modBus) {
        ATTRIBUTES.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener((DataPackRegistryEvent.NewRegistry event) ->
            event.dataPackRegistry(SulfurCubeArchetype.REGISTRY, SulfurCubeArchetype.CODEC));
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(SULFUR_CUBE.get(), SulfurCube.attributes().build()));
        modBus.addListener((RegisterSpawnPlacementsEvent event) -> event.register(SULFUR_CUBE.get(), SpawnPlacementTypes.ON_GROUND,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (type, level, reason, pos, random) -> Feature.SULFUR_CUBE.isEnabled()
                || reason != EntitySpawnReason.NATURAL && reason != EntitySpawnReason.CHUNK_GENERATION, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener((RegisterTooltipAppendersEvent event) -> event.registerComponentAppenderAfterAll(CONTENT,
            (stack, context, display, player, flag, lines) -> stack.addToTooltip(CONTENT.get(), context, display, lines, flag)));
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(SulfurCubes::setUp));
    }

    private static void setUp() {
        // As in 26.4, so that a block can make a cube fly further than the usual knockback.
        ((RangedAttribute) Attributes.KNOCKBACK_RESISTANCE.value()).minValue = -2.0;

        DispenserBlock.registerBehavior(BUCKET, new DefaultDispenseItemBehavior() {
            @Override
            protected ItemStack execute(BlockSource source, ItemStack stack) {
                BlockPos pos = inFrontOf(source);
                SulfurCubeBucketItem bucket = (SulfurCubeBucketItem) stack.getItem();
                bucket.emptyContents(null, source.level(), pos, null, stack);
                bucket.checkExtraContent(null, source.level(), stack, pos);
                return consumeWithRemainder(source, stack, new ItemStack(Items.BUCKET));
            }
        });
    }

    private static BlockPos inFrontOf(BlockSource source) {
        return source.pos().relative(source.state().getValue(DispenserBlock.FACING));
    }

    /** Gives a cube in front of the dispenser its block, or lights its fuse. False if there is no cube that wants either. */
    public static boolean dispense(BlockSource source, ItemStack stack) {
        ServerLevel level = source.level();
        BlockPos pos = inFrontOf(source);
        boolean block = SulfurCube.canSwallow(stack);
        if (!block && !stack.is(Items.FLINT_AND_STEEL)) {
            return false;
        }
        for (SulfurCube cube : level.getEntitiesOfClass(SulfurCube.class, new AABB(pos))) {
            if (block && cube.absorb(stack)) {
                stack.shrink(1);
                level.levelEvent(1000, source.pos(), 0);
            } else if (!block && cube.prime(false)) {
                stack.hurtAndBreak(1, level, null, item -> {
                });
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.4F + 0.8F);
            } else {
                continue;
            }
            level.levelEvent(2000, source.pos(), source.state().getValue(DispenserBlock.FACING).get3DDataValue());
            return true;
        }
        return false;
    }

    private static DeferredHolder<Attribute, Attribute> attribute(String name, double normal, double max) {
        return ATTRIBUTES.register(name, () -> new RangedAttribute("attribute.name." + name, normal, 0.0, max).setSyncable(true));
    }

    private static DeferredHolder<SoundEvent, SoundEvent> big(String name) {
        return ModSounds.event("entity.sulfur_cube." + name);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> small(String name) {
        return ModSounds.event("entity.small_sulfur_cube." + name);
    }
}
