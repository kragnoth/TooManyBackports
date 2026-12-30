package dev.kragnoth.toomanybackports.block;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.SmallItems;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A bed for one night. It never sets the spawn point (see SmallItems), and falls apart when its sleeper gets up or when
 * used where beds explode.
 */
public class StrawBedBlock extends BedBlock {
    private static final MapCodec<BedBlock> CODEC = simpleCodec(StrawBedBlock::new);
    /** How far above the block's bottom someone lies. */
    public static final double SLEEP_HEIGHT = 0.375;

    private static final VoxelShape MATTRESS = Block.column(16.0, 0.0, 4.0);
    private static final Map<Direction, VoxelShape> HEAD = Shapes.rotateHorizontal(Shapes.or(MATTRESS, Block.box(0, 0, 0, 16, 5, 8)));

    public StrawBedBlock(Properties properties) {
        super(DyeColor.YELLOW, properties);
    }

    @Override
    public MapCodec<BedBlock> codec() {
        return CODEC;
    }

    /** Drawn as a normal block model, so it needs none of a bed's block data. But chunks with straw beds log warnings if there is none at all. */
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Empty(pos, state);
    }

    public static class Empty extends BlockEntity {
        public Empty(BlockPos pos, BlockState state) {
            super(SmallItems.STRAW_BED_DATA.get(), pos, state);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PART) == BedPart.HEAD ? HEAD.get(state.getValue(FACING)) : MATTRESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS_SERVER;
        }
        BlockPos head = state.getValue(PART) == BedPart.HEAD ? pos : pos.relative(state.getValue(FACING));
        if (!level.getBlockState(head).is(this)) {
            return InteractionResult.CONSUME;
        }
        if (level.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, head).explodes()) {
            fallApart(level, head);
            return InteractionResult.SUCCESS_SERVER;
        }
        boolean wasAsleep = player.isSleeping();
        InteractionResult result = super.useWithoutItem(state, level, pos, player, hit);
        if (!wasAsleep && player.isSleeping()) {
            // 26.4 counts these nights separately.
            player.awardStat(Stats.CUSTOM.get(Stats.SLEEP_IN_BED), -1);
            player.awardStat(SmallItems.SLEEP_IN_STRAW_BED.get());
        }
        return result;
    }

    @Override
    public void setBedOccupied(BlockState state, Level level, BlockPos pos, LivingEntity sleeper, boolean occupied) {
        super.setBedOccupied(state, level, pos, sleeper, occupied);
        if (!occupied && !level.isClientSide()) {
            fallApart(level, pos);
        }
    }

    /** The other half goes with it. */
    private static void fallApart(Level level, BlockPos pos) {
        level.playSound(null, pos, SmallItems.STRAW_BED_BREAK_LEAVE.get(), SoundSource.BLOCKS);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
    }

    // It isn't springy like a real bed.

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
        entity.causeFallDamage(fallDistance, 1.0F, entity.damageSources().fall());
    }

    @Override
    public void updateEntityMovementAfterFallOn(BlockGetter level, Entity entity) {
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0, 0.0, 1.0));
    }
}
