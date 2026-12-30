package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Goes with LocalPlayerMixin: a boat that turns its passenger along did so in one step each tick, not smoothly. */
@Mixin(AbstractBoat.class)
abstract class AbstractBoatMixin {
    @WrapOperation(method = "positionRider", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;clampRotation(Lnet/minecraft/world/entity/Entity;)V"))
    private void toomanybackports$turnSmoothly(AbstractBoat boat, Entity passenger, Operation<Void> original) {
        float before = passenger.yRotO;
        original.call(boat, passenger);
        if (passenger instanceof LocalPlayer && Feature.RIDING_CAMERA.isEnabled()) {
            passenger.yRotO = before;
        }
    }
}
