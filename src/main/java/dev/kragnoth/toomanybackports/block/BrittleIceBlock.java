package dev.kragnoth.toomanybackports.block;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.IceContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRules;

/** Ice that cracks a little more with every step and then gives way, cracking the ice around it. */
public class BrittleIceBlock extends HalfTransparentBlock {
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
    private static final MapCodec<BrittleIceBlock> CODEC = simpleCodec(BrittleIceBlock::new);
    private static final int TICKS_BETWEEN_CRACKS = 24;

    public BrittleIceBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AGE, 0));
    }

    @Override
    protected MapCodec<BrittleIceBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    /** A scheduled tick does nothing itself. While one is pending the ice doesn't crack further. */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (!(level instanceof ServerLevel server) || !breaksUnder(entity, server, pos) || server.getBlockTicks().hasScheduledTick(pos, this)) {
            return;
        }
        if (crack(state, server, pos)) {
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                BlockState neighbor = server.getBlockState(next);
                if (neighbor.is(this) && !crack(neighbor, server, next)) {
                    server.scheduleTick(next, this, TICKS_BETWEEN_CRACKS);
                }
            }
        }
        server.scheduleTick(pos, this, TICKS_BETWEEN_CRACKS);
    }

    private static boolean breaksUnder(Entity entity, ServerLevel level, BlockPos pos) {
        if (!(entity instanceof LivingEntity) || entity.is(IceContent.DOES_NOT_BREAK_BRITTLE_ICE)) {
            return false;
        }
        return entity instanceof Player player ? !level.getServer().isUnderSpawnProtection(level, pos, player)
            : level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    /** Returns whether the ice broke. */
    private static boolean crack(BlockState state, ServerLevel level, BlockPos pos) {
        int age = state.getValue(AGE);
        if (age == BlockStateProperties.MAX_AGE_3) {
            level.destroyBlock(pos, false);
            return true;
        }
        level.setBlock(pos, state.setValue(AGE, age + 1), UPDATE_CLIENTS);
        level.playSound(null, pos, IceContent.BRITTLE_ICE_CRACK.get(), SoundSource.BLOCKS);
        if (age == 0) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                40, 0.3, 0.3, 0.3, 0.05);
        }
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(state));
        return false;
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState neighbor, Direction direction) {
        return neighbor.is(IceContent.FACE_OCCLUDING_ICE_BLOCKS) || super.skipRendering(state, neighbor, direction);
    }

    /** The same from the other side: vanilla ice doesn't know about this block. */
    @Override
    public boolean hidesNeighborFace(BlockGetter level, BlockPos pos, BlockState state, BlockState neighbor, Direction direction) {
        return neighbor.is(IceContent.FACE_OCCLUDING_ICE_BLOCKS);
    }
}
