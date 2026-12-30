package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kragnoth.toomanybackports.VanillaTweaks;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Lets monsters spawn on Peaceful where hoglins may. NaturalSpawnerMixin keeps the others out. */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @ModifyExpressionValue(method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V",
        at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ServerChunkCache;spawnEnemies:Z", opcode = Opcodes.GETFIELD, ordinal = 0))
    private boolean toomanybackports$spawnsPeacefulHoglins(boolean spawnEnemies) {
        return spawnEnemies || VanillaTweaks.onlyHoglinsSpawn(level);
    }
}
