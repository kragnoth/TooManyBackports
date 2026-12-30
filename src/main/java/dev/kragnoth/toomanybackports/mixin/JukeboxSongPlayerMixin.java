package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.JukeboxPlaylist;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Shows the notes above the playlist chest instead of inside it. */
@Mixin(JukeboxSongPlayer.class)
abstract class JukeboxSongPlayerMixin {
    @ModifyVariable(method = "spawnMusicParticles", at = @At("HEAD"), argsOnly = true)
    private static BlockPos toomanybackports$aboveChest(BlockPos pos, LevelAccessor level) {
        return JukeboxPlaylist.hasPlaylist(level, pos) ? pos.above() : pos;
    }
}
