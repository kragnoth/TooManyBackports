package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fireballs that hit nothing flew up as long as their chunk stayed loaded. Wind charges already end up there by themselves. */
@Mixin(AbstractHurtingProjectile.class)
abstract class AbstractHurtingProjectileMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$endAboveTheWorld(CallbackInfo info) {
        AbstractHurtingProjectile self = (AbstractHurtingProjectile) (Object) this;
        if (!self.level().isClientSide() && self.getBlockY() > self.level().getMaxY() + 30 && !(self instanceof AbstractWindCharge)
            && Feature.LOST_FIREBALLS.isEnabled()) {
            self.discard();
            info.cancel();
        }
    }
}
