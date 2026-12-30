package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.IdleTicker;
import net.minecraft.world.level.block.entity.SculkCatalystBlockEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Idle while it spreads nothing. */
@Mixin(SculkCatalystBlockEntity.class)
abstract class SculkCatalystBlockEntityMixin implements IdleTicker {
    @Override
    public boolean toomanybackports$isIdle() {
        SculkCatalystBlockEntity self = (SculkCatalystBlockEntity) (Object) this;
        return self.getClass() == SculkCatalystBlockEntity.class && self.getListener().getSculkSpreader().getCursors().isEmpty();
    }
}
