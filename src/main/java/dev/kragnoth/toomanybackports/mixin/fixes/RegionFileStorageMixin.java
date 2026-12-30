package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.Feature;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Looking for a chunk that was never saved made an empty file for its region. */
@Mixin(RegionFileStorage.class)
abstract class RegionFileStorageMixin {
    @Shadow
    @Final
    private Long2ObjectLinkedOpenHashMap<RegionFile> regionCache;
    @Shadow
    @Final
    private Path folder;

    @Inject(method = "read", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$readNothing(ChunkPos pos, CallbackInfoReturnable<CompoundTag> result) {
        if (toomanybackports$hasNoFile(pos)) {
            result.setReturnValue(null);
        }
    }

    @Inject(method = "scanChunk", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$scanNothing(ChunkPos pos, StreamTagVisitor scanner, CallbackInfo info) {
        if (toomanybackports$hasNoFile(pos)) {
            info.cancel();
        }
    }

    @Unique
    private boolean toomanybackports$hasNoFile(ChunkPos pos) {
        return !regionCache.containsKey(ChunkPos.pack(pos.getRegionX(), pos.getRegionZ())) && Feature.EMPTY_REGION_FILES.isEnabled()
            && Files.notExists(folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca"));
    }
}
