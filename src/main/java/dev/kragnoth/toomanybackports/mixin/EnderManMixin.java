package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An Enderman that rides something can't teleport away from projectiles. */
@Mixin(EnderMan.class)
abstract class EnderManMixin {
    /** Then the damage is handled like any other. */
    @ModifyExpressionValue(method = "hurtServer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/damagesource/DamageSource;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean toomanybackports$cantDodge(boolean projectile) {
        return projectile && !(((Entity) (Object) this).isPassenger() && Feature.RIDING_ENDERMEN.isEnabled());
    }
}
