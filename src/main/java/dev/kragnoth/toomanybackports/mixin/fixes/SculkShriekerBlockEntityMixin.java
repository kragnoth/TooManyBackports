package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.IdleTicker;
import dev.kragnoth.toomanybackports.SculkWork;
import net.minecraft.world.level.block.entity.SculkShriekerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Idle while it hears nothing. */
@Mixin(SculkShriekerBlockEntity.class)
abstract class SculkShriekerBlockEntityMixin implements IdleTicker {
    @Override
    public boolean toomanybackports$isIdle() {
        SculkShriekerBlockEntity self = (SculkShriekerBlockEntity) (Object) this;
        return SculkWork.isVanillaQuiet(self, self.getVibrationData());
    }
}
