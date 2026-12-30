package dev.kragnoth.toomanybackports.block;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.SulfurContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Hangs, stands, merges and falls like pointed dripstone, which can't be extended because it looks for itself by name.
 * It needs no water to grow, stays shorter, and doesn't hurt more to land on.
 */
public class SulfurSpikeBlock extends Block implements SimpleWaterloggedBlock, Fallable {
    public static final EnumProperty<Direction> TIP_DIRECTION = BlockStateProperties.VERTICAL_DIRECTION;
    public static final EnumProperty<DripstoneThickness> THICKNESS = BlockStateProperties.DRIPSTONE_THICKNESS;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private static final TagKey<Block> SPELEOTHEMS = SulfurContent.blockTag("speleothems");
    private static final MapCodec<SulfurSpikeBlock> CODEC = simpleCodec(SulfurSpikeBlock::new);
    private static final VoxelShape TIP_MERGE = Block.column(6.0, 0.0, 16.0);
    private static final VoxelShape TIP_UP = Block.column(6.0, 0.0, 11.0);
    private static final VoxelShape TIP_DOWN = Block.column(6.0, 5.0, 16.0);
    private static final VoxelShape FRUSTUM = Block.column(8.0, 0.0, 16.0);
    private static final VoxelShape MIDDLE = Block.column(10.0, 0.0, 16.0);
    private static final VoxelShape BASE = Block.column(12.0, 0.0, 16.0);
    private static final float GROWTH_CHANCE = 0.011377778F;
    /** One more than the steps to the tip, so spikes of one or two blocks grow, and three is the longest. */
    private static final int MAX_GROWING_LENGTH = 2;
    private static final int STALAGMITE_SEARCH = 10;

    public SulfurSpikeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TIP_DIRECTION, Direction.UP).setValue(THICKNESS, DripstoneThickness.TIP)
            .setValue(WATERLOGGED, false));
    }

    @Override
    protected MapCodec<SulfurSpikeBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TIP_DIRECTION, THICKNESS, WATERLOGGED);
    }

    // ---- placing and shape

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return canPoint(level, pos, state.getValue(TIP_DIRECTION));
    }

    private boolean canPoint(LevelReader level, BlockPos pos, Direction tip) {
        BlockPos behind = pos.relative(tip.getOpposite());
        BlockState state = level.getBlockState(behind);
        return state.isFaceSturdy(level, behind, tip) || state.is(this) && state.getValue(TIP_DIRECTION) == tip;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction tip = context.getNearestLookingVerticalDirection().getOpposite();
        if (!canPoint(level, pos, tip)) {
            tip = tip.getOpposite();
            if (!canPoint(level, pos, tip)) {
                return null;
            }
        }
        return pointed(level, pos, tip, thickness(level, pos, tip, !context.isSecondaryUseActive()));
    }

    private BlockState pointed(LevelReader level, BlockPos pos, Direction tip, DripstoneThickness thickness) {
        return defaultBlockState().setValue(TIP_DIRECTION, tip).setValue(THICKNESS, thickness)
            .setValue(WATERLOGGED, level.getFluidState(pos).isSourceOfType(Fluids.WATER));
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
        BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        if (state.getValue(WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        Direction tip = state.getValue(TIP_DIRECTION);
        if (direction.getAxis() != Direction.Axis.Y || tip == Direction.DOWN && ticks.getBlockTicks().hasScheduledTick(pos, this)) {
            return state;
        }
        if (direction == tip.getOpposite() && !canSurvive(state, level, pos)) {
            ticks.scheduleTick(pos, this, tip == Direction.DOWN ? 2 : 1);
            return state;
        }
        return state.setValue(THICKNESS, thickness(level, pos, tip, state.getValue(THICKNESS) == DripstoneThickness.TIP_MERGE));
    }

    private DripstoneThickness thickness(LevelReader level, BlockPos pos, Direction tip, boolean merge) {
        BlockState ahead = level.getBlockState(pos.relative(tip));
        if (ahead.is(this) && ahead.getValue(TIP_DIRECTION) == tip.getOpposite()) {
            return merge || ahead.getValue(THICKNESS) == DripstoneThickness.TIP_MERGE ? DripstoneThickness.TIP_MERGE : DripstoneThickness.TIP;
        }
        if (!pointsTo(ahead, tip)) {
            return DripstoneThickness.TIP;
        }
        DripstoneThickness aheadThickness = ahead.getValue(THICKNESS);
        if (aheadThickness == DripstoneThickness.TIP || aheadThickness == DripstoneThickness.TIP_MERGE) {
            return DripstoneThickness.FRUSTUM;
        }
        return pointsTo(level.getBlockState(pos.relative(tip.getOpposite())), tip) ? DripstoneThickness.MIDDLE : DripstoneThickness.BASE;
    }

    /** Also true for dripstone and the like. */
    private static boolean pointsTo(BlockState state, Direction direction) {
        return state.is(SPELEOTHEMS) && state.hasProperty(THICKNESS) && state.getValue(TIP_DIRECTION) == direction;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = switch (state.getValue(THICKNESS)) {
            case TIP_MERGE -> TIP_MERGE;
            case TIP -> state.getValue(TIP_DIRECTION) == Direction.DOWN ? TIP_DOWN : TIP_UP;
            case FRUSTUM -> FRUSTUM;
            case MIDDLE -> MIDDLE;
            case BASE -> BASE;
        };
        return shape.move(state.getOffset(pos));
    }

    @Override
    protected float getMaxHorizontalOffset() {
        return 2.0F / 16.0F;
    }

    @Override
    protected boolean isCollisionShapeFullBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return false;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    // ---- breaking and falling

    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        BlockPos pos = hit.getBlockPos();
        if (level instanceof ServerLevel server && projectile instanceof ThrownTrident && projectile.getDeltaMovement().length() > 0.6
            && projectile.mayInteract(server, pos) && projectile.mayBreak(server)
            && !(projectile.getOwner() instanceof Player player && !player.mayBuild())) {
            level.destroyBlock(pos, true);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(TIP_DIRECTION) == Direction.UP) {
            if (!canSurvive(state, level, pos)) {
                level.destroyBlock(pos, true);
            }
            return;
        }
        BlockPos.MutableBlockPos falling = pos.mutable();
        for (BlockState part = state; pointsTo(part, Direction.DOWN); part = level.getBlockState(falling)) {
            FallingBlockEntity entity = FallingBlockEntity.fall(level, falling, part);
            DripstoneThickness thickness = part.getValue(THICKNESS);
            if (thickness == DripstoneThickness.TIP || thickness == DripstoneThickness.TIP_MERGE) {
                entity.setHurtsEntities(Math.max(1 + pos.getY() - falling.getY(), 6), 40);
                break;
            }
            falling.move(Direction.DOWN);
        }
    }

    @Override
    public void onBrokenAfterFall(Level level, BlockPos pos, FallingBlockEntity entity) {
        if (!entity.isSilent()) {
            level.playSound(null, pos, SulfurContent.SPIKE_LAND.get(), SoundSource.BLOCKS, 2.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
        }
    }

    @Override
    public DamageSource getFallDamageSource(Entity entity) {
        return entity.damageSources().fallingStalactite(entity);
    }

    // ---- growing

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextFloat() < GROWTH_CHANCE) {
            tryToGrow(state, level, pos, random);
        }
    }

    /** Only the top block of a hanging spike does this. The spike gets longer, or one starts or grows on the floor below. */
    public void tryToGrow(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(TIP_DIRECTION) != Direction.DOWN || !level.getBlockState(pos.above()).is(ModBlocks.SULFUR)) {
            return;
        }
        BlockPos.MutableBlockPos tip = pos.mutable();
        BlockState tipState = state;
        for (int i = 1; i < MAX_GROWING_LENGTH && !isLooseTip(tipState, Direction.DOWN); i++) {
            tipState = level.getBlockState(tip.move(Direction.DOWN));
        }
        if (!isLooseTip(tipState, Direction.DOWN) || tipState.getValue(WATERLOGGED) || !hasRoom(level, tip, Direction.DOWN)) {
            return;
        }
        if (random.nextBoolean()) {
            grow(level, tip, Direction.DOWN);
        } else {
            growFromFloor(level, tip);
        }
    }

    private void growFromFloor(ServerLevel level, BlockPos hangingTip) {
        BlockPos.MutableBlockPos pos = hangingTip.mutable();
        for (int i = 0; i < STALAGMITE_SEARCH; i++) {
            BlockState state = level.getBlockState(pos.move(Direction.DOWN));
            if (!state.getFluidState().isEmpty()) {
                return;
            }
            if (isLooseTip(state, Direction.UP) && hasRoom(level, pos, Direction.UP)) {
                grow(level, pos, Direction.UP);
                return;
            }
            if (canPoint(level, pos, Direction.UP) && !level.isWaterAt(pos.below())) {
                grow(level, pos.below(), Direction.UP);
                return;
            }
        }
    }

    private boolean isLooseTip(BlockState state, Direction direction) {
        return state.is(this) && state.getValue(THICKNESS) == DripstoneThickness.TIP && state.getValue(TIP_DIRECTION) == direction;
    }

    private boolean hasRoom(ServerLevel level, BlockPos tip, Direction direction) {
        BlockState ahead = level.getBlockState(tip.relative(direction));
        return ahead.getFluidState().isEmpty() && (ahead.isAir() || isLooseTip(ahead, direction.getOpposite()));
    }

    private void grow(ServerLevel level, BlockPos from, Direction direction) {
        BlockPos target = from.relative(direction);
        BlockState current = level.getBlockState(target);
        if (isLooseTip(current, direction.getOpposite())) {
            BlockPos lower = current.getValue(TIP_DIRECTION) == Direction.UP ? target : target.below();
            level.setBlockAndUpdate(lower.above(), pointed(level, lower.above(), Direction.DOWN, DripstoneThickness.TIP_MERGE));
            level.setBlockAndUpdate(lower, pointed(level, lower, Direction.UP, DripstoneThickness.TIP_MERGE));
        } else if (current.isAir() || current.is(Blocks.WATER)) {
            level.setBlockAndUpdate(target, pointed(level, target, direction, DripstoneThickness.TIP));
        }
    }
}
