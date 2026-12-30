package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.VanillaTweaks;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Snowballs do no damage to players, so the game skips their knockback. */
@Mixin(Snowball.class)
abstract class SnowballMixin {
    @Inject(method = "onHitEntity", at = @At("TAIL"))
    private void toomanybackports$knocksBack(EntityHitResult hit, CallbackInfo info) {
        VanillaTweaks.knockBack((Snowball) (Object) this, hit.getEntity());
    }
}
