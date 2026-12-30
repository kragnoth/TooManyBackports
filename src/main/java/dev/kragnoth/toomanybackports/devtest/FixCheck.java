package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.nbt.IntTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Development only: shows each bug with its fix off and none with it on, and compares structure searches both ways. */
final class FixCheck {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final BlockPos SPOT = new BlockPos(8, 240, 8);
    private static final int PLACES = 20;

    private final MinecraftServer server;
    private final ServerLevel level;
    private final SelfCheck.Expect expect;

    private FixCheck(MinecraftServer server, SelfCheck.Expect expect) {
        this.server = server;
        this.level = server.overworld();
        this.expect = expect;
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        ItemsCheck.load(server, server.overworld());
        FixCheck check = new FixCheck(server, expect);
        check.structures();
        check.featureOrder();
        check.furnace();
        check.inhabitedTime();
        check.regionFiles();
        check.entities();
    }

    static void onlyWith(SelfCheck.Expect expect, Feature feature, String what, BooleanSupplier test) {
        var value = Config.FEATURES.get(feature);
        boolean before = value.get();
        value.set(true);
        expect.that(feature.name(), what + " when on", test.getAsBoolean());
        value.set(false);
        expect.that(feature.name(), "not: " + what + ", when off", !test.getAsBoolean());
        value.set(before);
    }

    /** Every structure in the dimensions it can be in, those of other mods too. */
    private void structures() {
        var structures = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var value = Config.FEATURES.get(Feature.FASTER_STRUCTURE_SEARCH);
        for (var key : List.of(Level.OVERWORLD, Level.NETHER, Level.END)) {
            ServerLevel dimension = server.getLevel(key);
            var biomes = dimension.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
            var possible = structures.listElements().filter(structure -> structure.value().biomes().stream().anyMatch(biomes::contains)).toList();
            long[] nanos = new long[2];
            List<List<String>> found = List.of(new ArrayList<>(), new ArrayList<>());
            RandomSource random = RandomSource.create(77);
            for (var structure : possible) {
                for (int i = 0; i < PLACES; i++) {
                    // Both ways at every place, taking turns at going first.
                    ChunkPos chunk = new ChunkPos(random.nextInt(4000) - 2000, random.nextInt(4000) - 2000);
                    for (int turn = 0; turn < 2; turn++) {
                        int on = (i + turn) % 2;
                        value.set(on == 1);
                        long start = System.nanoTime();
                        var context = new Structure.GenerationContext(server.registryAccess(), dimension.getChunkSource().getGenerator(),
                            dimension.getChunkSource().getGenerator().getBiomeSource(), dimension.getChunkSource().randomState(),
                            server.getStructureManager(), dimension.getSeed(), chunk, dimension, structure.value().biomes()::contains);
                        var stub = structure.value().findValidGenerationPoint(context);
                        nanos[on] += System.nanoTime() - start;
                        found.get(on).add(structure.key().identifier() + " " + chunk + " " + stub.map(at -> at.position() + " "
                            + at.getPiecesBuilder().build().pieces().stream().map(piece -> piece.getBoundingBox().toString()).toList().hashCode()).orElse("no"));
                    }
                }
            }
            value.set(true);
            LOGGER.info("SELFCHECK {} structures in {}: {} found, {} ms without and {} ms with the faster search", possible.size(), key.identifier().getPath(),
                found.get(0).stream().filter(place -> !place.endsWith(" no")).count(), nanos[0] / 1_000_000, nanos[1] / 1_000_000);
            expect.that(key.identifier().getPath(), "has structures to find", !found.get(0).stream().allMatch(place -> place.endsWith(" no")));
            expect.that(key.identifier().getPath(), "same structures either way", found.get(0).equals(found.get(1)));
        }
    }

    private void featureOrder() {
        var features = server.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE).listElements().toList();
        PlacedFeature one = features.get(0).value();
        PlacedFeature twin = new PlacedFeature(one.feature(), List.copyOf(one.placement()));
        PlacedFeature other = features.stream().map(Holder::value).filter(feature -> !feature.equals(one)).findFirst().orElseThrow();
        expect.that("feature order", "twins are equal", one.equals(twin) && one != twin);
        List<List<PlacedFeature>> biomes = List.of(List.of(one, other), List.of(other, twin));
        onlyWith(expect, Feature.FEATURE_ORDER, "twins make no cycle", () -> sorts(biomes));
        expect.that("feature order", "a real cycle is still found", !sorts(List.of(List.of(one, other), List.of(other, one))));
    }

    private static boolean sorts(List<List<PlacedFeature>> biomes) {
        try {
            FeatureSorter.buildFeaturesPerStep(biomes, biome -> List.of(HolderSet.direct(Holder::direct, biome)), true);
            return true;
        } catch (IllegalStateException cycle) {
            return false;
        }
    }

    private void furnace() {
        level.setBlock(SPOT, Blocks.FURNACE.defaultBlockState(), Block.UPDATE_CLIENTS);
        var furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(SPOT);
        for (String recipe : List.of("stone", "stick")) {
            server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace(recipe))).ifPresent(furnace::setRecipeUsed);
        }
        onlyWith(expect, Feature.FURNACE_RECIPES, "a crafting recipe in a furnace is ignored", () -> {
            try {
                return furnace.getRecipesToAwardAndPopExperience(level, Vec3.atCenterOf(SPOT)).size() == 1;
            } catch (ClassCastException e) {
                return false;
            }
        });
        level.setBlock(SPOT, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private void inhabitedTime() {
        ServerChunkCache chunks = level.getChunkSource();
        var player = ItemsCheck.player(level);
        level.addNewPlayer(player);
        var chunk = level.getChunkAt(SPOT);
        for (int i = 0; i < 20; i++) {
            chunks.tick(() -> true, true); // until the chunk is near a player
        }
        onlyWith(expect, Feature.INHABITED_TIME, "the first tick counts as one", () -> {
            set(chunks, "lastInhabitedUpdate", level.getGameTime() - 1_000_000);
            long before = chunk.getInhabitedTime();
            chunks.tick(() -> true, true);
            long passed = chunk.getInhabitedTime() - before;
            expect.that("inhabited time", "goes up", passed > 0);
            return passed == 1;
        });
        level.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
    }

    private static void set(Object object, String name, long value) {
        try {
            Field field = object.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.setLong(object, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void regionFiles() {
        int[] region = {4000};
        onlyWith(expect, Feature.EMPTY_REGION_FILES, "looking for a chunk makes no file", () -> {
            int x = region[0]++;
            level.getChunkSource().chunkScanner().scanChunk(new ChunkPos(x << 5, 0), new CollectFields(new FieldSelector(IntTag.TYPE, "DataVersion"))).join();
            return regionFiles("r." + x + ".0.mca") == 0;
        });
        // What is saved can still be read, before and after the file exists.
        ChunkPos pos = new ChunkPos(5000 << 5, 0);
        var map = level.getChunkSource().chunkMap;
        expect.that("region files", "nothing to read at first", map.read(pos).join().isEmpty());
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", 1);
        map.write(pos, () -> tag).join();
        map.synchronize(true).join();
        expect.that("region files", "saved chunk is there", map.read(pos).join().filter(tag::equals).isPresent() && regionFiles("r.5000.0.mca") == 1);
    }

    private long regionFiles(String name) {
        try (var files = Files.walk(server.getWorldPath(LevelResource.ROOT))) {
            return files.map(Path::getFileName).filter(file -> file.toString().equals(name)).count();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private void entities() {
        for (var type : List.of(EntityType.FIREBALL, EntityType.SMALL_FIREBALL, EntityType.DRAGON_FIREBALL, EntityType.WITHER_SKULL)) {
            onlyWith(expect, Feature.LOST_FIREBALLS, type + " ends above the world", () -> flies(type, level.getMaxY() + 40));
            expect.that(type.toString(), "flies on inside the world", !flies(type, level.getMaxY() - 5));
        }

        LivingEntity[] owner = {EntityType.PIG.create(server.getLevel(Level.NETHER), EntitySpawnReason.COMMAND)};
        Wolf wolf = new Wolf(EntityType.WOLF, level) {
            @Override
            public LivingEntity getOwner() {
                return owner[0];
            }
        };
        wolf.snapTo(Vec3.atBottomCenterOf(SPOT));
        owner[0].snapTo(Vec3.atBottomCenterOf(SPOT.offset(50, 0, 0)));
        onlyWith(expect, Feature.PETS_AND_PORTALS, "a pet waits for its owner in another dimension", () -> !wolf.shouldTryTeleportToOwner());
        owner[0] = EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
        owner[0].snapTo(Vec3.atBottomCenterOf(SPOT.offset(50, 0, 0)));
        expect.that("wolf", "still follows its owner in the same dimension", wolf.shouldTryTeleportToOwner());

        var player = ItemsCheck.player(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        player.setShiftKeyDown(false);
        onlyWith(expect, Feature.VILLAGER_SHEARING, "a villager keeps what it shows", () -> {
            var villager = EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
            villager.snapTo(Vec3.atBottomCenterOf(SPOT));
            villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.SADDLE)); // anything shears can take
            villager.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
            player.interactOn(villager, InteractionHand.MAIN_HAND, Vec3.ZERO);
            return !villager.getMainHandItem().isEmpty() && !villager.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        });
    }

    private boolean flies(EntityType<? extends AbstractHurtingProjectile> type, int height) {
        var ball = type.create(level, EntitySpawnReason.COMMAND);
        ball.snapTo(new Vec3(SPOT.getX(), height, SPOT.getZ()));
        ball.setDeltaMovement(0, 0.1, 0);
        ball.tick();
        return ball.isRemoved();
    }
}
