package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Mushrooms stand on anything solid in any light, but spread only where they always did. */
@Mixin(MushroomBlock.class)
abstract class MushroomBlockMixin {
    /** Not while the world generates, which would put mushrooms all over the surface. */
    @ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
    private boolean toomanybackports$standsAnywhere(boolean survives, BlockState state, LevelReader level, BlockPos pos) {
        return survives || level instanceof Level && Feature.MUSHROOMS_ANYWHERE.isEnabled() && Block.canSupportCenter(level, pos.below(), Direction.UP)
            && !level.getBlockState(pos.below()).canSustainPlant(level, pos.below(), Direction.UP, state).isFalse();
    }

    @WrapOperation(method = "randomTick", require = 2,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;canSurvive(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean toomanybackports$spreadsInTheDark(BlockState state, LevelReader level, BlockPos pos, Operation<Boolean> survives) {
        BlockState below = level.getBlockState(pos.below());
        return survives.call(state, level, pos) && (level.getRawBrightness(pos, 0) < 13 || below.is(BlockTags.OVERRIDES_MUSHROOM_LIGHT_REQUIREMENT)
            || below.canSustainPlant(level, pos.below(), Direction.UP, state).isTrue());
    }
}
