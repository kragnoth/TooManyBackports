package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.worldgen.BiomeColumn;
import java.util.Optional;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.structures.EndCityStructure;
import net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link BiomeColumn}. Both start seven blocks into the chunk. */
@Mixin({WoodlandMansionStructure.class, EndCityStructure.class})
abstract class MansionAndEndCityMixin {
    @Inject(method = "findGenerationPoint", at = @At("HEAD"), cancellable = true)
    private void toomanybackports$checkBiomesFirst(Structure.GenerationContext context, CallbackInfoReturnable<Optional<Structure.GenerationStub>> result) {
        if (BiomeColumn.rulesOut(context, context.chunkPos().getBlockX(7), context.chunkPos().getBlockZ(7))) {
            result.setReturnValue(Optional.empty());
        }
    }
}
