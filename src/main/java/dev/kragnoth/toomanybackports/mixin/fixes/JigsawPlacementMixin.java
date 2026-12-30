package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.sugar.Local;
import dev.kragnoth.toomanybackports.worldgen.BiomeColumn;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link BiomeColumn}. Villages, outposts, trail ruins and most structures of data packs. */
@Mixin(JigsawPlacement.class)
abstract class JigsawPlacementMixin {
    @Inject(method = "addPieces(Lnet/minecraft/world/level/levelgen/structure/Structure$GenerationContext;Lnet/minecraft/core/Holder;Ljava/util/Optional;ILnet/minecraft/core/BlockPos;ZLjava/util/Optional;Lnet/minecraft/world/level/levelgen/structure/structures/JigsawStructure$MaxDistance;Lnet/minecraft/world/level/levelgen/structure/pools/alias/PoolAliasLookup;Lnet/minecraft/world/level/levelgen/structure/pools/DimensionPadding;Lnet/minecraft/world/level/levelgen/structure/templatesystem/LiquidSettings;)Ljava/util/Optional;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;getFirstFreeHeight(IILnet/minecraft/world/level/levelgen/Heightmap$Types;Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/world/level/levelgen/RandomState;)I"),
        cancellable = true)
    private static void toomanybackports$checkBiomesFirst(CallbackInfoReturnable<Optional<Structure.GenerationStub>> result,
        @Local(argsOnly = true) Structure.GenerationContext context, @Local(argsOnly = true) BlockPos start, @Local Vec3i anchor,
        @Local(ordinal = 1) int centerX, @Local(ordinal = 2) int centerZ) {
        // The structure can ask to start above or below the terrain.
        int offset = start.getY() + anchor.getY();
        if (BiomeColumn.rulesOut(context, centerX, centerZ, context.heightAccessor().getMinY() + offset, context.heightAccessor().getMaxY() + 1 + offset)) {
            result.setReturnValue(Optional.empty());
        }
    }
}
