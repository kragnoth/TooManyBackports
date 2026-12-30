package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kragnoth.toomanybackports.DappledForest;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.IntProviders;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;

/** A straight trunk with one-block branches just under the crown. */
public class PoplarTrunkPlacer extends TrunkPlacer {
    public static final MapCodec<PoplarTrunkPlacer> CODEC = RecordCodecBuilder.mapCodec(instance -> trunkPlacerParts(instance)
        .and(instance.group(
            IntProviders.codec(0, 8).fieldOf("trunk_height_above_branches").forGetter(placer -> placer.heightAboveBranches),
            IntProviders.codec(1, 4).fieldOf("branch_amount").forGetter(placer -> placer.branches)))
        .apply(instance, PoplarTrunkPlacer::new));

    private final IntProvider heightAboveBranches;
    private final IntProvider branches;

    public PoplarTrunkPlacer(int baseHeight, int heightRandA, int heightRandB, IntProvider heightAboveBranches, IntProvider branches) {
        super(baseHeight, heightRandA, heightRandB);
        this.heightAboveBranches = heightAboveBranches;
        this.branches = branches;
    }

    @Override
    protected TrunkPlacerType<?> type() {
        return DappledForest.TRUNK_PLACER.get();
    }

    @Override
    public List<FoliagePlacer.FoliageAttachment> placeTrunk(WorldGenLevel level, BiConsumer<BlockPos, BlockState> setter, RandomSource random,
        int treeHeight, BlockPos origin, TreeConfiguration config) {
        placeBelowTrunkBlock(level, setter, random, origin.below(), config);
        int crown = treeHeight - heightAboveBranches.sample(random);
        for (int y = 0; y < treeHeight; y++) {
            placeLog(level, setter, random, origin.above(y), config);
        }
        BlockPos fork = origin.above(crown - 1);
        Direction.Plane.HORIZONTAL.shuffledCopy(random).stream().limit(branches.sample(random)).forEach(side -> placeLog(level, setter, random,
            fork.relative(side), config, state -> state.trySetValue(RotatedPillarBlock.AXIS, side.getAxis())));
        return List.of(new FoliagePlacer.FoliageAttachment(origin.above(crown), 0, false));
    }
}
