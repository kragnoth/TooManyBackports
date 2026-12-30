package dev.kragnoth.toomanybackports.block;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.DappledForest;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ParticleUtils;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Leaves that drop colored leaf particles and rustle when they are around a log. */
public class PoplarLeavesBlock extends LeavesBlock {
    private static final MapCodec<PoplarLeavesBlock> CODEC =
        simpleCodec(properties -> new PoplarLeavesBlock(DappledForest.RED_LEAF_PARTICLE, properties));
    private static final int RUSTLE_CHANCE = 300;

    private final Supplier<? extends ParticleOptions> particle;

    public PoplarLeavesBlock(Supplier<? extends ParticleOptions> particle, Properties properties) {
        super(0.01F, properties);
        this.particle = particle;
    }

    @Override
    public MapCodec<PoplarLeavesBlock> codec() {
        return CODEC;
    }

    @Override
    protected void spawnFallingLeavesParticle(Level level, BlockPos pos, RandomSource random) {
        ParticleUtils.spawnParticleBelow(level, pos, random, particle.get());
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        if (random.nextInt(RUSTLE_CHANCE) == 0 && isBesideTrunk(level, pos)) {
            level.playLocalSound(pos, DappledForest.LEAVES_AMBIENT.get(), SoundSource.AMBIENT, 1.0F, 1.0F, false);
        }
    }

    /** One log and three of the same leaves around it. */
    private boolean isBesideTrunk(Level level, BlockPos pos) {
        int logs = 0;
        int leaves = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState neighbor = level.getBlockState(pos.relative(side));
            if (neighbor.is(BlockTags.OVERWORLD_NATURAL_LOGS)) {
                logs++;
            } else if (neighbor.is(this)) {
                leaves++;
            }
        }
        return logs == 1 && leaves == 3;
    }
}
