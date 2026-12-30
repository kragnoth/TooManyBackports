package dev.kragnoth.toomanybackports.mixin.fixes;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.worldgen.BiomeColumn;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Collects the biomes in 3375 places, only to give up if one of them isn't an ocean. This gives up at that one. Not in Minecraft. */
@Mixin(OceanMonumentStructure.class)
abstract class OceanMonumentStructureMixin {
    @WrapOperation(method = "findGenerationPoint", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/biome/BiomeSource;getBiomesWithin(IIIILnet/minecraft/world/level/biome/Climate$Sampler;)Ljava/util/Set;"))
    private Set<Holder<Biome>> toomanybackports$stopEarly(BiomeSource biomes, int x, int y, int z, int radius, Climate.Sampler sampler,
        Operation<Set<Holder<Biome>>> original) {
        // Other sources may collect them in their own way.
        return biomes.getClass() == MultiNoiseBiomeSource.class && Feature.FASTER_STRUCTURE_SEARCH.isEnabled()
            ? BiomeColumn.firstOutside(BiomeTags.REQUIRED_OCEAN_MONUMENT_SURROUNDING, biomes, x, y, z, radius, sampler)
            : original.call(biomes, x, y, z, radius, sampler);
    }
}
