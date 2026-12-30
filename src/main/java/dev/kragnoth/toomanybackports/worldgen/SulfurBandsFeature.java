package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.SulfurContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.jspecify.annotations.Nullable;

/**
 * Turns the stone of the Sulfur Caves into bands of sulfur and cinnabar, one chunk at a time. 26.4 does this in the
 * overworld's surface rules, which other mods and data packs replace, so here it is the first feature of the biome.
 */
public class SulfurBandsFeature extends net.minecraft.world.level.levelgen.feature.Feature<NoneFeatureConfiguration> {
    private static final ResourceKey<NormalNoise.NoiseParameters> NOISE =
        ResourceKey.create(Registries.NOISE, SulfurContent.id("sulfur_cave_gradient"));

    public SulfurBandsFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        NormalNoise noise = level.getLevel().getChunkSource().randomState().getOrCreateNoise(NOISE);
        BlockState sulfur = Feature.SULFUR.isEnabled() ? ModBlocks.SULFUR.get().defaultBlockState() : null;
        BlockState cinnabar = Feature.CINNABAR.isEnabled() ? ModBlocks.CINNABAR.get().defaultBlockState() : null;
        BlockPos corner = context.origin();
        int minX = corner.getX() & ~15;
        int minZ = corner.getZ() & ~15;
        boolean placed = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x < minX + 16; x += 4) {
            for (int z = minZ; z < minZ + 16; z += 4) {
                for (int y = level.getMinY(); y <= level.getMaxY(); y += 4) {
                    int near = countNearby(level, x, y, z);
                    if (near == 0) {
                        continue;
                    }
                    for (int i = 0; i < 64; i++) {
                        pos.set(x + (i & 3), y + (i >> 4), z + (i >> 2 & 3));
                        BlockState old = level.getBlockState(pos);
                        boolean soil = old.is(Blocks.GRASS_BLOCK) || old.is(Blocks.DIRT);
                        if (!soil && !old.is(Blocks.STONE) && !old.is(Blocks.DEEPSLATE) || near < 27 && !level.getBiome(pos).is(SulfurContent.CAVES)) {
                            continue;
                        }
                        BlockState band = band(noise.getValue(pos.getX(), pos.getY(), pos.getZ()), sulfur, cinnabar);
                        if (band == null && soil) {
                            band = Blocks.STONE.defaultBlockState();
                        }
                        if (band != null) {
                            level.setBlock(pos, band, Block.UPDATE_CLIENTS);
                            placed = true;
                        }
                    }
                }
            }
        }
        return placed;
    }

    /** Biomes are stored for cells of 4x4x4 blocks and their borders blurred, so only the cells around can matter for a block. */
    private static int countNearby(WorldGenLevel level, int x, int y, int z) {
        int count = 0;
        for (int i = 0; i < 27; i++) {
            count += level.getNoiseBiome(QuartPos.fromBlock(x) + i % 3 - 1, QuartPos.fromBlock(y) + i / 3 % 3 - 1, QuartPos.fromBlock(z) + i / 9 - 1)
                .is(SulfurContent.CAVES) ? 1 : 0;
        }
        return count;
    }

    private static @Nullable BlockState band(double value, @Nullable BlockState sulfur, @Nullable BlockState cinnabar) {
        if (value >= 0.0 && value <= 0.4F) {
            return sulfur;
        }
        return value > 0.4F || value >= -0.4F && value <= -0.1F ? cinnabar : null;
    }
}
