package dev.kragnoth.toomanybackports.worldgen;

import dev.kragnoth.toomanybackports.TooManyBackports;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Caves of packed ice and calcite below frozen oceans. The biome and most of its contents are data files. */
public final class IceCaves {
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, id("ice_caves"));
    static final TagKey<Block> CREVASSE_REPLACEABLES = TagKey.create(Registries.BLOCK, id("ice_crevasse_replaceables"));
    static final TagKey<Block> LARGE_ICICLE_REPLACEABLES = TagKey.create(Registries.BLOCK, id("large_icicle_replaceable"));

    private static final ResourceKey<NormalNoise.NoiseParameters> BANDS = ResourceKey.create(Registries.NOISE, id("ice_cave_gradient"));
    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
        DeferredRegister.create(Registries.FEATURE, TooManyBackports.MOD_ID);

    static {
        FEATURES.register("ore_veins", OreVeinsFeature::new);
        FEATURES.register("icicle_cluster", () -> new IcicleClusterFeature(NoneFeatureConfiguration.CODEC));
        FEATURES.register("large_icicle", () -> new LargeIcicleFeature(NoneFeatureConfiguration.CODEC));
        FEATURES.register("ice_crevasse", () -> new IceCrevasseFeature(NoneFeatureConfiguration.CODEC));
    }

    private IceCaves() {
    }

    public static void register(IEventBus modBus) {
        FEATURES.register(modBus);
    }

    /** Turns the stone of one chunk into layers of ice and calcite where the biome is ours. */
    public static void addBands(WorldGenRegion region, RandomState random, ChunkAccess chunk) {
        NormalNoise noise = null;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int left = chunk.getPos().getMinBlockX();
        int back = chunk.getPos().getMinBlockZ();
        for (int index = 0; index < chunk.getSectionsCount(); index++) {
            if (chunk.getSection(index).hasOnlyAir() || !isNear(region, chunk, index)) {
                continue;
            }
            if (noise == null) {
                noise = random.getOrCreateNoise(BANDS);
            }
            int bottom = chunk.getSectionYFromSectionIndex(index) << 4;
            for (int i = 0; i < 4096; i++) {
                pos.set(left + (i & 15), bottom + (i >> 8), back + (i >> 4 & 15));
                BlockState old = chunk.getBlockState(pos);
                if (!old.is(Blocks.STONE) && !old.is(Blocks.DEEPSLATE)) {
                    continue;
                }
                Block band = band(noise.getValue(pos.getX(), pos.getY(), pos.getZ()));
                if (band != null && region.getBiome(pos).is(BIOME)) {
                    chunk.setBlockState(pos, band.defaultBlockState());
                }
            }
        }
    }

    private static Block band(double value) {
        if (value < -0.6 || value > 0.7) {
            return null;
        }
        boolean ice = value >= -0.5 && value <= 0.2 || value > 0.3 && value <= 0.5;
        return ice ? Blocks.PACKED_ICE : Blocks.CALCITE;
    }

    /** Biome borders are blurred by a few blocks, so the biome can reach in from the sections around. */
    private static boolean isNear(WorldGenRegion region, ChunkAccess chunk, int index) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkAccess neighbor = region.getChunk(chunk.getPos().x() + dx, chunk.getPos().z() + dz,
                    ChunkStatus.BIOMES);
                for (int i = Math.max(index - 1, 0); i <= Math.min(index + 1, chunk.getSectionsCount() - 1); i++) {
                    if (neighbor.getSection(i).getBiomes().maybeHas(biome -> biome.is(BIOME))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, path);
    }
}
