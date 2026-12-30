package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.kragnoth.toomanybackports.SculkWork;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.vibrations.VibrationInfo;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Before following a vibration through the blocks to see whether wool is in the way, looks whether it could still win. A listener
 * keeps one vibration a tick, the closest, and of equally close ones that with the highest frequency.
 */
@Mixin(VibrationSystem.Listener.class)
abstract class VibrationListenerMixin {
    @Shadow
    @Final
    private VibrationSystem system;

    @WrapOperation(method = "handleGameEvent", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/gameevent/vibrations/VibrationSystem$Listener;isOccluded(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Z"))
    private boolean toomanybackports$loserNeedsNoPath(Level level, Vec3 from, Vec3 to, Operation<Boolean> isOccluded, @Local(argsOnly = true) Holder<GameEvent> event) {
        var best = ((VibrationSelectorAccess) system.getVibrationData().getSelectionStrategy()).toomanybackports$best();
        if (best.isPresent() && SculkWork.isOn() && toomanybackports$loses(best.get(), level.getGameTime(), (float) from.distanceTo(to), event)) {
            return true;
        }
        return isOccluded.call(level, from, to);
    }

    @Unique
    private static boolean toomanybackports$loses(Pair<VibrationInfo, Long> best, long now, float distance, Holder<GameEvent> event) {
        if (best.getRight() != now) {
            return true;
        }
        float closest = best.getLeft().distance();
        return distance > closest || distance == closest
            && VibrationSystem.getGameEventFrequency(event) <= VibrationSystem.getGameEventFrequency(best.getLeft().gameEvent());
    }
}
