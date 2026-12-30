package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.IdleTicker;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Asks its block entity whether that is idle. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
abstract class BoundTickerMixin implements IdleTicker {
    @Shadow
    @Final
    private BlockEntity blockEntity;

    @Override
    public boolean toomanybackports$isIdle() {
        return blockEntity instanceof IdleTicker idle && idle.toomanybackports$isIdle();
    }
}
