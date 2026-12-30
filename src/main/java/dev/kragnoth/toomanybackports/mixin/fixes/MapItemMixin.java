package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kragnoth.toomanybackports.MapPainter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MapItem.class)
abstract class MapItemMixin {
    @Inject(method = "renderBiomePreviewMap", at = @At("HEAD"), cancellable = true)
    private static void toomanybackports$paintLater(ServerLevel level, ItemStack map, CallbackInfo ci) {
        if (MapPainter.paintLater(level, map)) {
            ci.cancel();
        }
    }

    @WrapOperation(method = "renderBiomePreviewMap",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
    private static Holder<Biome> toomanybackports$useFound(ServerLevel level, BlockPos pos, Operation<Holder<Biome>> original) {
        Holder<Biome> found = MapPainter.found(level, pos);
        return found == null ? original.call(level, pos) : found;
    }

    @WrapOperation(method = "renderBiomePreviewMap",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;setColor(IIB)V"))
    private static void toomanybackports$keepExplored(MapItemSavedData data, int x, int z, byte color, Operation<Void> original) {
        if (!MapPainter.keeps(data, x, z)) {
            original.call(data, x, z, color);
        }
    }
}
