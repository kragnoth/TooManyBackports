package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.MapPainter;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MapItemSavedData.class)
abstract class MapItemSavedDataMixin {
    /** A locked map is a copy, which needs the land on it. */
    @Inject(method = "locked", at = @At("HEAD"))
    private void toomanybackports$paintFirst(CallbackInfoReturnable<MapItemSavedData> cir) {
        MapPainter.finish((MapItemSavedData) (Object) this);
    }
}
