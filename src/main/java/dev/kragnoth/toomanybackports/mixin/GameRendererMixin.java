package dev.kragnoth.toomanybackports.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import dev.kragnoth.toomanybackports.client.PostEffectRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs our post effects after the world is drawn, before the game's own one for spectating a creeper and so on. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow
    @Final
    private CrossFrameResourcePool resourcePool;

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V", shift = At.Shift.AFTER))
    private void toomanybackports$postEffects(CallbackInfo info) {
        PostEffectRenderer.render(resourcePool);
    }
}
