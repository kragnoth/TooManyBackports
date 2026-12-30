package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.entity.ZombieConversion;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Leather armor keeps skeletons from turning into strays, as it keeps zombies from turning into Frostbites. */
@Mixin(Skeleton.class)
abstract class SkeletonMixin {
    @ModifyExpressionValue(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/monster/skeleton/Skeleton;isInPowderSnow:Z", opcode = Opcodes.GETFIELD))
    private boolean toomanybackports$staysWarm(boolean inPowderSnow) {
        return inPowderSnow && !(Feature.FROSTBITE.isEnabled() && ZombieConversion.isDressedWarmly((Skeleton) (Object) this));
    }
}
