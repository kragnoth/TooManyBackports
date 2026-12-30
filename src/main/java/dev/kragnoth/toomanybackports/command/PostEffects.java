package dev.kragnoth.toomanybackports.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.kragnoth.toomanybackports.TooManyBackports;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.synchronization.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The /posteffect command: full-screen shaders from resource packs, kept on each player. client.PostEffectRenderer draws them. */
public final class PostEffects {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
        DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TooManyBackports.MOD_ID);
    private static final Supplier<AttachmentType<List<Identifier>>> ACTIVE = ATTACHMENTS.register("post_effects",
        () -> AttachmentType.<List<Identifier>>builder(() -> List.of()).serialize(Identifier.CODEC.listOf().fieldOf("active"), list -> !list.isEmpty())
            .copyOnDeath().sync((holder, player) -> holder == player, Identifier.STREAM_CODEC.apply(ByteBufCodecs.list())).build());

    /** Only the client knows which effects its resource packs have, so it fills this in. */
    public static Supplier<Stream<Identifier>> available = Stream::of;
    private static final SuggestionProvider<CommandSourceStack> SUGGESTIONS = SuggestionProviders.cast(SuggestionProviders.register(
        Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, "post_effects"),
        (context, builder) -> SharedSuggestionProvider.suggestResource(available.get(), builder)));

    private static final SimpleCommandExceptionType ADD_FAILED = error("add");
    private static final SimpleCommandExceptionType CLEAR_FAILED = error("clear");
    private static final SimpleCommandExceptionType REMOVE_FAILED = error("remove");

    private PostEffects() {
    }

    public static List<Identifier> of(Player player) {
        return player.getData(ACTIVE);
    }

    /** Loads the class, so the suggestions exist on clients too. */
    public static void init() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("posteffect").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .then(Commands.literal("add").then(Commands.argument("targets", EntityArgument.players())
                .then(Commands.argument("posteffect", IdentifierArgument.id()).suggests(SUGGESTIONS).executes(context -> {
                    Identifier effect = IdentifierArgument.getId(context, "posteffect");
                    return change(context.getSource(), EntityArgument.getPlayers(context, "targets"), "add", effect, ADD_FAILED, old -> {
                        List<Identifier> effects = new ArrayList<>(old);
                        if (!effects.contains(effect)) {
                            effects.add(effect);
                        }
                        return effects;
                    });
                }))))
            .then(Commands.literal("remove").then(Commands.argument("targets", EntityArgument.players())
                .then(Commands.argument("posteffect", IdentifierArgument.id()).suggests(SUGGESTIONS).executes(context -> {
                    Identifier effect = IdentifierArgument.getId(context, "posteffect");
                    return change(context.getSource(), EntityArgument.getPlayers(context, "targets"), "remove", effect, REMOVE_FAILED,
                        old -> old.stream().filter(other -> !other.equals(effect)).toList());
                }))))
            .then(Commands.literal("clear").then(Commands.argument("targets", EntityArgument.players()).executes(context ->
                change(context.getSource(), EntityArgument.getPlayers(context, "targets"), "clear", null, CLEAR_FAILED, old -> List.of()))))
            .then(Commands.literal("list").then(Commands.argument("target", EntityArgument.player()).executes(context ->
                list(context.getSource(), EntityArgument.getPlayer(context, "target"))))));
    }

    private static int change(CommandSourceStack source, Collection<ServerPlayer> players, String action, @org.jspecify.annotations.Nullable Identifier effect,
        SimpleCommandExceptionType failure, UnaryOperator<List<Identifier>> edit) throws CommandSyntaxException {
        List<ServerPlayer> changed = new ArrayList<>();
        for (ServerPlayer player : players) {
            List<Identifier> before = of(player);
            List<Identifier> after = List.copyOf(edit.apply(before));
            if (!after.equals(before)) {
                player.setData(ACTIVE, after);
                changed.add(player);
            }
        }
        if (changed.isEmpty()) {
            throw failure.create();
        }
        String key = "commands.posteffect." + action + ".success." + (changed.size() == 1 ? "single" : "multiple");
        Object who = changed.size() == 1 ? changed.getFirst().getDisplayName() : changed.size();
        source.sendSuccess(() -> effect == null ? Component.translatable(key, who) : Component.translatable(key, effect.toString(), who), true);
        return changed.size();
    }

    private static int list(CommandSourceStack source, ServerPlayer player) {
        List<Identifier> effects = of(player);
        String names = effects.stream().map(Identifier::toString).collect(Collectors.joining(", "));
        source.sendSuccess(() -> effects.isEmpty() ? Component.translatable("commands.posteffect.list.empty", player.getDisplayName())
            : Component.translatable("commands.posteffect.list.success", player.getDisplayName(), effects.size(), names), false);
        return effects.size();
    }

    private static SimpleCommandExceptionType error(String action) {
        return new SimpleCommandExceptionType(Component.translatable("commands.posteffect." + action + ".failed"));
    }
}
