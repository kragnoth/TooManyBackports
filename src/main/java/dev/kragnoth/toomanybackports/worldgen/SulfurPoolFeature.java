package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.SulfurContent;
import dev.kragnoth.toomanybackports.block.GeyserState;
import dev.kragnoth.toomanybackports.block.PotentSulfurBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.material.Fluids;

/** A small lake in sulfur, with one block of potent sulfur on its bottom. */
public class SulfurPoolFeature extends Feature<NoneFeatureConfiguration> {
    public SulfurPoolFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        // The lake would cut spikes from the neighboring chunk off their bases.
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-8, -4, -8), origin.offset(7, 3, 7))) {
            if (level.getBlockState(pos).is(SulfurContent.SULFUR_SPIKE)) {
                return false;
            }
        }
        var lake = new LakeFeature.Configuration(BlockStateProvider.simple(Blocks.WATER), BlockStateProvider.simple(ModBlocks.SULFUR.get()));
        if (!LAKE.place(lake, level, context.chunkGenerator(), context.random(), origin)) {
            return false;
        }
        for (int i = 0; i <= 4; i++) {
            BlockPos bottom = origin.below(i);
            if (level.getBlockState(bottom).isSolid() && level.getFluidState(bottom.above()).isSourceOfType(Fluids.WATER)) {
                level.setBlock(bottom, SulfurContent.POTENT_SULFUR.get().defaultBlockState().setValue(PotentSulfurBlock.STATE, GeyserState.WET),
                    Block.UPDATE_CLIENTS);
                return true;
            }
        }
        return false;
    }
}
