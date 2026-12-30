#!/usr/bin/env python3
"""Converts Minecraft 26.4 resources for the backported blocks into mojang-resources/ (ignored by git).

Reads the private decompile in reference-private/. Run from anywhere: python3 tools/import_resources.py
"""
import fnmatch, gzip, json, shutil, struct, sys
from pathlib import Path

from PIL import Image

import camps

ROOT = Path(__file__).resolve().parent.parent
REF = ROOT / "reference-private"
NEW, OLD = REF / "26.4/minecraft", REF / "26.1.2/minecraft"
NEW_DL, OLD_DL = REF / "26.4/downloaded-assets", REF / "26.1.2/downloaded-assets"
OUT = ROOT / "mojang-resources"
MOD = "toomanybackports"

COLORS = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split()
CUTS = ("stairs", "slab", "wall")
BLOCKS = {f"{c}_{m}_{s}" for c in COLORS for m in ("wool", "concrete") for s in ("stairs", "slab")}
for base, singles in {
    "cinnabar": ["cinnabar", "chiseled_cinnabar"], "polished_cinnabar": ["polished_cinnabar"], "cinnabar_brick": ["cinnabar_bricks"],
    "sulfur": ["sulfur", "chiseled_sulfur"], "polished_sulfur": ["polished_sulfur"], "sulfur_brick": ["sulfur_bricks"],
    "packed_ice_brick": ["packed_ice_bricks", "chiseled_packed_ice"], "snow_brick": ["snow_bricks"],
    "calcite": ["calcite_pillar"], "polished_calcite": ["polished_calcite"], "polished_calcite_brick": ["polished_calcite_bricks"],
}.items():
    BLOCKS |= set(singles) | {f"{base}_{c}" for c in CUTS}
BLOCKS.add("chiseled_soulshale")
POPLAR = ("log wood planks stairs slab fence fence_gate door trapdoor pressure_plate button sign wall_sign hanging_sign wall_hanging_sign "
          "shelf").split()
BLOCKS |= {f"poplar_{part}" for part in POPLAR} | {"stripped_poplar_log", "stripped_poplar_wood"}
POPLAR_COLORS = ("red", "orange", "yellow")
BLOCKS |= {f"{c}_poplar_leaves" for c in POPLAR_COLORS} | {"poplar_sapling", "potted_poplar_sapling", "red_shrub", "shelf_mushroom"}
WALL_BLOCKS = {"poplar_wall_sign", "poplar_wall_hanging_sign"}  # they share the standing block's drops
NO_ITEM = WALL_BLOCKS | {"potted_poplar_sapling"}
PARTICLES = [f"{c}_poplar_leaves" for c in POPLAR_COLORS]
# Recipes for vanilla items that need one of our blocks, and that block. "*" matches any ending.
VANILLA_RECIPES = {"mushroom_stew": "shelf_mushroom", "rabbit_stew_from_shelf_mushroom": "shelf_mushroom", "suspicious_stew_from_*": "shelf_mushroom"}
TRADES = {"emerald_poplar_sapling": "poplar_sapling", "emerald_shelf_mushroom": "shelf_mushroom", "emerald_poplar_log": "poplar_log"}
TREES = [f"{c}_poplar{litter}" for c in POPLAR_COLORS for litter in ("", "_leaf_litter")] + ["fallen_poplar_tree"]
BIOMES = ["dappled_forest"]
SIGNS = {"poplar": "poplar_planks"}  # wood: block its signs' particles come from
ITEMS = {"poplar_boat", "poplar_chest_boat"}  # items that aren't blocks
ENTITIES = {"poplar_boat", "poplar_chest_boat"}
EXTRA_TEXTURES = ("entity/boat/poplar", "entity/chest_boat/poplar", "gui/hanging_signs/poplar")
SONGS = ["bounce", "flurry"]
BLOCKS.add("straw_bed")
ITEMS |= {f"{c}_cushion" for c in COLORS} | {f"music_disc_{song}" for song in SONGS}
ENTITIES |= {"cushion"}
EXTRA_TEXTURES += tuple(f"entity/cushion/{c}_cushion" for c in COLORS)
# Texts that aren't the name of a block, item or entity. Ours get our namespace, the rest keep their key.
OUR_TEXTS = [f"jukebox_song.minecraft.{song}" for song in SONGS] + ["stat.minecraft.sleep_in_straw_bed"]
OTHER_TEXTS = ["mount.sit", "record.playingNext"]
OTHER_TEXTS += [key for key in json.loads((NEW / "assets/minecraft/lang/en_us.json").read_text("utf-8"))
                if key.startswith(("commands.posteffect.", "commands.unpublish.", "commands.item."))]
ITEMS |= set(camps.MAPS)
EXTRA_TEXTURES += tuple(f"map/decorations/{name}" for name in camps.MARKERS)
OTHER_TEXTS += [key for key in json.loads((NEW / "assets/minecraft/lang/en_us.json").read_text("utf-8")) if key.endswith("_camp_map") and key.startswith("filled_map.")]
# The ice update. Tags new in 26.4 that only list vanilla blocks have to be asked for by name.
BLOCKS |= {"brittle_ice", "ice_crystal", "icicle"}
TRADES |= {"emerald_ice_crystal": "ice_crystal", "emerald_icicle": "icicle"}
FORCED_TAGS = {"block": {"melts_icicle_above", "triggers_ambient_ice_crystal_sounds", "large_icicle_replaceable", "ice_crevasse_replaceables",
                         "ice_cave_ore_replaceables", "height_specific_ore_replaceables"}}
BIOMES.append("ice_caves")
# Placed features of the Ice Caves, and the block that has to be on for them to generate.
ICE_FEATURES = {"ice_cave_ore_*": None, "large_icicle": None, "snow_layers": None, "ice_crystals": "ice_crystal", "icicle_cluster": "icicle",
                "ice_crevasse": "brittle_ice"}
ALIASED_SOUNDS = {"music.overworld.sulfur_caves": "music.overworld.ice_caves"}  # 26.4 plays the same list in both
ITEMS |= {"ice_ball", "frostbite_spawn_egg"}
ENTITIES |= {"ice_ball", "frostbite"}
MOB_LOOT = ["frostbite"]
PARTICLES.append("freezing")
EXTRA_TEXTURES += ("mob_effect/freezing", "entity/zombie/frostbite", "entity/zombie/frostbite_baby", "entity/zombie/frostbite_outer_layer")
OUR_TEXTS.append("effect.minecraft.freezing")
OTHER_TEXTS += [f"advancements.adventure.what_goes_around_comes_around.{part}" for part in ("title", "description")]
POTIONS = ["freezing"]
ICE_SOUNDS = ("block.brittle_ice.", "block.ice_crystal.", "block.icicle.", "entity.frostbite.", "entity.ice_ball.", "entity.parrot.imitate.frostbite",
              "entity.zombie.converted_to_frostbite", "entity.drowned.converted_to_zombie", "event.mob_effect.freezing")
IDS = BLOCKS | ITEMS | ENTITIES
SOUND_GROUPS = ("block.sulfur.", "block.cinnabar.", "block.packed_ice.", "block.chiseled_soulshale.", "block.poplar_leaves.", "block.shelf_mushroom.", "block.red_shrub.", "block.straw_bed.", "entity.cushion.",
                *(f"music_disc.{song}" for song in SONGS), *ICE_SOUNDS)
# Tags for features that aren't backported yet.
SKIP_TAGS = ("no_wolf_retaliation", "washed_away_by_fluids", "blocks_motion_no_leaves", "clonable_maps", "extendable_maps",
             "dangerous_for_teleportation", "enderman_does_not_teleport_to", "cat_does_not_teleport_to", "pathfinding/")
KEEP_TAGS = ()  # new tags we need although they only have vanilla members

# ---- the sulfur content of 26.2
BLOCKS |= {"potent_sulfur", "sulfur_spike"}
ITEMS |= {"sulfur_cube_bucket", "sulfur_cube_spawn_egg"}
ENTITIES |= {"sulfur_cube"}
IDS = BLOCKS | ITEMS | ENTITIES | {"sulfur_cube_hot", "bounciness", "friction_modifier", "air_drag_modifier"}
BIOMES += ["sulfur_caves"]
TRADES["emerald_sulfur_spike"] = "sulfur_spike"
PARTICLES += ["sulfur_bubbles", "noxious_gas", "geyser_base", "geyser_poof", "geyser_plume", "sulfur_cube_goo"]
EXTRA_TEXTURES += tuple(f"entity/sulfur_cube/sulfur_cube_{layer}" for layer in ("outer", "outer_small", "inner", "inner_small"))
SOUND_GROUPS += ("block.potent_sulfur.", "block.sulfur_spike.", "entity.sulfur_cube.", "entity.small_sulfur_cube.",
                 "item.bucket.empty_sulfur_cube", "item.bucket.fill_sulfur_cube", "music.overworld.sulfur_caves")
OUR_TEXTS += ["entity.minecraft.sulfur_cube.content"]
OTHER_TEXTS += ["advancements.husbandry.uh_oh.title", "advancements.husbandry.uh_oh.description",
                *(f"death.attack.sulfurCubeHot{end}" for end in ("", ".item", ".player")),
                *(f"attribute.name.{name}" for name in ("bounciness", "friction_modifier", "air_drag_modifier"))]
KEEP_TAGS += ("sulfur_cube_", "causes_periodic_geyser_eruptions", "causes_continuous_geyser_eruptions", "not_affected_by_geysers",
              "concrete", "concrete_powders", "glazed_terracotta")
# Our placed features for the caves, and the blocks that have to be on for each.
SULFUR_FEATURES = {"rooted_sulfur_spring": ["sulfur", "potent_sulfur"], "sulfur_pool": ["sulfur", "potent_sulfur"],
                   "sulfur_spike_cluster": ["sulfur", "sulfur_spike"], "sulfur_spike": ["sulfur", "sulfur_spike"], "glow_lichen": []}

skipped = []  # recipes that need something not backported yet


def load(path):
    return json.loads(path.read_text("utf-8"))


def save(rel, data):
    path = OUT / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", "utf-8")


def strings(node):
    if isinstance(node, str):
        yield node
    elif isinstance(node, dict):
        for value in node.values():
            yield from strings(value)
    elif isinstance(node, list):
        for value in node:
            yield from strings(value)


def rewrite(node, fn):
    if isinstance(node, str):
        return fn(node)
    if isinstance(node, dict):
        return {k: rewrite(v, fn) for k, v in node.items()}
    if isinstance(node, list):
        return [rewrite(v, fn) for v in node]
    return node


def strip(ref):
    return ref.removeprefix("minecraft:")


# ---- models and textures: keep pointing at vanilla for what 26.1.2 has, copy the rest

copied = set()


def asset_ref(ref):
    name = strip(ref)
    if ":" in name or "/" not in name:
        return ref
    for kind, ext in (("models", "json"), ("textures", "png")):
        rel = f"assets/minecraft/{kind}/{name}.{ext}"
        if (kind, name) in copied:
            return f"{MOD}:{name}"
        if not (NEW / rel).exists() or (OLD / rel).exists():
            continue
        copied.add((kind, name))
        target = f"assets/{MOD}/{kind}/{name}.{ext}"
        if kind == "models":
            save(target, rewrite(load(NEW / rel), asset_ref))
        else:
            (OUT / target).parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(NEW / rel, OUT / target)
            meta = NEW / f"{rel}.mcmeta"
            if meta.exists():
                shutil.copyfile(meta, OUT / f"{target}.mcmeta")
        # A model and a texture can share a name, so do both.
        other = f"assets/minecraft/textures/{name}.png"
        if kind == "models" and (NEW / other).exists() and not (OLD / other).exists():
            (OUT / f"assets/{MOD}/textures/{name}.png").parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(NEW / other, OUT / f"assets/{MOD}/textures/{name}.png")
            if (NEW / f"{other}.mcmeta").exists():
                shutil.copyfile(NEW / f"{other}.mcmeta", OUT / f"assets/{MOD}/textures/{name}.png.mcmeta")
        return f"{MOD}:{name}"
    return ref


# ---- data

def our_id(ref):
    return f"{MOD}:{strip(ref)}" if strip(ref) in IDS and not ref.startswith("#") else ref


CAN_SHEAR = {"condition": "minecraft:match_tool", "predicate": {"items": "minecraft:shears"}}
CAN_SILK_TOUCH = {"condition": "minecraft:match_tool", "predicate": {"predicates": {
    "minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}


def old_condition(node):
    if isinstance(node, str):
        return {"minecraft:tool/can_shear": CAN_SHEAR, "minecraft:tool/can_silk_touch": CAN_SILK_TOUCH}[node]
    kind = node["type"]
    if kind == "minecraft:match_block":
        return {"condition": "minecraft:block_state_property", "block": our_id(node["blocks"]), "properties": node["state"]}
    if kind in ("minecraft:any_of", "minecraft:all_of"):
        return {"condition": kind, "terms": [old_condition(t) for t in node["terms"]]}
    if kind == "minecraft:inverted":
        return {"condition": kind, "term": old_condition(node["term"])}
    if kind in ("minecraft:survives_explosion", "minecraft:table_bonus"):
        return {"condition": kind, **{k: v for k, v in node.items() if k != "type"}}
    sys.exit(f"can't convert loot condition {kind}")


def old_conditions(node):
    if "condition" not in node:
        return {}
    condition = old_condition(node["condition"])
    return {"conditions": condition["terms"] if condition["condition"] == "minecraft:all_of" else [condition]}


def old_function(node):
    kind = node["type"]
    if kind == "minecraft:set_count":
        return {"function": kind, "count": node["count"], "add": node.get("add", False), **old_conditions(node)}
    if kind == "minecraft:enchanted_count_increase":
        return {"function": kind, "enchantment": node["enchantment"], "count": node["count"], **old_conditions(node)}
    if kind == "minecraft:explosion_decay":
        return {"function": kind, **old_conditions(node)}
    sys.exit(f"can't convert loot modifier {kind}")


def old_entry(node):
    out = {"type": node["type"], **old_conditions(node)}
    if node["type"] == "minecraft:alternatives":
        out["children"] = [old_entry(c) for c in node["children"]]
    elif node["type"] == "minecraft:item":
        out["name"] = our_id(node["name"])
    else:
        sys.exit(f"can't convert loot entry {node['type']}")
    if "modifier" in node:
        out["functions"] = [old_function(f) for f in node["modifier"]]
    return out


def convert_loot(name, kind="blocks"):
    """26.4 loot tables use new field names. Stops on anything it doesn't know rather than guess."""
    table = load(NEW / f"data/minecraft/loot_table/{kind}/{name}.json")
    pools = [{"rolls": p["rolls"], "bonus_rolls": 0.0, "entries": [old_entry(e) for e in p["entries"]], **old_conditions(p)} for p in table["pools"]]
    return {"type": table["type"], "pools": pools, "random_sequence": f"{MOD}:{kind}/{name}"}


# ---- signs: 26.4 draws them as block models, 26.1.2 with the older 64x32 textures. Same art, packed differently.
# Each line moves one face: x, y, width, height on the old sheet, x, y on the new one, and how it is flipped.
SIGN_FACES = {
    "sign": [(2, 0, 24, 2, 0, 0, ""), (26, 0, 24, 2, 0, 28, "v"), (0, 2, 2, 12, 24, 16, ""), (2, 2, 24, 12, 0, 2, ""),
             (26, 2, 2, 12, 24, 2, ""), (28, 2, 24, 12, 0, 16, ""), (4, 14, 2, 2, 28, 30, "v"), (0, 16, 2, 14, 30, 16, ""),
             (2, 16, 2, 14, 28, 0, ""), (4, 16, 2, 14, 30, 0, ""), (6, 16, 2, 14, 28, 16, "")],
    "hanging_sign": [(2, 12, 14, 2, 2, 14, ""), (16, 12, 14, 2, 2, 26, "v"), (0, 14, 2, 10, 0, 16, ""), (2, 14, 14, 10, 2, 16, ""),
                     (16, 14, 2, 10, 16, 16, ""), (18, 14, 14, 10, 18, 16, ""), (4, 0, 16, 4, 0, 0, ""), (20, 0, 16, 4, 0, 9, "hv"),
                     (0, 4, 4, 2, 16, 7, ""), (4, 4, 16, 2, 0, 4, ""), (20, 4, 4, 2, 16, 4, ""), (24, 4, 16, 2, 0, 7, ""),
                     (0, 6, 3, 6, 22, 7, ""), (6, 6, 3, 6, 28, 7, ""), (14, 6, 12, 6, 20, 0, "")],
}


def import_signs():
    for wood, particle in SIGNS.items():
        for kind, faces in SIGN_FACES.items():
            sheet = Image.open(NEW / f"assets/minecraft/textures/block/{wood}_{kind}.png").convert("RGBA")
            old = Image.new("RGBA", (64, 32))
            for x, y, w, h, nx, ny, flip in faces:
                face = sheet.crop((nx, ny, nx + w, ny + h))
                face = face.transpose(Image.Transpose.FLIP_LEFT_RIGHT) if "h" in flip else face
                face = face.transpose(Image.Transpose.FLIP_TOP_BOTTOM) if "v" in flip else face
                old.paste(face, (x, y))
            target = OUT / f"assets/{MOD}/textures/entity/signs/{'hanging/' if kind == 'hanging_sign' else ''}{wood}.png"
            target.parent.mkdir(parents=True, exist_ok=True)
            old.save(target)
            save(f"assets/{MOD}/models/block/{wood}_{kind}.json", {"textures": {"particle": f"{MOD}:block/{particle}"}})
            for block in (f"{wood}_{kind}", f"{wood}_wall_{kind}"):
                save(f"assets/{MOD}/blockstates/{block}.json", {"variants": {"": {"model": f"{MOD}:block/{wood}_{kind}"}}})


def enabled(name):
    """Loads the file only while the config has this block or item on."""
    return {"neoforge:conditions": [{"type": f"{MOD}:enabled", "id": f"{MOD}:{name}"}]}


def import_recipes():
    known = {p.stem for p in (OLD / "assets/minecraft/items").glob("*.json")} | IDS
    recipes = {}
    for path in sorted((NEW / "data/minecraft/recipe").glob("*.json")):
        recipe = load(path)
        owner = next((block for pattern, block in VANILLA_RECIPES.items() if fnmatch.fnmatch(path.stem, pattern)), None)
        if owner is None:
            if (OLD / "data/minecraft/recipe" / path.name).exists():
                continue
            result = recipe.get("result", {})
            owner = strip(result.get("id", "") if isinstance(result, dict) else result)
            if owner not in IDS:
                continue
        parts = [recipe.get(k) for k in ("ingredient", "ingredients", "key", "input", "material")]
        items = [strip(s) for s in strings(parts) if not s.startswith("#")]
        tags = [strip(s[1:]) for s in strings(parts) if s.startswith("#")]
        new_tags = [t for t in tags if not (OLD / f"data/minecraft/tags/item/{t}.json").exists() and t not in NEW_TAGS["item"]]
        if any(i not in known for i in items) or new_tags:
            skipped.append(f"recipe {path.stem}: needs {[i for i in items if i not in known] + new_tags}")
            continue
        save(f"data/{MOD}/recipe/{path.name}", {**enabled(owner), **rewrite(recipe, lambda s: tag_or_id(s, "item"))})
        recipes[path.stem] = owner
    count = 0
    for path in sorted((NEW / "data/minecraft/advancement/recipes").rglob("*.json")):
        if path.stem not in recipes:
            continue
        adv = load(path)
        for criterion in adv["criteria"].values():
            if criterion["trigger"] == "minecraft:recipe_unlocked":
                criterion["conditions"] = {"recipe": f"{MOD}:{strip(criterion['conditions']['recipes'])}"}
            else:
                criterion["conditions"] = rewrite(criterion["conditions"], lambda s: tag_or_id(s, "item"))
        adv["rewards"]["recipes"] = [f"{MOD}:{strip(r)}" for r in adv["rewards"]["recipes"]]
        rel = path.relative_to(NEW / "data/minecraft/advancement")
        save(f"data/{MOD}/advancement/{rel}", {**enabled(recipes[path.stem]), **adv})
        count += 1
    return len(recipes), count


NEW_TAGS = {"block": set(), "item": set(), "entity_type": set(), "damage_type": set()}


def tag_or_id(ref, kind):
    if ref.startswith("#"):
        return f"#{MOD}:{strip(ref[1:])}" if strip(ref[1:]) in NEW_TAGS[kind] else ref
    return our_id(ref)


def import_tags(kind):
    """Adds our blocks to the vanilla tags they are in on 26.4. Tags new since 26.1.2 go in our namespace."""
    base = NEW / f"data/minecraft/tags/{kind}"
    tags = {str(p.relative_to(base))[:-5]: [v if isinstance(v, str) else v["id"] for v in load(p)["values"]] for p in base.rglob("*.json")}
    tags = {n: v for n, v in tags.items() if not n.startswith(SKIP_TAGS)}
    old = {n for n in tags if (OLD / f"data/minecraft/tags/{kind}/{n}.json").exists()}
    known = {p.stem for p in (OLD / "assets/minecraft/items").glob("*.json")} | {p.stem for p in (OLD / "assets/minecraft/blockstates").glob("*.json")}
    known |= {p.stem for folder in ("damage_type", "loot_table/entities") for p in (OLD / "data/minecraft" / folder).glob("*.json")}

    def ours(value):
        return strip(value[1:]) in NEW_TAGS[kind] if value.startswith("#") else strip(value) in IDS

    while True:
        found = {n for n, v in tags.items() if n not in old and (n.startswith(KEEP_TAGS) or n in FORCED_TAGS.get(kind, ()) or any(map(ours, v)))}
        if found == NEW_TAGS[kind]:
            break
        NEW_TAGS[kind] = found
    for name, values in tags.items():
        if name in old:
            values = [v for v in values if ours(v)]
        elif name in NEW_TAGS[kind]:
            values = [v for v in values if ours(v) or (strip(v[1:]) in old if v.startswith("#") else strip(v) in known)]
        else:
            continue
        if values:
            save(f"data/{'minecraft' if name in old else MOD}/tags/{kind}/{name}.json", {"values": [tag_or_id(v, kind) for v in values]})


# ---- world generation: 26.4 flattened its files and shortened how blocks are written

def old_state(node):
    if isinstance(node, str):
        return {"Name": our_id(node)}
    return {"Name": our_id(node["id"]), **({"Properties": node["properties"]} if "properties" in node else {})}


def old_provider(node):
    if isinstance(node, str) or "id" in node:
        return {"type": "minecraft:simple_state_provider", "state": old_state(node)}
    if node["type"] == "minecraft:weighted":
        return {"type": "minecraft:weighted_state_provider", "entries": [{"data": old_state(e["data"]), "weight": e["weight"]} for e in node["entries"]]}
    sys.exit(f"can't convert block provider {node['type']}")


OUR_TYPES = {"minecraft:poplar_foliage_placer", "minecraft:poplar_trunk_placer", "minecraft:shelf_mushroom"}


def old_part(node):
    """A decorator or a foliage or trunk placer."""
    out = {k: old_provider(v) if k in ("block_state_provider", "block_provider") else v for k, v in node.items()}
    if out["type"] in OUR_TYPES:
        out["type"] = f"{MOD}:{strip(out['type'])}"
    return out


def convert_tree(name):
    tree = load(NEW / f"data/minecraft/worldgen/feature/{name}.json")
    kind = tree.pop("type")
    # 26.1.2 puts dirt under trunks by default, the same rule as soil_beneath_tree.
    assert tree.pop("below_trunk_provider", "minecraft:soil_beneath_tree") == "minecraft:soil_beneath_tree", name
    for key, value in tree.items():
        if key.endswith("_provider"):
            tree[key] = old_provider(value)
        elif key.endswith("_placer"):
            tree[key] = old_part(value)
        elif key.endswith("decorators"):
            tree[key] = [old_part(v) for v in value]
    return {"type": kind, "config": tree}


def old_spawns(attribute):
    assert not attribute["spawn_costs"]
    spawners = {c: [] for c in ("ambient", "axolotls", "creature", "misc", "monster", "underground_water_creature", "water_ambient", "water_creature")}
    for category, entries in attribute["spawns_by_category"].items():
        for entry in entries:
            count = entry["count"]
            low, high = (count, count) if isinstance(count, int) else (count["min_inclusive"], count["max_inclusive"])
            spawners[category].append({"type": our_id(entry["type"]), "minCount": low, "maxCount": high, "weight": entry["weight"]})
    return spawners


def flat_rules(rule):
    """26.1.2 has no any_of, all_of or height_match for ores: yields one simple rule each, with the heights it holds for."""
    kind = strip(rule["predicate_type"])
    if kind == "any_of":
        for part in rule["rules"]:
            yield from flat_rules(part)
    elif kind == "all_of":
        height, other = rule["rules"]
        assert height["predicate_type"] == "minecraft:height_match", rule
        for simple, limits in flat_rules(other):
            yield simple, {**limits, "min_y": height["min_inclusive"], "max_y": height["max_inclusive"]}
    else:
        assert kind == "tag_match", rule
        yield {**rule, "tag": f"{MOD}:{strip(rule['tag'])}" if strip(rule["tag"]) in NEW_TAGS["block"] else rule["tag"]}, {}


def convert_ore(feature):
    parts = [part["feature"] for part in feature["features"]] if feature["type"] == "minecraft:sequence" else [feature]
    veins = [{"size": part["size"], "discard_chance_on_air_exposure": part["discard_chance_on_air_exposure"],
              "targets": [{"state": old_state(target["state"]), "target": rule, **limits}
                          for target in part["targets"] for rule, limits in flat_rules(target["target"])]} for part in parts]
    return {"type": f"{MOD}:ore_veins", "config": {"veins": veins}}


def old_placement(node):
    if node["type"] == "minecraft:offset":
        assert node["x"] == node["z"], node
        return {"type": "minecraft:random_offset", "xz_spread": node["x"], "y_spread": node["y"]}
    return rewrite(node, lambda s: f"{MOD}:{strip(s)}" if strip(s) in NEW_TAGS["block"] else our_id(s))


def import_ice_features(base):
    names = {p.stem: owner for pattern, owner in ICE_FEATURES.items() for p in (NEW / "data/minecraft/worldgen/placed_feature").glob(f"{pattern}.json")}
    for name, owner in names.items():
        placed = load(NEW / f"data/minecraft/worldgen/placed_feature/{name}.json")
        feature = strip(placed["feature"])
        filters = [{"type": f"{MOD}:enabled", "id": f"{MOD}:{owner}"}] if owner else []
        save(f"{base}/placed_feature/{name}.json", {"feature": f"{MOD}:{feature}", "placement": filters + [old_placement(p) for p in placed["placement"]]})
        config = load(NEW / f"data/minecraft/worldgen/feature/{feature}.json")
        if feature.startswith("ice_cave_ore_"):
            save(f"{base}/configured_feature/{feature}.json", convert_ore(config))
        elif config["type"] == "minecraft:simple_block":
            save(f"{base}/configured_feature/{feature}.json", {"type": config["type"], "config": {"to_place": old_provider(config["to_place"])}})
        else:  # our own class, see worldgen/IceCaves
            save(f"{base}/configured_feature/{feature}.json", {"type": f"{MOD}:{feature}", "config": {}})
    return set(names)


def import_worldgen():
    base = f"data/{MOD}/worldgen"
    for name in TREES:
        save(f"{base}/configured_feature/{name}.json", convert_tree(name))
    ours = {p.stem for p in (ROOT / f"src/main/resources/{base}/placed_feature").glob("*.json")} | SULFUR_FEATURES.keys() | import_ice_features(base)
    for name in BIOMES:
        biome = load(NEW / f"data/minecraft/worldgen/biome/{name}.json")
        biome["spawners"] = old_spawns(biome["attributes"].pop("minecraft:gameplay/natural_mob_spawns")["argument"])
        for entry in (e for entries in biome["spawners"].values() for e in entries):
            entry["type"] = our_id(entry["type"])
        biome["spawn_costs"] = {}
        for music in biome["attributes"].get("minecraft:audio/background_music", {}).values():
            alias = ALIASED_SOUNDS.get(strip(music["sound"]))
            music["sound"] = f"{MOD}:{alias}" if alias else music["sound"]
        for step in biome["features"]:
            for i, feature in enumerate(step):
                if strip(feature) in ours:
                    step[i] = f"{MOD}:{strip(feature)}"
                elif not (OLD / f"data/minecraft/worldgen/placed_feature/{strip(feature)}.json").exists():
                    sys.exit(f"biome {name} needs placed feature {feature}")
        if name == "dappled_forest":  # a surface rule in 26.4, see CoarseDirtFeature
            biome["features"][0].append(f"{MOD}:dappled_forest_coarse_dirt")
        if name == "sulfur_caves":  # also a surface rule in 26.4, see SulfurBandsFeature
            biome["features"][0].insert(0, f"{MOD}:sulfur_cave_bands")
            biome["attributes"]["minecraft:audio/background_music"]["default"]["sound"] = f"{MOD}:music.overworld.sulfur_caves"
        save(f"{base}/biome/{name}.json", biome)
        for path in (NEW / "data/minecraft/tags/worldgen/biome").rglob("*.json"):
            rel = path.relative_to(NEW)
            if f"minecraft:{name}" in load(path)["values"] and (OLD / rel).exists():
                save(rel, {"values": [f"{MOD}:{b}" for b in BIOMES if f"minecraft:{b}" in load(path)["values"]]})


# ---- sulfur: caves, springs and the cube

def import_sulfur_caves():
    base, new = f"data/{MOD}/worldgen", NEW / "data/minecraft/worldgen"
    noise = load(new / "noise/sulfur_cave_gradient.json")
    save(f"{base}/noise/sulfur_cave_gradient.json", {"firstOctave": noise["base_octave"], "amplitudes": noise["amplitude_modifiers"]})

    cluster = load(new / "feature/sulfur_spike_cluster.json")
    cluster = {k.replace("speleothem_block", "dripstone_block").replace("_of_speleothem", "_of_dripstone_column"): v for k, v in cluster.items()
               if k not in ("type", "base_block", "pointed_block", "replaceable_blocks")}
    spikes = [{"feature": {"type": f"{MOD}:sulfur_spike", "config": {}}, "placement": [old_placement(p) for p in choice["placement"]]}
              for choice in load(new / "feature/sulfur_spike.json")["features"]]
    lichen = load(new / "feature/glow_lichen.json")
    del lichen["type"]
    for name, feature in {
        "sulfur_spike_cluster": {"type": f"{MOD}:sulfur_spike_cluster", "config": cluster},
        "sulfur_spike": {"type": "minecraft:simple_random_selector", "config": {"features": spikes}},
        "glow_lichen": {"type": "minecraft:multiface_growth", "config": rewrite(lichen, our_id)},
        "sulfur_pool": {"type": f"{MOD}:sulfur_pool", "config": {}},
        "rooted_sulfur_spring": {"type": f"{MOD}:sulfur_spring", "config": {}},
    }.items():
        save(f"{base}/configured_feature/{name}.json", feature)
        placement = [old_placement(p) for p in load(new / f"placed_feature/{name}.json")["placement"]]
        enabled_only = [{"type": f"{MOD}:enabled", "id": f"{MOD}:{block}"} for block in SULFUR_FEATURES[name]]
        save(f"{base}/placed_feature/{name}.json", {"feature": f"{MOD}:{name}", "placement": enabled_only + placement})

    version = json.loads((OLD / "version.json").read_text("utf-8"))["world_version"]
    for path in (NEW / "data/minecraft/structure/spring").glob("*.nbt"):
        target = OUT / f"data/{MOD}/structure/spring/{path.name}"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(gzip.compress(old_structure(gzip.decompress(path.read_bytes()), version), mtime=0))


def import_cube_archetypes():
    """In 26.4 these are a registry of the game. Ours is one of the mod, so its files are one folder deeper."""
    def convert(value):
        name = strip(value)
        ours = name.startswith(("sulfur_cube", "entity.sulfur_cube", "#minecraft:sulfur_cube")) or "_add_" in name or "_mul_" in name
        return value.replace("minecraft:", f"{MOD}:") if ours else our_id(value)

    for path in (NEW / "data/minecraft/sulfur_cube_archetype").glob("*.json"):
        archetype = rewrite(load(path), convert)
        for entry in archetype.get("location_based_effects", []):
            effect = entry["effect"]
            effect["block_state"] = old_provider(effect["block_state"])
            for predicate in effect["predicate"]["predicates"]:
                if predicate["type"] == "minecraft:matching_fluids":
                    del predicate["state"]  # only still water counts as "water" in 26.1.2
            entry["requirements"] = old_requirements(entry["requirements"])
        save(f"data/{MOD}/{MOD}/sulfur_cube_archetype/{path.name}", archetype)
    save(f"data/{MOD}/damage_type/sulfur_cube_hot.json", load(NEW / "data/minecraft/damage_type/sulfur_cube_hot.json"))
    save(f"data/{MOD}/loot_table/entities/sulfur_cube.json", {"type": "minecraft:entity"})  # only the block inside drops


def old_requirements(node):
    out = {"condition": node["type"], **{k: v for k, v in node.items() if k != "type"}}
    if "terms" in out:
        out["terms"] = [old_requirements(term) for term in out["terms"]]
    if "term" in out:
        out["term"] = old_requirements(out["term"])
    if "predicate" in out:
        out["predicate"] = {strip(k): v for k, v in out["predicate"].items()}
    return out


def old_structure(nbt, version):
    """Renames our blocks and the palette's keys, which NBT stores as a length and the text, and says which version the file is for."""
    for block in BLOCKS:
        old, new = f"minecraft:{block}".encode(), f"{MOD}:{block}".encode()
        nbt = nbt.replace(struct.pack(">H", len(old)) + old, struct.pack(">H", len(new)) + new)
    start = nbt.index(b"\x09\x00\x07palette\x0a")
    later = [nbt.find(key, start + 1) for key in (b"\x09\x00\x06blocks\x0a", b"\x09\x00\x04size\x03", b"\x09\x00\x08entities", b"\x03\x00\x0bDataVersion")]
    end = min([at for at in later if at > 0], default=len(nbt))
    palette = nbt[start:end].replace(b"\x08\x00\x02id", b"\x08\x00\x04Name").replace(b"\x0a\x00\x0aproperties", b"\x0a\x00\x0aProperties")
    nbt = nbt[:start] + palette + nbt[end:]
    key = b"\x03\x00\x0bDataVersion"
    at = nbt.index(key) + len(key)
    return nbt[:at] + struct.pack(">i", version) + nbt[at + 4:]


def import_trades():
    for name, owner in TRADES.items():
        trade = load(NEW / f"data/minecraft/villager_trade/wandering_trader/{name}.json")
        save(f"data/{MOD}/villager_trade/wandering_trader/{name}.json", {**enabled(owner), **rewrite(trade, our_id)})
    for path in (NEW / "data/minecraft/tags/villager_trade/wandering_trader").glob("*.json"):
        ours = [n for n in TRADES if f"minecraft:wandering_trader/{n}" in load(path)["values"]]
        if ours:  # not required, because the config can take a trade away
            save(path.relative_to(NEW), {"values": [{"id": f"{MOD}:wandering_trader/{n}", "required": False} for n in ours]})


def import_particles():
    for name in PARTICLES:
        textures = [strip(t) for t in load(NEW / f"assets/minecraft/particles/{name}.json")["textures"]]
        for texture in textures:
            target = OUT / f"assets/{MOD}/textures/particle/{texture}.png"
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(NEW / f"assets/minecraft/textures/particle/{texture}.png", target)
        save(f"assets/{MOD}/particles/{name}.json", {"textures": [f"{MOD}:{t}" for t in textures]})


def import_songs():
    for name in SONGS:
        song = load(NEW / f"data/minecraft/jukebox_song/{name}.json")
        song["sound_event"] = f"{MOD}:{strip(song['sound_event'])}"
        song["description"]["translate"] = f"jukebox_song.{MOD}.{name}"
        save(f"data/{MOD}/jukebox_song/{name}.json", song)


def import_sounds():
    result = {}
    for event, spec in load(NEW_DL / "minecraft/sounds.json").items():
        names = [event] * event.startswith(SOUND_GROUPS) + [alias for old, alias in ALIASED_SOUNDS.items() if old == event]
        if not names:
            continue
        entries = []
        for sound in spec["sounds"]:
            name = strip(sound if isinstance(sound, str) else sound["name"])
            if not (isinstance(sound, dict) and sound.get("type") == "event") and not (OLD_DL / f"minecraft/sounds/{name}.ogg").exists():
                target = OUT / f"assets/{MOD}/sounds/{name}.ogg"
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(NEW_DL / f"minecraft/sounds/{name}.ogg", target)
                name = f"{MOD}:{name}"
            entries.append(name if isinstance(sound, str) else {**sound, "name": name})
        result |= {name: {**spec, "sounds": entries} for name in names}
    save(f"assets/{MOD}/sounds.json", result)
    return len(result)


def import_lang():
    files = [NEW / "assets/minecraft/lang/en_us.json", *sorted((NEW_DL / "minecraft/lang").glob("*.json"))]
    known = load(OLD / "assets/minecraft/lang/en_us.json")
    subtitles = sorted({spec["subtitle"] for spec in load(OUT / f"assets/{MOD}/sounds.json").values() if "subtitle" in spec} - known.keys())
    for path in files:
        lang = load(path)
        ours = {f"{kind}.{MOD}.{name}": lang[f"{kind}.minecraft.{name}"] for kind, names in (("block", BLOCKS), ("item", ITEMS), ("entity", ENTITIES))
                for name in sorted(names) if f"{kind}.minecraft.{name}" in lang}
        ours |= {f"biome.{MOD}.{b}": lang[f"biome.minecraft.{b}"] for b in BIOMES if f"biome.minecraft.{b}" in lang}
        ours |= {key: lang[key] for key in subtitles + OTHER_TEXTS if key in lang and key not in known}
        ours |= {key.replace(".minecraft.", f".{MOD}."): lang[key] for key in OUR_TEXTS if key in lang}
        for potion in POTIONS:
            for item in ("potion", "splash_potion", "lingering_potion", "tipped_arrow"):
                if (key := f"item.minecraft.{item}.effect.{potion}") in lang:
                    ours[f"item.minecraft.{item}.effect.{MOD}.{potion}"] = lang[key]
        if ours:
            save(f"assets/{MOD}/lang/{path.name}", ours)


def main():
    for path in (NEW, OLD, NEW_DL, OLD_DL):
        if not path.is_dir():
            sys.exit(f"missing {path}: see reference-private/README.md")
    shutil.rmtree(OUT, ignore_errors=True)
    sign_blocks = {f"{wood}_{kind}" for wood in SIGNS for kind in ("sign", "wall_sign", "hanging_sign", "wall_hanging_sign")}
    for name in sorted(BLOCKS | ITEMS):
        for kind in ("blockstates", "items"):
            if (kind == "blockstates" and name in ITEMS | sign_blocks) or (kind == "items" and name in NO_ITEM):
                continue
            save(f"assets/{MOD}/{kind}/{name}.json", rewrite(load(NEW / f"assets/minecraft/{kind}/{name}.json"), asset_ref))
        if name in BLOCKS - WALL_BLOCKS:
            save(f"data/{MOD}/loot_table/blocks/{name}.json", convert_loot(name))
    for name in MOB_LOOT:
        save(f"data/{MOD}/loot_table/entities/{name}.json", convert_loot(name, "entities"))
    import_signs()
    for name in EXTRA_TEXTURES:
        target = OUT / f"assets/{MOD}/textures/{name}.png"
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(NEW / f"assets/minecraft/textures/{name}.png", target)
    import_tags("block")
    import_tags("item")
    import_tags("entity_type")
    import_tags("damage_type")
    import_worldgen()
    import_sulfur_caves()
    import_cube_archetypes()
    import_trades()
    import_particles()
    import_songs()
    recipes, advancements = import_recipes()
    camps.run(sys.modules[__name__])
    sounds = import_sounds()
    import_lang()
    kinds = {k: sum(1 for c in copied if c[0] == k) for k in ("models", "textures")}
    print(f"{len(BLOCKS)} blocks, {kinds['models']} models, {len(list(OUT.rglob('*.png')))} textures, {recipes} recipes, "
          f"{advancements} recipe advancements, {sounds} sound events")
    print("new tags:", {k: sorted(v) for k, v in NEW_TAGS.items()})
    for line in skipped:
        print("skipped", line)


if __name__ == "__main__":
    main()
