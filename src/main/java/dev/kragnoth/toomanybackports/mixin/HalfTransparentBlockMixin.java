package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.IceContent;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ice and frosted ice hide the faces between them and other see-through ice. */
@Mixin(HalfTransparentBlock.class)
abstract class HalfTransparentBlockMixin {
    @ModifyReturnValue(method = "skipRendering", at = @At("RETURN"))
    private boolean toomanybackports$iceHidesIce(boolean skips, BlockState state, BlockState neighbor, Direction direction) {
        return skips || (Object) this instanceof IceBlock && neighbor.is(IceContent.FACE_OCCLUDING_ICE_BLOCKS) && Feature.ICE_INNER_FACES.isEnabled();
    }
}
