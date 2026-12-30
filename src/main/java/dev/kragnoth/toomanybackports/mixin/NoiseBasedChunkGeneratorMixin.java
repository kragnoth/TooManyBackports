package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.worldgen.IceCaves;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The bands of ice in the Ice Caves, a surface rule in 26.4. Data packs and other mods replace the surface rules, and a
 * feature would come too late: caves and ores have to cut through the ice.
 */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class NoiseBasedChunkGeneratorMixin {
    @Inject(method = "buildSurface(Lnet/minecraft/server/level/WorldGenRegion;Lnet/minecraft/world/level/StructureManager;"
        + "Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;)V", at = @At("TAIL"))
    private void toomanybackports$addIce(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk, CallbackInfo info) {
        IceCaves.addBands(region, random, chunk);
    }
}
