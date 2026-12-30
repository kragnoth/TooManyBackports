package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kragnoth.toomanybackports.SulfurCubes;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A Sulfur Cube in front of a dispenser comes before what the item usually does. No event covers this. */
@Mixin(DispenserBlock.class)
abstract class DispenserBlockMixin {
    @ModifyExpressionValue(method = "dispenseFrom", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/DispenserBlock;getDispenseMethod(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/core/dispenser/DispenseItemBehavior;"))
    private DispenseItemBehavior toomanybackports$cubeFirst(DispenseItemBehavior usual) {
        return (source, stack) -> SulfurCubes.dispense(source, stack) ? stack : usual.dispense(source, stack);
    }
}
