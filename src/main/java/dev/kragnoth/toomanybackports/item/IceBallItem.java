package dev.kragnoth.toomanybackports.item;

import dev.kragnoth.toomanybackports.IceContent;
import dev.kragnoth.toomanybackports.entity.IceBall;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.level.Level;

public class IceBallItem extends Item implements ProjectileItem {
    private static final float THROW_SPEED = 1.5F;

    public IceBallItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), IceContent.ICE_BALL_THROW.get(), SoundSource.NEUTRAL, 0.5F,
            IceContent.throwPitch(level.getRandom()));
        if (level instanceof ServerLevel server) {
            Projectile.spawnProjectileFromRotation(IceBall::new, server, stack, player, 0.0F, THROW_SPEED, 1.0F);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public Projectile asProjectile(Level level, Position position, ItemStack stack, Direction direction) {
        return new IceBall(level, position.x(), position.y(), position.z(), stack);
    }
}
