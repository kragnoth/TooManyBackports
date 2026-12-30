package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Development only: closes the client once resources are loaded and the title screen shows. */
final class ClientCheck {
    private ClientCheck() {
    }

    static void start() {
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> {
            if (event.getScreen() instanceof TitleScreen) {
                ClientFixCheck.run();
                LogUtils.getLogger().info("SELFCHECK client reached the title screen");
                Minecraft.getInstance().stop();
            }
        });
    }
}
