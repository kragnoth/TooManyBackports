package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Packed ice is no longer among the blocks snow can't lie on. */
@Mixin(SnowLayerBlock.class)
abstract class SnowLayerBlockMixin {
    @ModifyExpressionValue(method = "canSurvive",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/tags/TagKey;)Z", ordinal = 0))
    private boolean toomanybackports$liesOnPackedIce(boolean cannotSupport, @Local(ordinal = 1) BlockState below) {
        return cannotSupport && !(below.is(Blocks.PACKED_ICE) && Feature.SNOW_ON_PACKED_ICE.isEnabled());
    }
}
