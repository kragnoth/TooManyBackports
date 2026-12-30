package dev.kragnoth.toomanybackports;

import java.util.EnumMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;

/**
 * Switches for the backported content. Content that is off stays registered, so worlds keep the blocks they have and
 * clients and servers with different settings can still connect. It just can't be obtained any more.
 */
public final class Config {
    public static final Map<Feature.Drop, BooleanValue> DROPS = new EnumMap<>(Feature.Drop.class);
    public static final Map<Feature.Kind, BooleanValue> KINDS = new EnumMap<>(Feature.Kind.class);
    public static final Map<Feature, BooleanValue> FEATURES = new EnumMap<>(Feature.class);
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Content is available only if its drop, its kind and its own switch are all true.",
            "Content that is off can't be crafted and isn't in the creative tabs. Blocks already placed stay.",
            "Restart the game after a change. /reload is enough for recipes, but not for the creative tabs.",
            "In multiplayer the server's file decides what can be crafted, and each player's own file what their creative tabs show.",
            "", "By the Minecraft version that added it").push("drops");
        for (Feature.Drop drop : Feature.Drop.values()) {
            DROPS.put(drop, builder.comment("Everything added in Minecraft " + drop.version).define(drop.key(), true));
        }
        builder.pop().comment("By the kind of content").push("kinds");
        for (Feature.Kind kind : Feature.Kind.values()) {
            KINDS.put(kind, builder.comment(kind.description).define(Feature.key(kind), true));
        }
        builder.pop().comment("One by one").push("features");
        for (Feature feature : Feature.values()) {
            FEATURES.put(feature, builder.comment(feature.description + " (" + feature.drop.version + ", " + Feature.key(feature.kind) + ")")
                .define(Feature.key(feature), feature.onByDefault));
        }
        builder.pop();
        SPEC = builder.build();
    }

    private Config() {
    }

    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }
}
