package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The same as AbstractWidgetMixin for the handle of a slider. */
@Mixin(AbstractSliderButton.class)
abstract class AbstractSliderButtonMixin {
    @ModifyExpressionValue(method = "getHandleSprite", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
        target = "Lnet/minecraft/client/gui/components/AbstractSliderButton;canChangeValue:Z"))
    private boolean toomanybackports$mouseOnlyHovers(boolean lit) {
        return lit && !(Minecraft.getInstance().getLastInputType().isMouse() && Feature.BUTTON_HIGHLIGHT.isEnabled());
    }
}
