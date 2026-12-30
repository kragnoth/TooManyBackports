package dev.kragnoth.toomanybackports.devtest;

import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.IceContent;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.block.BrittleIceBlock;
import dev.kragnoth.toomanybackports.block.IcicleBlock;
import dev.kragnoth.toomanybackports.entity.Frostbite;
import dev.kragnoth.toomanybackports.entity.IceBall;
import dev.kragnoth.toomanybackports.entity.ZombieConversion;
import dev.kragnoth.toomanybackports.worldgen.IceCaves;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

/** Development only: cracks ice, grows and drops icicles, freezes things and fights a Frostbite. */
final class IceCheck {
    /** In the chunk ItemsCheck keeps running, with nothing but air around. */
    private static final BlockPos SPOT = new BlockPos(8, 220, 8);

    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final ServerLevel level;
    private final SelfCheck.Expect expect;

    private IceCheck(MinecraftServer server, SelfCheck.Expect expect) {
        this.level = server.overworld();
        this.expect = expect;
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        IceCheck check = new IceCheck(server, expect);
        List.<Runnable>of(check::brittleIce, check::iceCrystal, check::icicle, check::freezing, check::brewing, check::iceBall, check::frostbiteFights,
            check::frostbiteData, check::conversions, check::features).forEach(test -> {
            test.run();
            check.clear();
        });
        check.iceCaves();
    }

    // ---- blocks

    private void brittleIce() {
        BlockState ice = IceContent.BRITTLE_ICE.get().defaultBlockState();
        floor(ice);
        BlockPos center = SPOT.below();
        LivingEntity stray = spawn(EntityType.STRAY, SPOT);
        tick(60);
        expect.that("brittle_ice", "holds a stray", level.getBlockState(center) == ice);
        stray.discard();

        Pig pig = still(spawn(EntityType.PIG, SPOT));
        Block block = ice.getBlock();
        block.stepOn(level, center, level.getBlockState(center), pig);
        block.stepOn(level, center, level.getBlockState(center), pig);
        expect.that("brittle_ice", "cracks once, then rests", age(center) == 1);
        tick(25);
        block.stepOn(level, center, level.getBlockState(center), pig);
        expect.that("brittle_ice", "cracks further later", age(center) == 2);
        level.setBlockAndUpdate(center, ice.setValue(BrittleIceBlock.AGE, 3));
        tick(25);
        block.stepOn(level, center, level.getBlockState(center), pig);
        expect.that("brittle_ice", "breaks at the end", level.isEmptyBlock(center));
        expect.that("brittle_ice", "cracks its neighbors", Direction.Plane.HORIZONTAL.stream().allMatch(side -> age(center.relative(side)) == 1));
        expect.that("brittle_ice", "leaves farther ice alone", age(center.offset(1, 0, 1)) == 0);
        pig.discard();

        floor(ice);
        LivingEntity walker = spawn(EntityType.COW, SPOT);
        expect.that("brittle_ice", "gives way under a cow", tickUntil(400, () -> walker.getY() < SPOT.getY() - 1.5));
        walker.discard();

        ItemStack silk = new ItemStack(Items.IRON_PICKAXE);
        silk.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        expect.that("brittle_ice", "needs silk touch", Block.getDrops(ice, level, SPOT, null, null, new ItemStack(Items.IRON_PICKAXE)).isEmpty()
            && Block.getDrops(ice, level, SPOT, null, null, silk).size() == 1);

        floor(Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(SPOT.east(), Blocks.BLUE_ICE.defaultBlockState());
        level.setBlockAndUpdate(SPOT, Blocks.WATER.defaultBlockState());
        expect.that("brittle_ice", "forms where water touches blue ice", level.getBlockState(SPOT).is(IceContent.BRITTLE_ICE));
        level.setBlockAndUpdate(SPOT, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(SPOT.east(), Blocks.PACKED_ICE.defaultBlockState());
        level.setBlockAndUpdate(SPOT, Blocks.WATER.defaultBlockState());
        expect.that("brittle_ice", "doesn't form at packed ice", level.getBlockState(SPOT).is(Blocks.WATER));
    }

    private void iceCrystal() {
        BlockState crystal = IceContent.ICE_CRYSTAL.get().defaultBlockState();
        level.setBlockAndUpdate(SPOT, Blocks.PACKED_ICE.defaultBlockState());
        for (Direction side : Direction.values()) {
            level.setBlockAndUpdate(SPOT.relative(side), crystal.setValue(AmethystClusterBlock.FACING, side));
        }
        expect.that("ice_crystal", "grows on every side", Direction.stream().allMatch(side -> level.getBlockState(SPOT.relative(side)).is(crystal.getBlock())));
        expect.that("ice_crystal", "glows a little", crystal.getLightEmission(level, SPOT) == 4);
        level.setBlockAndUpdate(SPOT, Blocks.AIR.defaultBlockState());
        expect.that("ice_crystal", "needs support", Direction.stream().allMatch(side -> level.isEmptyBlock(SPOT.relative(side))));
    }

    private void icicle() {
        IcicleBlock block = (IcicleBlock) IceContent.ICICLE.get();
        BlockState hanging = block.defaultBlockState().setValue(IcicleBlock.TIP_DIRECTION, Direction.DOWN);
        BlockPos ceiling = SPOT.above(6);
        BlockPos top = ceiling.below();
        level.setBlockAndUpdate(ceiling, Blocks.PACKED_ICE.defaultBlockState());
        level.setBlockAndUpdate(top, hanging);
        for (int i = 0; i < 10; i++) {
            block.grow(level, top);
        }
        var shape = List.of(DripstoneThickness.BASE, DripstoneThickness.MIDDLE, DripstoneThickness.MIDDLE, DripstoneThickness.FRUSTUM, DripstoneThickness.TIP);
        boolean right = level.isEmptyBlock(top.below(5));
        for (int i = 0; i < 5; i++) {
            BlockState state = level.getBlockState(top.below(i));
            right &= state.is(block) && state.getValue(IcicleBlock.THICKNESS) == shape.get(i);
        }
        expect.that("icicle", "grows five long and no longer, in the right shape", right);

        floor(Blocks.STONE.defaultBlockState());
        LivingEntity husk = still(spawn(EntityType.HUSK, SPOT));
        BlockPos high = ceiling.above(4);
        for (int i = 0; i < 6; i++) {
            level.setBlockAndUpdate(top.below(i), Blocks.AIR.defaultBlockState());
        }
        level.setBlockAndUpdate(ceiling, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(high, Blocks.PACKED_ICE.defaultBlockState());
        level.setBlockAndUpdate(high.below(), hanging);
        float health = husk.getHealth();
        level.setBlockAndUpdate(high, Blocks.AIR.defaultBlockState());
        tick(4);
        boolean fell = !level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(SPOT).inflate(12)).isEmpty();
        expect.that("icicle", "falls when its ceiling is gone", fell && level.isEmptyBlock(high.below()));
        tick(60);
        expect.that("icicle", "hurts whoever is below", !husk.isAlive() || husk.getHealth() < health);
        husk.discard();

        level.setBlockAndUpdate(SPOT, Blocks.PACKED_ICE.defaultBlockState());
        level.setBlockAndUpdate(SPOT.below(), hanging);
        level.setBlockAndUpdate(SPOT.below(3), Blocks.MAGMA_BLOCK.defaultBlockState());
        block.grow(level, SPOT.below());
        expect.that("icicle", "doesn't grow above magma", level.isEmptyBlock(SPOT.below(2)));
        level.setBlockAndUpdate(SPOT.below(3), Blocks.AIR.defaultBlockState());
        block.grow(level, SPOT.below());
        expect.that("icicle", "grows without it", level.getBlockState(SPOT.below(2)).is(block));
        level.setBlockAndUpdate(SPOT.below(3).east(), Blocks.GLOWSTONE.defaultBlockState());
        updateLight();
        boolean melted = tickUntil(200, () -> {
            level.getBlockState(SPOT.below(2)).randomTick(level, SPOT.below(2), level.getRandom());
            return level.isEmptyBlock(SPOT.below(2));
        });
        expect.that("icicle", "melts off in the light", melted && level.getBlockState(SPOT.below()).is(block));

        level.setBlockAndUpdate(SPOT, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(SPOT.above(), block.defaultBlockState());
        LivingEntity faller = spawn(EntityType.HUSK, SPOT.above());
        float before = faller.getHealth();
        block.fallOn(level, level.getBlockState(SPOT.above()), SPOT.above(), faller, 3.0);
        expect.that("icicle", "spikes whoever lands on it", before - faller.getHealth() >= 4);
        faller.discard();
        level.setBlockAndUpdate(SPOT, Blocks.AIR.defaultBlockState());
        tick(3);
        expect.that("icicle", "breaks without a floor", level.isEmptyBlock(SPOT.above()));
    }

    // ---- the effect, the ice ball and the Frostbite

    private void freezing() {
        floor(Blocks.STONE.defaultBlockState());
        Pig pig = still(spawn(EntityType.PIG, SPOT));
        expect.that("freezing", "can be given", pig.addEffect(new MobEffectInstance(IceContent.FREEZING, 400)));
        tick(139);
        expect.that("freezing", "takes seven seconds", pig.getTicksFrozen() > 130 && !pig.isFullyFrozen() && pig.getHealth() == pig.getMaxHealth());
        tick(45);
        expect.that("freezing", "hurts by 1.5", pig.isFullyFrozen() && pig.getMaxHealth() - pig.getHealth() == IceContent.FREEZING_DAMAGE);
        pig.removeEffect(IceContent.FREEZING);
        tick(20);
        expect.that("freezing", "wears off", pig.getTicksFrozen() < 110);
        for (EntityType<? extends LivingEntity> immune : List.of(EntityType.POLAR_BEAR, EntityType.SNOW_GOLEM, EntityType.ZOMBIE, IceContent.FROSTBITE.get())) {
            LivingEntity entity = immune.create(level, EntitySpawnReason.COMMAND);
            expect.that("freezing", "doesn't affect " + immune, !entity.addEffect(new MobEffectInstance(IceContent.FREEZING, 400)));
        }
    }

    private void brewing() {
        PotionBrewing brewing = level.getServer().potionBrewing();
        ItemStack iceBall = new ItemStack(IceContent.ICE_BALL_ITEM.get());
        ItemStack freezing = PotionContents.createItemStack(Items.POTION, IceContent.FREEZING_POTION);
        expect.that("freezing potion", "is brewed from an ice ball", ItemStack.matches(freezing,
            brewing.mix(iceBall, PotionContents.createItemStack(Items.POTION, Potions.AWKWARD))));
        expect.that("freezing potion", "redstone makes it last", brewing.mix(new ItemStack(Items.REDSTONE), freezing).get(DataComponents.POTION_CONTENTS)
            .is(IceContent.LONG_FREEZING_POTION));
        expect.that("freezing potion", "can be made to splash", brewing.mix(new ItemStack(Items.GUNPOWDER), freezing).is(Items.SPLASH_POTION));
        Config.FEATURES.get(Feature.FREEZING_POTIONS).set(false);
        var without = PotionBrewing.bootstrap(level.enabledFeatures(), level.registryAccess());
        long shownWhenOff = shownPotions();
        Config.FEATURES.get(Feature.FREEZING_POTIONS).set(true);
        expect.that("freezing potion", "is in creative tabs only when on", shownWhenOff == 0 && shownPotions() == 8);
        expect.that("freezing potion", "can't be brewed when off", !without.hasMix(PotionContents.createItemStack(Items.POTION, Potions.AWKWARD), iceBall));
    }

    /** Potions, splash and lingering potions and arrows, short and long. */
    private long shownPotions() {
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
        return CreativeModeTabs.allTabs().stream().filter(tab -> tab.getType() == CreativeModeTab.Type.CATEGORY).flatMap(tab -> tab.getDisplayItems().stream())
            .map(stack -> stack.get(DataComponents.POTION_CONTENTS))
            .filter(contents -> contents != null && (contents.is(IceContent.FREEZING_POTION) || contents.is(IceContent.LONG_FREEZING_POTION))).count();
    }

    private void iceBall() {
        floor(Blocks.STONE.defaultBlockState());
        Pig pig = still(spawn(EntityType.PIG, SPOT));
        ItemStack stack = new ItemStack(IceContent.ICE_BALL_ITEM.get());
        IceBall ball = new IceBall(level, SPOT.getX() - 4, SPOT.getY() + 0.5, SPOT.getZ() + 0.5, stack);
        ball.shoot(1.0, 0.02, 0.0, 1.5F, 0.0F);
        level.addFreshEntity(ball);
        tick(8);
        expect.that("ice_ball", "hurts what it hits and breaks", ball.isRemoved() && pig.getMaxHealth() - pig.getHealth() == 2.0F);
        pig.discard();

        level.setBlockAndUpdate(SPOT, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.UP));
        ((DispenserBlockEntity) level.getBlockEntity(SPOT)).setItem(0, stack);
        level.setBlockAndUpdate(SPOT.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        expect.that("ice_ball", "is shot by dispensers", tickUntil(10, () -> !near(IceContent.ICE_BALL.get()).isEmpty()));
    }

    private void frostbiteFights() {
        floor(Blocks.STONE.defaultBlockState());
        Frostbite hitter = spawn(IceContent.FROSTBITE.get(), SPOT.west(2));
        Villager villager = still(spawn(EntityType.VILLAGER, SPOT.east(2)));
        expect.that("frostbite", "walks up to a villager, hits and freezes it", tickUntil(300, () -> villager.hasEffect(IceContent.FREEZING))
            && villager.getHealth() < villager.getMaxHealth());
        hitter.discard();
        villager.discard();

        BlockPos.betweenClosed(SPOT.offset(-7, -1, -3), SPOT.offset(7, -1, 3)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
        Frostbite thrower = spawn(IceContent.FROSTBITE.get(), SPOT.west(6));
        IronGolem golem = still(spawn(EntityType.IRON_GOLEM, SPOT.east(5)));
        thrower.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(IceContent.ICE_BALL_ITEM.get()));
        // On the spot and on hard, where it aims best. Otherwise it walks up and may miss its two or three throws.
        thrower.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.0);
        var difficulty = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.HARD, true);
        boolean[] threw = {false};
        boolean hit = tickUntil(400, () -> {
            threw[0] |= !near(IceContent.ICE_BALL.get()).isEmpty();
            return golem.getHealth() < golem.getMaxHealth() && thrower.distanceTo(golem) > 3.0;
        });
        level.getServer().setDifficulty(difficulty, true);
        expect.that("frostbite", "throws ice balls from afar", threw[0] && hit);
        expect.that("frostbite", "never runs out", thrower.getMainHandItem().is(IceContent.ICE_BALL_ITEM));
    }

    private void frostbiteData() {
        var type = IceContent.FROSTBITE.get();
        var table = level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable().orElseThrow());
        Frostbite frostbite = spawn(type, SPOT);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, frostbite.position())
            .withParameter(LootContextParams.THIS_ENTITY, frostbite).withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
            .create(LootContextParamSets.ENTITY);
        int[] most = {0, 0};
        for (int i = 0; i < 300; i++) {
            for (ItemStack stack : table.getRandomItems(params)) {
                int kind = stack.is(IceContent.ICE_BALL_ITEM) ? 0 : 1;
                most[kind] = Math.max(most[kind], stack.getCount());
            }
        }
        expect.that("frostbite", "drops up to 3 ice balls and 2 rotten flesh", most[0] == 3 && most[1] == 2);
        int armed = 0;
        for (int i = 0; i < 400; i++) {
            Frostbite fresh = type.create(level, EntitySpawnReason.COMMAND);
            fresh.finalizeSpawn(level, level.getCurrentDifficultyAt(SPOT), EntitySpawnReason.NATURAL, null);
            armed += fresh.getMainHandItem().is(IceContent.ICE_BALL_ITEM) ? 1 : 0;
        }
        expect.that("frostbite", "one in four has an ice ball: " + armed + " of 400", armed > 65 && armed < 135);
        var spawns = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.ICE_SPIKES).value().getMobSettings().getMobs(MobCategory.MONSTER);
        expect.that("frostbite", "spawns in Ice Spikes", spawns.unwrap().stream().anyMatch(entry -> entry.value().type() == type && entry.weight() == 25));
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "time set midnight");
        level.updateSkyBrightness();
        BooleanSupplier canSpawn = () -> {
            for (int i = 0; i < 100; i++) {
                if (SpawnPlacements.checkSpawnRules(type, level, EntitySpawnReason.NATURAL, SPOT, level.getRandom())) {
                    return true;
                }
            }
            return false;
        };
        floor(Blocks.STONE.defaultBlockState());
        updateLight();
        expect.that("frostbite", "spawns under the night sky", canSpawn.getAsBoolean());
        Config.FEATURES.get(Feature.FROSTBITE).set(false);
        expect.that("frostbite", "doesn't spawn when off", !canSpawn.getAsBoolean());
        Config.FEATURES.get(Feature.FROSTBITE).set(true);
        BlockPos.betweenClosed(SPOT.offset(-6, 3, -6), SPOT.offset(6, 3, 6)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
        updateLight();
        expect.that("frostbite", "doesn't spawn under a roof elsewhere", !canSpawn.getAsBoolean());
        expect.that("frostbite", "is in the data maps", type.builtInRegistryHolder().getData(NeoForgeDataMaps.PARROT_IMITATIONS) != null
            && type.builtInRegistryHolder().getData(NeoForgeDataMaps.ACCEPTABLE_VILLAGER_DISTANCES) != null);
        expect.that("frostbite", "is a zombie to the tags", type.builtInRegistryHolder().is(EntityTypeTags.ZOMBIES)
            && type.builtInRegistryHolder().is(EntityTypeTags.UNDEAD));
        expect.that("frostbite", "has its advancement", level.getServer().getAdvancements()
            .get(Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, "adventure/what_goes_around_comes_around")) != null);
    }

    private void conversions() {
        pit(Blocks.POWDER_SNOW.defaultBlockState());
        Zombie dressed = spawn(EntityType.ZOMBIE, SPOT);
        dressed.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        tick(ZombieConversion.TICKS_IN_SNOW + ZombieConversion.TICKS_SHAKING + 20);
        expect.that("zombie", "stays one in leather armor", dressed.isAlive() && dressed.isInPowderSnow);
        dressed.discard();
        becomes(EntityType.HUSK, EntityType.ZOMBIE, ZombieConversion.TICKS_IN_SNOW);
        becomes(EntityType.DROWNED, EntityType.ZOMBIE, ZombieConversion.TICKS_IN_SNOW);
        becomes(EntityType.ZOMBIE, IceContent.FROSTBITE.get(), ZombieConversion.TICKS_IN_SNOW);
        Config.FEATURES.get(Feature.FROSTBITE).set(false);
        Zombie zombie = spawn(EntityType.ZOMBIE, SPOT);
        tick(ZombieConversion.TICKS_IN_SNOW + 20);
        expect.that("zombie", "doesn't change when off", !zombie.hasData(IceContent.CONVERSION_TIME));
        Config.FEATURES.get(Feature.FROSTBITE).set(true);
        zombie.discard();
        pit(Blocks.WATER.defaultBlockState());
        becomes(IceContent.FROSTBITE.get(), EntityType.ZOMBIE, ZombieConversion.TICKS_IN_WATER);
    }

    private void becomes(EntityType<? extends Zombie> from, EntityType<? extends Zombie> to, int shakesAfter) {
        Zombie before = spawn(from, SPOT);
        before.setCustomName(Component.literal("tester"));
        tick(shakesAfter - 20);
        boolean early = before.getData(IceContent.IS_CONVERTING);
        tick(40);
        expect.that(from.toString(), "starts to shake", !early && before.getData(IceContent.IS_CONVERTING));
        tick(ZombieConversion.TICKS_SHAKING + 10);
        var after = near(to);
        expect.that(from.toString(), "becomes " + to, before.isRemoved() && after.size() == 1 && after.getFirst().hasCustomName());
        after.forEach(Entity::discard);
    }

    /** One block wide and four deep. */
    private void pit(BlockState filling) {
        BlockPos.betweenClosed(SPOT.offset(-1, -1, -1), SPOT.offset(1, 3, 1)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
        for (int i = 0; i < 4; i++) {
            level.setBlockAndUpdate(SPOT.above(i), filling);
        }
        level.setBlockAndUpdate(SPOT.above(4), Blocks.STONE.defaultBlockState());
    }

    // ---- the biome

    /** Each feature in a room made for it, because one stretch of cave may not have them all. */
    private void features() {
        BlockState ice = Blocks.PACKED_ICE.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos low = SPOT.offset(-20, -20, -20);
        BlockPos high = SPOT.offset(20, 24, 20);
        Runnable room = () -> BlockPos.betweenClosed(low, high)
            .forEach(pos -> level.setBlock(pos, pos.getY() < SPOT.getY() || pos.getY() > SPOT.getY() + 16 ? ice : air, QUIETLY));
        room.run();
        grow("icicle_cluster", SPOT.above(4));
        long hanging = count(low, high, state -> state.is(IceContent.ICICLE) && state.getValue(IcicleBlock.ATTACHED));
        expect.that("icicle_cluster", "hangs from the ceiling: " + hanging, hanging > 10
            && BlockPos.betweenClosedStream(low, high).noneMatch(pos -> level.getBlockState(pos).is(IceContent.ICICLE) && !level.getBlockState(pos).canSurvive(level, pos)));
        room.run();
        long before = count(low, high, state -> state.is(Blocks.PACKED_ICE));
        grow("large_icicle", SPOT.above(4));
        long added = count(low, high, state -> state.is(Blocks.PACKED_ICE)) - before;
        expect.that("large_icicle", "adds ice: " + added, added > 20);

        room.run();
        expect.that("ice_crevasse", "opens in a flat floor", grow("ice_crevasse", SPOT.below()));
        long lid = count(low, high, state -> state.is(IceContent.BRITTLE_ICE));
        long water = count(low, high, state -> state.is(Blocks.WATER));
        boolean tight = BlockPos.betweenClosedStream(low, high).filter(pos -> level.getBlockState(pos).is(Blocks.WATER))
            .allMatch(pos -> Direction.stream().filter(side -> side != Direction.UP).noneMatch(side -> level.isEmptyBlock(pos.relative(side))));
        expect.that("ice_crevasse", "has a lid (" + lid + ") and water (" + water + ") that stays in", lid >= 10 && water > 10 && tight
            && level.getBlockState(SPOT.below()).is(IceContent.BRITTLE_ICE) && level.isEmptyBlock(SPOT.below(2)));
        BlockPos.betweenClosed(low, high).forEach(pos -> level.setBlock(pos, air, QUIETLY));
    }

    private boolean grow(String feature, BlockPos pos) {
        var key = ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, feature));
        return level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(key).value()
            .place(level, level.getChunkSource().getGenerator(), RandomSource.create(26), pos);
    }

    private long count(BlockPos low, BlockPos high, Predicate<BlockState> what) {
        return BlockPos.betweenClosedStream(low, high).filter(pos -> what.test(level.getBlockState(pos))).count();
    }

    private void iceCaves() {
        var with = biomeTable();
        Config.FEATURES.get(Feature.ICE_CAVES).set(false);
        var without = biomeTable();
        Config.FEATURES.get(Feature.ICE_CAVES).set(true);
        expect.that("ice_caves", "is in the overworld", with.stream().filter(IceCheck::isIceCaves).count() == 1);
        with.removeIf(IceCheck::isIceCaves);
        expect.that("ice_caves", "is left out when off, and nothing else changes", without.equals(with));

        long start = System.nanoTime();
        var found = level.findClosestBiome3d(biome -> biome.is(IceCaves.BIOME), new BlockPos(0, 0, 0), 12800, 64, 32);
        expect.that("ice_caves", "exists in a real world", found != null);
        if (found == null) {
            return;
        }
        BlockPos center = found.getFirst();
        Map<Block, Integer> counts = new HashMap<>();
        int blocks = 0;
        int badIcicles = 0;
        List<BlockPos> floors = new ArrayList<>();
        var pos = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - 96; x < center.getX() + 96; x++) {
            for (int z = center.getZ() - 96; z < center.getZ() + 96; z++) {
                boolean solidBelow = false;
                for (int y = level.getMinY(); y < 64; y++) {
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if (level.getBiome(pos).is(IceCaves.BIOME)) {
                        blocks++;
                        counts.merge(state.getBlock(), 1, Integer::sum);
                        badIcicles += state.is(IceContent.ICICLE) && !state.canSurvive(level, pos) ? 1 : 0;
                        if (solidBelow && state.isAir() && floors.size() < 4000) {
                            floors.add(pos.immutable());
                        }
                    }
                    solidBelow = state.is(Blocks.PACKED_ICE) || state.is(Blocks.CALCITE);
                }
            }
        }
        LogUtils.getLogger().info("SELFCHECK ice caves at {} in {} s: {} blocks, {}", center.toShortString(), (System.nanoTime() - start) / 1_000_000_000L,
            blocks, counts.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue().reversed()).limit(40)
                .map(entry -> BuiltInRegistries.BLOCK.getKey(entry.getKey()).getPath() + "=" + entry.getValue()).collect(Collectors.joining(" ")));
        for (Block block : List.of(Blocks.PACKED_ICE, Blocks.CALCITE, Blocks.SNOW, IceContent.ICICLE.get(), IceContent.ICE_CRYSTAL.get(),
            IceContent.BRITTLE_ICE.get(), Blocks.IRON_ORE, Blocks.DEEPSLATE_DIAMOND_ORE)) {
            expect.that("ice_caves", "generates " + block, counts.getOrDefault(block, 0) > 0);
        }
        expect.that("ice_caves", "icicles hang from something", badIcicles == 0);
        for (EntityType<?> type : List.of(IceContent.FROSTBITE.get(), EntityType.STRAY)) {
            expect.that("ice_caves", type + " can spawn in the dark of the caves", floors.stream()
                .anyMatch(floor -> SpawnPlacements.checkSpawnRules(type, level, EntitySpawnReason.NATURAL, floor, level.getRandom())));
        }
    }

    private List<Pair<Climate.ParameterPoint, Holder<Biome>>> biomeTable() {
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        return new ArrayList<>(new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD, biomes).parameters().values());
    }

    private static boolean isIceCaves(Pair<Climate.ParameterPoint, Holder<Biome>> entry) {
        return entry.getSecond().is(IceCaves.BIOME);
    }

    // ---- helpers

    private <T extends Entity> List<? extends T> near(EntityType<T> type) {
        return level.getEntities(type, new AABB(SPOT).inflate(12), entity -> true);
    }

    private static <T extends Mob> T still(T mob) {
        mob.setNoAi(true);
        return mob;
    }

    private void updateLight() {
        var server = level.getServer();
        var light = level.getChunkSource().getLightEngine();
        var done = light.waitForPendingTasks(SPOT.getX() >> 4, SPOT.getZ() >> 4);
        light.tryScheduleUpdate();
        server.managedBlock(done::isDone);
    }

    private int age(BlockPos pos) {
        return level.getBlockState(pos).getValueOrElse(BrittleIceBlock.AGE, -1);
    }

    private void floor(BlockState state) {
        BlockPos.betweenClosed(SPOT.offset(-3, -1, -3), SPOT.offset(3, -1, 3)).forEach(pos -> level.setBlockAndUpdate(pos, state));
    }

    private <T extends LivingEntity> T spawn(EntityType<T> type, BlockPos pos) {
        T entity = type.create(level, EntitySpawnReason.COMMAND);
        entity.snapTo(Vec3.atBottomCenterOf(pos));
        level.addFreshEntity(entity);
        return entity;
    }

    private void tick(int ticks) {
        tickUntil(ticks, () -> false);
    }

    /** Runs the world until something is true. Returns whether it became true in time. */
    private boolean tickUntil(int ticks, BooleanSupplier done) {
        for (int i = 0; i < ticks; i++) {
            level.tick(() -> true);
            if (done.getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    private void clear() {
        level.getEntitiesOfClass(Entity.class, new AABB(SPOT).inflate(24), entity -> !(entity instanceof Player)).forEach(Entity::discard);
        BlockPos.betweenClosed(SPOT.offset(-7, -6, -7), SPOT.offset(7, 20, 7))
            .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        tick(1);
    }
}
