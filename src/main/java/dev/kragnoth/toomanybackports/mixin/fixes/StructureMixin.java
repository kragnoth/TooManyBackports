package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.worldgen.BiomeColumn;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link BiomeColumn}. Igloos, shipwrecks, swamp huts and many modded structures start this way. */
@Mixin(Structure.class)
abstract class StructureMixin {
    @Inject(method = "onTopOfChunkCenter", at = @At("HEAD"), cancellable = true)
    private static void toomanybackports$checkBiomesFirst(Structure.GenerationContext context, Heightmap.Types heightmap,
        Consumer<StructurePiecesBuilder> generator, CallbackInfoReturnable<Optional<Structure.GenerationStub>> result) {
        if (BiomeColumn.rulesOut(context, context.chunkPos().getMiddleBlockX(), context.chunkPos().getMiddleBlockZ())) {
            result.setReturnValue(Optional.empty());
        }
    }
}
