package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.IceContent;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** The Freezing effect works like standing in powder snow, but hurts more. Undead don't freeze. */
@Mixin(LivingEntity.class)
abstract class FreezingMixin {
    @ModifyExpressionValue(method = "aiStep",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;isInPowderSnow:Z", opcode = Opcodes.GETFIELD))
    private boolean toomanybackports$staysFrozen(boolean inPowderSnow) {
        return inPowderSnow || IceContent.isFreezing((LivingEntity) (Object) this);
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "CONSTANT", args = "floatValue=1.0"),
        slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isFullyFrozen()Z"),
            to = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;pushEntities()V")))
    private float toomanybackports$freezesHarder(float damage) {
        return IceContent.isFreezing((LivingEntity) (Object) this) ? IceContent.FREEZING_DAMAGE : damage;
    }

    @ModifyReturnValue(method = "canFreeze", at = @At("RETURN"))
    private boolean toomanybackports$undeadDontFreeze(boolean canFreeze) {
        return canFreeze && !(((LivingEntity) (Object) this).is(EntityTypeTags.UNDEAD) && Feature.FROSTBITE.isEnabled());
    }
}
