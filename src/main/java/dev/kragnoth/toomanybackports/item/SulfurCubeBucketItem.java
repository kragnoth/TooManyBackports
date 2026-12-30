package dev.kragnoth.toomanybackports.item;

import dev.kragnoth.toomanybackports.SulfurCubes;
import net.minecraft.core.BlockPos;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/** A mob in a dry bucket. 26.1.2 takes every bucket without a fluid for an empty one that wants to be filled. */
public class SulfurCubeBucketItem extends MobBucketItem {
    public SulfurCubeBucketItem(Properties properties) {
        super(SulfurCubes.SULFUR_CUBE.get(), Fluids.EMPTY, SulfurCubes.BUCKET_EMPTY_SOUND.get(), properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack bucket = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResult.PASS;
        }
        BlockPos target = hit.getBlockPos().relative(hit.getDirection());
        if (!level.mayInteract(player, hit.getBlockPos()) || !player.mayUseItemAt(target, hit.getDirection(), bucket)) {
            return InteractionResult.FAIL;
        }
        emptyContents(player, level, target, hit, bucket);
        checkExtraContent(player, level, bucket, target);
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResult.SUCCESS.heldItemTransformedTo(ItemUtils.createFilledResult(bucket, player, getEmptySuccessItem(bucket, player)));
    }

    @Override
    public boolean emptyContents(@Nullable LivingEntity user, Level level, BlockPos pos, @Nullable BlockHitResult hit, @Nullable ItemStack bucket) {
        playEmptySound(user, level, pos);
        return true;
    }
}
