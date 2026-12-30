package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.TooManyBackports;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * Small patches of coarse dirt across one chunk of Dappled Forest. 26.4 does this in the overworld's surface rules,
 * which other mods and data packs replace, so here it is a feature of the biome.
 */
public class CoarseDirtFeature extends Feature<NoneFeatureConfiguration> {
    private static final ResourceKey<NormalNoise.NoiseParameters> NOISE =
        ResourceKey.create(Registries.NOISE, Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, "small_patch"));
    private static final double THRESHOLD = 1.2;

    public CoarseDirtFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        NormalNoise noise = level.getLevel().getChunkSource().randomState().getOrCreateNoise(NOISE);
        BlockPos corner = context.origin();
        boolean placed = false;
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = corner.getX() + dx;
                int z = corner.getZ() + dz;
                if (noise.getValue(x, 0, z) < THRESHOLD) {
                    continue;
                }
                BlockPos ground = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
                if (level.getBlockState(ground).is(Blocks.GRASS_BLOCK) && level.getBiome(ground).is(DappledForest.BIOME)) {
                    level.setBlock(ground, Blocks.COARSE_DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                    placed = true;
                }
            }
        }
        return placed;
    }
}
