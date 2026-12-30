package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.kragnoth.toomanybackports.IdleTicker;
import dev.kragnoth.toomanybackports.SculkWork;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Passes over sculk whose tick would do nothing, before looking up its chunk and its block. It keeps its place in the order. */
@Mixin(Level.class)
abstract class LevelMixin {
    @WrapOperation(method = "tickBlockEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;shouldTickBlocksAt(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean toomanybackports$passOverIdleSculk(Level level, BlockPos pos, Operation<Boolean> shouldTick, @Local TickingBlockEntity ticker) {
        return !(ticker instanceof IdleTicker idle && idle.toomanybackports$isIdle() && SculkWork.isOn()) && shouldTick.call(level, pos);
    }
}
