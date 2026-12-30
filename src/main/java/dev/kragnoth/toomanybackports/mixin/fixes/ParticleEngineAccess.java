package dev.kragnoth.toomanybackports.mixin.fixes;

import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleLimit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets the group correct the engine's count of a limited kind of particle. */
@Mixin(ParticleEngine.class)
public interface ParticleEngineAccess {
    @Invoker("updateCount")
    void toomanybackports$updateCount(ParticleLimit limit, int change);
}
