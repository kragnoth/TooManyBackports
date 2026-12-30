package dev.kragnoth.toomanybackports.command;

import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.kragnoth.toomanybackports.Feature;
import java.util.function.Predicate;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class ModCommands {
    private static final SimpleCommandExceptionType NOT_PUBLISHED =
        new SimpleCommandExceptionType(Component.translatable("commands.unpublish.notPublished"));

    /** Closes a singleplayer world to the network again. Only the client has such worlds, so it fills this in. */
    public static Predicate<MinecraftServer> unpublisher = server -> false;

    private ModCommands() {
    }

    public static void register(IEventBus modBus) {
        PostEffects.ATTACHMENTS.register(modBus);
        PostEffects.init();
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            if (Feature.POSTEFFECT_COMMAND.isEnabled()) {
                PostEffects.register(event.getDispatcher());
            }
            if (Feature.ITEM_COMMAND.isEnabled()) {
                ItemFillCommand.register(event.getDispatcher(), event.getBuildContext());
            }
            if (Feature.UNPUBLISH_COMMAND.isEnabled() && event.getCommandSelection() == Commands.CommandSelection.INTEGRATED) {
                event.getDispatcher().register(Commands.literal("unpublish").requires(Commands.hasPermission(Commands.LEVEL_OWNERS)).executes(context -> {
                    if (!unpublisher.test(context.getSource().getServer())) {
                        throw NOT_PUBLISHED.create();
                    }
                    context.getSource().sendSuccess(() -> Component.translatable("commands.unpublish.success"), true);
                    return 1;
                }));
            }
        });
    }
}
