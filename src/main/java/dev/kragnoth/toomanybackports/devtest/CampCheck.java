package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Camps;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.ModBlocks;
import dev.kragnoth.toomanybackports.SmallItems;
import dev.kragnoth.toomanybackports.TooManyBackports;
import dev.kragnoth.toomanybackports.entity.Cushion;
import dev.kragnoth.toomanybackports.worldgen.StructureSearch;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.FeaturePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DataPackRegistriesHooks;

/** Development only: builds every abandoned camp on a platform, finds real ones, and follows the maps from their chests. */
final class CampCheck {
    private static final int ROUNDS = 8;
    private static final int REACH = 80;
    private static final int GROUND = 200;
    private static final BlockPos CENTER = new BlockPos(8, GROUND, 8);
    private static final Block[] TENT = {Blocks.CAMPFIRE, Blocks.BARREL, Blocks.CHEST};

    private final MinecraftServer server;
    private final ServerLevel level;
    private final SelfCheck.Expect expect;

    private CampCheck(MinecraftServer server, SelfCheck.Expect expect) {
        this.server = server;
        this.level = server.overworld();
        this.expect = expect;
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        CampCheck check = new CampCheck(server, expect);
        check.templates();
        check.pools();
        check.camps();
        check.switchedOff();
        check.realCamp();
        check.loot();
        check.searchTimes();
        check.cloning();
        check.notGeneratedWhenOff();
    }

    // ---- files

    /** Compares each file with what the game made of it, because it turns blocks it can't read into air without a word. */
    private void templates() {
        int templates = 0;
        long blocks = 0;
        var pools = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        for (var file : server.getResourceManager().listResources("structure/abandoned_camp", id -> id.getNamespace().equals(TooManyBackports.MOD_ID)).entrySet()) {
            String name = file.getKey().getPath().replaceFirst("^structure/", "").replaceFirst("\\.nbt$", "");
            CompoundTag source;
            try (var in = file.getValue().open()) {
                source = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            } catch (IOException e) {
                expect.that(name, "can be read", false);
                continue;
            }
            CompoundTag loaded = level.getStructureManager().get(id(name)).orElseThrow().save(new CompoundTag());
            Map<String, Integer> wanted = blockCounts(source);
            expect.that(name, "loads every block", wanted.equals(blockCounts(loaded)));
            int solid = wanted.entrySet().stream().filter(e -> !e.getKey().endsWith(":air")).mapToInt(Map.Entry::getValue).sum();
            expect.that(name, "isn't just air", solid > 10);
            blocks += solid;
            templates++;
            for (var tag : loaded.getListOrEmpty("blocks")) {
                CompoundTag nbt = tag.asCompound().orElseThrow().getCompoundOrEmpty("nbt");
                nbt.read("pool", Identifier.CODEC).ifPresent(pool ->
                    expect.that(name, "jigsaw pool " + pool + " exists", pools.get(ResourceKey.create(Registries.TEMPLATE_POOL, pool)).isPresent()));
                nbt.read("LootTable", Identifier.CODEC).ifPresent(table -> expect.that(name, "loot table " + table + " exists",
                    server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, table))
                        != LootTable.EMPTY));
            }
        }
        LogUtils.getLogger().info("SELFCHECK {} camp templates with {} blocks that aren't air", templates, blocks);
        expect.that("camp templates", "are all there", templates == 297);
    }

    private static Map<String, Integer> blockCounts(CompoundTag template) {
        List<String> palette = template.getListOrEmpty("palette").stream().map(t -> t.asCompound().orElseThrow().getStringOr("Name", "unreadable")).toList();
        Map<String, Integer> counts = new TreeMap<>();
        template.getListOrEmpty("blocks").forEach(t -> counts.merge(palette.get(t.asCompound().orElseThrow().getIntOr("state", 0)), 1, Integer::sum));
        return counts;
    }

    private void pools() {
        Set<Identifier> templates = new HashSet<>(level.getStructureManager().listTemplates().toList());
        int pools = 0;
        for (var pool : level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL).listElements().toList()) {
            if (!pool.key().identifier().getNamespace().equals(TooManyBackports.MOD_ID)) {
                continue;
            }
            pools++;
            expect.that(pool.key().identifier().toString(), "isn't empty", pool.value().size() > 0);
            for (var element : pool.value().getTemplates()) {
                if (element.getFirst() instanceof SinglePoolElement single) {
                    expect.that(pool.key().identifier().toString(), "has " + single.getTemplateLocation(), templates.contains(single.getTemplateLocation()));
                }
            }
        }
        expect.that("camp pools", "are all there", pools == 57);
        var set = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).get(ResourceKey.create(Registries.STRUCTURE_SET, id("abandoned_camp")));
        expect.that("abandoned_camp", "set has all 18 structures", set.isPresent() && set.get().value().structures().size() == 18);
        expect.that("abandoned_camp", "18 structures exist, each with a biome", structures().size() == 18
            && structures().stream().allMatch(s -> s.value().biomes().size() == 1));
    }

    private List<Holder.Reference<Structure>> structures() {
        return level.registryAccess().lookupOrThrow(Registries.STRUCTURE).listElements()
            .filter(s -> s.key().identifier().getNamespace().equals(TooManyBackports.MOD_ID)).toList();
    }

    // ---- building camps

    /** What a few camps of one kind are made of. */
    private static final class Built {
        final Map<Block, Integer> blocks = new HashMap<>();
        int trees;
        int grown;
        int cushions;
        int looseCushions;
        int beds;
        int noLoot;

        int count(Block block) {
            return blocks.getOrDefault(block, 0);
        }
    }

    private void camps() {
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                level.getChunk(x, z);
            }
        }
        for (var structure : structures()) {
            String name = structure.key().identifier().getPath();
            Built built = build(structure, name);
            LogUtils.getLogger().info("SELFCHECK {} x{}: campfires={} barrels={} chests={} cushions={} straw beds={} wool stairs={} trees={}/{}", name, ROUNDS,
                built.count(Blocks.CAMPFIRE), built.count(Blocks.BARREL), built.count(Blocks.CHEST), built.cushions, built.beds,
                built.count(ModBlocks.WOOL_STAIRS.get(DyeColor.WHITE).get()), built.grown, built.trees);
            for (Block block : TENT) {
                expect.that(name, "has " + block, built.count(block) > 0);
            }
            expect.that(name, "has cushions that stay", built.cushions > 0 && built.looseCushions == 0);
            expect.that(name, "has straw beds", built.beds > 0);
            expect.that(name, "has trees", built.grown > 0 || built.trees == 0 && name.endsWith("swamp")); // swamp camps have none in 26.4 either
            expect.that(name, "has loot in every container", built.noLoot == 0);
            expect.that(name, "leaves no jigsaw blocks", built.count(Blocks.JIGSAW) == 0);
        }
    }

    private Built build(Holder.Reference<Structure> structure, String name) {
        Built built = new Built();
        var generator = level.getChunkSource().getGenerator();
        AABB area = AABB.encapsulatingFullBlocks(CENTER.offset(-REACH, -20, -REACH), CENTER.offset(REACH, 60, REACH));
        for (int round = 0; round < ROUNDS; round++) {
            // The seed picks the parts. Few camps have trees, so half of the time look for one that does.
            StructureStart start = null;
            for (int attempt = 0; attempt < 2000; attempt++) {
                start = structure.value().generate(structure, level.dimension(), level.registryAccess(), generator, generator.getBiomeSource(),
                    level.getChunkSource().randomState(), level.getStructureManager(), round * 10000L + attempt, new ChunkPos(0, 0), 0, level, biome -> true);
                if (!start.isValid() || round % 2 == 0 || start.getPieces().stream().anyMatch(CampCheck::isTree)) {
                    break;
                }
            }
            expect.that(name, "can be placed", start.isValid());
            if (!start.isValid()) {
                continue;
            }
            // Lift it onto a meadow in the sky, where nothing is in its way.
            int lift = GROUND - start.getPieces().getFirst().getBoundingBox().minY();
            start.getPieces().forEach(piece -> piece.move(0, lift, 0));
            BoundingBox box = BoundingBox.encapsulatingBoxes(start.getPieces().stream().map(p -> p.getBoundingBox()).toList()).orElseThrow().inflatedBy(12);
            var parts = start.getPieces();
            // Camps outside the tent follow the real terrain, so put grass under each part at its own height.
            for (var piece : start.getPieces()) {
                var part = piece.getBoundingBox();
                BlockPos.betweenClosed(part.minX() - 3, part.minY() - 2, part.minZ() - 3, part.maxX() + 3, part.minY() - 1, part.maxZ() + 3)
                    .forEach(pos -> {
                        if (parts.stream().noneMatch(other -> other.getBoundingBox().isInside(pos))) {
                            level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        }
                    });
            }
            start.placeInChunk(level, level.structureManager(), generator, RandomSource.create(round), box, new ChunkPos(0, 0));
            for (var piece : start.getPieces()) {
                if (isTree(piece)) {
                    built.trees++;
                    var state = level.getBlockState(((PoolElementStructurePiece) piece).getPosition());
                    built.grown += state.is(BlockTags.LOGS) || state.is(Blocks.BAMBOO) ? 1 : 0;
                }
            }
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY() - 4, box.minZ(), box.maxX(), box.maxY() + 40, box.maxZ())) {
                var state = level.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                built.blocks.merge(state.getBlock(), 1, Integer::sum);
                built.beds += state.is(SmallItems.STRAW_BED) ? 1 : 0;
                if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container && container.getLootTable() == null) {
                    built.noLoot++;
                }
            }
            for (Cushion cushion : level.getEntitiesOfClass(Cushion.class, area)) {
                built.cushions++;
                // Big pines turn the path under a cushion into podzol, which pushes it off. They do in 26.4 too.
                built.looseCushions += cushion.survives() && cushion.getPos().equals(cushion.blockPosition())
                    || level.getBlockState(cushion.blockPosition()).is(Blocks.PODZOL) ? 0 : 1;
                cushion.discard();
            }
            BlockPos.betweenClosed(box.minX(), box.minY() - 4, box.minZ(), box.maxX(), box.maxY() + 40, box.maxZ()).forEach(pos -> {
                if (!level.isEmptyBlock(pos)) {
                    level.removeBlockEntity(pos);
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                }
            });
        }
        return built;
    }

    private static boolean isTree(StructurePiece piece) {
        return piece instanceof PoolElementStructurePiece part && part.getElement() instanceof FeaturePoolElement;
    }

    private void switchedOff() {
        List<Feature> parts = List.of(Feature.WOOL_STAIRS_AND_SLABS, Feature.CUSHIONS, Feature.STRAW_BED, Feature.POPLAR_WOOD, Feature.POPLAR_TREES);
        parts.forEach(feature -> Config.FEATURES.get(feature).set(false));
        var structure = structures().stream().filter(s -> s.key().identifier().getPath().equals("abandoned_camp_dappled_forest")).findFirst().orElseThrow();
        Built built = build(structure, "camp with parts off");
        List<Block> left = built.blocks.keySet().stream()
            .filter(b -> BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals(TooManyBackports.MOD_ID)).toList();
        expect.that("camp with parts off", "has none of them, found " + left, left.isEmpty() && built.cushions == 0);
        expect.that("camp with parts off", "has vanilla ones instead", built.count(Blocks.WHITE_WOOL) > 0 && built.count(Blocks.OAK_LOG) > 0
            && built.count(Blocks.OAK_FENCE) > 0 && built.count(Blocks.CAMPFIRE) > 0);
        Set<Identifier> loot = new HashSet<>();
        roll("barrels/abandoned_camp_barrel", 500, Vec3.ZERO).forEach(stack -> loot.add(BuiltInRegistries.ITEM.getKey(stack.getItem())));
        expect.that("barrel with parts off", "has none of them", loot.stream().noneMatch(i -> i.getNamespace().equals(TooManyBackports.MOD_ID)));
        parts.forEach(feature -> Config.FEATURES.get(feature).set(true));
    }

    /** The first camps that world generation itself makes. */
    private void realCamp() {
        TagKey<Structure> any = TagKey.create(Registries.STRUCTURE, id("abandoned_camp"));
        BlockPos found = level.findNearestMapStructure(any, BlockPos.ZERO, 20, false);
        expect.that("abandoned_camp", "generates in a real world", found != null);
        if (found == null) {
            return;
        }
        // Load all of it first, because every chunk builds its own part.
        ChunkPos center = ChunkPos.containing(found);
        var starts = level.structureManager().startsForStructure(center, structure -> structures().stream().anyMatch(s -> s.value() == structure));
        BoundingBox box = starts.getFirst().getBoundingBox();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        Map<Block, Integer> counts = new HashMap<>();
        BlockPos.betweenClosedStream(box).forEach(pos -> counts.merge(level.getBlockState(pos).getBlock(), 1, Integer::sum));
        int cushions = level.getEntitiesOfClass(Cushion.class, AABB.of(box)).size();
        LogUtils.getLogger().info("SELFCHECK real camp at {}: campfires={} barrels={} chests={} straw beds={} wool stairs={} cushions={}", box.getCenter().toShortString(),
            counts.getOrDefault(Blocks.CAMPFIRE, 0), counts.getOrDefault(Blocks.BARREL, 0), counts.getOrDefault(Blocks.CHEST, 0),
            counts.getOrDefault(SmallItems.STRAW_BED.get(), 0), counts.getOrDefault(ModBlocks.WOOL_STAIRS.get(DyeColor.WHITE).get(), 0), cushions);
        expect.that("abandoned_camp", "is complete in a real world", counts.containsKey(Blocks.CAMPFIRE) && counts.containsKey(SmallItems.STRAW_BED.get())
            && counts.containsKey(ModBlocks.WOOL_STAIRS.get(DyeColor.WHITE).get()) && counts.getOrDefault(Blocks.BARREL, 0) + counts.getOrDefault(Blocks.CHEST, 0) > 0);
    }

    // ---- loot and maps

    private List<ItemStack> roll(String table, int times, Vec3 where) {
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, where).create(LootContextParamSets.CHEST);
        var loot = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id(table)));
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            items.addAll(loot.getRandomItems(params));
        }
        return items;
    }

    private void loot() {
        List<ItemStack> barrel = roll("barrels/abandoned_camp_barrel", 1000, Vec3.ZERO);
        expect.that("camp barrel", "has cushions and straw beds", barrel.stream().anyMatch(s -> s.is(SmallItems.STRAW_BED.get().asItem()))
            && barrel.stream().anyMatch(s -> s.is(SmallItems.CUSHIONS.get(DyeColor.WHITE))));
        Map<String, Integer> maps = new TreeMap<>();
        for (String table : List.of("chests/abandoned_camp_common_chest", "chests/abandoned_camp_secret_chest")) {
            for (ItemStack stack : roll(table, 30, Vec3.ZERO)) {
                boolean ours = Camps.MAPS.stream().anyMatch(stack::is);
                if (!ours && !stack.is(Items.FILLED_MAP)) {
                    continue;
                }
                maps.merge(stack.getHoverName().getString(), 1, Integer::sum);
                var marks = stack.get(DataComponents.MAP_DECORATIONS).decorations();
                expect.that(stack.toString(), "has map data and one marker", stack.has(DataComponents.MAP_ID) && marks.size() == 1
                    && MapItem.getSavedData(stack, level) != null);
                var mark = marks.values().iterator().next();
                var chunk = level.getChunk((int) Math.floor(mark.x()) >> 4, (int) Math.floor(mark.z()) >> 4, ChunkStatus.STRUCTURE_STARTS);
                expect.that(stack.getHoverName().getString(), "leads to a structure, " + mark.type().getRegisteredName(), chunk.getAllStarts().values().stream()
                    .anyMatch(StructureStart::isValid));
            }
        }
        LogUtils.getLogger().info("SELFCHECK maps in 60 camp chests: {}", maps);
        expect.that("camp chests", "have camp maps and maps to other places", maps.size() > 6);
        Config.FEATURES.get(Feature.EXPLORER_MAPS).set(false);
        for (String table : List.of("chests/abandoned_camp_common_chest", "chests/abandoned_camp_secret_chest")) {
            expect.that(table, "has none of our maps when off", roll(table, 40, Vec3.ZERO).stream().noneMatch(s -> Camps.MAPS.stream().anyMatch(s::is)));
        }
        Config.FEATURES.get(Feature.EXPLORER_MAPS).set(true);
    }

    /** Opening a chest searches on the server thread. */
    private void searchTimes() {
        for (var tag : level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getTags().toList()) {
            String name = tag.key().location().getPath();
            boolean ours = tag.key().location().getNamespace().equals(TooManyBackports.MOD_ID);
            if (!(ours && name.startsWith("on_")) && !Set.of("on_trial_chambers_maps", "on_jungle_explorer_maps", "on_woodland_explorer_maps").contains(name)) {
                continue;
            }
            StringBuilder times = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                BlockPos from = new BlockPos(60000 * (i + 1), 64, -60000 * i);
                long begin = System.nanoTime();
                BlockPos found = StructureSearch.findUnmapped(level, tag.key(), from, 50);
                long millis = (System.nanoTime() - begin) / 1_000_000;
                expect.that(name, "is found without freezing the server, took " + millis + " ms", millis < 1000);
                times.append(' ').append(millis).append("ms/")
                    .append(found == null ? "none" : (int) Math.sqrt(found.atY(64).distSqr(from)) + "m");
            }
            LogUtils.getLogger().info("SELFCHECK search {}:{}", name, times);
        }
    }

    private void cloning() {
        for (var map : Camps.MAPS) {
            ItemStack stack = new ItemStack(map.get());
            stack.set(DataComponents.MAP_ID, new MapId(7));
            var input = CraftingInput.of(3, 1, List.of(stack, new ItemStack(Items.MAP), new ItemStack(Items.MAP)));
            var recipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
            ItemStack result = recipe.map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
            expect.that(map.getId().getPath(), "can be cloned", result.is(map) && result.getCount() == 3 && ItemStack.isSameItemSameComponents(result, stack));
        }
    }

    // ---- off

    /** Loads the world generation files again with camps off, as starting a world does. */
    private void notGeneratedWhenOff() {
        Config.FEATURES.get(Feature.ABANDONED_CAMPS).set(false);
        expect.that("abandoned_camp", "set is left out when off", setsAfterReload() == 0);
        Config.FEATURES.get(Feature.ABANDONED_CAMPS).set(true);
        expect.that("abandoned_camp", "set is back when on", setsAfterReload() == 1);
    }

    private long setsAfterReload() {
        List<HolderLookup.RegistryLookup<?>> context = new ArrayList<>();
        server.registries().getAccessForLoading(RegistryLayer.WORLDGEN).registries().forEach(r -> context.add(r.value()));
        var loaded = RegistryDataLoader.load(server.getResourceManager(), context,
            DataPackRegistriesHooks.getDataPackRegistries(), Runnable::run).join();
        expect.that("abandoned_camp", "structures stay registered", loaded.lookupOrThrow(Registries.STRUCTURE).listElementIds()
            .filter(key -> key.identifier().getNamespace().equals(TooManyBackports.MOD_ID)).count() == 18);
        return loaded.lookupOrThrow(Registries.STRUCTURE_SET).listElementIds()
            .filter(key -> key.identifier().getNamespace().equals(TooManyBackports.MOD_ID)).count();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, path);
    }
}
