package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.world.level.block.BedBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Beds return more of the speed someone lands with. */
@Mixin(BedBlock.class)
abstract class BedBlockMixin {
    @ModifyExpressionValue(method = "bounceUp", at = @At(value = "CONSTANT", args = "doubleValue=0.6600000262260437"))
    private double toomanybackports$bouncesHigher(double bounce) {
        return Feature.BOUNCIER_BEDS.isEnabled() ? 0.75 : bounce;
    }
}
