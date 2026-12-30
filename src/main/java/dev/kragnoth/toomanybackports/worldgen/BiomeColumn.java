package dev.kragnoth.toomanybackports.worldgen;

import dev.kragnoth.toomanybackports.Feature;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * Tells early that a structure can't start somewhere. The game works out the height of the terrain first, which is slow,
 * and only then looks whether the biome at that height is one the structure likes. If no height has such a biome,
 * the answer is known without the terrain.
 */
public final class BiomeColumn {
    private BiomeColumn() {
    }

    /** For structures that start on the terrain. One below the world is where they'd start if there were no blocks at all. */
    public static boolean rulesOut(Structure.GenerationContext context, int x, int z) {
        return rulesOut(context, x, z, context.heightAccessor().getMinY() - 1, context.heightAccessor().getMaxY() + 1);
    }

    public static boolean rulesOut(Structure.GenerationContext context, int x, int z, int lowest, int highest) {
        if (!Feature.FASTER_STRUCTURE_SEARCH.isEnabled()) {
            return false;
        }
        // Where the game asks for the final position's biome too.
        BiomeSource biomes = context.chunkGenerator().getBiomeSource();
        Climate.Sampler sampler = context.randomState().sampler();
        int quartX = QuartPos.fromBlock(x);
        int quartZ = QuartPos.fromBlock(z);
        for (int quartY = QuartPos.fromBlock(lowest); quartY <= QuartPos.fromBlock(highest); quartY++) {
            if (context.validBiome().test(biomes.getNoiseBiome(quartX, quartY, quartZ, sampler))) {
                return false;
            }
        }
        return true;
    }

    /** A biome around the position that isn't in the tag, or nothing. Looks at the same places as {@link BiomeSource#getBiomesWithin}. */
    public static Set<Holder<Biome>> firstOutside(TagKey<Biome> tag, BiomeSource biomes, int x, int y, int z, int radius, Climate.Sampler sampler) {
        int minX = QuartPos.fromBlock(x - radius);
        int minY = QuartPos.fromBlock(y - radius);
        int minZ = QuartPos.fromBlock(z - radius);
        int maxX = QuartPos.fromBlock(x + radius);
        int maxY = QuartPos.fromBlock(y + radius);
        int maxZ = QuartPos.fromBlock(z + radius);
        // Most places on land are ruled out by the middle.
        Holder<Biome> middle = biomes.getNoiseBiome((minX + maxX) >> 1, (minY + maxY) >> 1, (minZ + maxZ) >> 1, sampler);
        if (!middle.is(tag)) {
            return Set.of(middle);
        }
        for (int quartZ = minZ; quartZ <= maxZ; quartZ++) {
            for (int quartX = minX; quartX <= maxX; quartX++) {
                for (int quartY = minY; quartY <= maxY; quartY++) {
                    Holder<Biome> biome = biomes.getNoiseBiome(quartX, quartY, quartZ, sampler);
                    if (!biome.is(tag)) {
                        return Set.of(biome);
                    }
                }
            }
        }
        return Set.of();
    }
}
