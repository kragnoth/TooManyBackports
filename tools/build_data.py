"""Writes data/*.json(l): the class comparison in a form scripts can use. data/README.md describes the format.

Usage: python3 build_data.py --ref <folder with jars/>   (same input as diff_classes.py, about a minute and a half without --cache)
Optional: ref/sounds/<version>.json, the game's sounds.json, for the list of sound events.
"""
import json
import re
import zipfile
from collections import Counter, defaultdict

import classfile as cf
import matching
from compare import NEW, OLD, VERSIONS, arguments, load, successors

COLORS = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split()
MCP = "net/minecraft/"
COLLECTIONS = [MCP + "world/level/block/Blocks", MCP + "world/item/Items"]
# registry: classes whose constants are registered in it
CONSTANTS = {
    "attribute": ["world/entity/ai/attributes/Attributes"],
    "block_entity_type": ["world/level/block/entity/BlockEntityType", "world/level/block/entity/BlockEntityTypes"],
    "data_component_type": ["core/component/DataComponents"],
    "entity_type": ["world/entity/EntityType", "world/entity/EntityTypes"],
    "environment_attribute": ["world/attribute/EnvironmentAttributes"],
    "game_event": ["world/level/gameevent/GameEvent"],
    "menu": ["world/inventory/MenuType"],
    "mob_effect": ["world/effect/MobEffects"],
    "particle_type": ["core/particles/ParticleTypes"],
    "point_of_interest_type": ["world/entity/ai/village/poi/PoiTypes"],
    "potion": ["world/item/alchemy/Potions"],
    "custom_stat": ["stats/Stats"],
    "registry": ["core/registries/Registries"],
}
# registry: classes whose bootstrap method registers names
BOOTSTRAPS = {
    "block_predicate_type": ["world/level/levelgen/blockpredicates/BlockPredicateType"],
    "command_argument_type": ["commands/synchronization/ArgumentTypeInfos", "commands/arguments/SerializableArgumentTypes"],
    "density_function_type": ["world/level/levelgen/DensityFunctions", "world/level/levelgen/densityfunction/DensityFunctions"],
    "loot_condition_type": ["world/level/storage/loot/predicates/LootItemConditions", "world/level/storage/loot/predicates/LootItemConditionTypes"],
    "loot_function_type": ["world/level/storage/loot/functions/LootItemFunctions"],
    "loot_pool_entry_type": ["world/level/storage/loot/entries/LootPoolEntries"],
}
# file folders inside the jar: registry (or kind of file): prefix
FOLDERS = {"block": "assets/minecraft/blockstates/", "item": "assets/minecraft/items/", **{
    f"tag/{k}": f"data/minecraft/tags/{k}/" for k in ("block", "item", "entity_type", "damage_type", "fluid", "game_event", "enchantment", "worldgen/biome", "worldgen/structure")},
    "loot_table": "data/minecraft/loot_table/", "recipe": "data/minecraft/recipe/", "biome": "data/minecraft/worldgen/biome/",
    "damage_type": "data/minecraft/damage_type/", "enchantment": "data/minecraft/enchantment/", "block_model": "assets/minecraft/models/block/", "item_model": "assets/minecraft/models/item/",
    "block_texture": "assets/minecraft/textures/block/", "item_texture": "assets/minecraft/textures/item/"}


def dot(name):
    return name.replace("/", ".").replace("$", ".")


def lines(path, about, rows):
    """One JSON object per line: easy to grep, to stream and to compare. The first line describes the file."""
    with path.open("w", encoding="utf-8") as f:
        f.write(json.dumps({"from": OLD, "to": NEW, "about": about}, ensure_ascii=False) + "\n")
        for row in rows:
            f.write(json.dumps({k: v for k, v in row.items() if v not in ("", None, [], False)}, ensure_ascii=False) + "\n")
    print(f"{path.name}: {len(rows)} rows, {path.stat().st_size / 1e6:.2f} MB")


def class_rows(m):
    see = successors()
    rows = []
    for diffs, moves, drop in ((m.classes, m.moves, ""), (m.neo, m.neo_moves, "NeoForge")):
        for old, (new, conf, why, when) in sorted(moves.items()):
            rows.append({"kind": "moved", "old": old, "new": new, "confidence": conf, "drop": when, "why": why})
        for d in diffs.values():
            if d.status == "removed":
                names, note = see.get(d.old_name, ([], ""))
                rows.append({"kind": "removed", "old": d.old_name, "confidence": "manual", "drop": drop or d.drop,
                             "see": [n.replace(".", "/") for n in names], "note": note})
            elif d.status == "added":
                rows.append({"kind": "added", "new": d.name, "drop": drop or d.drop})
    return rows


def suggestions(pairs):
    """For members that went away: what their callers use now. {reference: (new reference, callers that do, callers)}"""
    used, together, gained = Counter(), defaultdict(Counter), Counter()
    for old, new in pairs:
        for name, a in old.items():
            b = new.get(name)
            for key, x in (a.methods.items() if b else ()):
                y = b.methods.get(key)
                if not y or x.own == y.own:
                    continue
                before, after = set(x.refs), set(y.refs)
                fresh = {r for r in after - before if r.startswith(("net/", "com/mojang/")) and "lambda$" not in r}
                gained.update(fresh)
                for r in before - after:
                    if r.startswith(("net/", "com/mojang/")):
                        used[r] += 1
                        together[r].update(fresh)
    out = {}
    for r, n in used.items():
        if n < 2 or not together[r]:
            continue
        word = r.partition(".")[2].partition(":")[0]
        def score(g):
            name = g.partition(".")[2].partition(":")[0]
            return together[r][g] / n * (together[r][g] / gained[g] + 0.3 + matching.name_match(word, name))
        best = max(together[r], key=score)
        if word.isupper() and matching.name_match(word, best.partition(".")[2].partition(":")[0]) < 0.5:
            continue  # a constant next to other constants says nothing
        if together[r][best] >= 2 and together[r][best] / n >= 0.5 and score(best) >= 0.6:
            out[r] = (best, together[r][best], n)
    return out


def member_rows(m):
    rows = []
    hints = suggestions([(m.old, m.new), (m.neo_old, m.neo_new)])
    ref = lambda owner, key: f"{owner}.{key if ':' in key else key.replace('(', ':(', 1)}"

    def inherited(name, key, classes):
        """Still there, only declared further up."""
        todo, seen = [name], set()
        while todo:
            c = classes.get(todo.pop())
            if not c or c.name in seen:
                continue
            seen.add(c.name)
            if c.name != name and c.member(key) and not c.member(key).access & cf.PRIVATE:
                return True
            todo += [c.super or "", *c.interfaces]
        return False

    everything = {**m.new, **m.neo_new}
    declares = defaultdict(list)
    for name, c in everything.items():
        for key, x in [*c.fields.items(), *c.methods.items()]:
            if not x.access & (cf.PRIVATE | cf.SYNTHETIC) and key[0] != "<":
                declares[key].append(name)

    def above(name):
        todo, seen = [name], set()
        while todo:
            c = everything.get(todo.pop())
            if c and c.name not in seen:
                seen.add(c.name)
                todo += [c.super or "", *c.interfaces]
        return seen

    concrete = defaultdict(set)
    for name, c in everything.items():
        for x in c.methods.values():
            if not x.access & (cf.ABSTRACT | cf.STATIC | cf.PRIVATE):
                concrete[x.name].add(name)
    for diffs, news, elsewhere, back, drop in ((m.classes, m.new, m.member_moves, m.old_names, ""), (m.neo, m.neo_new, m.neo_member_moves, {**m.old_names, **m.neo_old_names}, "NeoForge")):
        old_word = matching.renamer(back) or (lambda t: t)
        for d in diffs.values():
            if d.status == "removed":
                for (name, key), (to, conf, why) in ((k, v) for k, v in elsewhere.items() if k[0] == d.name):
                    rows.append({"class": d.old_name, "kind": "moved", "old": old_word(key), "new_class": to, "new": key, "confidence": conf, "why": why})
                continue
            if d.status != "changed":
                continue
            hide = cf.PRIVATE
            for c in d.changes:
                row = {"class": d.old_name, "new_class": d.name if d.name != d.old_name else "", "kind": c.kind, "old": old_word(c.old_key) if c.old_key else "", "new": c.new_key,
                       "drop": drop or c.drop, "old_text": c.old, "new_text": c.new}
                if c.private or c.kind in ("body", "init", "constant", "undeprecated"):
                    continue
                if c.kind == "removed":
                    to = elsewhere.get((d.name, c.old_key))
                    if to:
                        row |= {"kind": "moved", "new_class": to[0], "new": c.old_key, "confidence": to[1], "why": to[2]}
                    elif inherited(d.name, c.old_key, everything):
                        continue
                    else:
                        row["confidence"] = "manual"
                elif c.kind == "renamed":
                    row |= {"confidence": c.conf, "why": c.why}
                elif c.kind == "added":
                    row |= {"abstract": bool(news[d.name].member(c.new_key).access & cf.ABSTRACT and ":" not in c.new_key), "old": ""}
                    if row["abstract"]:
                        row["implemented_by"] = sorted(back.get(n, n) for n in concrete[c.new_key.partition("(")[0]] if n != d.name and d.name in above(n))
                elif c.kind == "access":
                    rank = lambda t: next((i for i, w in enumerate(("private ", "", "protected ", "public ")) if w and t.startswith(w)), 1)
                    if rank(c.new) >= rank(c.old) and " final " not in " " + c.new.replace(c.old, "") + " ":
                        continue
                    row["confidence"] = "manual"
                else:
                    row["confidence"] = "manual"
                if row["kind"] in ("removed", "signature"):
                    hint = hints.get(ref(d.name, c.old_key))
                    if hint and hint[0] != ref(d.name, c.new_key or ""):
                        row["callers_use"] = f"{hint[0]} ({hint[1]} of {hint[2]} callers)"
                if c.kind == "signature" and inherited(d.name, c.old_key, everything):
                    continue
                if row["kind"] in ("removed", "signature", "renamed") and "(" in c.old_key and c.old_key[0] != "<":
                    # a method with the old name and as many parameters is still there, unchanged or not
                    name, count = c.old_key.partition("(")[0], len(cf.Sig("(" + c.old_key.partition("(")[2]).method()[1])
                    row["overloaded"] = any(x.name == name and key != c.new_key and len(cf.Sig(x.desc).method()[1]) == count
                                            for n in above(d.name) for key, x in everything[n].methods.items() if not x.access & cf.SYNTHETIC)
                if row["kind"] in ("removed", "signature") and len(declares[c.old_key]) < 200:
                    row["still_in"] = [back.get(n, n) for n in declares[c.old_key] if n != d.name and d.name in above(n)]
                rows.append(row)
    return sorted(rows, key=lambda r: (r["class"], r["kind"], r.get("old", ""), r.get("new", "")))


def expression_rows(m):
    """Constants that went into a collection: Blocks.WHITE_WOOL -> Blocks.WOOL.white()"""
    rows = []
    camel = lambda w: re.sub(r"_(\w)", lambda x: x[1].upper(), w)
    states = {"": "unaffected", "EXPOSED_": "exposed", "WEATHERED_": "weathered", "OXIDIZED_": "oxidized"}
    for owner in COLLECTIONS:
        old, new = m.old[owner], m.new[owner]
        colls = {f.name: f.desc.rsplit("/", 1)[-1][:-1] for f in new.fields.values() if f.desc.endswith("Collection;")}
        same = {f.name for f in new.fields.values() if not f.desc.endswith("Collection;")}
        for f in old.fields.values():
            if f.name in same or not f.access & cf.STATIC:
                continue
            to = None
            for c in COLORS:
                rest = f.name.removeprefix(c.upper() + "_")
                for name in (rest, "DYED_" + rest) if rest != f.name else ():
                    if colls.get(name) == "ColorCollection":
                        to = f"{name}.{camel(c)}()"
            wax, rest = ("waxed", f.name[6:]) if f.name.startswith("WAXED_") else ("weathering", f.name)
            for prefix, state in states.items():
                base = rest.removeprefix(prefix)
                if prefix and base == rest:
                    continue
                for name in (base, base + "_BLOCK"):
                    if colls.get(name) == "WeatheringCopperCollection" and not to:
                        to = f"{name}.{wax}().{state}()"
            if to:
                rows.append({"class": owner, "old": f.name, "new": f"{matching.simple(owner)}.{to}", "confidence": "exact"})
    sounds = m.new[MCP + "world/level/block/sounds/BlockSoundSets"]
    for f in m.old[MCP + "world/level/block/SoundType"].fields.values():
        if f.access & cf.STATIC and any(g.name == f.name for g in sounds.fields.values()):
            rows.append({"class": MCP + "world/level/block/SoundType", "old": f.name, "new": f"BlockSoundSets.{f.name}", "import": sounds.name, "after": ".sound(", "confidence": "exact"})
    tags = "net/neoforged/neoforge/common/Tags$"
    both = {f.name for f in m.neo_new[tags + "BlockItems"].fields.values() if f.desc.endswith("BlockItemTagId;")}
    for kind, call in (("Blocks", "block()"), ("Items", "item()")):
        have = {f.name for f in m.neo_new[tags + kind].fields.values()}
        for f in m.neo_old[tags + kind].fields.values():
            if f.name in both and f.name not in have:
                rows.append({"class": tags + kind, "old": f.name, "new": f"Tags.BlockItems.{f.name}.{call}", "confidence": "exact"})
    return rows


def constant_ids(c, everything):
    """{constant: registered name}, looking through XIds.NAME constants."""
    out = {}
    for name, used in c.inits.items():
        text = next((u[1:] for u in used if u.startswith('"')), None)
        ref = next((u for u in used if re.match(r"net/minecraft/[\w/]*Ids\.\w+:", u)), None)
        if ref and not (used and used[0].startswith('"')):
            owner, _, rest = ref.partition(".")
            inner = everything.get(owner)
            text = inner and next((u[1:] for u in inner.inits.get(rest.partition(":")[0], ()) if u.startswith('"')), None)
        if text and name.isupper() and re.fullmatch(r"[a-z0-9_./:]+", text):
            out[name] = text
    return out


def registry_rows(m, ref):
    files = {}
    for v in (OLD, NEW):
        with zipfile.ZipFile(ref / "jars" / f"{v}.jar") as z:
            files[v] = z.namelist()
    ids = {}
    for kind, prefix in FOLDERS.items():
        ids[kind] = [{re.sub(r"\.\w+$", "", n[len(prefix):]) for n in files[v] if n.startswith(prefix) and not n.endswith((".mcmeta", "/"))} for v in (OLD, NEW)]
    for kind, owners in CONSTANTS.items():
        ids[kind] = [{i for o in owners if MCP + o in j for i in constant_ids(j[MCP + o], j).values()} for j in (m.old, m.new)]
    for kind, owners in BOOTSTRAPS.items():
        sets = []
        for j in (m.old, m.new):
            found = set()
            for o in owners:
                c = j.get(MCP + o)
                if c:
                    found |= {s for x in c.methods.values() for s in x.strings if re.fullmatch(r"[a-z0-9_]+", s)} if hasattr(c, "methods") else set()
                    found |= {u[1:] for used in c.inits.values() for u in used if re.fullmatch(r'"[a-z0-9_]+', u)}
            sets.append(found)
        if all(sets):
            ids[kind] = sets
    sounds = [ref / "sounds" / f"{v}.json" for v in (OLD, NEW)]
    if all(p.exists() for p in sounds):
        ids["sound_event"] = [set(json.loads(p.read_text("utf-8"))) for p in sounds]
    out = {}
    for kind, (a, b) in sorted(ids.items()):
        out[kind] = {"old_count": len(a), "new_count": len(b), "removed": sorted(a - b), "added": sorted(b - a)}
        print(f"  {kind}: {len(a)} -> {len(b)}, -{len(a - b)} +{len(b - a)}")
    return out


def main():
    a = arguments(__doc__, "data")
    m = load(a.ref, a.cache)
    a.out.mkdir(exist_ok=True)
    lines(a.out / "classes.jsonl", "classes that were moved, removed or added", class_rows(m))
    lines(a.out / "members.jsonl", "members of classes in both versions, or that went to another class", member_rows(m))
    lines(a.out / "expressions.jsonl", "constants that are now part of a collection", expression_rows(m))
    (a.out / "registries.json").write_text(json.dumps({"from": OLD, "to": NEW, "registries": registry_rows(m, a.ref)}, indent=1) + "\n", "utf-8")
    # who extends what, in 26.1.2 names: lets scripts find members a mod class inherits
    back = matching.renamer({**m.old_names, **m.neo_old_names})
    with (a.out / "hierarchy.tsv").open("w", encoding="utf-8") as f:
        f.write(f"# class, superclass, interfaces in {OLD}; Object, Record and Enum left out\n")
        for name, c in sorted({**m.old, **m.neo_old}.items()):
            if matching.NUMBERED.search(name):
                continue
            sup = "" if (c.super or "").startswith("java/lang/") else c.super or ""
            faces = ",".join(i for i in c.interfaces if not i.startswith("java/"))
            if sup or faces:
                f.write(back(f"{name}\t{sup}\t{faces}\n"))


if __name__ == "__main__":
    main()
