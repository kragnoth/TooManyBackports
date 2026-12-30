#!/usr/bin/env python3
"""Converts Minecraft 26.4 resources for the backported blocks into mojang-resources/ (ignored by git).

Reads the private decompile in reference-private/. Run from anywhere: python3 tools/import_resources.py
"""
import json, re, shutil, sys
from pathlib import Path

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
SOUND_GROUPS = ("block.sulfur.", "block.cinnabar.", "block.packed_ice.", "block.chiseled_soulshale.")
# Tags for features that aren't backported yet.
SKIP_TAGS = ("sulfur_cube_archetype/", "sulfur_spike_replaceable_blocks")

skipped = []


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
        return f"{MOD}:{name}"
    return ref


# ---- data

def our_id(ref):
    return f"{MOD}:{strip(ref)}" if strip(ref) in BLOCKS and not ref.startswith("#") else ref


def convert_loot(name):
    """26.4 loot tables use a new format; these blocks only need two shapes of it."""
    table = load(NEW / f"data/minecraft/loot_table/blocks/{name}.json")
    (pool,) = table["pools"]
    (entry,) = pool["entries"]
    item = f"{MOD}:{name}"
    out = {"type": "minecraft:item", "name": item}
    result = {"rolls": 1.0, "bonus_rolls": 0.0, "entries": [out]}
    if pool.get("condition") == {"type": "minecraft:survives_explosion"} and "modifier" not in entry:
        result["conditions"] = [{"condition": "minecraft:survives_explosion"}]
    elif [m["type"] for m in entry.get("modifier", [])] == ["minecraft:set_count", "minecraft:explosion_decay"]:
        count = entry["modifier"][0]
        assert count["condition"]["state"] == {"type": "double"} and count["count"] == 2, name
        out["functions"] = [
            {"function": "minecraft:set_count", "count": 2.0, "add": False, "conditions": [
                {"condition": "minecraft:block_state_property", "block": item, "properties": {"type": "double"}}]},
            {"function": "minecraft:explosion_decay"}]
    else:
        sys.exit(f"loot table {name} has a shape this script can't convert")
    assert strip(entry["name"]) == name, name
    return {"type": "minecraft:block", "pools": [result], "random_sequence": f"{MOD}:blocks/{name}"}


def enabled(name):
    """Loads the file only while the config has this block or item on."""
    return {"neoforge:conditions": [{"type": f"{MOD}:enabled", "id": f"{MOD}:{name}"}]}


def import_recipes():
    known = {p.stem for p in (OLD / "assets/minecraft/items").glob("*.json")} | BLOCKS
    recipes = {}
    for path in sorted((NEW / "data/minecraft/recipe").glob("*.json")):
        recipe = load(path)
        if (OLD / "data/minecraft/recipe" / path.name).exists():
            continue
        result = recipe.get("result", {})
        result = strip(result.get("id", "") if isinstance(result, dict) else result)
        if result not in BLOCKS:
            continue
        parts = [recipe.get(k) for k in ("ingredient", "ingredients", "key", "input", "material")]
        items = [strip(s) for s in strings(parts) if not s.startswith("#")]
        tags = [strip(s[1:]) for s in strings(parts) if s.startswith("#")]
        new_tags = [t for t in tags if not (OLD / f"data/minecraft/tags/item/{t}.json").exists() and t not in NEW_TAGS["item"]]
        if any(i not in known for i in items) or new_tags:
            skipped.append(f"recipe {path.stem}: needs {[i for i in items if i not in known] + new_tags}")
            continue
        save(f"data/{MOD}/recipe/{path.name}", {**enabled(result), **rewrite(recipe, lambda s: tag_or_id(s, "item"))})
        recipes[path.stem] = result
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


NEW_TAGS = {"block": set(), "item": set()}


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

    def ours(value):
        return strip(value[1:]) in NEW_TAGS[kind] if value.startswith("#") else strip(value) in BLOCKS

    while True:
        found = {n for n, v in tags.items() if n not in old and any(map(ours, v))}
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


def import_sounds():
    result = {}
    for event, spec in load(NEW_DL / "minecraft/sounds.json").items():
        if not event.startswith(SOUND_GROUPS):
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
        result[event] = {**spec, "sounds": entries}
    save(f"assets/{MOD}/sounds.json", result)
    return len(result)


def import_lang():
    files = [NEW / "assets/minecraft/lang/en_us.json", *sorted((NEW_DL / "minecraft/lang").glob("*.json"))]
    for path in files:
        lang = load(path)
        ours = {f"block.{MOD}.{b}": lang[f"block.minecraft.{b}"] for b in sorted(BLOCKS) if f"block.minecraft.{b}" in lang}
        if ours:
            save(f"assets/{MOD}/lang/{path.name}", ours)


def main():
    for path in (NEW, OLD, NEW_DL, OLD_DL):
        if not path.is_dir():
            sys.exit(f"missing {path}: see reference-private/README.md")
    shutil.rmtree(OUT, ignore_errors=True)
    for name in sorted(BLOCKS):
        for kind in ("blockstates", "items"):
            save(f"assets/{MOD}/{kind}/{name}.json", rewrite(load(NEW / f"assets/minecraft/{kind}/{name}.json"), asset_ref))
        save(f"data/{MOD}/loot_table/blocks/{name}.json", convert_loot(name))
    import_tags("block")
    import_tags("item")
    recipes, advancements = import_recipes()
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
