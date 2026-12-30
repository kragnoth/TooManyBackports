package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.JukeboxPlaylist;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets empty jukeboxes tick, so they can take a disc from the chest above. */
@Mixin(JukeboxBlock.class)
abstract class JukeboxBlockMixin {
    @Inject(method = "getTicker", at = @At("RETURN"), cancellable = true)
    private void toomanybackports$tickWhenEmpty(Level level, BlockState state, BlockEntityType<?> type,
        CallbackInfoReturnable<BlockEntityTicker<?>> info) {
        if (info.getReturnValue() == null && type == BlockEntityType.JUKEBOX && !level.isClientSide()) {
            BlockEntityTicker<JukeboxBlockEntity> ticker = JukeboxPlaylist::tick;
            info.setReturnValue(ticker);
        }
    }
}
