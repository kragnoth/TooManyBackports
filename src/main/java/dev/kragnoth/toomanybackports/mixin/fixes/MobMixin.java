package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Shears took the item a villager only holds up to show what it sells. */
@Mixin(Mob.class)
abstract class MobMixin {
    @ModifyReturnValue(method = "canShearEquipment", at = @At("RETURN"))
    private boolean toomanybackports$notFromVillagers(boolean can) {
        return can && !((Object) this instanceof AbstractVillager && Feature.VILLAGER_SHEARING.isEnabled());
    }
}
