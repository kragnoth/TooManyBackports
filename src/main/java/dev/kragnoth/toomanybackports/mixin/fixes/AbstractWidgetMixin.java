package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Buttons stayed lit after a click. They still do when chosen with the keyboard. */
@Mixin(AbstractWidget.class)
abstract class AbstractWidgetMixin {
    @Shadow
    public abstract boolean isHovered();

    @ModifyReturnValue(method = "isHoveredOrFocused", at = @At("RETURN"))
    private boolean toomanybackports$mouseOnlyHovers(boolean lit) {
        return lit && (isHovered() || !Minecraft.getInstance().getLastInputType().isMouse() || !Feature.BUTTON_HIGHLIGHT.isEnabled());
    }
}
