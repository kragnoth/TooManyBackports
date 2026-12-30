package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.SulfurContent;
import dev.kragnoth.toomanybackports.SulfurCubes;
import dev.kragnoth.toomanybackports.entity.SulfurCube;
import dev.kragnoth.toomanybackports.entity.SulfurCubeArchetype;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Development only: the Sulfur Cube. Nothing else ticks while this runs, so a tick here is one of this class's. */
final class SulfurCubeCheck {
    private static final BlockPos SPOT = SulfurCheck.SPOT;
    /** A block for every archetype that vanilla blocks can have. */
    private static final Map<String, Item> EXAMPLES = new HashMap<>();

    private SulfurCubeCheck() {
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        ServerLevel level = server.overworld();
        life(level, expect);
        blocks(level, expect);
        archetypes(level, expect);
        explosions(level, expect);
        buckets(level, expect);
        dispensers(level, expect);
        spawning(level, expect);
        SulfurCheck.clear(level);
    }

    private static void that(SelfCheck.Expect expect, String what, boolean ok) {
        expect.that("sulfur_cube", what, ok);
    }

    private static void floor(ServerLevel level, Block block) {
        SulfurCheck.clear(level);
        BlockPos.betweenClosed(SPOT.offset(-7, -1, -7), SPOT.offset(7, -1, 7)).forEach(
            pos -> level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    private static SulfurCube cube(ServerLevel level, boolean baby) {
        SulfurCube cube = SulfurCubes.SULFUR_CUBE.get().create(level, EntitySpawnReason.COMMAND);
        cube.snapTo(SPOT.getX() + 0.5, SPOT.getY(), SPOT.getZ() + 0.5, 0.0F, 0.0F);
        cube.setBaby(baby);
        cube.setSize(baby ? 1 : 2, true);
        level.addFreshEntity(cube);
        return cube;
    }

    private static SulfurCube cube(ServerLevel level, Item block) {
        SulfurCube cube = cube(level, false);
        cube.absorb(new ItemStack(block));
        tick(cube, 5);
        return cube;
    }

    private static void tick(Entity entity, int ticks) {
        for (int i = 0; i < ticks && !entity.isRemoved(); i++) {
            entity.tickCount++;
            entity.tick();
        }
    }

    private static List<SulfurCube> cubes(ServerLevel level) {
        return level.getEntitiesOfClass(SulfurCube.class, new AABB(SPOT).inflate(16.0), Entity::isAlive);
    }

    private static boolean dropped(ServerLevel level, Item item) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(SPOT).inflate(16.0)).stream().anyMatch(entity -> entity.getItem().is(item));
    }

    private static Player player(ServerLevel level, Item held) {
        Player player = ItemsCheck.player(level);
        player.setPos(SPOT.getX() + 0.5, SPOT.getY(), SPOT.getZ() - 1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(held));
        return player;
    }

    private static Player use(ServerLevel level, SulfurCube cube, Item held) {
        Player player = player(level, held);
        player.interactOn(cube, InteractionHand.MAIN_HAND, Vec3.ZERO);
        return player;
    }

    private static void life(ServerLevel level, SelfCheck.Expect expect) {
        floor(level, Blocks.STONE);
        SulfurCube cube = cube(level, false);
        that(expect, "big ones have 8 health and are twice as wide", cube.getMaxHealth() == 8.0F && Math.abs(cube.getBbWidth() - 0.98F) < 0.001F);
        Vec3 start = cube.position();
        boolean hopped = false;
        double far = 0.0;
        for (int i = 0; i < 600; i++) {
            tick(cube, 1);
            hopped |= cube.getY() > start.y + 0.3;
            far = Math.max(far, cube.position().distanceTo(start));
        }
        LogUtils.getLogger().info("SELFCHECK sulfur cube wandered {} blocks", far);
        that(expect, "hops around", hopped && far > 1.0);

        floor(level, Blocks.STONE);
        cube = cube(level, false);
        cube.kill(level);
        cube.remove(Entity.RemovalReason.KILLED);
        List<SulfurCube> children = cubes(level);
        that(expect, "splits into two small ones", children.size() == 2
            && children.stream().allMatch(child -> child.getSize() == 1 && child.isBaby() && child.getMaxHealth() == 4.0F));

        SulfurCube child = children.getFirst();
        int age = child.getAge();
        Item food = BuiltInRegistries.ITEM.getTagOrEmpty(SulfurCubes.FOOD).iterator().next().value();
        use(level, child, food);
        that(expect, "small ones grow when fed", child.getAge() > age);
        that(expect, "small ones take no block", !child.absorb(new ItemStack(Items.STONE)) && !child.hasBlock());
        child.setAge(-1);
        tick(child, 2);
        that(expect, "small ones grow up", !child.isBaby() && child.getSize() == 2 && child.getHealth() == 8.0F);
        SulfurCube other = children.getLast();
        other.kill(level);
        other.remove(Entity.RemovalReason.KILLED);
        that(expect, "small ones don't split", cubes(level).size() == 1);
    }

    private static void blocks(ServerLevel level, SelfCheck.Expect expect) {
        floor(level, Blocks.STONE);
        // A fence, or it would sooner or later hop off the edge.
        BlockPos.betweenClosed(SPOT.offset(-7, 0, -7), SPOT.offset(7, 4, 7)).forEach(pos -> {
            if (Math.abs(pos.getX() - SPOT.getX()) == 7 || Math.abs(pos.getZ() - SPOT.getZ()) == 7) {
                level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        });
        SulfurCube cube = cube(level, false);
        ItemEntity item = new ItemEntity(level, cube.getX() + 3.0, cube.getY(), cube.getZ(), new ItemStack(Items.OAK_PLANKS, 3));
        item.setNoPickUpDelay();
        level.addFreshEntity(item);
        for (int i = 0; i < 600 && !cube.hasBlock(); i++) {
            tick(cube, 1);
        }
        that(expect, "goes to a dropped block and absorbs one", cube.getBlock().is(Items.OAK_PLANKS) && item.getItem().getCount() == 2);
        item.discard();
        tick(cube, 200);
        Vec3 rest = cube.position();
        tick(cube, 200);
        that(expect, "stays where it is with a block", cube.position().distanceTo(rest) < 0.1);
        that(expect, "can only be leashed with a block, and then doesn't despawn", cube.canBeLeashed() && cube.requiresCustomPersistence());

        cube.hurtServer(level, level.damageSources().playerAttack(player(level, Items.AIR)), 4.0F);
        that(expect, "a block protects it from hits", cube.getHealth() == cube.getMaxHealth());
        that(expect, "a hit makes it fly", cube.getDeltaMovement().horizontalDistance() > 0.1);

        Player player = use(level, cube, Items.STONE);
        that(expect, "swaps its block", cube.getBlock().is(Items.STONE) && dropped(level, Items.OAK_PLANKS) && player.getMainHandItem().isEmpty());
        player = use(level, cube, Items.SHEARS);
        that(expect, "shears take the block out", !cube.hasBlock() && dropped(level, Items.STONE) && player.getMainHandItem().getDamageValue() == 1);
        // Items don't tick here, so their own delay would never end.
        level.getEntitiesOfClass(ItemEntity.class, new AABB(SPOT).inflate(16.0)).forEach(ItemEntity::setNoPickUpDelay);
        boolean hops = false;
        for (int i = 0; i < 80; i++) {
            tick(cube, 1);
            hops |= cube.getY() > SPOT.getY() + 0.3;
        }
        that(expect, "doesn't take it straight back", !cube.hasBlock());
        that(expect, "hops by itself again", hops && !cube.canBeLeashed());
        for (int i = 0; i < 900 && !cube.hasBlock(); i++) {
            tick(cube, 1);
        }
        that(expect, "takes one again later", cube.hasBlock());

        floor(level, Blocks.STONE);
        cube = cube(level, Items.STONE);
        cube.kill(level);
        that(expect, "drops its block when it dies", dropped(level, Items.STONE));
    }

    private static void archetypes(ServerLevel level, SelfCheck.Expect expect) {
        Map<String, SulfurCubeArchetype> all = level.registryAccess().lookupOrThrow(SulfurCubeArchetype.REGISTRY).entrySet().stream()
            .collect(Collectors.toMap(entry -> entry.getKey().identifier().getPath(), Map.Entry::getValue));
        that(expect, "all 13 archetypes load", all.size() == 13);
        all.forEach((name, archetype) -> BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(stack -> stack.is(archetype.items())).findFirst()
            .ifPresent(stack -> EXAMPLES.put(name, stack.getItem())));
        that(expect, "all archetypes have blocks", EXAMPLES.size() == 13);
        List<Item> homeless = BuiltInRegistries.ITEM.stream().filter(item -> SulfurCube.canSwallow(new ItemStack(item))
            && all.values().stream().noneMatch(archetype -> new ItemStack(item).is(archetype.items()))).toList();
        LogUtils.getLogger().info("SELFCHECK swallowable without archetype: {}", homeless);
        that(expect, "every swallowable block has an archetype", homeless.isEmpty());

        Map<String, Double> slide = new HashMap<>();
        Map<String, Double> bounce = new HashMap<>();
        Map<String, Double> flight = new HashMap<>();
        EXAMPLES.forEach((name, block) -> {
            floor(level, Blocks.STONE);
            SulfurCube cube = cube(level, block);
            all.get(name).modifiers().forEach(entry -> that(expect, name + " changes " + entry.attribute().getRegisteredName(),
                cube.getAttribute(entry.attribute()).hasModifier(entry.modifier().id())));
            cube.setDeltaMovement(0.3, 0.0, 0.0);
            double x = cube.getX();
            tick(cube, 15);
            slide.put(name, cube.getX() - x);

            floor(level, Blocks.STONE);
            SulfurCube dropped = cube(level, block);
            dropped.setPos(SPOT.getX() + 0.5, SPOT.getY() + 4.0, SPOT.getZ() + 0.5);
            dropped.setDeltaMovement(Vec3.ZERO);
            boolean landed = false;
            double top = 0.0;
            for (int i = 0; i < 200; i++) {
                tick(dropped, 1);
                landed |= dropped.getDeltaMovement().y > 0.0 || dropped.onGround();
                top = landed ? Math.max(top, dropped.getY() - SPOT.getY()) : 0.0;
            }
            bounce.put(name, top);

            floor(level, Blocks.STONE);
            SulfurCube hit = cube(level, block);
            hit.hurtServer(level, level.damageSources().playerAttack(player(level, Items.AIR)), 1.0F);
            flight.put(name, hit.getDeltaMovement().length());
        });
        LogUtils.getLogger().info("SELFCHECK slide={}\nSELFCHECK bounce={}\nSELFCHECK hit={}", slide, bounce, flight);
        that(expect, "bouncy bounces higher than regular", bounce.get("bouncy") > bounce.get("regular") + 0.5);
        that(expect, "sliding ones slide further than regular", slide.get("fast_sliding") > slide.get("regular") * 1.5
            && slide.get("cold") > slide.get("regular") * 1.5);
        that(expect, "sticky doesn't slide", slide.get("sticky") < slide.get("regular"));
        that(expect, "high resistance flies slower when hit", flight.get("high_resistance") < flight.get("regular"));

        floor(level, Blocks.STONE);
        SulfurCube changed = cube(level, EXAMPLES.get("bouncy"));
        double before = changed.getAttributeValue(SulfurCubes.BOUNCINESS);
        use(level, changed, Items.SHEARS);
        that(expect, "loses the effects with the block", before > 0.0 && changed.getAttributeValue(SulfurCubes.BOUNCINESS) == 0.0);

        floor(level, Blocks.STONE);
        SulfurCube hot = cube(level, EXAMPLES.get("hot"));
        LivingEntity pig = SulfurCheck.spawn(level, EntityType.PIG, SPOT);
        float health = pig.getHealth();
        tick(hot, 3);
        that(expect, "hot ones hurt what touches them", pig.getHealth() < health);

        // The cold one stands on ice in a pool and freezes the water around it.
        floor(level, Blocks.STONE);
        BlockPos.betweenClosed(SPOT.offset(-5, 0, -5), SPOT.offset(5, 0, 5)).forEach(pos -> level.setBlock(pos,
            Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        level.setBlockAndUpdate(SPOT, Blocks.PACKED_ICE.defaultBlockState());
        SulfurCube cold = cube(level, false);
        cold.setPos(SPOT.getX() + 0.5, SPOT.getY() + 1.0, SPOT.getZ() + 0.5);
        tick(cold, 3);
        that(expect, "freezes nothing without a cold block", level.getBlockState(SPOT.east(2)).is(Blocks.WATER));
        cold.setPos(SPOT.getX() + 0.5, SPOT.getY() + 1.0, SPOT.getZ() + 0.5);
        cold.setDeltaMovement(Vec3.ZERO);
        cold.absorb(new ItemStack(EXAMPLES.get("cold")));
        tick(cold, 3);
        cold.setPos(SPOT.getX() + 0.5, SPOT.getY() + 1.0, SPOT.getZ() + 1.5);
        tick(cold, 3);
        that(expect, "cold ones freeze water", level.getBlockState(SPOT.east(2)).is(Blocks.FROSTED_ICE));

        for (String name : List.of("regular", "high_resistance")) {
            floor(level, Blocks.STONE);
            BlockPos.betweenClosed(SPOT.offset(-3, 0, -3), SPOT.offset(3, 4, 3)).forEach(pos -> level.setBlock(pos,
                Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            SulfurCube swimmer = cube(level, EXAMPLES.get(name));
            tick(swimmer, 200);
            that(expect, name + (all.get(name).buoyant() ? " floats" : " sinks"), swimmer.getY() > SPOT.getY() + 3.0 == all.get(name).buoyant());
        }
    }

    private static void explosions(ServerLevel level, SelfCheck.Expect expect) {
        floor(level, Blocks.STONE);
        SulfurCube cube = cube(level, Items.STONE);
        use(level, cube, Items.FLINT_AND_STEEL);
        that(expect, "can't be lit with stone", !cube.isPrimed());

        floor(level, Blocks.DIRT);
        cube = cube(level, Items.TNT);
        level.getGameRules().set(GameRules.TNT_EXPLODES, false, level.getServer());
        use(level, cube, Items.FLINT_AND_STEEL);
        that(expect, "can't be lit when TNT is off", !cube.isPrimed());
        level.getGameRules().set(GameRules.TNT_EXPLODES, true, level.getServer());
        Player player = use(level, cube, Items.FLINT_AND_STEEL);
        that(expect, "flint and steel light one with TNT", cube.isPrimed() && player.getMainHandItem().getDamageValue() == 1);
        use(level, cube, Items.SHEARS);
        that(expect, "a lit one keeps its block", cube.hasBlock());
        int fuse = cube.getFuse();
        tick(cube, fuse - 2);
        boolean waited = cube.isAlive();
        tick(cube, 4);
        that(expect, "blows up after its fuse", fuse > 20 && waited && cube.isRemoved() && level.getBlockState(SPOT.below()).isAir());
        that(expect, "leaves no small ones", cubes(level).isEmpty());

        floor(level, Blocks.STONE);
        cube = cube(level, Items.TNT);
        level.setBlockAndUpdate(SPOT.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        tick(cube, 1);
        that(expect, "redstone lights one with TNT", cube.isPrimed());

        floor(level, Blocks.STONE);
        cube = cube(level, Items.TNT);
        cube.hurtServer(level, level.damageSources().explosion(null, null), 1.0F);
        that(expect, "an explosion lights it with a short fuse", cube.isPrimed() && cube.getFuse() < fuse / 2);
    }

    private static SulfurCube reload(ServerLevel level, SulfurCube cube) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        cube.saveWithoutId(output);
        cube.discard();
        SulfurCube loaded = SulfurCubes.SULFUR_CUBE.get().create(level, EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()));
        level.addFreshEntity(loaded);
        tick(loaded, 1);
        return loaded;
    }

    private static void buckets(ServerLevel level, SelfCheck.Expect expect) {
        floor(level, Blocks.STONE);
        SulfurCube cube = reload(level, cube(level, EXAMPLES.get("bouncy")));
        that(expect, "keeps size, block and its effects when saved", cube.getSize() == 2 && !cube.isBaby() && cube.getBlock().is(EXAMPLES.get("bouncy"))
            && cube.getAttributeValue(SulfurCubes.BOUNCINESS) > 0.0);
        cube.setCustomName(net.minecraft.network.chat.Component.literal("Bob"));
        Player player = use(level, cube, Items.BUCKET);
        ItemStack bucket = player.getMainHandItem().copy();
        that(expect, "goes into a bucket", bucket.is(SulfurCubes.BUCKET) && cube.isRemoved());
        that(expect, "the bucket knows the block", bucket.has(SulfurCubes.CONTENT.get())
            && bucket.getTooltipLines(Item.TooltipContext.of(level), player, TooltipFlag.NORMAL).stream()
                .anyMatch(line -> line.getString().contains(new ItemStack(EXAMPLES.get("bouncy")).getHoverName().getString())));

        DispenserBlockEntity dispenser = dispenser(level, bucket);
        fire(level);
        SulfurCube released = cubes(level).stream().findFirst().orElse(null);
        that(expect, "comes out of the bucket the same", released != null && released.getSize() == 2 && released.getBlock().is(EXAMPLES.get("bouncy"))
            && released.fromBucket() && "Bob".equals(released.getName().getString()));
        that(expect, "leaves an empty bucket and no water", dispenser.countItem(Items.BUCKET) == 1 && level.getFluidState(SPOT).isEmpty());

        floor(level, Blocks.STONE);
        SulfurCube baby = cube(level, true);
        baby.setAge(-500);
        bucket = use(level, baby, Items.BUCKET).getMainHandItem();
        boolean picked = bucket.is(SulfurCubes.BUCKET);
        LogUtils.getLogger().info("SELFCHECK small cube in a bucket: {} {}", picked, bucket.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, CustomData.EMPTY));
        that(expect, "small ones don't go into a bucket", !picked && baby.isAlive());
    }

    private static DispenserBlockEntity dispenser(ServerLevel level, ItemStack stack) {
        level.setBlockAndUpdate(SPOT.west(), Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
        DispenserBlockEntity dispenser = (DispenserBlockEntity) level.getBlockEntity(SPOT.west());
        dispenser.setItem(0, stack);
        return dispenser;
    }

    private static void fire(ServerLevel level) {
        level.getBlockState(SPOT.west()).tick(level, SPOT.west(), level.getRandom());
    }

    private static void dispensers(ServerLevel level, SelfCheck.Expect expect) {
        floor(level, Blocks.STONE);
        SulfurCube cube = cube(level, false);
        DispenserBlockEntity dispenser = dispenser(level, new ItemStack(Items.TNT, 2));
        fire(level);
        that(expect, "a dispenser gives it a block", cube.getBlock().is(Items.TNT) && dispenser.getItem(0).getCount() == 1);
        dispenser.setItem(0, new ItemStack(Items.SHEARS));
        fire(level);
        that(expect, "a dispenser shears it", !cube.hasBlock() && dropped(level, Items.TNT));
        cube.absorb(new ItemStack(Items.TNT));
        dispenser.setItem(0, new ItemStack(Items.FLINT_AND_STEEL));
        fire(level);
        that(expect, "a dispenser lights it", cube.isPrimed() && level.getBlockState(SPOT).isAir());
    }

    private static void spawning(ServerLevel level, SelfCheck.Expect expect) {
        SulfurCheck.clear(level);
        var biome = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getValueOrThrow(SulfurContent.CAVES);
        that(expect, "lives in Sulfur Caves", biome.getMobSettings().getMobs(MobCategory.MONSTER).unwrap().stream()
            .anyMatch(entry -> entry.value().type() == SulfurCubes.SULFUR_CUBE.get()));
        that(expect, "can spawn when on", mayAppear(level, EntitySpawnReason.NATURAL));
        Config.FEATURES.get(Feature.SULFUR_CUBE).set(false);
        that(expect, "doesn't spawn when off", !mayAppear(level, EntitySpawnReason.NATURAL) && mayAppear(level, EntitySpawnReason.SPAWN_ITEM_USE));
        Config.FEATURES.get(Feature.SULFUR_CUBE).set(true);
    }

    private static boolean mayAppear(ServerLevel level, EntitySpawnReason reason) {
        return SpawnPlacements.checkSpawnRules(SulfurCubes.SULFUR_CUBE.get(), level, reason, SPOT, level.getRandom());
    }
}
