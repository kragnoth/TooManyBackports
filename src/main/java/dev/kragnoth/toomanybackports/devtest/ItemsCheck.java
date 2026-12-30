package dev.kragnoth.toomanybackports.devtest;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.SmallItems;
import dev.kragnoth.toomanybackports.block.StrawBedBlock;
import dev.kragnoth.toomanybackports.entity.Cushion;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Development only: sits on cushions, sleeps in straw beds and opens igloo chests. */
final class ItemsCheck {
    private static final BlockPos SPOT = new BlockPos(8, 200, 8);

    private ItemsCheck() {
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        ServerLevel level = server.overworld();
        load(server, level);
        cushions(level, player(level), expect);
        cushionPlaces(level, player(level), expect);
        strawBed(server, level, expect);
        discs(level, expect);
        for (var item : List.<net.minecraft.world.level.ItemLike>of(ModBlocks.WOOL_STAIRS.get(DyeColor.RED), ModBlocks.WOOL_SLABS.get(DyeColor.RED), SmallItems.CUSHIONS.get(DyeColor.RED))) {
            expect.that(item.toString(), "burns as fuel", new ItemStack(item).getBurnTime(null, server.fuelValues()) >= 50);
        }
    }

    private static void cushions(ServerLevel level, FakePlayer player, SelfCheck.Expect expect) {
        level.setBlockAndUpdate(SPOT.below(), Blocks.STONE.defaultBlockState());
        AABB around = new AABB(SPOT).inflate(1.0);
        for (DyeColor color : DyeColor.values()) {
            String name = color.getName() + "_cushion";
            ItemStack stack = new ItemStack(SmallItems.CUSHIONS.get(color).get(), 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var click = new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(SPOT), Direction.UP, SPOT.below(), false));
            stack.useOn(click);
            stack.useOn(click);
            var placed = level.getEntitiesOfClass(Cushion.class, around);
            expect.that(name, "can be placed once per spot", placed.size() == 1 && stack.getCount() == 1);
            if (placed.size() != 1) {
                continue;
            }
            Cushion cushion = placed.getFirst();
            expect.that(name, "has its color and lies on the block", cushion.getColor() == color && cushion.getY() == SPOT.getY() && cushion.survives());
            // FakePlayer refuses to ride anything, so a pig sits down.
            var pig = net.minecraft.world.entity.EntityType.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            pig.snapTo(cushion.position());
            level.addFreshEntity(pig);
            expect.that(name, "can be sat on", pig.startRiding(cushion) && pig.getY() > SPOT.getY() - 1);
            pig.discard();
            level.setBlockAndUpdate(SPOT.below(), Blocks.AIR.defaultBlockState());
            expect.that(name, "needs something below", !cushion.survives());
            level.setBlockAndUpdate(SPOT.below(), Blocks.STONE.defaultBlockState());
            cushion.hurtServer(level, level.damageSources().generic(), 1.0F);
            var drops = level.getEntitiesOfClass(ItemEntity.class, around);
            expect.that(name, "breaks into its item", cushion.isRemoved() && drops.size() == 1
                && drops.getFirst().getItem().is(SmallItems.CUSHIONS.get(color)));
            drops.forEach(ItemEntity::discard);
        }
        level.setBlockAndUpdate(SPOT.below(), Blocks.AIR.defaultBlockState());
    }

    private static void cushionPlaces(ServerLevel level, FakePlayer player, SelfCheck.Expect expect) {
        BlockPos below = SPOT.below();
        // Where it ends up on lower and hollow blocks. The player looks into the hopper from above.
        player.snapTo(SPOT.getX() + 0.5, SPOT.getY() + 0.5, SPOT.getZ() + 0.5);
        var places = java.util.Map.of(Blocks.STONE_SLAB, 0.5, Blocks.HOPPER, 0.6875, Blocks.CAULDRON, 0.25, Blocks.CYAN_CARPET, 0.0625);
        places.forEach((block, height) -> {
            level.setBlock(below, block.defaultBlockState(), 2 | 16);
            // Aim like a player does, because hollow blocks have a different shape for clicking.
            Vec3 eye = player.getEyePosition();
            var hit = level.clip(new ClipContext(eye, eye.add(0.0, -5.0, 0.0), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            Cushion cushion = place(level, player, hit.getLocation().y);
            expect.that("cushion", "lies at height " + height + " on " + block + ", got " + (cushion == null ? "none" : cushion.getY() - below.getY()),
                cushion != null && Math.abs(cushion.getY() - below.getY() - height) < 1.0E-4);
            if (cushion != null) {
                cushion.discard();
            }
        });
        level.setBlock(below, Blocks.STONE.defaultBlockState(), 2 | 16);
        level.setBlock(SPOT, Blocks.STONE.defaultBlockState(), 2 | 16);
        expect.that("cushion", "doesn't fit inside a block", place(level, player, SPOT.getY()) == null);
        level.setBlock(SPOT, Blocks.AIR.defaultBlockState(), 2 | 16);
        for (var hazard : List.of(Blocks.FIRE, Blocks.LAVA)) {
            Cushion cushion = place(level, player, SPOT.getY());
            level.setBlock(SPOT, hazard.defaultBlockState(), 2 | 16);
            for (int i = 0; i <= 100; i++) {
                cushion.tick();
                cushion.tickCount++;
            }
            expect.that("cushion", "burns in " + hazard, cushion.isRemoved());
            level.setBlock(SPOT, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        Cushion pushed = place(level, player, SPOT.getY());
        pushed.move(net.minecraft.world.entity.MoverType.PISTON, new Vec3(0.5, 0.0, 0.0));
        expect.that("cushion", "breaks when a piston moves it", pushed.isRemoved());
        ItemStack stack = new ItemStack(SmallItems.CUSHIONS.get(DyeColor.RED).get());
        stack.set(SmallItems.CUSHION_COLOR.get(), DyeColor.LIME);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Cushion recolored = placeHeld(level, player, SPOT.getY());
        expect.that("cushion", "takes the color its item's data says", recolored != null && recolored.get(SmallItems.CUSHION_COLOR.get()) == DyeColor.LIME);
        if (recolored != null) {
            recolored.discard();
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(SPOT).inflate(3.0)).forEach(ItemEntity::discard);
        level.setBlock(below, Blocks.AIR.defaultBlockState(), 2 | 16);
    }

    private static Cushion place(ServerLevel level, FakePlayer player, double y) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SmallItems.CUSHIONS.get(DyeColor.RED).get()));
        return placeHeld(level, player, y);
    }

    private static Cushion placeHeld(ServerLevel level, FakePlayer player, double y) {
        Vec3 clicked = new Vec3(SPOT.getX() + 0.5, y, SPOT.getZ() + 0.5);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(clicked, Direction.UP, SPOT.below(), false)));
        return level.getEntitiesOfClass(Cushion.class, new AABB(SPOT).inflate(1.0)).stream().findFirst().orElse(null);
    }

    private static void strawBed(MinecraftServer server, ServerLevel level, SelfCheck.Expect expect) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set midnight");
        level.updateSkyBrightness();
        expect.that("straw_bed", "test runs at night", level.isDarkOutside());
        FakePlayer player = player(level);
        BlockPos head = placeBed(level);
        use(level, player);
        expect.that("straw_bed", "can be slept in", player.isSleeping());
        expect.that("straw_bed", "sleeper lies on the straw", player.getY() == head.getY() + StrawBedBlock.SLEEP_HEIGHT);
        expect.that("straw_bed", "doesn't set the spawn point", player.getRespawnConfig() == null);
        expect.that("straw_bed", "has its stat", Stats.CUSTOM.contains(SmallItems.SLEEP_IN_STRAW_BED.get()));
        player.stopSleeping();
        expect.that("straw_bed", "is gone after one night", level.isEmptyBlock(head) && level.isEmptyBlock(SPOT));
        expect.that("straw_bed", "drops nothing then", level.getEntitiesOfClass(ItemEntity.class, new AABB(SPOT).inflate(3.0)).isEmpty());

        // The test is only worth something if a real bed does set it.
        level.setBlockAndUpdate(SPOT, Blocks.RED_BED.defaultBlockState());
        level.setBlockAndUpdate(SPOT.relative(level.getBlockState(SPOT).getValue(BedBlock.FACING)),
            Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        use(level, player);
        expect.that("red_bed", "still sets the spawn point", player.getRespawnConfig() != null);
        player.stopSleeping();
        level.setBlockAndUpdate(SPOT, Blocks.AIR.defaultBlockState());

        ServerLevel nether = server.getLevel(Level.NETHER);
        nether.getChunkAt(SPOT);
        nether.setBlockAndUpdate(SPOT.below(), Blocks.DIRT.defaultBlockState());
        BlockPos netherHead = placeBed(nether);
        use(nether, player(nether));
        expect.that("straw_bed", "falls apart in the Nether", nether.isEmptyBlock(netherHead) && nether.isEmptyBlock(SPOT));
        expect.that("straw_bed", "doesn't explode in the Nether", nether.getBlockState(SPOT.below()).is(Blocks.DIRT));
    }

    private static BlockPos placeBed(ServerLevel level) {
        var foot = SmallItems.STRAW_BED.get().defaultBlockState();
        BlockPos head = SPOT.relative(foot.getValue(BedBlock.FACING));
        level.setBlock(SPOT, foot, 2 | 16);
        level.setBlock(head, foot.setValue(BedBlock.PART, BedPart.HEAD), 2 | 16);
        return head;
    }

    private static void use(ServerLevel level, FakePlayer player) {
        level.getBlockState(SPOT).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(SPOT), Direction.UP, SPOT, false));
    }

    private static void discs(ServerLevel level, SelfCheck.Expect expect) {
        var songs = level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG);
        for (var disc : List.of(SmallItems.MUSIC_DISC_BOUNCE, SmallItems.MUSIC_DISC_FLURRY)) {
            var song = JukeboxSong.fromStack(new ItemStack(disc.get()));
            expect.that(disc.toString(), "plays its song", song.isPresent() && song.get().value().soundEvent().isBound()
                && song.get().unwrapKey().map(key -> songs.get(key).isPresent()).orElse(false));
        }
        expect.that("music_disc_flurry", "is in about 30% of igloo chests", Math.abs(chestsWith(level, "igloo_chest", SmallItems.MUSIC_DISC_FLURRY) - 300) < 60);
        expect.that("chiseled_soulshale", "is in about 23% of ancient city chests",
            Math.abs(chestsWith(level, "ancient_city", ModBlocks.CHISELED_SOULSHALE) - 230) < 60);
    }

    /** How many of 1000 chests have the item. */
    private static int chestsWith(ServerLevel level, String chest, net.minecraft.world.level.ItemLike item) {
        var key = ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/" + chest));
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
        int found = 0;
        for (int i = 0; i < 1000; i++) {
            found += level.getServer().reloadableRegistries().getLootTable(key).getRandomItems(params).stream()
                .anyMatch(stack -> stack.is(item.asItem())) ? 1 : 0;
        }
        LogUtils.getLogger().info("SELFCHECK {} in {} of 1000 {} chests", item.asItem(), found, chest);
        return found;
    }

    static FakePlayer player(ServerLevel level) {
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "tester"));
        player.snapTo(Vec3.atBottomCenterOf(SPOT));
        return player;
    }

    /** Entities only show up in chunks that are fully running. */
    static void load(MinecraftServer server, ServerLevel level) {
        level.setChunkForced(SPOT.getX() >> 4, SPOT.getZ() >> 4, true);
        long end = System.nanoTime() + 20_000_000_000L;
        server.managedBlock(() -> level.isPositionEntityTicking(SPOT) || System.nanoTime() > end);
    }
}
