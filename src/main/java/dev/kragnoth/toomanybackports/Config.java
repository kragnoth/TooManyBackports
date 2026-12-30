package dev.kragnoth.toomanybackports;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;

/**
 * Switches for the backported content, and how much work to save on particles. Content that is off stays registered, so worlds keep the blocks they have and
 * clients and servers with different settings can still connect. It just can't be obtained any more.
 */
public final class Config {
    public static final Map<Feature.Drop, BooleanValue> DROPS = new EnumMap<>(Feature.Drop.class);
    public static final Map<Feature.Kind, BooleanValue> KINDS = new EnumMap<>(Feature.Kind.class);
    public static final Map<Feature, BooleanValue> FEATURES = new EnumMap<>(Feature.class);
    public static final ModConfigSpec.EnumValue<ParticleLevel> PARTICLE_LEVEL;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PARTICLES_NEVER_REDUCED;
    public static final BooleanValue FASTER_SCULK;
    public static final BooleanValue PAINT_MAPS_IN_BACKGROUND;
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
        builder.pop().comment("Less work for particles, for big bases with many machines. Not from a later Minecraft.",
            "A change applies at once, without a restart.").push("particles");
        PARTICLE_LEVEL = builder.comment(
            "OFF: Minecraft as it is.",
            "IDENTICAL: the same particles, drawn and moved with less work. Nothing looks different. The default.",
            "BALANCED: also fewer decorative particles beyond 12 blocks (35% at 32) and when more than 1500 are around. Recommended for big bases.",
            "STRONG: far fewer: all only within 6 blocks, a tenth at 24, none beyond, and fewer from 400 particles on.",
            "Only particles that blocks, machines and mobs show for decoration get fewer. Never those the server sends (like /particle),",
            "forced or always visible ones, block breaking, item pickup, fireworks, or the kinds in never_reduced.")
            .defineEnum("level", ParticleLevel.IDENTICAL);
        PARTICLES_NEVER_REDUCED = builder.comment("Kinds of particles that BALANCED and STRONG leave alone, because they tell the player something.",
            "Add the id of any other kind that should always appear, like \"create:steam_jet\".")
            .defineListAllowEmpty("never_reduced", List.of("minecraft:crit", "minecraft:enchanted_hit", "minecraft:block", "minecraft:block_marker",
                "minecraft:heart", "minecraft:angry_villager", "minecraft:happy_villager", "minecraft:note", "minecraft:vibration", "minecraft:shriek",
                "minecraft:sculk_charge", "minecraft:totem_of_undying", "minecraft:flash", "minecraft:firework", "minecraft:entity_effect",
                "minecraft:effect", "minecraft:instant_effect", "minecraft:infested", "minecraft:raid_omen", "minecraft:trial_omen"),
                () -> "minecraft:", id -> id instanceof String text && Identifier.tryParse(text) != null);
        builder.pop().comment("Less work for sculk, for worlds with ancient cities or a lot of it in builds. Not from a later Minecraft.",
            "A change applies at once, without a restart.").push("sculk");
        FASTER_SCULK = builder.comment("Sculk that hears nothing doesn't tick, and a sound isn't checked against sculk that is too far away to hear it.",
            "It reacts exactly as before.").define("faster_sculk", true);
        builder.pop().comment("Explorer maps, which stop the whole server for a moment when they are made. Not from a later Minecraft.",
            "A change applies at once, without a restart.").push("maps");
        PAINT_MAPS_IN_BACKGROUND = builder.comment("The land on a new explorer map is painted while the game goes on. It looks the same, but can appear a moment later.")
            .define("paint_in_background", true);
        builder.pop();
        SPEC = builder.build();
    }

    private Config() {
    }

    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }
}
