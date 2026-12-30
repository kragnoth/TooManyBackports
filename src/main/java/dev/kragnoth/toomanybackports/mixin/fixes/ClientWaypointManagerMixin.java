package dev.kragnoth.toomanybackports.mixin.fixes;

import com.mojang.datafixers.util.Either;
import dev.kragnoth.toomanybackports.Feature;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.waypoints.ClientWaypointManager;
import net.minecraft.world.waypoints.TrackedWaypoint;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server can move a waypoint this client never heard of. That disconnected the player. */
@Mixin(ClientWaypointManager.class)
abstract class ClientWaypointManagerMixin {
    @Shadow
    @Final
    private Map<Either<UUID, String>, TrackedWaypoint> waypoints;

    @Inject(method = "updateWaypoint", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$skipUnknown(TrackedWaypoint waypoint, CallbackInfo info) {
        if (!waypoints.containsKey(waypoint.id()) && Feature.WAYPOINT_UPDATES.isEnabled()) {
            info.cancel();
        }
    }
}
