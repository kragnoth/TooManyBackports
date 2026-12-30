package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.client.ParticleWork;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** From the particle level BALANCED on, fewer decorative particles appear far from the camera and in a crowd. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "doAddParticle", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$fewerParticles(ParticleOptions particle, boolean overrideLimiter, boolean alwaysShow, double x, double y, double z,
            double xd, double yd, double zd, CallbackInfo info) {
        if (!overrideLimiter && !alwaysShow && ParticleWork.leaveOut(particle, x, y, z)) {
            info.cancel();
        }
    }
}
