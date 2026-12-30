package dev.kragnoth.toomanybackports.devtest;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.IceContent;
import dev.kragnoth.toomanybackports.VanillaTweaks;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import org.slf4j.Logger;

/** Development only: tries each small vanilla change with its switch on and off. */
final class TweakCheck {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** In the chunk ItemsCheck keeps running, with nothing but air around. */
    private static final BlockPos SPOT = new BlockPos(8, 240, 8);

    private final MinecraftServer server;
    private final ServerLevel level;
    private final SelfCheck.Expect expect;

    private TweakCheck(MinecraftServer server, SelfCheck.Expect expect) {
        this.server = server;
        this.level = server.overworld();
        this.expect = expect;
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        TweakCheck check = new TweakCheck(server, expect);
        for (Feature feature : List.of(Feature.SNOWBALL_KNOCKBACK, Feature.SHORTER_STEERING_BOOSTS, Feature.NO_BEDROCK_TELEPORTS, Feature.RIDING_ENDERMEN)) {
            expect.that(feature.name(), "is off by default", !Config.FEATURES.get(feature).getDefault());
        }
        check.blocks();
        check.tools();
        check.movement();
        check.endermen();
        check.snowballs();
        check.hoglins();
    }

    /** Expects something to be true only while the feature is on. */
    private void onlyWith(Feature feature, String what, BooleanSupplier test) {
        var value = Config.FEATURES.get(feature);
        boolean before = value.get();
        value.set(true);
        expect.that(feature.name(), what + " when on", test.getAsBoolean());
        value.set(false);
        expect.that(feature.name(), "not: " + what + ", when off", !test.getAsBoolean());
        value.set(before);
    }

    private void blocks() {
        var mushroom = Blocks.RED_MUSHROOM.defaultBlockState();
        level.setBlockAndUpdate(SPOT.below(), Blocks.STONE.defaultBlockState());
        light();
        expect.that("mushroom", "test runs in bright light", level.getRawBrightness(SPOT, 0) >= 13);
        onlyWith(Feature.MUSHROOMS_ANYWHERE, "stands on stone in the light", () -> mushroom.canSurvive(level, SPOT));
        level.setBlockAndUpdate(SPOT.below(), Blocks.AIR.defaultBlockState());
        expect.that("mushroom", "needs something below", !mushroom.canSurvive(level, SPOT));

        BlockPos.betweenClosed(SPOT.offset(-4, -1, -4), SPOT.offset(4, -1, 4)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
        level.setBlock(SPOT, mushroom, Block.UPDATE_CLIENTS);
        light();
        RandomSource random = RandomSource.create(1);
        for (int i = 0; i < 2000; i++) {
            mushroom.randomTick(level, SPOT, random);
        }
        expect.that("mushroom", "doesn't spread in the light", mushrooms() == 1);
        BlockPos.betweenClosed(SPOT.offset(-4, -1, -4), SPOT.offset(4, -1, 4)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.MYCELIUM.defaultBlockState()));
        for (int i = 0; i < 2000; i++) {
            mushroom.randomTick(level, SPOT, random);
        }
        expect.that("mushroom", "still spreads on mycelium", mushrooms() > 1);
        BlockPos.betweenClosed(SPOT.offset(-4, -1, -4), SPOT.offset(4, 1, 4)).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16));

        var snow = Blocks.SNOW.defaultBlockState();
        level.setBlockAndUpdate(SPOT.below(), Blocks.PACKED_ICE.defaultBlockState());
        onlyWith(Feature.SNOW_ON_PACKED_ICE, "snow lies on packed ice", () -> snow.canSurvive(level, SPOT));
        level.setBlockAndUpdate(SPOT.below(), Blocks.ICE.defaultBlockState());
        expect.that("snow", "still doesn't lie on ice", !snow.canSurvive(level, SPOT));

        var ice = Blocks.ICE.defaultBlockState();
        onlyWith(Feature.ICE_INNER_FACES, "ice hides its face to brittle ice",
            () -> ice.skipRendering(IceContent.BRITTLE_ICE.get().defaultBlockState(), Direction.UP)
                && Blocks.FROSTED_ICE.defaultBlockState().skipRendering(ice, Direction.UP));
        expect.that("ice", "shows its face to stone", !ice.skipRendering(Blocks.STONE.defaultBlockState(), Direction.UP));
    }

    private long mushrooms() {
        return BlockPos.betweenClosedStream(SPOT.offset(-4, 0, -4), SPOT.offset(4, 1, 4)).filter(pos -> level.getBlockState(pos).is(Blocks.RED_MUSHROOM)).count();
    }

    private void tools() {
        FakePlayer player = ItemsCheck.player(level);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        for (var tool : List.of(Items.IRON_HOE, Items.IRON_SHOVEL)) {
            onlyWith(Feature.SHIELD_BEFORE_TOOLS, tool + " waits for the shield", () -> !changesGrass(player, tool));
            player.setShiftKeyDown(true);
            expect.that(tool.toString(), "works while sneaking", changesGrass(player, tool));
            player.setShiftKeyDown(false);
        }
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        expect.that("hoe", "works without a shield", changesGrass(player, Items.IRON_HOE));
    }

    private boolean changesGrass(FakePlayer player, net.minecraft.world.item.Item tool) {
        level.setBlockAndUpdate(SPOT.below(), Blocks.GRASS_BLOCK.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atBottomCenterOf(SPOT), Direction.UP, SPOT.below(), false)));
        return !level.getBlockState(SPOT.below()).is(Blocks.GRASS_BLOCK);
    }

    private void movement() {
        Mob pig = spawn(level, EntityType.PIG, SPOT);
        onlyWith(Feature.BOUNCIER_BEDS, "bed gives back three quarters", () -> {
            pig.setDeltaMovement(0, -1, 0);
            Blocks.RED_BED.updateEntityMovementAfterFallOn(level, pig);
            return Math.abs(pig.getDeltaMovement().y - 0.75) < 0.001;
        });
        onlyWith(Feature.ENDER_PEARL_MOMENTUM, "pearl stops its thrower", () -> {
            pig.snapTo(Vec3.atBottomCenterOf(SPOT.above(3)));
            pig.setDeltaMovement(0.5, 0.5, 0.5);
            level.setBlockAndUpdate(SPOT.below(), Blocks.STONE.defaultBlockState());
            ThrownEnderpearl pearl = new ThrownEnderpearl(level, pig, new ItemStack(Items.ENDER_PEARL));
            pearl.snapTo(Vec3.atBottomCenterOf(SPOT.above()));
            pearl.setDeltaMovement(0, -1.5, 0);
            level.addFreshEntity(pearl);
            for (int i = 0; i < 5 && !pearl.isRemoved(); i++) {
                pearl.tick();
            }
            expect.that("ender_pearl", "lands", pearl.isRemoved());
            return pig.getDeltaMovement().length() < 0.01;
        });
        pig.discard();
        onlyWith(Feature.SHORTER_STEERING_BOOSTS, "boosts stay under 701 ticks", () -> {
            var steering = new Object() {
                int longest;
            };
            for (int i = 0; i < 300; i++) {
                var ridden = EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
                ridden.boost();
                steering.longest = Math.max(steering.longest, boostTicks(ridden));
            }
            return steering.longest <= 700;
        });
    }

    /** The length is private, but the boost ends after it. */
    private static int boostTicks(net.minecraft.world.entity.animal.pig.Pig pig) {
        for (var value : pig.getEntityData().getNonDefaultValues()) {
            if (value.value() instanceof Integer ticks && ticks >= 140) {
                return ticks;
            }
        }
        return 0;
    }

    private void endermen() {
        Mob enderman = spawn(level, EntityType.ENDERMAN, SPOT);
        BlockPos.betweenClosed(SPOT.offset(-1, -1, -1), SPOT.offset(1, -1, 1)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.BEDROCK.defaultBlockState()));
        onlyWith(Feature.NO_BEDROCK_TELEPORTS, "enderman avoids bedrock",
            () -> EventHooks.onEnderTeleport(enderman, SPOT.getX() + 0.5, SPOT.getY(), SPOT.getZ() + 0.5).isCanceled());
        BlockPos.betweenClosed(SPOT.offset(-1, -1, -1), SPOT.offset(1, -1, 1)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
        var cart = EntityType.MINECART.create(level, EntitySpawnReason.COMMAND);
        cart.snapTo(Vec3.atBottomCenterOf(SPOT));
        level.addFreshEntity(cart);
        onlyWith(Feature.RIDING_ENDERMEN, "projectile hurts a riding enderman", () -> {
            enderman.setHealth(enderman.getMaxHealth());
            enderman.invulnerableTime = 0;
            enderman.startRiding(cart, true, false);
            expect.that("enderman", "rides", enderman.isPassenger());
            enderman.hurtServer(level, level.damageSources().thrown(new Snowball(level, 0, 0, 0, new ItemStack(Items.SNOWBALL)), null), 4);
            return enderman.getHealth() < enderman.getMaxHealth();
        });
        enderman.discard();
        cart.discard();

        // Bedrock is all a shulker finds here, so with the switch on it can't go anywhere.
        BlockPos.betweenClosed(SPOT.offset(-7, -2, -7), SPOT.offset(7, -2, 7)).forEach(pos -> level.setBlock(pos, Blocks.BEDROCK.defaultBlockState(), 2));
        BlockPos.betweenClosed(SPOT.offset(-1, -1, -1), SPOT.offset(1, -1, 1)).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2));
        Mob shulker = spawn(level, EntityType.SHULKER, SPOT.below());
        onlyWith(Feature.NO_BEDROCK_TELEPORTS, "shulker avoids bedrock", () -> {
            BlockPos start = shulker.blockPosition();
            for (int i = 0; i < 300 && shulker.blockPosition().equals(start); i++) {
                shulker.setHealth(5); // below half health one hit in four makes it teleport
                shulker.invulnerableTime = 0;
                shulker.hurtServer(level, level.damageSources().magic(), 1);
            }
            return shulker.blockPosition().equals(start);
        });
        shulker.discard();
        BlockPos.betweenClosed(SPOT.offset(-7, -2, -7), SPOT.offset(7, 2, 7)).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16));
    }

    private FakePlayer vulnerablePlayer() {
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "target")) {
            @Override
            public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
                return false;
            }
        };
        player.setInvulnerable(false); // or no mob sees an enemy in it
        player.snapTo(Vec3.atBottomCenterOf(SPOT));
        return player;
    }

    private void snowballs() {
        FakePlayer player = vulnerablePlayer();
        Snowball ball = new Snowball(level, SPOT.getX(), SPOT.getY(), SPOT.getZ(), new ItemStack(Items.SNOWBALL));
        ball.setDeltaMovement(1, 0, 0);
        onlyWith(Feature.SNOWBALL_KNOCKBACK, "pushes a player the way it flew", () -> {
            player.setDeltaMovement(Vec3.ZERO);
            VanillaTweaks.knockBack(ball, player);
            return player.getDeltaMovement().x > 0.3;
        });
        player.getAbilities().invulnerable = true;
        Config.FEATURES.get(Feature.SNOWBALL_KNOCKBACK).set(true);
        player.setDeltaMovement(Vec3.ZERO);
        VanillaTweaks.knockBack(ball, player);
        expect.that("snowball", "leaves players in creative alone", player.getDeltaMovement().equals(Vec3.ZERO));
        Config.FEATURES.get(Feature.SNOWBALL_KNOCKBACK).set(false);
    }

    private void hoglins() {
        ServerLevel nether = server.getLevel(Level.NETHER);
        var found = nether.findClosestBiome3d(biome -> biome.is(Biomes.CRIMSON_FOREST), new BlockPos(0, 64, 0), 3000, 32, 64);
        expect.that("hoglin", "has a crimson forest to spawn in", found != null);
        if (found == null) {
            return;
        }
        BlockPos at = found.getFirst();
        Difficulty before = server.getWorldData().getDifficulty();
        FakePlayer player = new FakePlayer(nether, new GameProfile(UUID.randomUUID(), "visitor"));
        player.snapTo(Vec3.atBottomCenterOf(at));

        server.setDifficulty(Difficulty.NORMAL, true);
        expect.that("hoglin", "fights back on Normal", fightsBack());
        server.setDifficulty(Difficulty.PEACEFUL, true);
        expect.that("hoglin", "doesn't fight back on Peaceful", !fightsBack());

        nether.addNewPlayer(player);
        long end = System.nanoTime() + 30_000_000_000L;
        server.managedBlock(() -> nether.isPositionEntityTicking(at) && nether.isPositionEntityTicking(at.offset(48, 0, 0)) || System.nanoTime() > end);
        AABB around = new AABB(at).inflate(140);
        var value = Config.FEATURES.get(Feature.PEACEFUL_HOGLINS);
        value.set(false);
        clear(nether, around);
        for (int i = 0; i < 400; i++) {
            nether.tick(() -> true);
        }
        expect.that("hoglin", "doesn't spawn on Peaceful when off", nether.getEntitiesOfClass(Hoglin.class, around).isEmpty());
        value.set(true);
        int ticks = 0;
        while (nether.getEntitiesOfClass(Hoglin.class, around).isEmpty() && ticks++ < 4000) {
            nether.tick(() -> true);
        }
        for (int i = 0; i < 400; i++) {
            nether.tick(() -> true);
        }
        int hoglins = nether.getEntitiesOfClass(Hoglin.class, around).size();
        LOGGER.info("SELFCHECK {} hoglins on Peaceful, the first after {} ticks", hoglins, ticks);
        expect.that("hoglin", "spawns and stays on Peaceful", hoglins > 0);
        expect.that("hoglin", "is the only monster there", nether.getEntitiesOfClass(Mob.class, around,
            mob -> mob.getType().getCategory() == MobCategory.MONSTER && !(mob instanceof Hoglin)).isEmpty());
        expect.that("hoglin", "attacks nobody there", nether.getEntitiesOfClass(Hoglin.class, around,
            hoglin -> hoglin.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)).isEmpty());
        clear(nether, around);
        nether.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        server.setDifficulty(before, true);
    }

    /** In open air, because it has to see who hit it. */
    private boolean fightsBack() {
        FakePlayer player = vulnerablePlayer();
        Hoglin hoglin = EntityType.HOGLIN.create(level, EntitySpawnReason.COMMAND);
        hoglin.setBaby(false);
        hoglin.snapTo(Vec3.atBottomCenterOf(SPOT.east(3)));
        hoglin.hurtServer(level, level.damageSources().playerAttack(player), 1);
        return hoglin.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET);
    }

    private static void clear(ServerLevel level, AABB area) {
        level.getEntitiesOfClass(Mob.class, area).forEach(Entity::discard);
    }

    private static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, BlockPos pos) {
        T mob = type.create(level, EntitySpawnReason.COMMAND);
        mob.snapTo(Vec3.atBottomCenterOf(pos));
        level.addFreshEntity(mob);
        return mob;
    }

    private void light() {
        var light = level.getChunkSource().getLightEngine();
        var done = light.waitForPendingTasks(SPOT.getX() >> 4, SPOT.getZ() >> 4);
        light.tryScheduleUpdate();
        server.managedBlock(done::isDone);
        level.updateSkyBrightness();
    }
}
