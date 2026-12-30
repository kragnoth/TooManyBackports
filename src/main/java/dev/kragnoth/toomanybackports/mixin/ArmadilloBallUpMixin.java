package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.armadillo.ArmadilloAi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Armadillos can't stay rolled up in water, but kept trying. */
@Mixin(ArmadilloAi.ArmadilloBallUp.class)
abstract class ArmadilloBallUpMixin {
    @ModifyReturnValue(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/armadillo/Armadillo;)Z",
        at = @At("RETURN"))
    private boolean toomanybackports$notInWater(boolean starts, ServerLevel level, Armadillo armadillo) {
        return starts && !(armadillo.isInLiquid() && Feature.ARMADILLOS_IN_WATER.isEnabled());
    }
}
