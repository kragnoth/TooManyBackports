package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The first tick after a start counted as many as the world is old, and chunks added them to the time players spent there. */
@Mixin(ServerChunkCache.class)
abstract class InhabitedTimeMixin {
    @ModifyArg(method = "tickChunks()V", index = 1,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache;tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V"))
    private long toomanybackports$oneTickIsOneTick(long passed) {
        return Feature.INHABITED_TIME.isEnabled() ? Math.min(passed, 1) : passed;
    }
}
