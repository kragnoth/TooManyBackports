package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.entity.Cushion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** "Press Shift to get up" on cushions, instead of "to dismount". */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @ModifyArg(method = "handleSetEntityPassengersPacket", index = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"))
    private String toomanybackports$sitMessage(String key) {
        var player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof Cushion ? "mount.sit" : key;
    }
}
