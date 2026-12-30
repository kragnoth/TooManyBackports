package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.SmallItems;
import dev.kragnoth.toomanybackports.SulfurContent;
import dev.kragnoth.toomanybackports.block.GeyserState;
import dev.kragnoth.toomanybackports.block.PotentSulfurBlock;
import dev.kragnoth.toomanybackports.block.SulfurSpikeBlock;
import dev.kragnoth.toomanybackports.worldgen.SulfurSpringFeature;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Development only: spikes, potent sulfur, springs and the Sulfur Caves. */
final class SulfurCheck {
    static final BlockPos SPOT = new BlockPos(8, 230, 8);

    private SulfurCheck() {
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        ServerLevel level = server.overworld();
        ItemsCheck.load(server, level);
        spikes(level, expect);
        geysers(level, expect);
        springs(level, expect);
        caves(server, level, expect);
        SulfurCubeCheck.run(server, expect);
    }

    static void clear(ServerLevel level) {
        BlockPos.betweenClosed(SPOT.offset(-7, -14, -7), SPOT.offset(7, 26, 7)).forEach(
            pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        level.getEntitiesOfClass(Entity.class, new AABB(SPOT).inflate(16.0)).forEach(Entity::discard);
    }

    private static BlockState spike(Direction tip) {
        return SulfurContent.SULFUR_SPIKE.get().defaultBlockState().setValue(SulfurSpikeBlock.TIP_DIRECTION, tip);
    }

    // ---- spikes

    private static void spikes(ServerLevel level, SelfCheck.Expect expect) {
        clear(level);
        SulfurSpikeBlock block = (SulfurSpikeBlock) SulfurContent.SULFUR_SPIKE.get();
        level.setBlockAndUpdate(SPOT.above(), ModBlocks.SULFUR.get().defaultBlockState());
        level.setBlockAndUpdate(SPOT, spike(Direction.DOWN));
        level.setBlockAndUpdate(SPOT.below(), spike(Direction.DOWN));
        expect.that("sulfur_spike", "gets thicker behind its tip", level.getBlockState(SPOT).getValue(SulfurSpikeBlock.THICKNESS) == DripstoneThickness.FRUSTUM);
        level.setBlockAndUpdate(SPOT.below(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(SPOT.below(5), Blocks.STONE.defaultBlockState());

        RandomSource random = RandomSource.create(26);
        for (int i = 0; i < 60; i++) {
            block.tryToGrow(level.getBlockState(SPOT), level, SPOT, random);
        }
        int hanging = 0;
        int standing = 0;
        for (int i = 0; i < 5; i++) {
            BlockState state = level.getBlockState(SPOT.below(i));
            if (state.is(block)) {
                hanging += state.getValue(SulfurSpikeBlock.TIP_DIRECTION) == Direction.DOWN ? 1 : 0;
                standing += state.getValue(SulfurSpikeBlock.TIP_DIRECTION) == Direction.UP ? 1 : 0;
            }
        }
        LogUtils.getLogger().info("SELFCHECK spike grew to {} hanging and {} standing", hanging, standing);
        expect.that("sulfur_spike", "grows down to three blocks and up from the floor", hanging == 3 && standing >= 1);

        clear(level);
        level.setBlockAndUpdate(SPOT.above(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(SPOT, spike(Direction.DOWN));
        for (int i = 0; i < 60; i++) {
            block.tryToGrow(level.getBlockState(SPOT), level, SPOT, random);
        }
        expect.that("sulfur_spike", "only grows under sulfur", level.getBlockState(SPOT.below()).isAir());

        level.setBlockAndUpdate(SPOT.below(), spike(Direction.DOWN));
        level.setBlockAndUpdate(SPOT.above(), Blocks.AIR.defaultBlockState());
        expect.that("sulfur_spike", "falls soon after its support goes", level.getBlockTicks().hasScheduledTick(SPOT, block));
        level.getBlockState(SPOT).tick(level, SPOT, random);
        List<FallingBlockEntity> falling = level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(SPOT).inflate(3.0));
        expect.that("sulfur_spike", "falls block by block", falling.size() == 2 && level.getBlockState(SPOT).isAir());
        LivingEntity victim = spawn(level, EntityType.PIG, SPOT.below(10));
        level.setBlockAndUpdate(SPOT.below(11), Blocks.STONE.defaultBlockState());
        float health = victim.getHealth();
        for (int i = 0; i < 60; i++) {
            falling.stream().filter(entity -> !entity.isRemoved()).forEach(Entity::tick);
        }
        expect.that("sulfur_spike", "hurts what it falls on", victim.getHealth() < health);
        expect.that("sulfur_spike", "breaks when it lands", falling.stream().allMatch(Entity::isRemoved) && level.getBlockState(SPOT.below(10)).isAir());

        clear(level);
        level.setBlockAndUpdate(SPOT.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(SPOT, spike(Direction.UP));
        ThrownTrident trident = new ThrownTrident(level, SPOT.getX() + 0.5, SPOT.getY() + 3.0, SPOT.getZ() + 0.5, new ItemStack(Items.TRIDENT));
        trident.setOwner(ItemsCheck.player(level));
        trident.setDeltaMovement(0.0, -1.5, 0.0);
        for (int i = 0; i < 5; i++) {
            trident.tick();
        }
        expect.that("sulfur_spike", "a trident breaks it", level.getBlockState(SPOT).isAir());
    }

    static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, BlockPos pos) {
        T entity = type.create(level, EntitySpawnReason.COMMAND);
        entity.snapTo(Vec3.atBottomCenterOf(pos));
        level.addFreshEntity(entity);
        return entity;
    }

    // ---- potent sulfur

    private static GeyserState state(ServerLevel level) {
        return level.getBlockState(SPOT).getValue(PotentSulfurBlock.STATE);
    }

    private static void geysers(ServerLevel level, SelfCheck.Expect expect) {
        clear(level);
        String name = "potent_sulfur";
        BlockPos.betweenClosed(SPOT.offset(-3, -1, -3), SPOT.offset(3, 3, 3)).forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2 | 16));
        BlockPos.betweenClosed(SPOT.offset(-2, 1, -2), SPOT.offset(2, 2, 2)).forEach(pos -> level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2 | 16));
        BlockPos.betweenClosed(SPOT.offset(-3, 3, -3), SPOT.offset(3, 3, 3)).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16));
        level.setBlockAndUpdate(SPOT, SulfurContent.POTENT_SULFUR.get().defaultBlockState());
        level.setBlockAndUpdate(SPOT.above(), Blocks.AIR.defaultBlockState());
        expect.that(name, "is dry without water", state(level) == GeyserState.DRY);
        level.setBlockAndUpdate(SPOT.above(), Blocks.WATER.defaultBlockState());
        expect.that(name, "is wet under water", state(level) == GeyserState.WET);

        LivingEntity villager = spawn(level, EntityType.VILLAGER, SPOT.above(2));
        tick(level, 20);
        expect.that(name, "gas causes nausea", villager.hasEffect(MobEffects.NAUSEA));
        villager.discard();

        level.setBlockAndUpdate(SPOT.below(), Blocks.MAGMA_BLOCK.defaultBlockState());
        expect.that(name, "waits over magma", state(level) == GeyserState.DORMANT);
        int wait = tickUntil(level, GeyserState.ERUPTING, 1200);
        int erupt = tickUntil(level, GeyserState.DORMANT, 400);
        int again = tickUntil(level, GeyserState.ERUPTING, 1200);
        LogUtils.getLogger().info("SELFCHECK geyser with 2 water: waits {} ticks, erupts {} ticks, waits {} ticks", wait, erupt, again);
        // Two blocks of water: 10 + (15 to 30) seconds, then 1 + (1 to 2).
        expect.that(name, "erupts in its rhythm", again >= 25 * 20 && again <= 40 * 20 && erupt >= 2 * 20 && erupt <= 3 * 20 && wait <= again + 20);

        LivingEntity pig = spawn(level, EntityType.PIG, SPOT.above(3));
        pig.setDeltaMovement(Vec3.ZERO);
        tick(level, 1);
        expect.that(name, "an eruption pushes up", pig.getDeltaMovement().y > 0.15);
        for (int i = 0; i < 20; i++) {
            tick(level, 1);
        }
        expect.that(name, "but only up to a speed", pig.getDeltaMovement().y < 0.75);

        level.setBlockAndUpdate(SPOT.below(), Blocks.LAVA.defaultBlockState());
        expect.that(name, "never stops over lava", state(level) == GeyserState.CONTINUOUS);
        level.setBlockAndUpdate(SPOT.below(), Blocks.STONE.defaultBlockState());
        expect.that(name, "calms down without heat", state(level) == GeyserState.WET);
        clear(level);
    }

    private static int tickUntil(ServerLevel level, GeyserState wanted, int limit) {
        int ticks = 0;
        for (; ticks < limit && state(level) != wanted; ticks++) {
            tick(level, 1);
        }
        return ticks;
    }

    private static void tick(ServerLevel level, int ticks) {
        for (int i = 0; i < ticks; i++) {
            ((ServerLevelData) level.getLevelData()).setGameTime(level.getGameTime() + 1);
            BlockEntity entity = level.getBlockEntity(SPOT);
            tick(level, entity, level.getBlockState(SPOT));
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> void tick(ServerLevel level, T entity, BlockState state) {
        BlockEntityTicker<T> ticker = (BlockEntityTicker<T>) state.getTicker(level, entity.getType());
        if (ticker != null) {
            ticker.tick(level, SPOT, state, entity);
        }
    }

    // ---- springs and caves

    private static void springs(ServerLevel level, SelfCheck.Expect expect) {
        RandomSource random = RandomSource.create(26);
        BlockPos center = new BlockPos(8, 250, 8);
        int good = 0;
        boolean varied = false;
        for (int i = 0; i < 30; i++) {
            BlockPos.betweenClosed(center.offset(-24, -10, -24), center.offset(24, -1, 24)).forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2 | 16));
            boolean placed = SulfurSpringFeature.placeSpring(level, random, center);
            Map<Block, Integer> counts = count(level, center.offset(-24, -10, -24), center.offset(24, 12, 24));
            BlockState[] spikes = BlockPos.betweenClosedStream(center.offset(-24, -10, -24), center.offset(24, 12, 24)).map(level::getBlockState)
                .filter(state -> state.is(SulfurContent.SULFUR_SPIKE)).toArray(BlockState[]::new);
            varied |= java.util.Arrays.stream(spikes).anyMatch(state -> state.getValue(SulfurSpikeBlock.THICKNESS) != DripstoneThickness.TIP);
            good += placed && counts.containsKey(SulfurContent.POTENT_SULFUR.get()) && counts.containsKey(ModBlocks.SULFUR.get())
                && counts.containsKey(Blocks.WATER) && counts.containsKey(Blocks.TUFF) ? 1 : 0;
            BlockPos.betweenClosed(center.offset(-24, -10, -24), center.offset(24, 12, 24)).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16));
        }
        expect.that("sulfur_spring", "all 30 have water, tuff, sulfur and potent sulfur, not " + good, good == 30);
        expect.that("sulfur_spring", "blocks keep their states", varied);
    }

    private static Map<Block, Integer> count(ServerLevel level, BlockPos from, BlockPos to) {
        Map<Block, Integer> counts = new HashMap<>();
        BlockPos.betweenClosed(from, to).forEach(pos -> counts.merge(level.getBlockState(pos).getBlock(), 1, Integer::sum));
        return counts;
    }

    private static boolean inBiomeTable(MinecraftServer server) {
        var biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
        return new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD, biomes).parameters().values().stream()
            .anyMatch(entry -> entry.getSecond().is(SulfurContent.CAVES));
    }

    private static void caves(MinecraftServer server, ServerLevel level, SelfCheck.Expect expect) {
        String name = "sulfur_caves";
        expect.that(name, "is in the overworld", inBiomeTable(server));
        Config.FEATURES.get(Feature.SULFUR_CAVES).set(false);
        expect.that(name, "is left out when off", !inBiomeTable(server));
        Config.FEATURES.get(Feature.SULFUR_CAVES).set(true);

        var found = level.findClosestBiome3d(biome -> biome.is(SulfurContent.CAVES), new BlockPos(0, 0, 0), 6400, 32, 32);
        expect.that(name, "exists in a real world", found != null);
        if (found == null) {
            return;
        }
        BlockPos center = found.getFirst();
        Map<Block, Integer> inside = new HashMap<>();
        int springs = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - 64; x < center.getX() + 64; x++) {
            for (int z = center.getZ() - 64; z < center.getZ() + 64; z++) {
                level.getChunk(x >> 4, z >> 4);
                for (int y = level.getMinY(); y < 120; y++) {
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if (state.isAir()) {
                        continue;
                    }
                    if (level.getBiome(pos).is(SulfurContent.CAVES)) {
                        inside.merge(state.getBlock(), 1, Integer::sum);
                    } else if (state.is(SulfurContent.POTENT_SULFUR)) {
                        springs++;
                    }
                }
            }
        }
        List<Block> blocks = List.of(ModBlocks.SULFUR.get(), ModBlocks.CINNABAR.get(), SulfurContent.POTENT_SULFUR.get(), SulfurContent.SULFUR_SPIKE.get());
        LogUtils.getLogger().info("SELFCHECK caves at {}: {}, stone={} deepslate={} water={} lichen={}, potent sulfur outside={}", center.toShortString(),
            blocks.stream().map(block -> block.getDescriptionId() + "=" + inside.getOrDefault(block, 0)).toList(), inside.getOrDefault(Blocks.STONE, 0),
            inside.getOrDefault(Blocks.DEEPSLATE, 0), inside.getOrDefault(Blocks.WATER, 0), inside.getOrDefault(Blocks.GLOW_LICHEN, 0), springs);
        for (Block block : blocks) {
            expect.that(name, "generates " + block, inside.getOrDefault(block, 0) > 0);
        }

        int here = chestsWithBounce(level, center);
        int elsewhere = chestsWithBounce(level, new BlockPos(0, 300, 0));
        LogUtils.getLogger().info("SELFCHECK bounce in {} of 1000 mineshaft chests in the caves, {} elsewhere", here, elsewhere);
        // Three rolls of one in six.
        expect.that("music_disc_bounce", "is in mineshaft chests of the Sulfur Caves only", here > 360 && here < 480 && elsewhere == 0);
    }

    private static int chestsWithBounce(ServerLevel level, BlockPos pos) {
        var key = ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/abandoned_mineshaft"));
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos)).create(LootContextParamSets.CHEST);
        int found = 0;
        for (int i = 0; i < 1000; i++) {
            found += level.getServer().reloadableRegistries().getLootTable(key).getRandomItems(params).stream()
                .anyMatch(stack -> stack.is(SmallItems.MUSIC_DISC_BOUNCE)) ? 1 : 0;
        }
        return found;
    }
}
