package dev.kragnoth.toomanybackports.effect;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** Freezes as powder snow does. FreezingMixin keeps the cold from wearing off meanwhile. */
public class FreezingEffect extends MobEffect {
    public FreezingEffect(ParticleOptions particle) {
        super(MobEffectCategory.HARMFUL, 0x9EEEEE, particle);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int ticksLeft, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
        if (entity.canFreeze() && !entity.isOnFire()) {
            entity.setTicksFrozen(Math.min(entity.getTicksFrozen() + 1, entity.getTicksRequiredToFreeze()));
        }
        return true;
    }
}
