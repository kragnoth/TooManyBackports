package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.SculkWork;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.level.gameevent.EuclideanGameEventListenerRegistry;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.GameEventListenerRegistry;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Each step of each mob asked every listener in up to 27 parts of chunks how far away it is. Now a part remembers where its
 * listeners are and how far they hear, and is passed over when none can hear the step.
 */
@Mixin(EuclideanGameEventListenerRegistry.class)
abstract class ListenerRegistryMixin {
    @Shadow
    @Final
    private List<GameEventListener> listeners;
    @Shadow
    private boolean processing;
    @Unique
    private SculkWork.@Nullable Reach toomanybackports$reach;

    @Inject(method = {"register", "unregister"}, at = @At("HEAD"))
    private void toomanybackports$forget(GameEventListener listener, CallbackInfo info) {
        toomanybackports$reach = null;
    }

    @Inject(method = "visitInRangeListeners", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$passOverDeaf(Holder<GameEvent> event, Vec3 sound, GameEvent.Context context,
            GameEventListenerRegistry.ListenerVisitor action, CallbackInfoReturnable<Boolean> result) {
        // While it is being visited, listeners that come and go wait in lists of their own.
        if (processing || !SculkWork.isOn()) {
            return;
        }
        if (listeners.isEmpty()) {
            result.setReturnValue(false);
            return;
        }
        if (toomanybackports$reach == null) {
            toomanybackports$reach = SculkWork.Reach.of(listeners);
        }
        if (toomanybackports$reach.isTooFarFrom(sound)) {
            result.setReturnValue(false);
        }
    }
}
