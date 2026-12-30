package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A pet whose owner went to another dimension teleported to the same coordinates in its own. */
@Mixin(TamableAnimal.class)
abstract class TamableAnimalMixin {
    @ModifyReturnValue(method = "shouldTryTeleportToOwner", at = @At("RETURN"))
    private boolean toomanybackports$sameDimension(boolean teleports) {
        TamableAnimal self = (TamableAnimal) (Object) this;
        if (!teleports || !Feature.PETS_AND_PORTALS.isEnabled()) {
            return teleports;
        }
        LivingEntity owner = self.getOwner();
        return owner != null && owner.level() == self.level();
    }
}
