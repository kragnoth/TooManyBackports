package dev.kragnoth.toomanybackports.devtest;

import com.mojang.logging.LogUtils;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.MapPainter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.slf4j.Logger;

/** Development only: explorer maps painted in the background look the same, and how long the server stands still for them. */
final class MapCheck {
    private static final Logger LOGGER = LogUtils.getLogger();

    private MapCheck() {
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        ServerLevel level = server.overworld();
        List<Long> now = new ArrayList<>();
        List<Long> later = new ArrayList<>();
        List<Long> whole = new ArrayList<>();
        int same = 0;
        int painted = 0;
        int maps = 0;
        for (int i = 0; i < 20; i++) {
            // The first ones are at spawn, where some chunks are loaded.
            int x = i < 5 ? i * 40 : i * 3001 - 30000;
            int z = i < 5 ? i * 24 : i * -2003 + 7000;
            byte zoom = (byte) (i % 5);
            Config.PAINT_MAPS_IN_BACKGROUND.set(false);
            ItemStack one = MapItem.create(level, x, z, zoom, true, true);
            long start = System.nanoTime();
            MapItem.renderBiomePreviewMap(level, one);
            now.add(System.nanoTime() - start);
            Config.PAINT_MAPS_IN_BACKGROUND.set(true);
            ItemStack other = MapItem.create(level, x, z, zoom, true, true);
            start = System.nanoTime();
            MapItem.renderBiomePreviewMap(level, other);
            later.add(System.nanoTime() - start);
            MapItemSavedData data = MapItem.getSavedData(other, level);
            server.managedBlock(() -> !MapPainter.isWaiting(data));
            whole.add(System.nanoTime() - start);
            byte[] colors = MapItem.getSavedData(one, level).colors;
            maps++;
            Config.PAINT_MAPS_IN_BACKGROUND.set(false);
            ItemStack again = MapItem.create(level, x, z, zoom, true, true);
            MapItem.renderBiomePreviewMap(level, again);
            byte[] repeated = MapItem.getSavedData(again, level).colors;
            int off = 0;
            int offWithout = 0;
            for (int k = 0; k < colors.length; k++) {
                off += colors[k] == data.colors[k] ? 0 : 1;
                offWithout += colors[k] == repeated[k] ? 0 : 1;
            }
            if (off + offWithout > 0) {
                LOGGER.info("SELFCHECK maps: map {} at {} {} zoom {}: {} points differ in the background, {} between two maps without it", i, x, z, zoom, off, offWithout);
            }
            same += Arrays.equals(colors, data.colors) ? 1 : 0;
            painted += Arrays.equals(colors, new byte[colors.length]) ? 0 : 1;
        }
        LOGGER.info("SELFCHECK maps: {} maps, {} with something on them, {} the same. Server stands still, ms: {} without and {} with painting in the background, done after {}",
            maps, painted, same, millis(now), millis(later), millis(whole));
        expect.that("maps", "maps look the same", same == maps && painted > 10);

        Config.PAINT_MAPS_IN_BACKGROUND.set(true);
        ItemStack map = MapItem.create(level, -9000, 9000, (byte) 2, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        MapItemSavedData data = MapItem.getSavedData(map, level);
        boolean waited = MapPainter.isWaiting(data);
        data.setColor(64, 64, (byte) 17);
        MapItemSavedData locked = data.locked();
        expect.that("maps", "a copy made too early is painted", waited && !MapPainter.isWaiting(data) && Arrays.equals(locked.colors, data.colors)
            && Arrays.stream(toInts(data.colors)).filter(color -> color != 0).count() > 100);
        expect.that("maps", "what was explored before stays", data.colors[64 + 64 * 128] == 17);

        ItemStack last = MapItem.create(level, -9000, 9000, (byte) 2, true, true);
        MapItem.renderBiomePreviewMap(level, last);
        MapItemSavedData lastData = MapItem.getSavedData(last, level);
        boolean lastWaited = MapPainter.isWaiting(lastData);
        MapPainter.finishAll();
        expect.that("maps", "maps are painted before the server stops", lastWaited && !MapPainter.isWaiting(lastData) && Arrays.stream(toInts(lastData.colors)).anyMatch(color -> color != 0));

        //SAMPLER
        for (int skill : new int[] {2, 3, 5}) {
            for (boolean background : new boolean[] {false, true}) {
                Config.PAINT_MAPS_IN_BACKGROUND.set(background);
                List<Long> took = new ArrayList<>();
                for (int i = 0; i < 6; i++) {
                    var villager = EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
                    // Two places next to each other, so that both look for much the same, but the second can't use what the first remembered.
                    villager.setPos(20000 + i * 7000 + (background ? 3000 : 0), 100, skill * 9000);
                    villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.CARTOGRAPHER).withLevel(skill));
                    long start = System.nanoTime();
                    villager.getOffers();
                    took.add(System.nanoTime() - start);
                    MapPainter.finishAll();
                }
                LOGGER.info("SELFCHECK maps: cartographer gets level {}, painting in the background {}: server stands still for {} ms", skill, background, millis(took));
            }
        }
        Config.PAINT_MAPS_IN_BACKGROUND.set(true);
    }

    private static int[] toInts(byte[] bytes) {
        int[] ints = new int[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            ints[i] = bytes[i];
        }
        return ints;
    }

    private static List<Long> millis(List<Long> nanos) {
        return nanos.stream().map(time -> Math.round(time / 1e6)).toList();
    }
}
