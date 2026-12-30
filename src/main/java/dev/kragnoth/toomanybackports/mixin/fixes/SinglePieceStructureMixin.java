package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.worldgen.BiomeColumn;
import java.util.Optional;
import net.minecraft.world.level.levelgen.structure.SinglePieceStructure;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link BiomeColumn}. Desert and jungle pyramids look at four heights before they try the middle of the chunk. */
@Mixin(SinglePieceStructure.class)
abstract class SinglePieceStructureMixin {
    @Inject(method = "findGenerationPoint", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$checkBiomesFirst(Structure.GenerationContext context, CallbackInfoReturnable<Optional<Structure.GenerationStub>> result) {
        if (BiomeColumn.rulesOut(context, context.chunkPos().getMiddleBlockX(), context.chunkPos().getMiddleBlockZ())) {
            result.setReturnValue(Optional.empty());
        }
    }
}
