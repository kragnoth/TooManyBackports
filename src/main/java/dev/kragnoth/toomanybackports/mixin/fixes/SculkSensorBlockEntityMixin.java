package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.IdleTicker;
import dev.kragnoth.toomanybackports.SculkWork;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Idle while it hears nothing. */
@Mixin(SculkSensorBlockEntity.class)
abstract class SculkSensorBlockEntityMixin implements IdleTicker {
    @Override
    public boolean toomanybackports$isIdle() {
        SculkSensorBlockEntity self = (SculkSensorBlockEntity) (Object) this;
        return SculkWork.isVanillaQuiet(self, self.getVibrationData());
    }
}
