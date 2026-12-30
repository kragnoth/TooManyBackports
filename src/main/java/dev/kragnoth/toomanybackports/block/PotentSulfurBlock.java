package dev.kragnoth.toomanybackports.block;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.SulfurContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/** Under water it gives off a gas that causes nausea. With something hot below as well, it is a geyser. */
public class PotentSulfurBlock extends BaseEntityBlock {
    public static final EnumProperty<GeyserState> STATE = EnumProperty.create("potent_sulfur_state", GeyserState.class);
    private static final MapCodec<PotentSulfurBlock> CODEC = simpleCodec(PotentSulfurBlock::new);

    public PotentSulfurBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(STATE, GeyserState.DRY));
    }

    @Override
    protected MapCodec<PotentSulfurBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STATE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PotentSulfurBlockEntity(pos, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return updated(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
        BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        return updated(state, level, pos);
    }

    private static BlockState updated(BlockState state, LevelReader level, BlockPos pos) {
        GeyserState current = state.getValue(STATE);
        GeyserState next;
        if (!level.getFluidState(pos.above()).isSourceOfType(Fluids.WATER)) {
            next = GeyserState.DRY;
        } else {
            BlockState below = level.getBlockState(pos.below());
            boolean flowing = !below.getFluidState().isEmpty() && !below.getFluidState().isSource();
            if (!flowing && below.is(SulfurContent.CONTINUOUS_GEYSER)) {
                next = GeyserState.CONTINUOUS;
            } else if (!flowing && below.is(SulfurContent.PERIODIC_GEYSER)) {
                next = current == GeyserState.ERUPTING ? current : GeyserState.DORMANT;
                if (current != GeyserState.ERUPTING && current != GeyserState.DORMANT
                    && level.getBlockEntity(pos) instanceof PotentSulfurBlockEntity entity) {
                    entity.resetCountdown();
                }
            } else {
                next = GeyserState.WET;
            }
        }
        return state.setValue(STATE, next);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (state.getValue(STATE).isErupting()) {
            level.blockEvent(pos, this, 0, 0);
            level.playSound(null, pos, (state.getValue(STATE) == GeyserState.CONTINUOUS ? SulfurContent.CONTINUOUS_START : SulfurContent.ERUPTION_START).get(),
                SoundSource.BLOCKS);
            level.gameEvent(GameEvent.BLOCK_ACTIVATE, pos, GameEvent.Context.of(state));
        }
    }

    /** Tells clients when the eruption started, which its particles and sounds are timed by. */
    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int data) {
        if (level.getBlockEntity(pos) instanceof PotentSulfurBlockEntity entity) {
            entity.eruptionStarted(level.getGameTime());
        }
        return true;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(STATE) == GeyserState.DRY || !level.getFluidState(pos.above()).isSourceOfType(Fluids.WATER)) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            level.addAlwaysVisibleParticle(SulfurContent.BUBBLES.get(), pos.getX() + random.nextFloat(), pos.getY() + 1 + random.nextFloat(),
                pos.getZ() + random.nextFloat(), 0.0, 0.0, 0.0);
        }
        if (random.nextInt(10) == 0) {
            level.playLocalSound(pos.getX(), pos.getY(), pos.getZ(), SulfurContent.NOXIOUS_GAS_SOUND.get(), SoundSource.AMBIENT, 1.0F, 1.0F, false);
        }
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (state.getValue(STATE) == GeyserState.DRY) {
            return null;
        }
        return createTickerHelper(type, SulfurContent.POTENT_SULFUR_ENTITY.get(),
            level.isClientSide() ? PotentSulfurBlockEntity::clientTick : PotentSulfurBlockEntity::serverTick);
    }
}
