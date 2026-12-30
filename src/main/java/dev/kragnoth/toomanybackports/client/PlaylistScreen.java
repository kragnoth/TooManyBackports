package dev.kragnoth.toomanybackports.client;

import dev.kragnoth.toomanybackports.JukeboxPlaylist;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/** The chest screen, with a line on the disc that plays next. */
final class PlaylistScreen extends ContainerScreen {
    PlaylistScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        if (hoveredSlot != null && hoveredSlot.index == ((JukeboxPlaylist.Menu) menu).nextSlot()) {
            lines.add(Component.translatable("record.playingNext"));
        }
        return lines;
    }
}
