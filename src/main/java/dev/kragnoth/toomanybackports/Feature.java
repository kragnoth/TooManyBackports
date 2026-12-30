package dev.kragnoth.toomanybackports;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.Identifier;

/** A group of backported content that can be turned off by itself, by the drop that added it, or by its kind. */
public enum Feature {
    CINNABAR(Drop.V26_2, Kind.BUILDING_BLOCKS, "Cinnabar and its polished, brick and chiseled blocks"),
    SULFUR(Drop.V26_2, Kind.BUILDING_BLOCKS, "Sulfur and its polished, brick and chiseled blocks"),
    WOOL_STAIRS_AND_SLABS(Drop.V26_3, Kind.BUILDING_BLOCKS, "Wool stairs and slabs"),
    CONCRETE_STAIRS_AND_SLABS(Drop.V26_3, Kind.BUILDING_BLOCKS, "Concrete stairs and slabs"),
    POPLAR_WOOD(Drop.V26_3, Kind.WOOD, "Poplar logs, planks and everything made from them, boats included"),
    POPLAR_TREES(Drop.V26_3, Kind.PLANTS, "Poplar saplings and leaves"),
    RED_SHRUB(Drop.V26_3, Kind.PLANTS, "Red shrubs, also where they generate"),
    SHELF_MUSHROOM(Drop.V26_3, Kind.PLANTS, "Shelf mushrooms, their stews, and where they generate"),
    DAPPLED_FOREST(Drop.V26_3, Kind.BIOMES, "The Dappled Forest biome. Affects chunks generated after the change"),
    ABANDONED_CAMPS(Drop.V26_3, Kind.STRUCTURES, "Abandoned camps in 18 biomes. Affects chunks generated after the change"),
    EXPLORER_MAPS(Drop.V26_3, Kind.STRUCTURES, "Maps to other camps, ancient cities, mineshafts and more, found in camps"),
    CUSHIONS(Drop.V26_3, Kind.FURNITURE, "Cushions to sit on, in every color"),
    STRAW_BED(Drop.V26_3, Kind.FURNITURE, "Straw beds, which last one night"),
    MUSIC_DISC_BOUNCE(Drop.V26_2, Kind.MUSIC, "The music disc Bounce"),
    MUSIC_DISC_FLURRY(Drop.V26_4, Kind.MUSIC, "The music disc Flurry, also in igloo chests"),
    UNPUBLISH_COMMAND(Drop.V26_2, Kind.COMMANDS, "/unpublish, which closes a world opened to LAN"),
    POSTEFFECT_COMMAND(Drop.V26_3, Kind.COMMANDS, "/posteffect, which puts resource pack shaders on a player's screen"),
    ITEM_COMMAND(Drop.V26_3, Kind.COMMANDS, "/item fill and /item override"),
    JUKEBOX_PLAYLISTS(Drop.V26_4, Kind.MUSIC, "Jukeboxes play the discs in a chest on top of them"),
    SULFUR_CAVES(Drop.V26_2, Kind.BIOMES, "The Sulfur Caves biome, with its pools and the springs above it. Affects chunks generated after the change"),
    POTENT_SULFUR(Drop.V26_2, Kind.BUILDING_BLOCKS, "Potent sulfur, which makes gas and geysers, also where it generates"),
    SULFUR_SPIKE(Drop.V26_2, Kind.BUILDING_BLOCKS, "Sulfur spikes, also where they generate"),
    SULFUR_CUBE(Drop.V26_2, Kind.MOBS, "The Sulfur Cube, its bucket and spawn egg, and where it spawns"),
    CALCITE_BLOCKS(Drop.V26_4, Kind.BUILDING_BLOCKS, "Calcite stairs, slab, wall and pillar, polished calcite and its bricks"),
    PACKED_ICE_BRICKS(Drop.V26_4, Kind.BUILDING_BLOCKS, "Packed ice bricks and chiseled packed ice"),
    SNOW_BRICKS(Drop.V26_4, Kind.BUILDING_BLOCKS, "Snow bricks"),
    CHISELED_SOULSHALE(Drop.V26_4, Kind.BUILDING_BLOCKS, "Chiseled soulshale, also in ancient city chests"),
    BRITTLE_ICE(Drop.V26_4, Kind.NATURAL_BLOCKS, "Brittle ice, also where water touches blue ice"),
    ICE_CRYSTAL(Drop.V26_4, Kind.NATURAL_BLOCKS, "Ice crystals, also where they generate"),
    ICICLE(Drop.V26_4, Kind.NATURAL_BLOCKS, "Icicles, also where they generate"),
    FROSTBITE(Drop.V26_4, Kind.MOBS, "The Frostbite, a freezing zombie, and its ice balls. Zombies turn into it in powder snow"),
    FREEZING_POTIONS(Drop.V26_4, Kind.POTIONS, "Brewing potions and arrows of Freezing"),
    ICE_CAVES(Drop.V26_4, Kind.BIOMES, "The Ice Caves biome below frozen oceans. Affects chunks generated after the change"),
    MUSHROOMS_ANYWHERE(Drop.V26_4, Kind.VANILLA_TWEAKS, "Red and brown mushrooms can be placed on any solid block in any light. They spread as before"),
    SNOW_ON_PACKED_ICE(Drop.V26_4, Kind.VANILLA_TWEAKS, "Snow can lie on packed ice"),
    ENDER_PEARL_MOMENTUM(Drop.V26_3, Kind.VANILLA_TWEAKS, "Ender pearls stop your movement when they teleport you"),
    SHIELD_BEFORE_TOOLS(Drop.V26_3, Kind.VANILLA_TWEAKS, "Using a hoe or shovel with a shield in the other hand raises the shield. Sneak to use the tool"),
    BOUNCIER_BEDS(Drop.V26_2, Kind.VANILLA_TWEAKS, "Beds bounce a bit higher"),
    ARMADILLOS_IN_WATER(Drop.V26_3, Kind.VANILLA_TWEAKS, "Armadillos don't try to roll up in water"),
    ICE_INNER_FACES(Drop.V26_4, Kind.VANILLA_TWEAKS, "Kinds of see-through ice next to each other show no faces in between"),
    PEACEFUL_HOGLINS(Drop.V26_2, Kind.VANILLA_TWEAKS, "Hoglins also spawn in the Nether on Peaceful, where they don't attack. Not in Minecraft: 26.2 removes them there"),
    SNOWBALL_KNOCKBACK(Drop.V26_4, Kind.VANILLA_TWEAKS, false, "Snowballs knock players back"),
    SHORTER_STEERING_BOOSTS(Drop.V26_4, Kind.VANILLA_TWEAKS, false, "Carrots and fungi on a stick boost for 7 to 35 seconds instead of 7 to 49"),
    NO_BEDROCK_TELEPORTS(Drop.V26_3, Kind.VANILLA_TWEAKS, false, "Endermen and shulkers don't teleport onto bedrock"),
    RIDING_ENDERMEN(Drop.V26_3, Kind.VANILLA_TWEAKS, false, "Projectiles hurt Endermen that ride something"),
    FASTER_STRUCTURE_SEARCH(Drop.V26_4, Kind.PERFORMANCE, "/locate, explorer maps and new chunks rule out places for structures faster. Finds the same structures"),
    FEATURE_ORDER(Drop.V26_3, Kind.BUG_FIXES, "Features with the same contents don't cause \"Feature order cycle found\". Can move some decorations in new chunks"),
    FURNACE_RECIPES(Drop.V26_4, Kind.BUG_FIXES, "Breaking a furnace doesn't disconnect you when one of its recipes changed to another kind"),
    WAYPOINT_UPDATES(Drop.V26_3, Kind.BUG_FIXES, "News about an unknown waypoint doesn't disconnect you"),
    INHABITED_TIME(Drop.V26_3, Kind.BUG_FIXES, "Opening a world doesn't make its chunks more dangerous"),
    EMPTY_REGION_FILES(Drop.V26_3, Kind.BUG_FIXES, "Looking for structures leaves no empty files in the world folder"),
    LOST_FIREBALLS(Drop.V26_4, Kind.BUG_FIXES, "Fireballs that hit nothing disappear above the world"),
    PETS_AND_PORTALS(Drop.V26_4, Kind.BUG_FIXES, "Pets don't teleport away when their owner is in another dimension"),
    VILLAGER_SHEARING(Drop.V26_4, Kind.BUG_FIXES, "Shears don't take what a villager shows you"),
    BUTTON_HIGHLIGHT(Drop.V26_4, Kind.BUG_FIXES, "Buttons and sliders don't stay lit after a click"),
    RIDING_CAMERA(Drop.V26_3, Kind.BUG_FIXES, "The camera turns smoothly while you ride"),
    PARTICLE_LIMIT(Drop.V26_4, Kind.BUG_FIXES, "Particles with a limit of their own, like spore blossom air, keep appearing after very many particles at once");

    /** The Minecraft version that added the content. */
    public enum Drop {
        V26_2("26.2"), V26_3("26.3"), V26_4("26.4");

        public final String version;

        Drop(String version) {
            this.version = version;
        }

        String key() {
            return "drop_" + version.replace('.', '_');
        }
    }

    /** What sort of content it is. */
    public enum Kind {
        BUILDING_BLOCKS("Decorative blocks and their stairs, slabs and walls"),
        WOOD("Sets of wooden blocks, signs and boats"),
        PLANTS("Saplings, leaves, mushrooms and other plants"),
        FURNITURE("Things to sit and sleep on"),
        MUSIC("Music discs and jukebox playlists"),
        COMMANDS("New commands. Changes apply after /reload"),
        STRUCTURES("New structures, and the maps that lead to them"),
        MOBS("New mobs, their spawn eggs and what else belongs to them"),
        NATURAL_BLOCKS("Ice and other blocks found in the world"),
        POTIONS("Potions and tipped arrows"),
        BIOMES("New biomes in the overworld"),
        VANILLA_TWEAKS("Small changes to what Minecraft already has. Those that make something harder are off at first"),
        BUG_FIXES("Fixes for bugs of Minecraft 26.1.2"),
        PERFORMANCE("Less work for the same result");

        public final String description;

        Kind(String description) {
            this.description = description;
        }
    }

    private static final Map<Identifier, Feature> BY_ID = new HashMap<>();

    public final Drop drop;
    public final Kind kind;
    public final boolean onByDefault;
    public final String description;

    Feature(Drop drop, Kind kind, String description) {
        this(drop, kind, true, description);
    }

    Feature(Drop drop, Kind kind, boolean onByDefault, String description) {
        this.onByDefault = onByDefault;
        this.drop = drop;
        this.kind = kind;
        this.description = description;
    }

    public boolean isEnabled() {
        return Config.DROPS.get(drop).get() && Config.KINDS.get(kind).get() && Config.FEATURES.get(this).get();
    }

    /** Records which feature a block or item belongs to. */
    void own(Identifier id) {
        BY_ID.put(id, this);
    }

    public static Feature of(Identifier id) {
        Feature feature = BY_ID.get(id);
        if (feature == null) {
            throw new IllegalArgumentException(id + " doesn't belong to a feature");
        }
        return feature;
    }

    /** Whether it has blocks, items or recipes, rather than changing how something works. */
    public boolean hasContent() {
        return kind != Kind.VANILLA_TWEAKS && kind != Kind.BUG_FIXES && kind != Kind.PERFORMANCE;
    }

    static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
