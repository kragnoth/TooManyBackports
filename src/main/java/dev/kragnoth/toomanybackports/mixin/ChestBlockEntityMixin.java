package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.JukeboxPlaylist;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Opens a playlist chest with the menu that shows which disc is next. */
@Mixin(ChestBlockEntity.class)
abstract class ChestBlockEntityMixin {
    @Inject(method = "createMenu", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$playlistMenu(int id, Inventory inventory, CallbackInfoReturnable<AbstractContainerMenu> info) {
        ChestBlockEntity chest = (ChestBlockEntity) (Object) this;
        if (chest.getLevel().getBlockEntity(chest.getBlockPos().below()) instanceof JukeboxBlockEntity jukebox
            && JukeboxPlaylist.hasPlaylist(chest.getLevel(), jukebox.getBlockPos())) {
            info.setReturnValue(new JukeboxPlaylist.Menu(id, inventory, chest, jukebox));
        }
    }
}
