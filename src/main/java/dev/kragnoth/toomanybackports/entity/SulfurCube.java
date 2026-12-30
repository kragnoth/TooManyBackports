package dev.kragnoth.toomanybackports.entity;

import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.SmallItems;
import dev.kragnoth.toomanybackports.SulfurCubes;
import dev.kragnoth.toomanybackports.item.SulfurCubeContent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.ConversionType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.ConditionalEffect;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.effects.EnchantmentLocationBasedEffect;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.EventHooks;
import org.jspecify.annotations.Nullable;

/**
 * A harmless cube that hops around until it absorbs a block. Then it only moves when something moves it, and the block's
 * archetypes decide how. 26.4 gave every living entity the physics for that; here only this one has them.
 */
public class SulfurCube extends AgeableMob implements Bucketable, Shearable {
    private static final EntityDataAccessor<Integer> SIZE = SynchedEntityData.defineId(SulfurCube.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STARTED_FUSE = SynchedEntityData.defineId(SulfurCube.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FROM_BUCKET = SynchedEntityData.defineId(SulfurCube.class, EntityDataSerializers.BOOLEAN);

    private static final int SMALL = 1;
    private static final int BIG = 2;
    private static final int PICKUP_DELAY_AFTER_SHEARING = 100;
    private static final double PUSH_RANGE = 1.3F;
    private static final SulfurCubeArchetype.Sounds DEFAULT_SOUNDS = new SulfurCubeArchetype.Sounds(Optional.of(SulfurCubes.REGULAR_HIT),
        Optional.of(SulfurCubes.REGULAR_PUSH), 0.2F, 0.5F);
    private static final ExplosionDamageCalculator KEEPS_PORTALS = new ExplosionDamageCalculator() {
        @Override
        public boolean shouldBlockExplode(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, float power) {
            return !state.is(Blocks.NETHER_PORTAL) && super.shouldBlockExplode(explosion, level, pos, state, power);
        }

        @Override
        public Optional<Float> getBlockExplosionResistance(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, FluidState fluid) {
            return state.is(Blocks.NETHER_PORTAL) ? Optional.empty() : super.getBlockExplosionResistance(explosion, level, pos, state, fluid);
        }
    };

    /** For the renderer. */
    public float squish;
    public float oldSquish;
    private float targetSquish;
    private boolean wasOnGround;

    private int pickupTimer;
    private int pushSoundTimer;
    private int fuse = -1;

    /** The block that everything below was set up for. Only the server keeps track. */
    private ItemStack knownBlock = ItemStack.EMPTY;
    private List<SulfurCubeArchetype> archetypes = List.of();
    private final Set<EnchantmentLocationBasedEffect> activeLocationEffects = new HashSet<>();

    /** 26.1.2 doesn't tell {@link #knockback} what hit. This is the last hit, still going on or from the same tick. */
    private record Hit(DamageSource source, float damage, int tick, boolean finished) {
    }

    private @Nullable Hit lastHit;

    public SulfurCube(EntityType<? extends SulfurCube> type, Level level) {
        super(type, level);
        fixupDimensions();
        moveControl = new CubeGoals.Move(this);
        lookControl = new CubeGoals.Look(this);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.TEMPT_RANGE, 8.0).add(SulfurCubes.BOUNCINESS).add(SulfurCubes.FRICTION_MODIFIER)
            .add(SulfurCubes.AIR_DRAG_MODIFIER);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SIZE, SMALL);
        data.define(STARTED_FUSE, -1);
        data.define(FROM_BUCKET, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new CubeGoals.Swim(this));
        goalSelector.addGoal(2, new CubeGoals.Tempt(this, stack -> isBaby() ? stack.is(SulfurCubes.FOOD) : canSwallow(stack)));
        goalSelector.addGoal(3, new CubeGoals.FindBlock(this));
        goalSelector.addGoal(4, new CubeGoals.Wander(this));
        goalSelector.addGoal(5, new CubeGoals.KeepHopping(this));
    }

    CubeGoals.Move move() {
        return (CubeGoals.Move) moveControl;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Size", getSize() - 1);
        output.putBoolean("wasOnGround", wasOnGround);
        output.putInt("pickup_timer", pickupTimer);
        output.putBoolean("from_bucket", fromBucket());
        output.putInt("fuse", fuse);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        setSize(input.getIntOr("Size", 0) + 1, false);
        super.readAdditionalSaveData(input);
        wasOnGround = input.getBooleanOr("wasOnGround", false);
        pickupTimer = input.getIntOr("pickup_timer", 0);
        setFromBucket(input.getBooleanOr("from_bucket", false));
        setFuse(input.getIntOr("fuse", -1));
    }

    // ---- size and age

    public int getSize() {
        return entityData.get(SIZE);
    }

    private boolean isSmall() {
        return getSize() <= SMALL;
    }

    public void setSize(int size, boolean heal) {
        int actual = Mth.clamp(size, SMALL, 127);
        entityData.set(SIZE, actual);
        reapplyPosition();
        refreshDimensions();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(4 * actual);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.2F + 0.1F * actual);
        if (heal) {
            setHealth(getMaxHealth());
            if (actual == SMALL && !isBaby()) {
                setBaby(true);
            }
        }
    }

    @Override
    protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if (!isBaby()) {
            setSize(BIG, true);
        }
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
        @Nullable SpawnGroupData group) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, group);
        setSize(isBaby() ? SMALL : BIG, true);
        return data;
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        SulfurCube child = SulfurCubes.SULFUR_CUBE.get().create(level, EntitySpawnReason.BREEDING);
        if (child != null) {
            child.setSize(SMALL, true);
        }
        return child;
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return getType().getDimensions().scale(getSize());
    }

    /** Grows from the bottom, not from the center. */
    @Override
    public void refreshDimensions() {
        Vec3 pos = position();
        super.refreshDimensions();
        setPos(pos);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        if (SIZE.equals(accessor)) {
            refreshDimensions();
            setYRot(yHeadRot);
            yBodyRot = yHeadRot;
            if (isInWater() && random.nextInt(20) == 0) {
                doWaterSplashEffect();
            }
        } else if (STARTED_FUSE.equals(accessor)) {
            fuse = entityData.get(STARTED_FUSE);
        }
        super.onSyncedDataUpdated(accessor);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return new Vec3(0.0, dimensions.height() - 0.015625 * getSize() * scale, 0.0);
    }

    /** A big one leaves two small ones behind, unless it blew up. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && getSize() > SMALL && isDeadOrDying()) {
            float offset = getDimensions(getPose()).width() / 2.0F;
            int size = getSize() / 2;
            var params = new ConversionParams(ConversionType.SPLIT_ON_DEATH, false, false, getTeam());
            List<Mob> children = new ArrayList<>();
            preventConversionSpawns = true;
            for (int i = 0; i < (isPrimed() ? 0 : 2); i++) {
                float dx = (i - 0.5F) * offset;
                SulfurCube child = convertTo(SulfurCubes.SULFUR_CUBE.get(), params, EntitySpawnReason.TRIGGERED, cube -> {
                    cube.setSize(size, true);
                    cube.snapTo(getX() + dx, getY() + 0.5, getZ() - 0.5F * offset, random.nextFloat() * 360.0F, 0.0F);
                    cube.setBaby(true);
                });
                if (child != null) {
                    children.add(child);
                }
            }
            preventConversionSpawns = false;
            if (!EventHooks.onMobSplit(this, children).isCanceled()) {
                children.forEach(level()::addFreshEntity);
            }
        }
        super.remove(reason);
    }

    @Override
    protected int getBaseExperienceReward(ServerLevel level) {
        return isBaby() ? 0 : 1 + random.nextInt(2);
    }

    // ---- the block inside

    public static boolean canSwallow(ItemStack stack) {
        return stack.is(SulfurCubes.SWALLOWABLE);
    }

    public ItemStack getBlock() {
        return getItemBySlot(EquipmentSlot.BODY);
    }

    public boolean hasBlock() {
        return !getBlock().isEmpty();
    }

    boolean canPickUpBlocks() {
        return pickupTimer <= 0;
    }

    /** Takes one of the stack without shrinking it, and drops the block it had. False if it doesn't want it. */
    public boolean absorb(ItemStack stack) {
        if (isBaby() || isPrimed() || getBlock().is(stack.getItem())) {
            return false;
        }
        if (level() instanceof ServerLevel level) {
            if (hasBlock()) {
                spawnAtLocation(level, getBlock(), topOffset());
            }
            setBodyArmorItem(stack.copyWithCount(1));
            updateBlock(level);
        }
        playSound(SulfurCubes.ABSORB.get());
        return true;
    }

    private Vec3 topOffset() {
        return getAttachments().getAverage(EntityAttachment.PASSENGER);
    }

    private void updateBlock(ServerLevel level) {
        ItemStack block = getBlock();
        if (ItemStack.matches(block, knownBlock)) {
            return;
        }
        List<SulfurCubeArchetype> previous = archetypes;
        previous.forEach(archetype -> archetype.modifiers().forEach(entry -> {
            AttributeInstance attribute = getAttribute(entry.attribute());
            if (attribute != null) {
                attribute.removeModifier(entry.modifier());
            }
        }));
        EnchantedItemInUse old = new EnchantedItemInUse(knownBlock, EquipmentSlot.BODY, this);
        activeLocationEffects.forEach(effect -> effect.onDeactivated(old, this, position(), 1));
        activeLocationEffects.clear();

        knownBlock = block.copy();
        archetypes = level.registryAccess().lookupOrThrow(SulfurCubeArchetype.REGISTRY).stream().filter(archetype -> block.is(archetype.items())).toList();
        archetypes.forEach(archetype -> archetype.modifiers().forEach(entry -> {
            AttributeInstance attribute = getAttribute(entry.attribute());
            if (attribute != null) {
                attribute.addOrUpdateTransientModifier(entry.modifier());
            }
        }));
        // 26.1.2 forgets removed goals without stopping them, and then nothing else may ever move the cube.
        goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning).forEach(WrappedGoal::stop);
        removeAllGoals(goal -> true);
        if (block.isEmpty()) {
            registerGoals();
        } else {
            setSpeed(0.0F);
        }
        runLocationEffects(level);
    }

    /** Works like the enchantment effects it borrows, such as Frost Walker's. */
    private void runLocationEffects(ServerLevel level) {
        EnchantedItemInUse item = new EnchantedItemInUse(getBlock(), EquipmentSlot.BODY, this);
        for (SulfurCubeArchetype archetype : archetypes) {
            for (ConditionalEffect<EnchantmentLocationBasedEffect> entry : archetype.locationEffects()) {
                EnchantmentLocationBasedEffect effect = entry.effect();
                boolean active = activeLocationEffects.contains(effect);
                if (entry.matches(Enchantment.locationContext(level, 1, this, active))) {
                    effect.onChangedBlock(level, 1, item, this, position(), !active);
                    activeLocationEffects.add(effect);
                } else if (active) {
                    effect.onDeactivated(item, this, position(), 1);
                    activeLocationEffects.remove(effect);
                }
            }
        }
    }

    @Override
    protected void onChangedBlock(ServerLevel level, BlockPos pos) {
        super.onChangedBlock(level, pos);
        runLocationEffects(level);
    }

    @Override
    public boolean canPickUpLoot() {
        return !hasBlock();
    }

    @Override
    public boolean canHoldItem(ItemStack stack) {
        return !hasBlock() && canSwallow(stack) && !isBaby();
    }

    @Override
    protected void pickUpItem(ServerLevel level, ItemEntity entity) {
        if (canHoldItem(entity.getItem()) && canPickUpBlocks()) {
            onItemPickup(entity);
            setBodyArmorItem(entity.getItem().split(1));
            playSound(SulfurCubes.ABSORB.get());
            take(entity, 1);
        }
    }

    @Override
    public boolean canUseSlot(EquipmentSlot slot) {
        return slot == EquipmentSlot.BODY ? isAlive() && !isBaby() : super.canUseSlot(slot);
    }

    @Override
    protected boolean canDispenserEquipIntoSlot(EquipmentSlot slot) {
        return slot == EquipmentSlot.BODY;
    }

    @Override
    public boolean readyForShearing() {
        return hasBlock() && !isPrimed();
    }

    @Override
    public void shear(ServerLevel level, SoundSource source, ItemStack tool) {
        ItemStack block = getBlock();
        setItemSlot(EquipmentSlot.BODY, ItemStack.EMPTY);
        updateBlock(level);
        if (spawnAtLocation(level, block, topOffset()) != null) {
            playSound(SulfurCubes.EJECT.get());
            pickupTimer = PICKUP_DELAY_AFTER_SHEARING;
        }
    }

    // ---- what players do with it

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (isBaby()) {
            if (!held.is(SulfurCubes.FOOD) || !canAgeUp()) {
                return super.mobInteract(player, hand);
            }
            int age = getAge();
            usePlayerItem(player, hand, held);
            ageUp(getSpeedUpSecondsWhenFeeding(-age), true);
            makeSound(SulfurCubes.SMALL_EAT.get());
            return InteractionResult.SUCCESS;
        }
        if (isPrimed()) {
            return InteractionResult.PASS;
        }
        if (canExplode() && (held.is(Items.FLINT_AND_STEEL) || held.is(Items.FIRE_CHARGE))) {
            return ignite(player, hand, held);
        }
        if (held.is(Items.SHEARS) && readyForShearing()) {
            if (level() instanceof ServerLevel level) {
                ItemStack block = getBlock();
                shear(level, SoundSource.PLAYERS, held);
                gameEvent(GameEvent.SHEAR, player);
                held.hurtAndBreak(1, player, hand.asEquipmentSlot());
                CriteriaTriggers.PLAYER_SHEARED_EQUIPMENT.trigger((ServerPlayer) player, block, this);
            }
            return InteractionResult.SUCCESS;
        }
        if (canSwallow(held)) {
            if (!absorb(held)) {
                return InteractionResult.PASS;
            }
            held.consume(1, player);
            gameEvent(GameEvent.ENTITY_INTERACT);
            return InteractionResult.SUCCESS_SERVER;
        }
        return held.is(Items.BUCKET) && isAlive() ? pickUpWithBucket(player, hand, held) : super.mobInteract(player, hand);
    }

    private InteractionResult ignite(Player player, InteractionHand hand, ItemStack held) {
        if (level() instanceof ServerLevel level && !level.getGameRules().get(GameRules.TNT_EXPLODES)) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.tnt.disabled"));
            return InteractionResult.PASS;
        }
        prime(false);
        if (held.is(Items.FLINT_AND_STEEL)) {
            level().playSound(null, blockPosition(), SoundEvents.FLINTANDSTEEL_USE, player.getSoundSource(), 1.0F, random.nextFloat() * 0.4F + 0.8F);
            held.hurtAndBreak(1, player, hand.asEquipmentSlot());
        } else {
            level().playSound(null, blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0F, (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F);
            held.consume(1, player);
        }
        player.awardStat(Stats.ITEM_USED.get(held.getItem()));
        return InteractionResult.SUCCESS_SERVER;
    }

    /** {@link Bucketable#bucketMobPickup} only takes water buckets. */
    private InteractionResult pickUpWithBucket(Player player, InteractionHand hand, ItemStack empty) {
        playSound(getPickupSound(), 1.0F, 1.0F);
        ItemStack bucket = getBucketItemStack();
        saveToBucketTag(bucket);
        player.setItemInHand(hand, ItemUtils.createFilledResult(empty, player, bucket, false));
        if (player instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.FILLED_BUCKET.trigger(serverPlayer, bucket);
        }
        discard();
        return InteractionResult.SUCCESS;
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(SulfurCubes.BUCKET.get());
    }

    @Override
    public SoundEvent getPickupSound() {
        return SulfurCubes.BUCKET_FILL_SOUND.get();
    }

    @Override
    @SuppressWarnings("deprecation") // the other bucket mobs use it too
    public void saveToBucketTag(ItemStack bucket) {
        Bucketable.saveDefaultDataToBucketTag(this, bucket);
        bucket.copyFrom(SulfurCubes.CONTENT.get(), this);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> {
            tag.putInt("age", getAge());
            tag.putBoolean("age_locked", isAgeLocked());
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void loadFromBucketTag(CompoundTag tag) {
        Bucketable.loadDefaultDataFromBucketTag(this, tag);
        setAge(tag.getIntOr("age", 0));
        setAgeLocked(tag.getBooleanOr("age_locked", false));
    }

    @Override
    public boolean fromBucket() {
        return entityData.get(FROM_BUCKET);
    }

    @Override
    public void setFromBucket(boolean fromBucket) {
        entityData.set(FROM_BUCKET, fromBucket);
    }

    @Override
    public <T> @Nullable T get(DataComponentType<? extends T> type) {
        if (type != SulfurCubes.CONTENT.get()) {
            return super.get(type);
        }
        return castComponentValue(type, hasBlock() ? new SulfurCubeContent(ItemStackTemplate.fromNonEmptyStack(getBlock())) : null);
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        applyImplicitComponentIfPresent(components, SulfurCubes.CONTENT.get());
        super.applyImplicitComponents(components);
    }

    @Override
    protected <T> boolean applyImplicitComponent(DataComponentType<T> type, T value) {
        if (value instanceof SulfurCubeContent content) {
            setBodyArmorItem(content.block().create());
            return true;
        }
        return super.applyImplicitComponent(type, value);
    }

    @Override
    public boolean requiresCustomPersistence() {
        return super.requiresCustomPersistence() || hasBlock() || fromBucket();
    }

    @Override
    public boolean canBeLeashed() {
        return hasBlock();
    }

    @Override
    public Vec3 getLeashOffset() {
        return new Vec3(0.0, getBbHeight() / 2.0F, 0.0);
    }

    // ---- exploding

    private Optional<SulfurCubeArchetype.Explosion> explosion() {
        return archetypes.stream().flatMap(archetype -> archetype.explosion().stream()).reduce((first, last) -> last);
    }

    public int getFuse() {
        return fuse;
    }

    private void setFuse(int fuse) {
        this.fuse = fuse;
        entityData.set(STARTED_FUSE, fuse);
    }

    public boolean isPrimed() {
        return fuse >= 0;
    }

    public boolean canExplode() {
        return isAlive() && !isPrimed() && explosion().isPresent();
    }

    /** Lights the fuse. An explosion nearby shortens it. */
    public boolean prime(boolean soon) {
        if (!canExplode() || !(level() instanceof ServerLevel level) || !level.getGameRules().get(GameRules.TNT_EXPLODES)) {
            return false;
        }
        int time = explosion().orElseThrow().fuse();
        setInvulnerable(true);
        setFuse(soon ? random.nextInt(Math.max(1, time / 4)) + time / 8 : time);
        makeSound(SoundEvents.TNT_PRIMED);
        gameEvent(GameEvent.PRIME_FUSE);
        return true;
    }

    private void explode(ServerLevel level, SulfurCubeArchetype.Explosion explosion) {
        dropLeash();
        dead = true;
        if (level.getGameRules().get(GameRules.TNT_EXPLODES)) {
            level.explode(this, Explosion.getDefaultDamageSource(level, this), getPortalCooldown() > 0 ? KEEPS_PORTALS : null, getX(), getY(0.0625), getZ(),
                explosion.power(), explosion.causesFire(),
                level.getGameRules().get(GameRules.MOB_GRIEFING) ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        }
        triggerOnDeathMobEffects(level, RemovalReason.KILLED);
        discard();
    }

    // ---- every tick

    @Override
    public void tick() {
        if (level() instanceof ServerLevel level) {
            updateBlock(level);
        }
        if (fuse > 0) {
            fuse--;
        }
        if (level() instanceof ServerLevel level) {
            if (fuse == 0 && explosion().isPresent()) {
                explode(level, explosion().get());
            } else if (canExplode() && isPowered(level, blockPosition())) {
                prime(false);
            }
        }
        oldSquish = squish;
        squish += (targetSquish - squish) * 0.5F;
        super.tick();
        if (onGround() && !wasOnGround) {
            land();
        } else if (!onGround() && wasOnGround) {
            targetSquish = 1.0F;
        }
        wasOnGround = onGround();
        targetSquish *= 0.6F;
    }

    private static boolean isPowered(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return level.hasNeighborSignal(pos)
            || state.isSignalSource() && Direction.stream().anyMatch(direction -> state.getSignal(level, pos, direction) > 0);
    }

    private void land() {
        float width = getDimensions(getPose()).width();
        for (int i = 0; i < width * 32.0F; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            float distance = width * (0.5F + 0.5F * random.nextFloat());
            level().addParticle(SulfurCubes.GOO.get(), getX() + Mth.sin(angle) * distance, getY(), getZ() + Mth.cos(angle) * distance, 0.0, 0.0, 0.0);
        }
        playSound(isSmall() ? SulfurCubes.SMALL_SQUISH.get() : hasBlock() ? SulfurCubes.BOUNCE.get() : SulfurCubes.SQUISH.get(), getSoundVolume(),
            ((random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F) / 0.8F);
        targetSquish = -0.5F;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        pickupTimer = Math.max(0, pickupTimer - 1);
        pushSoundTimer = Math.max(0, pushSoundTimer - 1);
    }

    // ---- moving

    @Override
    public void travel(Vec3 input) {
        if (shouldTravelInFluid(level().getFluidState(blockPosition()))) {
            super.travel(input);
            if (hasBlock() && archetypes.stream().anyMatch(SulfurCubeArchetype::buoyant)) {
                float wobble = 0.2F * Mth.sin(tickCount * 0.4F);
                double depth = getFluidInteraction().getMaxFluidHeightMatching(this, (entity, type, height) -> true) - getFluidJumpThreshold() + wobble;
                if (depth > 0.0) {
                    addDeltaMovement(new Vec3(0.0, Math.min(1.0, depth) * 0.04F, 0.0));
                }
            }
        } else {
            travelInAir(input);
        }
    }

    /** Like any mob's, but the attributes change how much the ground and the air slow it down. */
    private void travelInAir(Vec3 input) {
        BlockPos below = getBlockPosBelowThatAffectsMyMovement();
        float ground = onGround()
            ? modified(level().getBlockState(below).getFriction(level(), below, this), getAttributeValue(SulfurCubes.FRICTION_MODIFIER)) : 1.0F;
        float speed = !onGround() ? getFlyingSpeed() : ground > 0.6F ? getSpeed() * 0.21600002F / (ground * ground * ground) : getSpeed();
        moveRelative(speed, input);
        if (onClimbable()) {
            Vec3 movement = getDeltaMovement();
            resetFallDistance();
            setDeltaMovement(Mth.clamp(movement.x, -0.15F, 0.15F), Math.max(movement.y, -0.15F), Mth.clamp(movement.z, -0.15F, 0.15F));
        }
        move(MoverType.SELF, getDeltaMovement());

        Vec3 movement = getDeltaMovement();
        double y = (horizontalCollision || jumping) && onClimbable() ? 0.2 : movement.y;
        MobEffectInstance levitation = getEffect(MobEffects.LEVITATION);
        if (levitation != null) {
            y += (0.05 * (levitation.getAmplifier() + 1) - y) * 0.2;
        } else if (!level().isClientSide() || level().hasChunkAt(below)) {
            y -= getEffectiveGravity();
        } else {
            y = getY() > level().getMinY() ? -0.1 : 0.0;
        }
        if (shouldDiscardFriction()) {
            setDeltaMovement(movement.x, y, movement.z);
        } else {
            float air = modified(0.91F, getAttributeValue(SulfurCubes.AIR_DRAG_MODIFIER));
            setDeltaMovement(movement.x * ground * air, y * verticalDrag(), movement.z * ground * air);
        }
    }

    private float verticalDrag() {
        return modified(hasBlock() ? 0.91F : 0.98F, getAttributeValue(SulfurCubes.AIR_DRAG_MODIFIER));
    }

    private static float modified(float friction, double modifier) {
        return Mth.clamp(1.0F - (1.0F - friction) * (float) modifier, 0.0F, 1.0F);
    }

    /** Bounces off whatever stopped it. */
    @Override
    public void move(MoverType type, Vec3 delta) {
        Vec3 before = stuckSpeedMultiplier.lengthSqr() > 1.0E-7 ? Vec3.ZERO : getDeltaMovement();
        Vec3 from = position();
        super.move(type, delta);
        if (noPhysics || isRemoved() || before.equals(Vec3.ZERO) || !canSimulateMovement() || !verticalCollision && !horizontalCollision) {
            return;
        }
        Vec3 moved = position().subtract(from);
        double bounciness = isSuppressingBounce() ? 0.0 : getAttributeValue(SulfurCubes.BOUNCINESS);
        Vec3 after = before;
        if (!Mth.equal(delta.x, moved.x)) {
            after = after.with(Direction.Axis.X, -before.x * bounciness);
        }
        if (!Mth.equal(delta.z, moved.z)) {
            after = after.with(Direction.Axis.Z, -before.z * bounciness);
        }
        boolean bounced = bounciness > 0.0 && horizontalCollision;
        if (verticalCollision) {
            double vertical = bounciness;
            if (verticalCollisionBelow) {
                vertical = -before.y <= getEffectiveGravity() || isSuppressingBounce() ? 0.0 : groundBounciness(bounciness);
            }
            double y = 0.0;
            if (vertical > 0.0 && before.y != 0.0) {
                // It hit during the tick, so gravity and drag only count for the part before that.
                double part = moved.y / before.y;
                y = (part * getEffectiveGravity() - before.y) * Mth.lerp(part, 1.0, verticalDrag()) * vertical;
                bounced = true;
            }
            after = after.with(Direction.Axis.Y, y);
        }
        if (bounced) {
            needsSync = true;
        }
        float blockSpeed = getBlockSpeedFactor();
        setDeltaMovement(after.multiply(blockSpeed, 1.0, blockSpeed));
    }

    private double groundBounciness(double own) {
        BlockState ground = level().getBlockState(getOnPosLegacy());
        if (ground.is(Blocks.HONEY_BLOCK)) {
            return 0.0;
        }
        boolean soft = ground.is(DappledForest.SHELF_MUSHROOM) || ground.getBlock() instanceof BedBlock && !ground.is(SmallItems.STRAW_BED);
        return Math.max(own, ground.is(Blocks.SLIME_BLOCK) ? 1.0 : soft ? 0.75 : 0.0);
    }

    @Override
    public void jumpFromGround() {
        Vec3 movement = getDeltaMovement();
        setDeltaMovement(movement.x, getJumpPower(), movement.z);
        needsSync = true;
        CommonHooks.onLivingJump(this);
    }

    @Override
    public double getFluidJumpThreshold() {
        return getBbHeight() * 0.2;
    }

    @Override
    public float maxUpStep() {
        return hasBlock() ? 0.0F : super.maxUpStep();
    }

    @Override
    public int getMaxHeadXRot() {
        return 0;
    }

    // ---- hits and pushes

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        lastHit = new Hit(source, damage, tickCount, false);
        try {
            return hasBlock() ? hurtWithBlock(level, source, damage) : super.hurtServer(level, source, damage);
        } finally {
            lastHit = new Hit(source, damage, tickCount, true);
        }
    }

    private boolean hurtWithBlock(ServerLevel level, DamageSource source, float damage) {
        updateBlock(level);
        if (source.is(DamageTypeTags.IS_FIRE) || source.getDirectEntity() instanceof AbstractArrow arrow && arrow.isOnFire()) {
            prime(false);
        } else if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            prime(true);
        }
        if (!source.is(SulfurCubes.BLOCK_PROTECTS_FROM)) {
            return super.hurtServer(level, source, damage);
        }
        if (!source.is(DamageTypeTags.NO_KNOCKBACK)) {
            double x = 0.0;
            double z = 0.0;
            if (source.getDirectEntity() instanceof Projectile projectile) {
                var direction = projectile.calculateHorizontalHurtKnockbackDirection(this, source);
                x = -direction.leftDouble();
                z = -direction.rightDouble();
            } else if (source.getSourcePosition() != null) {
                x = source.getSourcePosition().x() - getX();
                z = source.getSourcePosition().z() - getZ();
            }
            knockback(0.4F, x, z);
        }
        return true;
    }

    @Override
    public void knockback(double power, double x, double z) {
        Hit hit = lastHit;
        if (!hasBlock() || hit == null || hit.tick != tickCount || hit.source.getEntity() == null) {
            super.knockback(power, x, z);
            return;
        }
        // After the hit come sweep attacks, which count like another hit, and extra knockback from sprinting and enchantments.
        boolean extra = hit.finished && (power != 0.4F || hit.source.is(DamageTypes.SPEAR));
        hitLikeABall(hit.source.getEntity(), Mth.sqrt(hit.damage) * (extra ? (float) power * 0.25F : 1.0F), x, z);
    }

    /** It matters where the attacker aims: off to a side turns it, low lifts it, and hitting it from above or below tilts that. */
    private void hitLikeABall(Entity attacker, float strength, double x, double z) {
        SulfurCubeArchetype.Knockback base = archetypes.isEmpty() ? SulfurCubeArchetype.Knockback.DEFAULT : archetypes.getLast().knockback();
        Vec3 eyes = attacker.getEyePosition();
        Vec3 aim = attacker.getLookAngle().normalize();
        Vec3 center = getBoundingBox().getCenter();
        Vec3 toCenter = center.subtract(eyes).normalize();
        double side = Math.atan2(aim.x * toCenter.z - aim.z * toCenter.x, aim.x * toCenter.x + aim.z * toCenter.z);
        Vec2 direction = rotate((float) x, (float) z, side * 1.6F);

        double top = center.add(0.0, getBbHeight() / 2.0, 0.0).subtract(eyes).normalize().y;
        double bottom = center.add(0.0, -getBbHeight() / 2.0, 0.0).subtract(eyes).normalize().y;
        float lift = 0.5F * (float) Mth.clampedMap(aim.y, top, bottom, -1.0, 1.0);

        Vec3 between = position().subtract(attacker.position());
        double slope = Math.atan2(-between.y, between.horizontalDistance());
        Vec2 powers = rotate(base.horizontal() * (1.0F - lift), base.vertical() * (1.0F + lift), -slope * 0.8F);
        float excess = Math.max(base.horizontal() > 0.0F ? Math.abs(powers.x) / base.horizontal() : 0.0F,
            base.vertical() > 0.0F ? Math.abs(powers.y) / base.vertical() : 0.0F);
        strength *= (1.0F - (float) getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)) / Math.max(1.0F, excess);

        float away = Mth.clamp(powers.x * strength * 0.4F, -128.0F, 128.0F);
        float up = Mth.clamp(powers.y * strength, -128.0F, 128.0F);
        Vec3 push = new Vec3(direction.x, 0.0, direction.y).normalize().scale(-away);
        addDeltaMovement(new Vec3(push.x, up * 1.2, push.z));
        needsSync = true;
        sounds().hit().ifPresent(sound -> playSound(sound.value()));
    }

    private static Vec2 rotate(float x, float y, double angle) {
        float cos = Mth.cos(angle);
        float sin = Mth.sin(angle);
        return new Vec2(x * cos - y * sin, y * cos + x * sin);
    }

    private SulfurCubeArchetype.Sounds sounds() {
        return archetypes.isEmpty() ? DEFAULT_SOUNDS : archetypes.getLast().sounds();
    }

    @Override
    protected void doPush(Entity entity) {
        super.doPush(entity);
        hurtOnContact(entity);
    }

    @Override
    public void playerTouch(Player player) {
        super.playerTouch(player);
        Entity pusher = player.isPassenger() ? player.getRootVehicle() : player;
        Vec3 away = position().subtract(pusher.position());
        if (!hasBlock() || away.horizontalDistance() >= PUSH_RANGE || pusher.getY() > getY() + getBbHeight() || pusher.getY() + pusher.getBbHeight() <= getY()) {
            return;
        }
        double power = Math.max(0.0, 1.0 - getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        double speed = Mth.clamp(player.getKnownSpeed().length() * 2.0 * (player.isPassenger() ? 0.16F : 0.3F), 0.0, 0.5);
        Vec3 push = away.horizontal().normalize().add(0.0, onGround() ? 0.3F : 0.0, 0.0).scale(power * speed);
        SulfurCubeArchetype.Sounds sounds = sounds();
        if (sounds.push().isPresent() && pushSoundTimer <= 0 && push.lengthSqr() > sounds.pushThreshold() * sounds.pushThreshold()) {
            pushSoundTimer = (int) (sounds.pushCooldown() * 20.0F);
            playSound(sounds.push().get().value());
        }
        addDeltaMovement(push);
        needsSync = true;
        hurtOnContact(player);
    }

    private void hurtOnContact(Entity entity) {
        if (level() instanceof ServerLevel level) {
            archetypes.stream().flatMap(archetype -> archetype.contactDamage().stream()).forEach(damage -> entity.hurtServer(level,
                new DamageSource(damage.type(), damage.attributeToSource() || entity instanceof Player ? this : null), damage.amount().sample(random)));
        }
    }

    @Override
    public boolean canBreatheUnderwater() {
        return hasBlock() || super.canBreatheUnderwater();
    }

    @Override
    public boolean canFreeze() {
        return !hasBlock() && super.canFreeze();
    }

    // ---- sounds

    void playJumpSound() {
        playSound(isSmall() ? SulfurCubes.SMALL_JUMP.get() : SulfurCubes.JUMP.get(), getSoundVolume(),
            ((random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F) * (isSmall() ? 1.4F : 0.8F));
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.NEUTRAL;
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F * getSize();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return isSmall() ? SulfurCubes.SMALL_HURT.get() : SulfurCubes.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return isSmall() ? SulfurCubes.SMALL_DEATH.get() : SulfurCubes.DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (!hasBlock()) {
            super.playStepSound(pos, state);
        }
    }
}
