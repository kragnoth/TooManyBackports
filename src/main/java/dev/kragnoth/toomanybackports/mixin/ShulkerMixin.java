package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Shulkers don't teleport onto bedrock. For Endermen see VanillaTweaks. */
@Mixin(Shulker.class)
abstract class ShulkerMixin {
    @WrapOperation(method = "teleportSomewhere",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Shulker;findAttachableSurface(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Direction;"))
    private @Nullable Direction toomanybackports$notOntoBedrock(Shulker shulker, BlockPos target, Operation<Direction> find) {
        Direction side = find.call(shulker, target);
        boolean bedrock = side != null && Feature.NO_BEDROCK_TELEPORTS.isEnabled() && shulker.level().getBlockState(target.relative(side)).is(Blocks.BEDROCK);
        return bedrock ? null : side;
    }
}
