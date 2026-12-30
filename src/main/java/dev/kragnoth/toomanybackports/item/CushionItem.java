package dev.kragnoth.toomanybackports.item;

import dev.kragnoth.toomanybackports.SmallItems;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.entity.Cushion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class CushionItem extends Item {
    /** Hollow blocks, where the cushion goes on the surface things stand on instead of the outline. */
    private static final TagKey<Block> USES_COLLISION_SHAPE =
        TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, "cushion_uses_collision_shape"));

    private final DyeColor color;

    public CushionItem(DyeColor color, Properties properties) {
        super(properties);
        this.color = color;
    }

    @Override
    public InteractionResult useOn(UseOnContext clicked) {
        UseOnContext context = onCollisionShape(clicked);
        if (context.getClickedFace() != Direction.UP) {
            return InteractionResult.FAIL;
        }
        Level level = context.getLevel();
        BlockPlaceContext place = new BlockPlaceContext(context);
        BlockPos pos = place.getClickedPos();
        Vec3 spot = new Vec3(pos.getX() + 0.5, context.getClickLocation().y, pos.getZ() + 0.5);
        AABB box = SmallItems.CUSHION.get().getSpawnAABB(spot.x, spot.y, spot.z);
        if (!Cushion.canBePlacedAt(level, box)) {
            return InteractionResult.FAIL;
        }
        if (level instanceof ServerLevel server) {
            Player player = context.getPlayer();
            ItemStack stack = context.getItemInHand();
            Cushion cushion = SmallItems.CUSHION.get().create(server, EntitySpawnReason.SPAWN_ITEM_USE);
            if (cushion == null || !server.getEntitiesOfClass(Cushion.class, box).isEmpty()) {
                return InteractionResult.FAIL;
            }
            EntityType.<Cushion>createDefaultStackConfig(server, stack, player).accept(cushion);
            cushion.setColor(color);
            cushion.snapTo(spot, Direction.fromYRot(place.getRotation()).toYRot(), 0.0F);
            server.addFreshEntity(cushion);
            cushion.burnIfInFire(server);
            if (!cushion.isSilent()) {
                server.playSound(null, spot.x, spot.y, spot.z, SmallItems.CUSHION_PLACE.get(), SoundSource.BLOCKS, 0.75F, 0.8F);
            }
            cushion.gameEvent(GameEvent.ENTITY_PLACE, player);
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }

    private static UseOnContext onCollisionShape(UseOnContext context) {
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        var state = context.getLevel().getBlockState(pos);
        if (player == null || !state.is(USES_COLLISION_SHAPE)) {
            return context;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 end = context.getClickLocation().add(context.getClickLocation().subtract(eye).normalize().scale(0.001));
        BlockHitResult hit = state.getCollisionShape(context.getLevel(), pos).clip(eye, end, pos);
        return hit == null ? context : new UseOnContext(player, context.getHand(), hit);
    }
}
