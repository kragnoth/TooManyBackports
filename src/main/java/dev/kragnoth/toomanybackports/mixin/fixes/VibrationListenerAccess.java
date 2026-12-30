package dev.kragnoth.toomanybackports.mixin.fixes;

import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Tells what listens. */
@Mixin(VibrationSystem.Listener.class)
public interface VibrationListenerAccess {
    @Accessor("system")
    VibrationSystem toomanybackports$system();
}
