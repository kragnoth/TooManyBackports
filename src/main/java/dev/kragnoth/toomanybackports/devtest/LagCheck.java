package dev.kragnoth.toomanybackports.devtest;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

/** Development only: builds what people blame for lag, one thing at a time, and measures what a tick costs with it. */
final class LagCheck {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int X = 1600;
    private static final int Y = 200;
    private static final int Z = 1600;
    private static final int WIDTH = 48;

    private final MinecraftServer server;
    private final ServerLevel level;
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private double empty;

    private LagCheck(MinecraftServer server) {
        this.server = server;
        this.level = server.overworld();
    }

    static void run(MinecraftServer server) {
        new LagCheck(server).run();
    }

    private void run() {
        for (int x = -1; x <= WIDTH / 16; x++) {
            for (int z = -1; z <= WIDTH / 16; z++) {
                level.setChunkForced((X >> 4) + x, (Z >> 4) + z, true);
            }
        }
        long end = System.nanoTime() + 60_000_000_000L;
        server.managedBlock(() -> System.nanoTime() > end || level.isPositionEntityTicking(new BlockPos(X, Y, Z))
            && level.isPositionEntityTicking(new BlockPos(X + WIDTH - 1, Y, Z + WIDTH - 1)));
        command("gamerule minecraft:max_entity_cramming 0");
        command("gamerule minecraft:spawn_mobs false");
        command("gamerule minecraft:advance_time false");
        command("gamerule minecraft:advance_weather false");
        command("weather clear");
        command("time set 3000");
        measure("nothing", 100, () -> { });
        measure("nothing", 300, () -> { });

        measure("100 villagers, each with a lectern, in cells", 400, () -> hall(100, true, false));
        measure("100 villagers without work, in cells, no workstations", 400, () -> hall(100, false, false));
        measure("100 villagers without work, in cells, 60 free lecterns they can't reach", 400, () -> hall(100, false, true));
        measure("100 villagers in one 12x12 pen", 400, () -> pen("minecraft:villager", 100, 12));
        measure("200 villagers in one 12x12 pen", 400, () -> pen("minecraft:villager", 200, 12));
        measure("iron farm: 20 villagers with beds and a zombie", 400, () -> {
            for (int i = 0; i < 20; i++) {
                block(8 + i % 10, 0, 8 + i / 10 * 6, "minecraft:red_bed[facing=south,part=foot]");
                block(8 + i % 10, 0, 9 + i / 10 * 6, "minecraft:red_bed[facing=south,part=head]");
                summon("minecraft:villager", 8.5 + i % 10, 1, 9.5 + i / 10 * 6, "");
            }
            cell(24, 11);
            summon("minecraft:zombie", 24.5, 0, 11.5, "PersistenceRequired:1b");
        });
        measure("200 cows in one 7x7 pen", 300, () -> pen("minecraft:cow", 200, 7));
        measure("200 cows in one 2x2 pen", 300, () -> pen("minecraft:cow", 200, 2));
        measure("200 cows in one 20x20 pen", 300, () -> pen("minecraft:cow", 200, 20));
        measure("200 chickens in one 2x2 pen", 300, () -> pen("minecraft:chicken", 200, 2));
        measure("200 husks in one 12x12 pen", 300, () -> pen("minecraft:husk", 200, 12));
        measure("100 piglins in one 12x12 pen", 300, () -> pen("minecraft:piglin", 100, 12, "IsImmuneToZombification:1b"));
        measure("100 bees in one 12x12 pen", 300, () -> pen("minecraft:bee", 100, 12));
        measure("50 allays in one 12x12 pen", 300, () -> pen("minecraft:allay", 50, 12));
        measure("30 copper golems and 60 chests", 400, () -> {
            pen("minecraft:copper_golem", 30, 16);
            for (int i = 0; i < 60; i++) {
                block(5 + i % 12, 0, 5 + i / 12 * 3, i % 5 == 0 ? "minecraft:copper_chest{Items:[{Slot:0b,id:\"minecraft:dirt\",count:64}]}" : "minecraft:chest");
            }
        });
        measure("1000 dropped items that can't stack, spread out", 300, () -> items(1000, 40));
        measure("1000 dropped items that can't stack, in a 2x2 pile", 300, () -> items(1000, 2));
        measure("500 experience orbs", 300, () -> {
            for (int i = 0; i < 500; i++) {
                summon("minecraft:experience_orb", 4 + i % 25 * 1.5, 0, 4 + i / 25 * 1.5, "Value:" + (i + 1));
            }
        });
        measure("1000 armor stands", 300, () -> grid(1000, (x, z) -> summon("minecraft:armor_stand", x + 0.5, 0, z + 0.5, "")));
        measure("1000 item frames", 300, () -> frames(1000, "id:\"minecraft:diamond\""));
        measure("1000 empty hoppers, nothing above", 300, () -> grid(1000, (x, z) -> block(x, 0, z, "minecraft:hopper")));
        measure("500 hoppers with a chest of stone above each, all full", 300, () -> grid(500, (x, z) -> {
            block(x, 0, z, "minecraft:hopper{Items:[{Slot:0b,id:\"minecraft:dirt\",count:64},{Slot:1b,id:\"minecraft:dirt\",count:64},{Slot:2b,id:\"minecraft:dirt\",count:64},{Slot:3b,id:\"minecraft:dirt\",count:64},{Slot:4b,id:\"minecraft:dirt\",count:1}]}");
            block(x, 1, z, "minecraft:barrel{Items:[{Slot:26b,id:\"minecraft:stone\",count:64}]}");
        }));
        measure("200 hopper minecarts on rails", 300, () -> grid(200, (x, z) -> {
            block(x, 0, z, "minecraft:rail");
            summon("minecraft:hopper_minecart", x + 0.5, 0.1, z + 0.5, "");
        }));
        measure("1000 furnaces, not burning", 300, () -> grid(1000, (x, z) -> block(x, 0, z, "minecraft:furnace")));
        measure("1000 chests", 300, () -> grid(1000, (x, z) -> block(x, 0, z, "minecraft:chest")));
        measure("20 redstone clocks, each with 15 dust, 1 lamp and 1 piston", 300, () -> {
            for (int i = 0; i < 20; i++) {
                int z = 3 + i * 2;
                for (int x = 0; x < 15; x++) {
                    block(6 + x, 0, z, "minecraft:redstone_wire");
                }
                block(21, 0, z, "minecraft:redstone_lamp");
                block(22, 0, z, "minecraft:air");
                block(6, 0, z + 1, "minecraft:piston[facing=up]");
                block(4, 0, z, "minecraft:observer[facing=west]");
                block(3, 0, z, "minecraft:observer[facing=east]");
                block(5, 0, z, "minecraft:redstone_wire");
            }
        });
        measure("chase: 100 zombies that see a villager they can't reach", 300, () -> {
            pen("minecraft:zombie", 100, 12);
            fill(20, 0, 8, 22, 1, 10, "minecraft:glass");
            fill(21, 0, 9, 21, 1, 9, "minecraft:air");
            command("time set 18000");
            summon("minecraft:villager", 21.5, 0, 9.5, "Invulnerable:1b");
        });
        measure("chase: the same 100 zombies without a villager", 300, () -> {
            pen("minecraft:zombie", 100, 12);
            command("time set 18000");
        });
        command("time set 3000");
        measure("idle armor: 1000 marker armor stands", 300, () -> grid(1000, (x, z) -> summon("minecraft:armor_stand", x + 0.5, 0, z + 0.5, "Marker:1b")));
        measure("idle armor: 1000 armor stands two blocks apart", 300, () -> {
            for (int i = 0; i < 1000; i++) {
                summon("minecraft:armor_stand", 2.5 + i % 22 * 2, i / 484 * 3 % 6, 2.5 + i / 22 % 22 * 2, "NoGravity:1b");
            }
        });
        measure("idle armor: 1000 armor stands without gravity", 300, () -> grid(1000, (x, z) -> summon("minecraft:armor_stand", x + 0.5, 0, z + 0.5, "NoGravity:1b")));
        measure("idle display: 1000 item displays", 300, () -> grid(1000, (x, z) -> summon("minecraft:item_display", x + 0.5, 0, z + 0.5, "item:{id:\"minecraft:diamond\",count:1}")));
        maps();
        for (int players : new int[] {1, 10}) {
            while (channels.size() < players) {
                join();
            }
            measure("nothing, " + players + " players", 300, () -> { });
            empty = last;
            measure("1000 item frames, " + players + " players", 300, () -> frames(1000, "id:\"minecraft:diamond\""));
            measure("1000 item frames with maps, " + players + " players", 300, () -> frames(1000, "MAP"));
            measure("1000 armor stands, " + players + " players", 300, () -> grid(1000, (x, z) -> summon("minecraft:armor_stand", x + 0.5, 0, z + 0.5, "")));
            measure("200 cows in one 7x7 pen, " + players + " players", 300, () -> pen("minecraft:cow", 200, 7));
            measure("200 husks in one 12x12 pen, " + players + " players", 300, () -> pen("minecraft:husk", 200, 12));
            measure("100 villagers, each with a lectern, in cells, " + players + " players", 300, () -> hall(100, true, false));
        }
    }

    private double last;

    /** How long the server stands still when a cartographer gets a new level, and with it a map to sell. */
    private void maps() {
        String only = System.getenv("LAG_ONLY");
        if (only != null && !only.contains("maps")) {
            return;
        }
        for (int round = 0; round < 6; round++) {
            int skill = new int[] {2, 3, 5}[round % 3];
            var search = dev.kragnoth.toomanybackports.Config.FEATURES.get(dev.kragnoth.toomanybackports.Feature.FASTER_STRUCTURE_SEARCH);
            search.set(round >= 3);
            List<String> took = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                var villager = net.minecraft.world.entity.EntityType.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                villager.setPos(X + i * 6000, Y, Z + (round + 1) * 9000);
                villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), net.minecraft.world.entity.npc.villager.VillagerProfession.CARTOGRAPHER)
                    .withLevel(skill));
                long start = System.nanoTime();
                String sells = villager.getOffers().stream().map(offer -> offer.getResult().getHoverName().getString()).toList().toString();
                took.add(Math.round((System.nanoTime() - start) / 1e6) + " ms " + sells);
            }
            LOGGER.info("SELFCHECK lagmaps|cartographer level {}, faster search {}|{}", skill, search.get(), took);
        }
    }

    private void measure(String what, int warm, Runnable build) {
        // LAG_ONLY=cows,armor measures only what has one of these words in its name.
        String only = System.getenv("LAG_ONLY");
        if (only != null && !what.startsWith("nothing") && java.util.Arrays.stream(only.split(",")).noneMatch(what::contains)) {
            return;
        }
        for (Entity entity : level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(X - 16, Y - 20, Z - 16, X + WIDTH + 16, Y + 40, Z + WIDTH + 16), e -> !(e instanceof Player))) {
            entity.discard();
        }
        fill(0, -1, 0, WIDTH - 1, -1, WIDTH - 1, "minecraft:smooth_stone");
        for (int y = 0; y < 5; y++) {
            fill(0, y, 0, WIDTH - 1, y, WIDTH - 1, "minecraft:air");
        }
        tick(5);
        build.run();
        tick(warm);
        int count = level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(X - 16, Y - 20, Z - 16, X + WIDTH + 16, Y + 40, Z + WIDTH + 16), e -> !(e instanceof Player)).size();
        List<Long> nanos = new ArrayList<>();
        long from = System.currentTimeMillis();
        long all = 0;
        for (int i = 0; i < 400; i++) {
            long start = System.nanoTime();
            level.tick(() -> false);
            long took = System.nanoTime() - start;
            nanos.add(took);
            all += took;
            channels.forEach(channel -> channel.releaseOutbound());
        }
        long to = System.currentTimeMillis();
        Collections.sort(nanos);
        last = all / 1e6 / nanos.size();
        if (what.equals("nothing")) {
            empty = last;
        }
        LOGGER.info(String.format(Locale.ROOT, "SELFCHECK lag|%s|%.3f|%.2f|%.2f|%d|%d|%d", what, last - empty, nanos.get(nanos.size() * 95 / 100) / 1e6,
            nanos.getLast() / 1e6, count, from, to));
    }

    private void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            level.tick(() -> false);
            channels.forEach(channel -> channel.releaseOutbound());
        }
    }

    private void command(String line) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), line);
    }

    private void block(int x, int y, int z, String block) {
        command("setblock %d %d %d %s".formatted(X + x, Y + y, Z + z, block));
    }

    private void fill(int x, int y, int z, int x2, int y2, int z2, String block) {
        command("fill %d %d %d %d %d %d %s".formatted(X + x, Y + y, Z + z, X + x2, Y + y2, Z + z2, block));
    }

    private void summon(String type, double x, double y, double z, String data) {
        command(String.format(Locale.ROOT, "summon %s %.2f %.2f %.2f {%s}", type, X + x, Y + y, Z + z, data));
    }

    interface At {
        void at(int x, int z);
    }

    private static void grid(int count, At at) {
        for (int i = 0; i < count; i++) {
            at.at(3 + i % 40, 3 + i / 40);
        }
    }

    /** Glass around one block, two high. */
    private void cell(int x, int z) {
        fill(x - 1, 0, z - 1, x + 1, 1, z + 1, "minecraft:glass");
        fill(x, 0, z, x, 1, z, "minecraft:air");
    }

    private void hall(int count, boolean work, boolean unreachable) {
        for (int i = 0; i < count; i++) {
            int x = 4 + i % 10 * 3;
            int z = 4 + i / 10 * 4;
            cell(x, z);
            if (work) {
                block(x, 0, z + 1, "minecraft:lectern");
            }
        }
        for (int i = 0; unreachable && i < 60; i++) {
            block(36 + i % 10, 0, 4 + i / 10 * 3, "minecraft:lectern");
        }
        for (int i = 0; i < count; i++) {
            summon("minecraft:villager", 4.5 + i % 10 * 3, 0, 4.5 + i / 10 * 4, "");
        }
    }

    private void pen(String type, int count, int width) {
        pen(type, count, width, "");
    }

    private void pen(String type, int count, int width, String data) {
        fill(3, 0, 3, width + 4, 3, width + 4, "minecraft:glass");
        fill(4, 0, 4, width + 3, 2, width + 3, "minecraft:air");
        for (int i = 0; i < count; i++) {
            summon(type, 4.5 + i * 0.618 % 1 * (width - 1), 0, 4.5 + (i + 0.5) / count * (width - 1), data.isEmpty() ? "PersistenceRequired:1b" : data + ",PersistenceRequired:1b");
        }
    }

    private void items(int count, int width) {
        for (int i = 0; i < count; i++) {
            summon("minecraft:item", 4 + i * 0.618 % 1 * width, 0, 4 + (i + 0.5) / count * width,
                "Item:{id:\"minecraft:iron_sword\",count:1,components:{\"minecraft:damage\":%d}}".formatted(i % 200));
        }
    }

    /** On both sides of walls four high. */
    private void frames(int count, String item) {
        boolean maps = item.equals("MAP");
        for (int wall = 0; wall * 160 < count; wall++) {
            fill(3, 0, 4 + wall * 3, 42, 3, 4 + wall * 3, "minecraft:stone");
        }
        for (int i = 0; i < count; i++) {
            String held = maps ? "id:\"minecraft:filled_map\",components:{\"minecraft:map_id\":" + (i + 1) + "}" : item;
            if (maps) {
                var id = new net.minecraft.world.level.saveddata.maps.MapId(i + 1);
                if (level.getMapData(id) == null) {
                    level.setMapData(id, net.minecraft.world.level.saveddata.maps.MapItemSavedData.createFresh(X, Z, (byte) 0, true, false, level.dimension()));
                }
            }
            summon("minecraft:item_frame", 3.5 + i % 40, i / 40 % 4 + 0.5, 5 + i / 160 * 3, "Facing:3b,Item:{" + held + ",count:1}");
        }
    }

    /** A player without a client, as the game's own tests use. */
    private void join() {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("lag" + channels.size()).getBytes()), "lag" + channels.size());
        ServerPlayer player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        player.teleportTo(X + WIDTH / 2.0 + channels.size(), Y + 8, Z + WIDTH / 2.0);
        channels.add(channel);
        tick(40);
    }
}
