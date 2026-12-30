package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.client.ParticleWork;
import java.util.Map;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the particle levels when the particles are being ticked, and how many there are. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
    @Shadow
    @Final
    private Map<ParticleRenderType, ParticleGroup<?>> particles;

    @Inject(method = "tick", at = @At("HEAD"))
    private void toomanybackports$beforeParticles(CallbackInfo info) {
        ParticleWork.engineTicks(true, toomanybackports$count());
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void toomanybackports$afterParticles(CallbackInfo info) {
        ParticleWork.engineTicks(false, toomanybackports$count());
    }

    @Unique
    private int toomanybackports$count() {
        int count = 0;
        for (ParticleGroup<?> group : particles.values()) {
            count += group.size();
        }
        return count;
    }
}
