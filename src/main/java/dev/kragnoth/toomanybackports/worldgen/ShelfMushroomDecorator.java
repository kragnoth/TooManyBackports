package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.block.ShelfMushroomBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;

/** Puts shelf mushrooms low on two sides of a standing trunk, or along both sides of a fallen one. */
public class ShelfMushroomDecorator extends TreeDecorator {
    public static final MapCodec<ShelfMushroomDecorator> CODEC = Codec.floatRange(0.0F, 1.0F).fieldOf("probability")
        .xmap(ShelfMushroomDecorator::new, decorator -> decorator.probability);
    private static final float CHANCE_PER_SIDE = 0.25F;

    private final float probability;

    public ShelfMushroomDecorator(float probability) {
        this.probability = probability;
    }

    @Override
    protected TreeDecoratorType<?> type() {
        return DappledForest.MUSHROOM_DECORATOR.get();
    }

    @Override
    public void place(Context context) {
        RandomSource random = context.random();
        List<BlockPos> logs = context.logs();
        if (random.nextFloat() >= probability || logs.isEmpty() || !Feature.SHELF_MUSHROOM.isEnabled()) {
            return;
        }
        BlockPos first = logs.getFirst();
        BlockPos last = logs.getLast();
        if (first.getY() == last.getY()) {
            Direction side = first.getX() != last.getX() ? Direction.NORTH : Direction.EAST;
            for (BlockPos log : logs) {
                for (Direction facing : List.of(side, side.getOpposite())) {
                    BlockPos pos = log.relative(facing);
                    if (random.nextFloat() <= CHANCE_PER_SIDE && isFree(context, pos) && !hasMushroomBeside(context, pos)
                        && !hasMushroomBeside(context, log)) {
                        grow(context, pos, facing);
                    }
                }
            }
        } else {
            Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            for (BlockPos log : logs) {
                int height = log.getY() - first.getY();
                if (height < 1 || height > 4) {
                    continue;
                }
                for (Direction facing : List.of(side, side.getClockWise())) {
                    BlockPos pos = log.relative(facing);
                    if (random.nextFloat() <= CHANCE_PER_SIDE && isFree(context, pos) && !isMushroom(context, pos.below())) {
                        grow(context, pos, facing);
                        break;
                    }
                }
            }
        }
    }

    private static void grow(Context context, BlockPos pos, Direction facing) {
        context.setBlock(pos, DappledForest.SHELF_MUSHROOM.get().defaultBlockState().setValue(ShelfMushroomBlock.FACING, facing)
            .setValue(ShelfMushroomBlock.AGE, context.random().nextInt(2)));
    }

    private static boolean isFree(Context context, BlockPos pos) {
        return context.checkBlock(pos, BlockBehaviour.BlockStateBase::canBeReplaced) && !isWater(context, pos)
            && Direction.Plane.HORIZONTAL.stream().noneMatch(side -> isWater(context, pos.relative(side)));
    }

    private static boolean isWater(Context context, BlockPos pos) {
        return context.checkBlock(pos, state -> state.is(Blocks.WATER));
    }

    private static boolean isMushroom(Context context, BlockPos pos) {
        return context.checkBlock(pos, state -> state.is(DappledForest.SHELF_MUSHROOM.get()));
    }

    private static boolean hasMushroomBeside(Context context, BlockPos pos) {
        return Direction.Plane.HORIZONTAL.stream().anyMatch(side -> isMushroom(context, pos.relative(side)));
    }
}
