"""Part of import_resources.py: the abandoned camps, and the maps and loot found in them.

Structure templates are the tricky bit. 26.1.2 reads an unconverted 26.4 one without complaint, as nothing but air.
"""
import sys

import nbt

DATA_VERSION = 4790  # 26.1.2. An older number would make the game run its upgrades on the file.
MAPS = ["abandoned_camp_map", "buried_ancient_city_map", "buried_mineshaft_map", "desert_pyramid_map", "warm_ocean_ruins_map"]
MARKERS = ["abandoned_camp", "ancient_city", "mineshaft", "desert_pyramid", "warm_ocean_ruins"]
# 26.4 made these separate items. 26.1.2 has the same maps as filled maps with a name: name, and structure tag to look for.
VANILLA_MAPS = {
    "buried_trial_chambers_map": ("filled_map.trial_chambers", "on_trial_chambers_maps"),
    "jungle_pyramid_map": ("filled_map.explorer_jungle", "on_jungle_explorer_maps"),
    "woodland_mansion_map": ("filled_map.mansion", "on_woodland_explorer_maps"),
}
OUR_MARKERS = {"abandoned_camp", "ancient_city", "mineshaft", "desert_pyramid", "ocean_ruin_warm"}
FEATURES = ["bamboo_in_structure", "red_poplar", "orange_poplar", "yellow_poplar"]
LOOT = ["chests/abandoned_camp_common_chest", "chests/abandoned_camp_secret_chest", "barrels/abandoned_camp_barrel"]


def run(importer):
    """importer is the import_resources module, for its paths and helpers."""
    global r, NEW_DATA, OLD_DATA
    r = importer
    NEW_DATA, OLD_DATA = r.NEW / "data/minecraft", r.OLD / "data/minecraft"
    templates = import_templates()
    pools = import_pools(templates)
    structures = import_structures()
    import_tags()
    for name in LOOT:
        r.save(f"data/{r.MOD}/loot_table/{name}.json", convert_loot(name))
    import_cloning()
    print(f"abandoned camps: {structures} structures, {pools} pools, {len(templates)} templates")


def ours(ref):
    return f"{r.MOD}:{r.strip(ref)}"


def our_biome(name):
    return ours(name) if r.strip(name) in r.BIOMES else name


# ---- templates

def import_templates():
    known = {p.stem for p in (r.OLD / "assets/minecraft/blockstates").glob("*.json")}
    base = NEW_DATA / "structure"
    done = {}
    for path in sorted((base / "abandoned_camp").rglob("*.nbt")):
        root = nbt.load(path)
        pools = convert_template(root, known, path)
        rel = path.relative_to(base).as_posix()
        nbt.save(r.OUT / f"data/{r.MOD}/structure/{rel}", root)
        done[rel.removesuffix(".nbt")] = pools
    return done


def convert_template(root, known, path):
    """Changes the template in place and returns the pools its jigsaws ask for."""
    def block(ref):
        name = r.strip(ref)
        if name not in known and name not in r.BLOCKS:
            sys.exit(f"{path.name}: unknown block {ref}")
        return ref if name in known else ours(ref)

    root["DataVersion"] = (nbt.INT, DATA_VERSION)
    for state in root["palette"][1][1]:
        assert state.keys() <= {"id", "properties"}, path
        converted = {"Name": (nbt.STRING, block(state["id"][1]))}
        if "properties" in state:
            converted["Properties"] = state["properties"]
        state.clear()
        state.update(converted)
    pools = set()
    for info in root["blocks"][1][1]:
        if "nbt" not in info:
            continue
        data = info["nbt"][1]
        if "LootTable" in data:
            assert r.strip(data["LootTable"][1]) in LOOT, path
            data["LootTable"] = (nbt.STRING, ours(data["LootTable"][1]))
        if data["id"][1] == "minecraft:jigsaw":
            assert r.strip(data["final_state"][1].split("[")[0]) in known, path
            pool = r.strip(data["pool"][1])
            if pool != "empty":
                pools.add(pool)
                data["pool"] = (nbt.STRING, ours(pool))
            if pool.startswith("abandoned_camp/trees/"):
                # 26.3 lets features join any jigsaw. In 26.1.2 their side is always called this.
                data["target"] = (nbt.STRING, "minecraft:bottom")
    for info in root["entities"][1][1]:
        data = info["nbt"][1]
        assert data["id"][1] == "minecraft:cushion", path
        data["id"] = (nbt.STRING, ours("cushion"))
        del data["block_pos"], data["UUID"]  # from the world the template was made in
    return pools


# ---- pools, structures, tags

def import_pools(templates):
    base = NEW_DATA / "worldgen/template_pool"
    names, used = set(), set()
    for path in sorted((base / "abandoned_camp").rglob("*.json")):
        pool = r.load(path)
        for entry in pool["elements"]:
            element = entry["element"]
            if "location" in element:
                assert element["processors"] == {"processors": []}, path
                used.add(r.strip(element["location"]))
                element["location"] = ours(element["location"])
                element["processors"] = ours("abandoned_camp")
            elif r.strip(element["feature"]) in FEATURES:
                element["feature"] = ours(element["feature"])
            elif not (OLD_DATA / f"worldgen/placed_feature/{r.strip(element['feature'])}.json").exists():
                sys.exit(f"{path.name} needs placed feature {element['feature']}")
        rel = path.relative_to(base).as_posix()
        names.add(rel.removesuffix(".json"))
        r.save(f"data/{r.MOD}/worldgen/template_pool/{rel}", pool)
    if used != templates.keys() or not set().union(*templates.values()) <= names:
        sys.exit("the camps' pools and templates don't match")
    for name in FEATURES:
        feature = r.load(NEW_DATA / f"worldgen/placed_feature/{name}.json")
        if r.strip(feature["feature"]) in r.TREES:
            feature["feature"] = ours(feature["feature"])
        for modifier in feature["placement"]:
            if "state" in modifier.get("predicate", {}):
                modifier["predicate"]["state"] = r.old_state(modifier["predicate"]["state"])
        if "poplar" in name:
            feature["placement"][:0] = [{"type": ours("enabled"), "id": ours(owner)} for owner in ("poplar_log", "poplar_sapling")]
        r.save(f"data/{r.MOD}/worldgen/placed_feature/{name}.json", feature)
    return len(names)


def import_structures():
    paths = sorted((NEW_DATA / "worldgen/structure").glob("abandoned_camp_*.json"))
    for path in paths:
        structure = r.load(path)
        structure["biomes"] = "#" + ours(structure["biomes"][1:])
        structure["start_pool"] = ours(structure["start_pool"])
        r.save(f"data/{r.MOD}/worldgen/structure/{path.name}", structure)
    structures = r.load(NEW_DATA / "worldgen/structure_set/abandoned_camp.json")
    for entry in structures["structures"]:
        entry["structure"] = ours(entry["structure"])
    # Only the set can be switched off. Without the structures, chunks that already have a camp wouldn't load cleanly.
    r.save(f"data/{r.MOD}/worldgen/structure_set/abandoned_camp.json", {**r.enabled("abandoned_camp"), **structures})
    return len(paths)


def import_tags():
    for path in sorted((NEW_DATA / "tags/worldgen/biome/has_structure").glob("abandoned_camp_*.json")):
        r.save(f"data/{r.MOD}/tags/worldgen/biome/has_structure/{path.name}", {"values": [our_biome(b) for b in r.load(path)["values"]]})
    base = NEW_DATA / "tags/worldgen/structure"
    for path in [*sorted(base.glob("*abandoned_camp*.json")), *(base / f"on_{n}_maps.json" for n in ("ancient_city", "mineshaft", "desert_pyramid", "ocean_ruin_warm"))]:
        values = [ours(v) if "abandoned_camp" in v else v for v in r.load(path)["values"]]
        r.save(f"data/{r.MOD}/tags/worldgen/structure/{path.name}", {"values": values})


# ---- loot

def as_list(node):
    return node if isinstance(node, list) else [node]


def when_enabled(name):
    return {"condition": ours("enabled"), "id": ours(name)}


def old_condition(node):
    if node["type"] == "minecraft:inverted":
        return {"condition": node["type"], "term": old_condition(node["term"])}
    if node["type"] == "minecraft:location_check":
        return {"condition": node["type"], "predicate": {"biomes": our_biome(node["predicate"]["biomes"])}}
    sys.exit(f"can't convert loot condition {node['type']}")


def old_function(node):
    kind = node["type"]
    if kind == "minecraft:set_count":
        return r.old_function(node)
    if kind in ("minecraft:set_potion", "minecraft:set_name"):
        return {"function": kind, **{k: v for k, v in node.items() if k != "type"}}
    if kind == "minecraft:filtered":
        assert node["on_fail"] == {"type": "minecraft:discard"}
        return {"function": kind, "item_filter": node["item_filter"], "on_fail": {"function": "minecraft:discard"}}
    sys.exit(f"can't convert loot modifier {kind}")


def old_map(name, modifiers):
    """The function is ours, see ExplorerMapFunction. 26.4's order stays."""
    out = [{"function": "minecraft:set_name", "name": {"translate": VANILLA_MAPS[name][0]}, "target": "item_name"}] if name in VANILLA_MAPS else []
    for node in modifiers:
        if node["type"] != "minecraft:exploration_map":
            out.append(old_function(node))
            continue
        assert node.keys() <= {"type", "destination", "decoration"}
        marker = r.strip(node.get("decoration", "minecraft:mansion"))
        out.append({"function": ours("explorer_map"),
                    "destination": f"minecraft:{VANILLA_MAPS[name][1]}" if name in VANILLA_MAPS else ours(node["destination"][1:]),
                    "decoration": ours(marker) if marker in OUR_MARKERS else f"minecraft:{marker}"})
    return out


def old_entry(node):
    assert node["type"] == "minecraft:item" and node.keys() <= {"type", "name", "modifier", "condition"}, node
    name = r.strip(node["name"])
    modifiers = as_list(node.get("modifier", []))
    conditions = [old_condition(c) for c in as_list(node.get("condition", []))]
    if name in r.IDS:
        conditions.append(when_enabled(name))
    is_map = name in MAPS or name in VANILLA_MAPS
    if "dappled_forest" in str(modifiers):  # don't search the world for a biome that isn't in it
        conditions.append(when_enabled("dappled_forest"))
    out = {"type": node["type"], "name": "minecraft:filled_map" if name in VANILLA_MAPS else r.our_id(node["name"])}
    if conditions:
        out["conditions"] = conditions
    out["functions"] = old_map(name, modifiers) if is_map else [old_function(m) for m in modifiers]
    return out


def convert_loot(name):
    table = r.load(NEW_DATA / f"loot_table/{name}.json")
    pools = []
    for pool in table["pools"]:
        assert pool.keys() == {"rolls", "entries"}, name
        pools.append({"rolls": pool["rolls"], "entries": [old_entry(e) for e in pool["entries"]]})
    return {"type": table["type"], "pools": pools, "random_sequence": ours(name)}


# ---- cloning: 26.4 has one recipe for every map. 26.1.2's makes a fixed item, so each map needs its own.

def import_cloning():
    recipe = r.load(OLD_DATA / "recipe/map_cloning.json")
    advancement = r.load(OLD_DATA / "advancement/recipes/misc/map_cloning.json")
    for name in MAPS:
        def change(text):
            return {"minecraft:filled_map": ours(name), "minecraft:map_cloning": ours(f"{name}_from_cloning")}.get(text, text)

        r.save(f"data/{r.MOD}/recipe/{name}_from_cloning.json", {**r.enabled(name), **r.rewrite(recipe, change)})
        r.save(f"data/{r.MOD}/advancement/recipes/misc/{name}_from_cloning.json", {**r.enabled(name), **r.rewrite(advancement, change)})
