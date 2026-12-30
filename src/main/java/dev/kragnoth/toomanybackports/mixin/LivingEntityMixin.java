package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.block.StrawBedBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Straw beds are lower than beds, and the game puts every sleeper at bed height. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "setPosToBed", at = @At("TAIL"))
    private void toomanybackports$lieLower(BlockPos pos, CallbackInfo info) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().getBlockState(pos).getBlock() instanceof StrawBedBlock) {
            self.setPos(pos.getX() + 0.5, pos.getY() + StrawBedBlock.SLEEP_HEIGHT, pos.getZ() + 0.5);
        }
    }
}
