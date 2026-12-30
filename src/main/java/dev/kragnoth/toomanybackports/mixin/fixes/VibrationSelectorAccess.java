package dev.kragnoth.toomanybackports.mixin.fixes;

import java.util.Optional;
import net.minecraft.world.level.gameevent.vibrations.VibrationInfo;
import net.minecraft.world.level.gameevent.vibrations.VibrationSelector;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The best vibration heard so far, and when. */
@Mixin(VibrationSelector.class)
public interface VibrationSelectorAccess {
    @Accessor("currentVibrationData")
    Optional<Pair<VibrationInfo, Long>> toomanybackports$best();
}
