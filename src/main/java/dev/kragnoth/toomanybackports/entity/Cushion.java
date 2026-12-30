package dev.kragnoth.toomanybackports.entity;

import dev.kragnoth.toomanybackports.SmallItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A seat that lies on top of a block and breaks when what it lies on goes away. */
public class Cushion extends BlockAttachedEntity {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(Cushion.class, EntityDataSerializers.INT);
    private static final int CHECK_INTERVAL = 100;
    private static final double THIN = 1.0 / 64.0;

    public Cushion(EntityType<? extends Cushion> type, Level level) {
        super(type, level);
    }

    public DyeColor getColor() {
        return DyeColor.byId(entityData.get(COLOR));
    }

    public void setColor(DyeColor color) {
        entityData.set(COLOR, color.getId());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOR, DyeColor.WHITE.getId());
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("color", DyeColor.CODEC, getColor());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        // Not super: it logs an error if block_pos is missing or far away, as it is in structures. The entity's own position is set by now.
        setColor(input.read("color", DyeColor.CODEC).orElse(DyeColor.WHITE));
    }

    @Override
    public <T> @Nullable T get(DataComponentType<? extends T> type) {
        return type == SmallItems.CUSHION_COLOR.get() ? castComponentValue(type, getColor()) : super.get(type);
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        applyImplicitComponentIfPresent(components, SmallItems.CUSHION_COLOR.get());
        super.applyImplicitComponents(components);
    }

    @Override
    protected <T> boolean applyImplicitComponent(DataComponentType<T> type, T value) {
        if (type == SmallItems.CUSHION_COLOR.get()) {
            setColor(castComponentValue(SmallItems.CUSHION_COLOR.get(), value));
            return true;
        }
        return super.applyImplicitComponent(type, value);
    }

    // ---- sitting

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        if (player.isSecondaryUseActive() || isVehicle()) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide() || !player.startRiding(this)) {
            return InteractionResult.CONSUME;
        }
        playSound(SmallItems.CUSHION_SIT.get());
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide() && !isRemoved()) {
            playSound(SmallItems.CUSHION_GET_UP.get());
        }
    }

    // ---- where it can lie

    /** Something to lie on, and not completely inside another block. */
    public static boolean canBePlacedAt(Level level, AABB box) {
        if (!canStayAt(level, box)) {
            return false;
        }
        AABB bottom = new AABB(box.minX, box.minY, box.minZ, box.maxX, box.minY + THIN, box.maxZ).deflate(1.0E-6);
        VoxelShape open = Shapes.create(bottom);
        for (VoxelShape block : level.getBlockCollisions(null, bottom)) {
            open = Shapes.join(open, block, BooleanOp.ONLY_FIRST);
        }
        return !open.isEmpty();
    }

    private static boolean canStayAt(Level level, AABB box) {
        return hasSupport(level, box) && !isSuffocated(level, box);
    }

    private static boolean hasSupport(Level level, AABB box) {
        AABB below = new AABB(box.minX, box.minY - THIN, box.minZ, box.maxX, box.minY, box.maxZ).deflate(1.0E-6, 0.0, 1.0E-6);
        // Fences and such are taller than their own block, so also look a bit further down.
        for (BlockPos pos : BlockPos.betweenClosed(below.expandTowards(0.0, -0.125, 0.0))) {
            VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
            if (!shape.isEmpty() && shape.bounds().move(pos).intersects(below)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSuffocated(Level level, AABB box) {
        for (BlockPos pos : BlockPos.betweenClosed(box.deflate(1.0E-6))) {
            if (!level.getBlockState(pos).isSuffocating(level, pos)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean survives() {
        return canStayAt(level(), getBoundingBox());
    }

    @Override
    public void setPos(double x, double y, double z) {
        setPosRaw(x, y, z); // unlike paintings, it isn't always in the middle of a block
        super.setPos(x, y, z);
    }

    @Override
    protected void recalculateBoundingBox() {
        setBoundingBox(makeBoundingBox());
    }

    // ---- breaking

    @Override
    public void tick() {
        super.tick();
        if (tickCount % CHECK_INTERVAL == 0 && level() instanceof ServerLevel level) {
            burnIfInFire(level);
        }
    }

    public void burnIfInFire(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(getBoundingBox().deflate(1.0E-6))) {
            if (isRemoved()) {
                return;
            }
            var state = level.getBlockState(pos);
            var fluid = state.getFluidState();
            if (fluid.is(FluidTags.LAVA) && pos.getY() + fluid.getHeight(level, pos) > getY()) {
                hurtServer(level, damageSources().lava(), 4.0F);
            } else if (state.is(BlockTags.FIRE)) {
                hurtServer(level, damageSources().inFire(), 1.0F);
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.getEntity() instanceof Player player && (!player.mayBuild() || !level.mayInteract(player, pos))) {
            return false;
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    public boolean hurtClient(DamageSource source) {
        return !(source.getEntity() instanceof Player player && !player.mayBuild()) && super.hurtClient(source);
    }

    @Override
    public void thunderHit(ServerLevel level, LightningBolt lightning) {
        if (!isRemoved()) {
            kill(level);
            dropItem(level, lightning);
        }
    }

    @Override
    public void dropItem(ServerLevel level, @Nullable Entity causedBy) {
        playSound(SmallItems.CUSHION_BREAK.get());
        var wool = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(getColor().getName() + "_wool")).defaultBlockState();
        double spread = getBbWidth() / 4.0F;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wool), getX(), getY(2.0 / 3.0), getZ(), 10, spread, getBbHeight() / 4.0F, spread,
            0.05);
        boolean creative = causedBy instanceof Player player && player.hasInfiniteMaterials();
        if (level.getGameRules().get(GameRules.ENTITY_DROPS) && !creative) {
            ItemStack stack = getPickResult();
            stack.set(DataComponents.CUSTOM_NAME, getCustomName());
            spawnAtLocation(level, stack);
        }
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(SmallItems.CUSHIONS.get(getColor()).get());
    }
}
