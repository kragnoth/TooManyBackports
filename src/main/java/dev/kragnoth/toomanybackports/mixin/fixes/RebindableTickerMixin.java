package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.IdleTicker;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Asks what it holds whether that is idle. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$RebindableTickingBlockEntityWrapper")
abstract class RebindableTickerMixin implements IdleTicker {
    @Shadow
    private TickingBlockEntity ticker;

    @Override
    public boolean toomanybackports$isIdle() {
        return ticker instanceof IdleTicker idle && idle.toomanybackports$isIdle();
    }
}
