package dev.kragnoth.toomanybackports.block;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.IceContent;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Shaped and placed like an amethyst cluster. */
public class IceCrystalBlock extends AmethystClusterBlock {
    private static final MapCodec<AmethystClusterBlock> CODEC = simpleCodec(IceCrystalBlock::new);
    private static final int AMBIENT_SOUND_CHANCE = 250;

    public IceCrystalBlock(Properties properties) {
        super(7.0F, 10.0F, properties);
    }

    @Override
    public MapCodec<AmethystClusterBlock> codec() {
        return CODEC;
    }

    /** Amethyst chimes when hit, this doesn't. */
    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(AMBIENT_SOUND_CHANCE) == 0 && level.getBlockState(pos.below()).is(IceContent.TRIGGERS_AMBIENT_ICE_CRYSTAL_SOUNDS)) {
            level.playLocalSound(pos.getX(), pos.getY(), pos.getZ(), IceContent.ICE_CRYSTAL_AMBIENT.get(), SoundSource.AMBIENT, 1.0F, 1.0F, false);
        }
    }
}
