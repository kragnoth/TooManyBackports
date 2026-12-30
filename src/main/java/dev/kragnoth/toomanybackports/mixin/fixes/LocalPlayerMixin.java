package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While riding, the view followed the player's head, which turns 20 times a second. Now it follows the mouse, as on foot. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @ModifyReturnValue(method = "getViewYRot", at = @At("RETURN"))
    private float toomanybackports$followMouse(float turn, float partialTick) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        return self.isPassenger() && Feature.RIDING_CAMERA.isEnabled() ? self.getYRot(partialTick) : turn;
    }
}
