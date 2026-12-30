package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.world.entity.ItemBasedSteering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Boosts take 140 ticks plus a random number below this. */
@Mixin(ItemBasedSteering.class)
abstract class ItemBasedSteeringMixin {
    @ModifyArg(method = "boost", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextInt(I)I"))
    private int toomanybackports$boostsShorter(int range) {
        return Feature.SHORTER_STEERING_BOOSTS.isEnabled() ? 561 : range;
    }
}
