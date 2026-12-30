package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kragnoth.toomanybackports.client.ParticleWork;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Particles the server asks for mean something, so the particle levels never leave them out. */
@Mixin(ClientPacketListener.class)
abstract class ParticlePacketMixin {
    @WrapOperation(method = "handleParticleEvent", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDDDD)V"))
    private void toomanybackports$keepServerParticles(ClientLevel level, ParticleOptions particle, boolean overrideLimiter, boolean alwaysShow,
            double x, double y, double z, double xd, double yd, double zd, Operation<Void> add) {
        ParticleWork.fromServer(true);
        try {
            add.call(level, particle, overrideLimiter, alwaysShow, x, y, z, xd, yd, zd);
        } finally {
            ParticleWork.fromServer(false);
        }
    }
}
