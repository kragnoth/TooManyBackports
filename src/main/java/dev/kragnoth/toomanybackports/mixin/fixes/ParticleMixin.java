package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kragnoth.toomanybackports.client.ParticleWork;
import java.util.List;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Two savings that change nothing to see, from the particle level IDENTICAL on. A particle in open air doesn't ask what it
 * collides with, and it asks for the light where it is once a tick instead of once a frame.
 */
@Mixin(Particle.class)
abstract class ParticleMixin {
    @Shadow
    protected double x;
    @Shadow
    protected double y;
    @Shadow
    protected double z;
    @Unique
    private int toomanybackports$lightAt = Integer.MIN_VALUE;
    @Unique
    private long toomanybackports$lightPlace;
    @Unique
    private int toomanybackports$light;

    @WrapOperation(method = "move", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;collideBoundingBox(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/level/Level;Ljava/util/List;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 toomanybackports$skipOpenAir(Entity source, Vec3 movement, AABB box, Level level, List<VoxelShape> others, Operation<Vec3> collide) {
        if (ParticleWork.nothingToHit(level, box, movement.x, movement.y, movement.z)) {
            return movement;
        }
        return collide.call(source, movement, box, level, others);
    }

    @Inject(method = "getLightCoords", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$sameLightThisTick(float partialTick, CallbackInfoReturnable<Integer> info) {
        if (toomanybackports$lightAt == ParticleWork.clock() && toomanybackports$lightPlace == toomanybackports$place() && ParticleWork.level().savesWork()) {
            info.setReturnValue(toomanybackports$light);
        }
    }

    @Inject(method = "getLightCoords", at = @At("RETURN"))
    private void toomanybackports$rememberLight(float partialTick, CallbackInfoReturnable<Integer> info) {
        toomanybackports$lightAt = ParticleWork.clock();
        toomanybackports$lightPlace = toomanybackports$place();
        toomanybackports$light = info.getReturnValueI();
    }

    @Unique
    private long toomanybackports$place() {
        return BlockPos.asLong(Mth.floor(x), Mth.floor(y), Mth.floor(z));
    }
}
