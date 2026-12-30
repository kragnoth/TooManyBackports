package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.Feature;
import java.util.Queue;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A full group threw out its oldest particle without telling the count of its kind, so kinds with a limit of their own
 * stopped appearing. Now a group that is three quarters full takes fewer and fewer new ones, and none when full.
 */
@Mixin(ParticleGroup.class)
abstract class ParticleGroupMixin {
    @Unique
    private static final int toomanybackports$FULL = 16384;
    @Unique
    private static final int toomanybackports$ROOM = toomanybackports$FULL / 4;
    @Unique
    private static final RandomSource toomanybackports$RANDOM = RandomSource.create();

    @Shadow
    @Final
    protected ParticleEngine engine;
    @Shadow
    @Final
    protected Queue<Particle> particles;

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$refuseWhenFull(Particle particle, CallbackInfo info) {
        int free = toomanybackports$FULL - particles.size();
        if (free >= toomanybackports$ROOM || !Feature.PARTICLE_LIMIT.isEnabled()) {
            return;
        }
        float share = (float) free / toomanybackports$ROOM;
        if (free <= 0 || toomanybackports$RANDOM.nextFloat() >= share * share) {
            // The engine counted it when it was queued.
            particle.getParticleLimit().ifPresent(limit -> ((ParticleEngineAccess) engine).toomanybackports$updateCount(limit, -1));
            info.cancel();
        }
    }
}
