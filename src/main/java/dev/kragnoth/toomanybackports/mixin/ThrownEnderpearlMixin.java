package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whoever an ender pearl teleports arrives standing still. */
@Mixin(ThrownEnderpearl.class)
abstract class ThrownEnderpearlMixin {
    @ModifyExpressionValue(method = "onHit", require = 2, at = {
        @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"),
        @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;")})
    private Vec3 toomanybackports$stopsMoving(Vec3 movement) {
        return Feature.ENDER_PEARL_MOMENTUM.isEnabled() ? Vec3.ZERO : movement;
    }
}
