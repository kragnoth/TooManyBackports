package dev.kragnoth.toomanybackports.client;

import java.net.InetSocketAddress;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Undoes "Open to LAN": stops listening, sends guests away, and puts back the owner's permissions. */
final class Unpublisher {
    private Unpublisher() {
    }

    static boolean unpublish(MinecraftServer server) {
        if (!(server instanceof IntegratedServer integrated) || !integrated.isPublished()) {
            return false;
        }
        var channels = integrated.getConnection().channels;
        synchronized (channels) {
            // The owner's own connection is in here too, but not over the network.
            channels.removeIf(channel -> {
                boolean network = channel.channel().localAddress() instanceof InetSocketAddress;
                if (network) {
                    channel.channel().close().syncUninterruptibly();
                }
                return network;
            });
        }
        for (ServerPlayer player : List.copyOf(integrated.getPlayerList().getPlayers())) {
            if (!integrated.isSingleplayerOwner(player.nameAndId())) {
                player.connection.disconnect(Component.translatable("multiplayer.disconnect.server_shutdown"));
            }
        }
        if (integrated.lanPinger != null) {
            integrated.lanPinger.interrupt();
            integrated.lanPinger = null;
        }
        integrated.publishedPort = -1;
        integrated.publishedGameType = null;
        integrated.getPlayerList().setAllowCommandsForAllPlayers(false);
        for (ServerPlayer player : integrated.getPlayerList().getPlayers()) {
            integrated.getPlayerList().sendPlayerPermissionLevel(player);
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(() -> {
                if (minecraft.player != null) {
                    minecraft.player.setPermissions(integrated.getProfilePermissions(minecraft.player.nameAndId()));
                }
            });
        }
        return true;
    }
}
