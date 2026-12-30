package dev.kragnoth.toomanybackports.devtest;

import com.mojang.authlib.GameProfile;
import dev.kragnoth.toomanybackports.JukeboxPlaylist;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Development only: plays a chest full of discs. */
final class PlaylistCheck {
    private static final BlockPos POS = new BlockPos(4, 200, 4);

    private PlaylistCheck() {
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        ServerLevel level = server.overworld();
        level.setBlockAndUpdate(POS, Blocks.JUKEBOX.defaultBlockState());
        level.setBlockAndUpdate(POS.above(), Blocks.CHEST.defaultBlockState());
        JukeboxBlockEntity jukebox = (JukeboxBlockEntity) level.getBlockEntity(POS);
        ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(POS.above());
        tick(level, jukebox);
        expect.that("playlist", "waits for discs", jukebox.getTheItem().isEmpty());
        chest.setItem(2, Items.STONE.getDefaultInstance());
        chest.setItem(3, Items.MUSIC_DISC_CAT.getDefaultInstance());
        chest.setItem(9, Items.MUSIC_DISC_MALL.getDefaultInstance());
        tick(level, jukebox);
        expect.that("playlist", "starts by itself", jukebox.getTheItem().is(Items.MUSIC_DISC_CAT) && jukebox.getSongPlayer().isPlaying()
            && chest.getItem(3).isEmpty());
        tick(level, jukebox);
        expect.that("playlist", "lets the song finish", jukebox.getTheItem().is(Items.MUSIC_DISC_CAT));
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "listener"));
        expect.that("playlist", "menu shows the next disc",
            chest.createMenu(1, player.getInventory(), player) instanceof JukeboxPlaylist.Menu menu && menu.nextSlot() == 9);
        finish(level, jukebox);
        expect.that("playlist", "plays the next disc", jukebox.getTheItem().is(Items.MUSIC_DISC_MALL) && chest.getItem(9).is(Items.MUSIC_DISC_CAT));
        expect.that("playlist", "saves its place", jukebox.saveWithoutMetadata(server.registryAccess()).getIntOr("playlist_position", -1) == 9);
        finish(level, jukebox);
        expect.that("playlist", "starts over", jukebox.getTheItem().is(Items.MUSIC_DISC_CAT) && jukebox.getSongPlayer().isPlaying());
        chest.clearContent();
        finish(level, jukebox);
        expect.that("playlist", "repeats a lone disc", jukebox.getTheItem().is(Items.MUSIC_DISC_CAT) && jukebox.getSongPlayer().isPlaying());
        jukebox.popOutTheItem();
        var ejected = level.getEntitiesOfClass(ItemEntity.class, new AABB(POS).inflate(3));
        expect.that("playlist", "ejects above the chest", ejected.size() == 1 && ejected.getFirst().getY() > POS.getY() + 2);
        ejected.forEach(ItemEntity::discard);
        level.setBlockAndUpdate(POS.above(), Blocks.AIR.defaultBlockState());
        jukebox.setTheItem(Items.MUSIC_DISC_CAT.getDefaultInstance());
        finish(level, jukebox);
        expect.that("jukebox", "stops without a chest", !jukebox.getSongPlayer().isPlaying());
        jukebox.clearContent();
        level.setBlockAndUpdate(POS, Blocks.AIR.defaultBlockState());
    }

    private static void finish(ServerLevel level, JukeboxBlockEntity jukebox) {
        jukebox.getSongPlayer().stop(level, level.getBlockState(POS));
        tick(level, jukebox);
    }

    private static void tick(ServerLevel level, JukeboxBlockEntity jukebox) {
        BlockState state = level.getBlockState(POS);
        state.getTicker(level, BlockEntityType.JUKEBOX).tick(level, POS, state, jukebox);
    }
}
