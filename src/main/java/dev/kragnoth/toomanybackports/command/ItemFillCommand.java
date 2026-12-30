package dev.kragnoth.toomanybackports.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic3CommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceOrIdArgument;
import net.minecraft.commands.arguments.SlotsArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.SlotProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * /item fill and /item override, next to 26.1.2's own /item. Both write a row of items to a range of slots. When there are
 * more slots than items, fill starts over with the first item and override empties the rest.
 */
final class ItemFillCommand {
    private static final Dynamic3CommandExceptionType TARGET_NOT_CONTAINER = notContainer("target");
    private static final Dynamic3CommandExceptionType SOURCE_NOT_CONTAINER = notContainer("source");
    private static final SimpleCommandExceptionType NO_TARGET_SLOT = error("target.no_such_slot.unnamed");
    private static final SimpleCommandExceptionType NO_SOURCE_SLOT = error("source.no_such_slot.unnamed");
    private static final SimpleCommandExceptionType NO_CHANGES = error("target.failed");

    private ItemFillCommand() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registries) {
        var item = Commands.literal("item").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        for (boolean repeat : new boolean[] {true, false}) {
            item.then(Commands.literal(repeat ? "fill" : "override")
                .then(Commands.literal("block").then(Commands.argument("pos", BlockPosArgument.blockPos())
                    .then(sources(Commands.argument("slots", SlotsArgument.slots()), registries, (context, items) -> {
                        BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
                        int count = write(container(context, pos, TARGET_NOT_CONTAINER), slots(context, "slots"), items, repeat);
                        if (count < 0) {
                            throw NO_TARGET_SLOT.create();
                        } else if (count == 0) {
                            throw NO_CHANGES.create();
                        }
                        context.getSource().sendSuccess(
                            () -> Component.translatable("commands.item.block.replace.success", count, pos.getX(), pos.getY(), pos.getZ()), true);
                        return count;
                    }))))
                .then(Commands.literal("entity").then(Commands.argument("targets", EntityArgument.entities())
                    .then(sources(Commands.argument("slots", SlotsArgument.slots()), registries, (context, items) ->
                        writeToEntities(context, items, repeat))))));
        }
        dispatcher.register(item);
    }

    private interface Target {
        int write(CommandContext<CommandSourceStack> context, List<ItemStack> items) throws CommandSyntaxException;
    }

    private interface Source {
        List<ItemStack> read(CommandContext<CommandSourceStack> context) throws CommandSyntaxException;
    }

    /** Adds "with item [count]" and "from block|entity where slots [modifier]". */
    private static ArgumentBuilder<CommandSourceStack, ?> sources(ArgumentBuilder<CommandSourceStack, ?> slots, CommandBuildContext registries,
        Target target) {
        return slots
            .then(Commands.literal("with").then(Commands.argument("item", ItemArgument.item(registries))
                .executes(context -> target.write(context, List.of(ItemArgument.getItem(context, "item").createItemStack(1))))
                .then(Commands.argument("count", IntegerArgumentType.integer(1, 99)).executes(context -> target.write(context,
                    List.of(ItemArgument.getItem(context, "item").createItemStack(IntegerArgumentType.getInteger(context, "count"))))))))
            .then(Commands.literal("from")
                .then(Commands.literal("block").then(from(Commands.argument("source", BlockPosArgument.blockPos()), registries, target, context ->
                    read(List.of(container(context, BlockPosArgument.getLoadedBlockPos(context, "source"), SOURCE_NOT_CONTAINER)), context))))
                .then(Commands.literal("entity").then(from(Commands.argument("source", EntityArgument.entities()), registries, target, context ->
                    read(EntityArgument.getEntities(context, "source"), context)))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> from(ArgumentBuilder<CommandSourceStack, ?> where, CommandBuildContext registries, Target target,
        Source source) {
        return where.then(Commands.argument("sourceSlots", SlotsArgument.slots()).executes(context -> target.write(context, source.read(context)))
            .then(Commands.argument("modifier", ResourceOrIdArgument.lootModifier(registries))
                .executes(context -> target.write(context, modified(context, source.read(context))))));
    }

    private static int writeToEntities(CommandContext<CommandSourceStack> context, List<ItemStack> items, boolean repeat) throws CommandSyntaxException {
        List<Entity> changed = new ArrayList<>();
        int total = 0;
        boolean anySlot = false;
        for (Entity entity : EntityArgument.getEntities(context, "targets")) {
            int count = write(entity, slots(context, "slots"), items, repeat);
            anySlot |= count >= 0;
            if (count > 0) {
                total += count;
                changed.add(entity);
                if (entity instanceof ServerPlayer player) {
                    player.containerMenu.broadcastChanges();
                }
            }
        }
        if (!anySlot) {
            throw NO_TARGET_SLOT.create();
        } else if (changed.isEmpty()) {
            throw NO_CHANGES.create();
        }
        int slotCount = total;
        context.getSource().sendSuccess(() -> changed.size() == 1
            ? Component.translatable("commands.item.entity.replace.success.single", slotCount, changed.getFirst().getDisplayName())
            : Component.translatable("commands.item.entity.replace.success.multiple", changed.size()), true);
        return changed.size() == 1 ? slotCount : changed.size();
    }

    /** Returns how many slots took their item, or -1 if the target has none of the slots. */
    private static int write(SlotProvider target, List<Integer> slots, List<ItemStack> items, boolean repeat) {
        int next = 0;
        int written = 0;
        for (int slot : slots) {
            SlotAccess access = target.getSlot(slot);
            if (access == null) {
                continue;
            }
            ItemStack stack = items.isEmpty() || !repeat && next >= items.size() ? ItemStack.EMPTY : items.get(next % items.size()).copy();
            next++;
            written += access.set(stack) ? 1 : 0;
        }
        if (target instanceof Container container) {
            container.setChanged();
        }
        return next == 0 ? -1 : written;
    }

    private static List<ItemStack> read(java.util.Collection<? extends SlotProvider> sources, CommandContext<CommandSourceStack> context)
        throws CommandSyntaxException {
        List<ItemStack> items = new ArrayList<>();
        for (SlotProvider source : sources) {
            for (int slot : slots(context, "sourceSlots")) {
                SlotAccess access = source.getSlot(slot);
                if (access != null) {
                    items.add(access.get().copy());
                }
            }
        }
        if (items.isEmpty()) {
            throw NO_SOURCE_SLOT.create();
        }
        return items;
    }

    private static List<ItemStack> modified(CommandContext<CommandSourceStack> context, List<ItemStack> items) throws CommandSyntaxException {
        var modifier = ResourceOrIdArgument.getLootModifier(context, "modifier").value();
        CommandSourceStack source = context.getSource();
        LootParams params = new LootParams.Builder(source.getLevel()).withParameter(LootContextParams.ORIGIN, source.getPosition())
            .withOptionalParameter(LootContextParams.THIS_ENTITY, source.getEntity()).create(LootContextParamSets.COMMAND);
        LootContext loot = new LootContext.Builder(params).create(Optional.empty());
        loot.pushVisitedElement(LootContext.createVisitedEntry(modifier));
        return items.stream().map(item -> {
            ItemStack result = modifier.apply(item, loot);
            result.limitSize(result.getMaxStackSize());
            return result;
        }).toList();
    }

    private static Container container(CommandContext<CommandSourceStack> context, BlockPos pos, Dynamic3CommandExceptionType error)
        throws CommandSyntaxException {
        if (context.getSource().getLevel().getBlockEntity(pos) instanceof Container container) {
            return container;
        }
        throw error.create(pos.getX(), pos.getY(), pos.getZ());
    }

    private static List<Integer> slots(CommandContext<CommandSourceStack> context, String name) {
        return SlotsArgument.getSlots(context, name).slots();
    }

    private static Dynamic3CommandExceptionType notContainer(String side) {
        return new Dynamic3CommandExceptionType((x, y, z) -> Component.translatableEscape("commands.item." + side + ".not_a_container", x, y, z));
    }

    private static SimpleCommandExceptionType error(String key) {
        return new SimpleCommandExceptionType(Component.translatable("commands.item." + key));
    }
}
