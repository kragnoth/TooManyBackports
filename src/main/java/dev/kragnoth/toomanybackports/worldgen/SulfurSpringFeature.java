package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.SulfurContent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** From a cave ceiling up to level ground: a spring there, and a column of sulfur that leads down to the caves. */
public class SulfurSpringFeature extends net.minecraft.world.level.levelgen.feature.Feature<NoneFeatureConfiguration> {
    private static final int MAX_COLUMN = 184;
    private static final int ROOM_ABOVE = 5;
    private static final int LEVEL_DISTANCE = 8;
    private static final int LEVEL_DEVIATION = 2;
    private static final int TEMPLATE_DEPTH = 7;

    /** The templates "sulfur_spring_[name]_1" and up, in a patch of tuff. */
    private record Size(String name, int variants, int tuff, int tuffSpread) {
    }

    private static final WeightedList<Size> SIZES = WeightedList.<Size>builder().add(new Size("small", 4, 64, 7), 200)
        .add(new Size("medium", 3, 80, 8), 90).add(new Size("large", 2, 96, 9), 20).add(new Size("extra_large", 1, 128, 10), 5).build();

    public SulfurSpringFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        if (!level.getBlockState(origin).isAir()) {
            return false;
        }
        for (int i = 1; i <= MAX_COLUMN; i++) {
            BlockPos pos = origin.above(i);
            if (level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) < pos.getY()) {
                break;
            }
            if (!level.getBlockState(pos).is(BlockTags.AIR) || !isOpenAndLevel(level, pos)) {
                continue;
            }
            if (level.getFluidState(pos.below()).is(FluidTags.LAVA) || !level.getBlockState(pos.below()).isSolid()) {
                break;
            }
            if (placeSpring(level, random, pos)) {
                placeColumn(level, random, origin, i - 1);
                break;
            }
        }
        return true;
    }

    private static boolean isOpenAndLevel(WorldGenLevel level, BlockPos pos) {
        for (int i = 1; i <= ROOM_ABOVE; i++) {
            if (!level.getBlockState(pos.above(i)).isAir()) {
                return false;
            }
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(direction, LEVEL_DISTANCE);
            if (level.getBlockState(side.below(LEVEL_DEVIATION)).isAir() || !level.getBlockState(side.above(LEVEL_DEVIATION)).isAir()) {
                return false;
            }
        }
        return true;
    }

    /** Also used by the self-check. */
    public static boolean placeSpring(WorldGenLevel level, RandomSource random, BlockPos pos) {
        Size size = SIZES.getRandomOrThrow(random);
        boolean placed = false;
        for (int i = 0; i < size.tuff; i++) {
            BlockPos ground = pos.offset(spread(random, size.tuffSpread), spread(random, 3), spread(random, size.tuffSpread));
            for (int down = 0; down <= 4; down++) {
                if (level.getBlockState(ground.below(down)).isSolid()) {
                    level.setBlock(ground.below(down), Blocks.TUFF.defaultBlockState(), Block.UPDATE_CLIENTS);
                    placed = true;
                    break;
                }
            }
        }
        if (!placed) {
            return false;
        }
        String name = "spring/sulfur_spring_" + size.name + "_" + (1 + random.nextInt(size.variants));
        StructureTemplate template = level.getLevel().getServer().getStructureManager().getOrCreate(SulfurContent.id(name));
        Rotation rotation = Rotation.getRandom(random);
        BlockPos corner = pos.below(TEMPLATE_DEPTH).offset(halfBack(rotation, Direction.WEST, template.getSize().getX()))
            .offset(halfBack(rotation, Direction.NORTH, template.getSize().getZ()));
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setRandom(random);
        List<Block> off = new ArrayList<>();
        if (!Feature.SULFUR_SPIKE.isEnabled()) {
            off.add(SulfurContent.SULFUR_SPIKE.get());
        }
        if (!Feature.CINNABAR.isEnabled()) {
            off.add(ModBlocks.CINNABAR.get());
        }
        if (!off.isEmpty()) {
            settings.addProcessor(new BlockIgnoreProcessor(off));
        }
        return template.placeInWorld(level, corner, corner, settings, random, Block.UPDATE_ALL);
    }

    private static Vec3i halfBack(Rotation rotation, Direction direction, int length) {
        return rotation.rotate(direction).getUnitVec3i().multiply(length / 2);
    }

    /** Most often near zero. */
    private static int spread(RandomSource random, int max) {
        return random.nextInt(max + 1) - random.nextInt(max + 1);
    }

    private static void placeColumn(WorldGenLevel level, RandomSource random, BlockPos bottom, int height) {
        for (int y = 0; y < height; y++) {
            for (int i = 0; i < 20; i++) {
                BlockPos pos = bottom.offset(random.nextInt(3) - random.nextInt(3), y, random.nextInt(3) - random.nextInt(3));
                if (level.getBlockState(pos).is(BlockTags.AZALEA_ROOT_REPLACEABLE)) {
                    level.setBlock(pos, ModBlocks.SULFUR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        // The block in the cave's ceiling the column started from.
        if (level.isEmptyBlock(bottom) && level.getBlockState(bottom.above()).isFaceSturdy(level, bottom, Direction.DOWN)) {
            level.setBlock(bottom, ModBlocks.SULFUR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
