package dev.kragnoth.toomanybackports.devtest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.kragnoth.toomanybackports.command.PostEffects;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Development only: runs the backported commands. */
final class CommandCheck {
    private CommandCheck() {
    }

    static void run(MinecraftServer server, SelfCheck.Expect expect) {
        ServerLevel level = server.overworld();
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "tester"));
        CommandSourceStack source = server.createCommandSourceStack().withEntity(player).withSuppressedOutput();
        Identifier invert = Identifier.withDefaultNamespace("invert");
        expect.that("/posteffect", "adds", run(server, source, "posteffect add @s invert") == 1 && PostEffects.of(player).equals(List.of(invert)));
        expect.that("/posteffect", "adds only once", run(server, source, "posteffect add @s invert") == -1);
        expect.that("/posteffect", "keeps the order", run(server, source, "posteffect add @s creeper") == 1 && PostEffects.of(player).getFirst().equals(invert));
        expect.that("/posteffect", "lists", run(server, source, "posteffect list @s") == 2);
        expect.that("/posteffect", "removes", run(server, source, "posteffect remove @s invert") == 1 && PostEffects.of(player).size() == 1);
        expect.that("/posteffect", "clears", run(server, source, "posteffect clear @s") == 1 && PostEffects.of(player).isEmpty());
        expect.that("/posteffect", "fails with nothing to clear", run(server, source, "posteffect clear @s") == -1);

        BlockPos pos = new BlockPos(8, 200, 8);
        for (BlockPos where : List.of(pos, pos.above(2))) {
            level.setBlockAndUpdate(where, Blocks.CHEST.defaultBlockState());
        }
        Container from = (Container) level.getBlockEntity(pos);
        Container to = (Container) level.getBlockEntity(pos.above(2));
        expect.that("/item fill", "fills every slot", run(server, source, "item fill block 8 202 8 container.* with stone 3") == 27
            && IntStream.range(0, 27).allMatch(i -> holds(to, i, Items.STONE, 3)));
        from.setItem(0, new ItemStack(Items.DIRT));
        from.setItem(1, new ItemStack(Items.SAND, 2));
        run(server, source, "item fill block 8 202 8 container.* from block 8 200 8 armor.*");
        expect.that("/item fill", "leaves everything alone if the source slots don't exist", holds(to, 0, Items.STONE, 3));
        run(server, source, "item replace block 8 200 8 container.2 with gravel");
        run(server, source, "item fill block 8 202 8 container.* from block 8 200 8 container.1");
        expect.that("/item fill", "repeats its source", holds(to, 0, Items.SAND, 2) && holds(to, 26, Items.SAND, 2));
        run(server, source, "item override block 8 202 8 container.* from block 8 200 8 container.0");
        expect.that("/item override", "empties the rest", holds(to, 0, Items.DIRT, 1) && IntStream.range(1, 27).allMatch(i -> to.getItem(i).isEmpty()));
        expect.that("/item override", "writes to entities", run(server, source, "item override entity @s hotbar.* with stick") > 0
            && player.getInventory().getItem(0).is(Items.STICK) && player.getInventory().getItem(1).isEmpty());
        expect.that("/item replace", "still works", holds(from, 2, Items.GRAVEL, 1));
        for (Container chest : List.of(from, to)) {
            chest.clearContent();
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.above(2), Blocks.AIR.defaultBlockState());
    }

    private static boolean holds(Container container, int slot, Item item, int count) {
        return container.getItem(slot).is(item) && container.getItem(slot).getCount() == count;
    }

    /** -1 when the command fails. */
    private static int run(MinecraftServer server, CommandSourceStack source, String command) {
        try {
            return server.getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            return -1;
        }
    }
}
