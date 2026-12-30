package dev.kragnoth.toomanybackports.block;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.IceContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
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
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** Pointed dripstone made of ice. It grows under packed ice in the cold and dark, and comes down where it is warm. */
public class IcicleBlock extends Block implements Fallable, SimpleWaterloggedBlock {
    public static final EnumProperty<Direction> TIP_DIRECTION = BlockStateProperties.VERTICAL_DIRECTION;
    public static final EnumProperty<DripstoneThickness> THICKNESS = BlockStateProperties.DRIPSTONE_THICKNESS;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    /** Whether it was put on another block rather than on an icicle. Only changes the model. */
    public static final BooleanProperty ATTACHED = BlockStateProperties.ATTACHED;

    public static final float GROWTH_CHANCE = 0.011377778F;
    private static final int LONGEST_THAT_GROWS = 4;
    private static final int BRIGHTEST_LIGHT = 4;
    private static final float SNOW_DRIP_CHANCE = 0.02F;
    private static final double TRIDENT_SPEED_TO_BREAK = 0.6;
    private static final int MIN_FALL_DAMAGE_PER_BLOCK = 6;
    private static final int MAX_FALL_DAMAGE = 40;

    private static final MapCodec<IcicleBlock> CODEC = simpleCodec(IcicleBlock::new);
    private static final VoxelShape TIP_UP = column(6.0, 0.0, 11.0);
    private static final VoxelShape TIP_DOWN = column(6.0, 5.0, 16.0);
    private static final VoxelShape MERGED_TIP = column(6.0, 0.0, 16.0);
    private static final VoxelShape FRUSTUM = column(8.0, 0.0, 16.0);
    private static final VoxelShape MIDDLE = column(10.0, 0.0, 16.0);
    private static final VoxelShape BASE = column(12.0, 0.0, 16.0);

    public IcicleBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(TIP_DIRECTION, Direction.UP).setValue(THICKNESS, DripstoneThickness.TIP)
            .setValue(WATERLOGGED, false).setValue(ATTACHED, false));
    }

    @Override
    protected MapCodec<IcicleBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TIP_DIRECTION, THICKNESS, WATERLOGGED, ATTACHED);
    }

    // ---- placement and shape

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction tip = context.getNearestLookingVerticalDirection().getOpposite();
        if (!isSupported(level, pos, tip)) {
            tip = tip.getOpposite();
            if (!isSupported(level, pos, tip)) {
                return null;
            }
        }
        return defaultBlockState().setValue(TIP_DIRECTION, tip).setValue(THICKNESS, thickness(level, pos, tip, !context.isSecondaryUseActive()))
            .setValue(WATERLOGGED, level.getFluidState(pos).isSourceOfType(Fluids.WATER))
            .setValue(ATTACHED, !level.getBlockState(pos.relative(tip.getOpposite())).is(this));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return isSupported(level, pos, state.getValue(TIP_DIRECTION));
    }

    private boolean isSupported(LevelReader level, BlockPos pos, Direction tip) {
        BlockPos base = pos.relative(tip.getOpposite());
        BlockState state = level.getBlockState(base);
        return state.isFaceSturdy(level, base, tip) || state.is(this) && pointsTo(state, tip);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos neighborPos,
        BlockState neighbor, RandomSource random) {
        if (state.getValue(WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        Direction tip = state.getValue(TIP_DIRECTION);
        boolean aboutToFall = tip == Direction.DOWN && ticks.getBlockTicks().hasScheduledTick(pos, this);
        if (side.getAxis().isHorizontal() || aboutToFall) {
            return state;
        }
        if (side == tip.getOpposite() && !canSurvive(state, level, pos)) {
            ticks.scheduleTick(pos, this, tip == Direction.DOWN ? 2 : 1);
            return state;
        }
        return state.setValue(THICKNESS, thickness(level, pos, tip, state.getValue(THICKNESS) == DripstoneThickness.TIP_MERGE));
    }

    /** Also looks at pointed dripstone, which can stand between icicles. */
    public DripstoneThickness thickness(LevelReader level, BlockPos pos, Direction tip, boolean merge) {
        BlockState ahead = level.getBlockState(pos.relative(tip));
        if (ahead.is(this) && pointsTo(ahead, tip.getOpposite())) {
            return merge || ahead.getValue(THICKNESS) == DripstoneThickness.TIP_MERGE ? DripstoneThickness.TIP_MERGE : DripstoneThickness.TIP;
        }
        if (!pointsTo(ahead, tip)) {
            return DripstoneThickness.TIP;
        }
        if (isTip(ahead)) {
            return DripstoneThickness.FRUSTUM;
        }
        return pointsTo(level.getBlockState(pos.relative(tip.getOpposite())), tip) ? DripstoneThickness.MIDDLE : DripstoneThickness.BASE;
    }

    private static boolean pointsTo(BlockState state, Direction tip) {
        return state.is(IceContent.SPELEOTHEMS) && state.getValueOrElse(TIP_DIRECTION, tip.getOpposite()) == tip;
    }

    private static boolean isTip(BlockState state) {
        DripstoneThickness thickness = state.getValueOrElse(THICKNESS, DripstoneThickness.BASE);
        return thickness == DripstoneThickness.TIP || thickness == DripstoneThickness.TIP_MERGE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(THICKNESS)) {
            case TIP_MERGE -> MERGED_TIP;
            case TIP -> state.getValue(TIP_DIRECTION) == Direction.DOWN ? TIP_DOWN : TIP_UP;
            case FRUSTUM -> FRUSTUM;
            case MIDDLE -> MIDDLE;
            case BASE -> BASE;
        };
    }

    @Override
    protected boolean isCollisionShapeFullBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return false;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    public PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
        return PathType.DAMAGE_CAUTIOUS;
    }

    // ---- falling, breaking and hurting

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(TIP_DIRECTION) == Direction.DOWN) {
            drop(level, pos);
        } else if (!canSurvive(state, level, pos)) {
            level.destroyBlock(pos, true);
        }
    }

    /** Lets everything from here down to the tip fall. Only the tip hurts, more so below a long icicle. */
    private static void drop(ServerLevel level, BlockPos top) {
        BlockPos.MutableBlockPos pos = top.mutable();
        for (BlockState state = level.getBlockState(pos); pointsTo(state, Direction.DOWN); state = level.getBlockState(pos.move(Direction.DOWN))) {
            FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, state);
            if (isTip(state)) {
                falling.setHurtsEntities(Math.max(1 + top.getY() - pos.getY(), MIN_FALL_DAMAGE_PER_BLOCK), MAX_FALL_DAMAGE);
                return;
            }
        }
    }

    @Override
    public void onBrokenAfterFall(Level level, BlockPos pos, FallingBlockEntity entity) {
        if (!entity.isSilent()) {
            level.playSound(null, pos, IceContent.ICICLE_LAND.get(), SoundSource.BLOCKS, 2.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
        }
    }

    @Override
    public DamageSource getFallDamageSource(Entity entity) {
        return entity.damageSources().fallingStalactite(entity);
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double distance) {
        if (state.getValue(TIP_DIRECTION) == Direction.UP && state.getValue(THICKNESS) == DripstoneThickness.TIP) {
            entity.causeFallDamage(distance + 2.5, 2.0F, level.damageSources().stalagmite());
        } else {
            super.fallOn(level, state, pos, entity, distance);
        }
    }

    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        BlockPos pos = hit.getBlockPos();
        if (level instanceof ServerLevel server && projectile instanceof ThrownTrident && projectile.getDeltaMovement().length() > TRIDENT_SPEED_TO_BREAK
            && projectile.mayInteract(server, pos) && projectile.mayBreak(server)) {
            level.destroyBlock(pos, true);
        }
    }

    // ---- growing and melting

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean hangs = state.getValue(TIP_DIRECTION) == Direction.DOWN;
        boolean first = !level.getBlockState(pos.relative(state.getValue(TIP_DIRECTION).getOpposite())).is(this);
        if (!first && wouldMelt(level, pos)) {
            if (hangs && (!isTip(state) || level.isEmptyBlock(pos.below()))) {
                drop(level, pos);
            } else {
                level.destroyBlock(pos, true);
            }
        } else if (first && hangs && random.nextFloat() < GROWTH_CHANCE) {
            grow(level, pos);
        }
    }

    /** Adds one block to a hanging icicle, given its topmost block. */
    public void grow(ServerLevel level, BlockPos top) {
        if (!level.getBlockState(top.above()).is(Blocks.PACKED_ICE) || wouldMelt(level, top)) {
            return;
        }
        BlockPos.MutableBlockPos pos = top.mutable();
        for (int length = 1; length <= LONGEST_THAT_GROWS; length++, pos.move(Direction.DOWN)) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(this) || !pointsTo(state, Direction.DOWN)) {
                return;
            }
            if (isTip(state)) {
                BlockPos below = pos.below();
                if (state.getValue(THICKNESS) == DripstoneThickness.TIP && !state.getValue(WATERLOGGED) && level.isEmptyBlock(below)) {
                    level.setBlockAndUpdate(below, defaultBlockState().setValue(TIP_DIRECTION, Direction.DOWN));
                }
                return;
            }
        }
    }

    private static boolean wouldMelt(ServerLevel level, BlockPos pos) {
        return level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos)
            || level.getBrightness(LightLayer.BLOCK, pos) > BRIGHTEST_LIGHT
            || level.getBlockState(pos.below()).is(IceContent.MELTS_ICICLE_ABOVE) || level.getBlockState(pos.below(2)).is(IceContent.MELTS_ICICLE_ABOVE);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(TIP_DIRECTION) == Direction.DOWN && state.getValue(THICKNESS) == DripstoneThickness.TIP && !state.getValue(WATERLOGGED)
            && random.nextFloat() <= SNOW_DRIP_CHANCE) {
            level.addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SNOW.defaultBlockState()),
                pos.getX() + 0.5, pos.getY() + TIP_DOWN.min(Direction.Axis.Y) - 0.0625, pos.getZ() + 0.5, 0.0, 0.0, 0.0);
        }
    }
}
