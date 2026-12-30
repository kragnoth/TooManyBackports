package dev.kragnoth.toomanybackports;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Small changes to vanilla content. Those without an event are in the mixins that ask for a feature of this kind. */
public final class VanillaTweaks {
    private static final double SNOWBALL_KNOCKBACK = 0.4;

    private VanillaTweaks() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(VanillaTweaks::raiseShieldInstead);
        NeoForge.EVENT_BUS.addListener((EntityTeleportEvent.EnderEntity event) -> {
            if (event.getEntity() instanceof EnderMan enderman && Feature.NO_BEDROCK_TELEPORTS.isEnabled()
                && enderman.level().getBlockState(BlockPos.containing(event.getTarget()).below()).is(Blocks.BEDROCK)) {
                event.setCanceled(true);
            }
        });
    }

    /** Axes do this in vanilla. */
    private static void raiseShieldInstead(BlockEvent.BlockToolModificationEvent event) {
        Player player = event.getPlayer();
        boolean tool = event.getItemAbility() == ItemAbilities.HOE_TILL || event.getItemAbility() == ItemAbilities.SHOVEL_FLATTEN;
        if (tool && player != null && event.getContext().getHand() == InteractionHand.MAIN_HAND && !player.isSecondaryUseActive()
            && player.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS) && Feature.SHIELD_BEFORE_TOOLS.isEnabled()) {
            event.setCanceled(true);
        }
    }

    /** Whether the only reason for monsters to spawn here now is that hoglins may. */
    public static boolean onlyHoglinsSpawn(ServerLevel level) {
        return level.getDifficulty() == Difficulty.PEACEFUL && level.dimension() == Level.NETHER && Feature.PEACEFUL_HOGLINS.isEnabled()
            && level.getGameRules().get(GameRules.SPAWN_MONSTERS);
    }

    public static void knockBack(Snowball snowball, Entity target) {
        if (!(target instanceof Player player) || !(snowball.level() instanceof ServerLevel level) || !Feature.SNOWBALL_KNOCKBACK.isEnabled()) {
            return;
        }
        boolean justHurt = player.invulnerableTime > 10;
        if (justHurt || player.getAbilities().invulnerable || player.isInvulnerableTo(level, snowball.damageSources().thrown(snowball, snowball.getOwner()))
            || player.isBlocking() || snowball.getOwner() instanceof Player thrower && thrower != player && !thrower.canHarmPlayer(player)) {
            return;
        }
        Vec3 flight = snowball.getDeltaMovement();
        player.knockback(SNOWBALL_KNOCKBACK, -flight.x, -flight.z);
        player.hurtMarked = true;
    }
}
