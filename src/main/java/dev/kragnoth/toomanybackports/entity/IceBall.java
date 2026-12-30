package dev.kragnoth.toomanybackports.entity;

import dev.kragnoth.toomanybackports.IceContent;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** A snowball that hurts, more so the faster it flies. */
public class IceBall extends ThrowableItemProjectile {
    private static final float DAMAGE_PER_SPEED = 1.3F;

    public IceBall(EntityType<? extends IceBall> type, Level level) {
        super(type, level);
    }

    public IceBall(Level level, LivingEntity thrower, ItemStack stack) {
        super(IceContent.ICE_BALL.get(), thrower, level, stack);
    }

    public IceBall(Level level, double x, double y, double z, ItemStack stack) {
        super(IceContent.ICE_BALL.get(), x, y, z, level, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return IceContent.ICE_BALL_ITEM.get();
    }

    @Override
    public ItemStack getWeaponItem() {
        return getItem();
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level() instanceof ServerLevel level) {
            int damage = Mth.ceil(getDeltaMovement().length() * DAMAGE_PER_SPEED);
            var source = damageSources().thrown(this, getOwner());
            if (hit.getEntity().hurtServer(level, source, damage) && damage > 0 && hit.getEntity() instanceof LivingEntity target) {
                EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, source, getWeaponItem());
            }
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level().isClientSide()) {
            return;
        }
        level().broadcastEntityEvent(this, EntityEvent.DEATH);
        if (!isSilent()) {
            var at = hit.getLocation();
            level().playSound(null, at.x, at.y, at.z, IceContent.ICE_BALL_BREAK.get(), SoundSource.NEUTRAL, 0.5F, IceContent.throwPitch(random));
        }
        discard();
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EntityEvent.DEATH && !getItem().isEmpty()) {
            var shard = new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(getItem()));
            for (int i = 0; i < 8; i++) {
                level().addParticle(shard, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
            }
        }
    }
}
