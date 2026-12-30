#!/usr/bin/env python3
"""Writes classes/: every class that differs between Minecraft 26.1.2 and 26.4 (NeoForge builds), grouped by area.

    PORTING_REF=/path/to/private/files python3 tools/diff_classes.py [--cache /tmp/model.pickle]

Only names and signatures are written, never code. See compare.py for the files it needs.
"""
import re
import shutil
from collections import Counter, defaultdict

import classfile as cf
from compare import NEW, OLD, arguments, load, successors
from matching import NUMBERED

NEXT = successors()
# longest matching prefix wins; the rest goes to "misc"
AREAS = {
    "world-level-block": ("Blocks, block states, block entities", ["net/minecraft/world/level/block"]),
    "world-level-levelgen": ("World generation code", ["net/minecraft/world/level/levelgen", "net/minecraft/world/level/biome"]),
    "world-level-storage-loot": ("Loot tables in code", ["net/minecraft/world/level/storage/loot"]),
    "world-level": ("Level, chunks, light, path finding, saved data", ["net/minecraft/world/level"]),
    "world-entity": ("Entities, AI, attributes", ["net/minecraft/world/entity"]),
    "world-item": ("Items, components, crafting, enchantments", ["net/minecraft/world/item"]),
    "world-other": ("Damage, effects, food, menus, scores, environment attributes and more", ["net/minecraft/world"]),
    "client-renderer": ("Rendering", ["net/minecraft/client/renderer"]),
    "client-model": ("Entity models, animation, model loading, textures", ["net/minecraft/client/model", "net/minecraft/client/animation", "net/minecraft/client/resources"]),
    "client-gui": ("Screens, widgets, HUD", ["net/minecraft/client/gui"]),
    "client-other": ("The rest of the client", ["net/minecraft/client"]),
    "blaze3d-renderpearl": ("Low-level rendering and window: blaze3d, renderpearl, math", ["com/mojang/blaze3d", "com/mojang/renderpearl", "com/mojang/math"]),
    "realms": ("Realms and friends screens", ["com/mojang/realmsclient", "net/minecraft/realms"]),
    "server": ("Server, players, packs, management protocol", ["net/minecraft/server"]),
    "commands": ("Commands and arguments", ["net/minecraft/commands", "net/minecraft/server/commands"]),
    "network": ("Packets, codecs, chat components", ["net/minecraft/network"]),
    "core-registries": ("Registries, holders, components, particles, dispenser", ["net/minecraft/core", "net/minecraft/resources", "net/minecraft/references", "net/minecraft/tags"]),
    "advancements": ("Advancements, triggers, predicates", ["net/minecraft/advancements"]),
    "data-worldgen": ("Data generators and built-in worldgen data", ["net/minecraft/data", "net/minecraft/client/data"]),
    "datafix": ("World upgrade code (data fixers)", ["net/minecraft/util/datafix", "net/minecraft/util/filefix", "net/minecraft/util/worldupdate"]),
    "misc": ("NBT, sounds, stats, game tests, utilities, top-level classes", ["net/minecraft", "com/mojang"]),
}
LOOKUP = sorted(((p, area) for area, (_, ps) in AREAS.items() for p in ps), key=lambda x: -len(x[0]))


def area_of(name):
    return next(area for p, area in LOOKUP if name.startswith(p + "/"))


def dot(name):
    return name.replace("/", ".").replace("$", ".")


def outer(name):
    return name.partition("$")[0]


def tag(drop, conf=""):
    parts = [drop.replace("+", " + ")] if drop else []
    if conf and conf != "exact":
        parts.append(conf)
    return f" [{', '.join(parts)}]" if parts else ""


def write_changes(d, out, moved, new_classes):
    """The lines of one class (top-level or nested) without its heading."""
    if d.head_old:
        out.append(f"- header{tag(d.head_drop)}: `{d.head_old}` → `{d.head_new}`")
    if d.components:
        a, b, drop = d.components
        out.append(f"- record parts{tag(drop)}: `({a})` → `({b})`")
    by = defaultdict(list)
    for c in d.changes:
        by[c.kind].append(c)
    for c in by["renamed"]:
        out.append(f"- renamed{tag(c.drop, c.conf)}: `{c.old}` → `{c.new}`")
    for c in by["signature"]:
        out.append(f"- signature{tag(c.drop)}: `{c.old}` → `{c.new}`")
    for c in by["access"]:
        out.append(f"- modifiers{tag(c.drop)}: `{c.old}` → `{c.new}`")
    gen = defaultdict(list)
    for c in by["generic"]:
        if c.old_key[len(c.member)] == ":":
            gen[c.old.rpartition(" ")[0], c.new.rpartition(" ")[0], c.drop].append(c.member)
        else:
            out.append(f"- generics{tag(c.drop)}: `{c.old}` → `{c.new}`")
    for (a, b, drop), names in gen.items():
        out.append(f"- generics{tag(drop)}: `{a}` → `{b}`: {names_list(names)}")
    for kind in ("removed", "added"):
        fields = defaultdict(list)
        for c in by[kind]:
            to = moved.get((d.name, c.old_key)) if kind == "removed" else None
            where = f" → now in `{cf.Sig(f'L{to[0]};').type()}`{'' if to[1] == 'exact' else ' (likely)'}" if to else ""
            if c.type:
                fields[c.type, c.drop, where].append(c.member)
            else:
                out.append(f"- {kind}{tag(c.drop)}: `{c.old or c.new}`{where}")
        for (type_, drop, where), names in fields.items():
            out.append(f"- {kind}{tag(drop)}: `{type_}` {names_list(names)}{where}")
    consts = defaultdict(list)
    for c in by["constant"]:
        consts[c.drop].append(c.member)
    for drop, names in consts.items():
        out.append(f"- constant has another value{tag(drop)}: {names_list(names)}")
    for kind in ("deprecated", "undeprecated"):
        if by[kind]:
            out.append(f"- {'now' if kind == 'deprecated' else 'no longer'} deprecated: {names_list(sorted({c.member for c in by[kind]}))}")
    bodies = defaultdict(set)
    for c in by["body"] + by["init"]:
        bodies[c.drop].add("constructor" if c.member == "<init>" else c.member)
    for drop, names in sorted(bodies.items()):
        out.append(f"- same signature, other code{tag(drop)}: {names_list(sorted(names))}")
    if d.anon:
        out.append("- anonymous classes inside changed")


def names_list(names):
    return ", ".join(f"`{n}`" if n != "static initialiser" else n for n in names)


def group(classes):
    """{top-level name: [diffs of it and its nested classes]}"""
    tops = defaultdict(list)
    for name, d in classes.items():
        tops[outer(name)].append(d)
    return tops


def render(tops, classes, moved, old_names, out, counts):
    """One area. Sections: moved, added, removed, changed API, only the code changed."""
    sections = {k: [] for k in ("moved", "added", "removed", "api", "code")}
    for name, parts in sorted(tops.items()):
        parts.sort(key=lambda d: d.name)
        top = next((d for d in parts if d.name == name), None)
        if top and top.status in ("added", "removed"):
            nested = [d for d in parts if d is not top]
            text = f"- `{dot(name)}`{tag(top.drop)}: `{top.head_new}`"
            for want in ("added",) if top.status == "added" else ("removed",):
                inner = [d.name.partition("$")[2].replace("$", ".") for d in nested if d.status == want]
                if inner:
                    text += f"; nested: {names_list(inner)}"
            if top.status == "removed" and top.old_name in NEXT:
                names, note = NEXT[top.old_name]
                text += " → see " + "; ".join([", ".join(f"`{dot(n)}`" for n in names)] * bool(names) + [note] * bool(note))
            sections[top.status].append(text)
            counts[top.status] += 1
            left = [d for d in nested if d.status != top.status]
            if not left:
                continue
            parts = left  # nested classes that existed before and were moved in here
        lines = []
        moved_here = top and top.old_name != name and top.status == "changed"
        if moved_here:
            sections["moved"].append(f"- `{dot(top.old_name)}` → `{dot(name)}`{tag(top.moved_drop, top.conf)}")
            counts["moved"] += 1
        api = False
        for d in parts:
            sub = []
            short = d.name.partition("$")[2].replace("$", ".")
            if d.status == "changed":
                write_changes(d, sub, moved, classes)
                if d is not top and d.old_name != d.name and not (top and d.old_name == top.old_name + d.name[len(name):]):
                    sub.insert(0, f"- was `{dot(d.old_name)}`{tag(d.moved_drop, d.conf)}")
                    sections["moved"].append(f"- `{dot(d.old_name)}` → `{dot(d.name)}`{tag(d.moved_drop, d.conf)}")
                    counts["moved nested"] += 1
                    api = True
                api |= d.api
                if d is not top and sub:
                    sub = [f"- **{short}**"] + ["  " + s for s in sub]
            else:
                sub = [f"- nested class {d.status}{tag(d.drop)}: `{d.head_new}`"]
                api = True
            lines += sub
        if not lines:
            continue
        if not api and not moved_here:
            code = Counter()
            for s in lines:
                hit = re.search(r"^\s*- same signature, other code(?: \[(.*?)\])?: (.*)", s)
                if hit:
                    code[hit[1] or ""] += 1
            sections["code"].append((name, lines))
            counts["code only"] += 1
        else:
            sections["api"].append((name, lines))
            counts["api"] += 1
    if sections["moved"]:
        out += ["## Moved and renamed", ""] + sections["moved"] + [""]
    if sections["added"]:
        out += [f"## Added in {NEW} (not in {OLD})", ""] + sections["added"] + [""]
    if sections["removed"]:
        out += [f"## Removed (in {OLD}, not in {NEW})", ""] + sections["removed"] + [""]
    if sections["api"]:
        out += ["## Changed API", ""]
        for name, lines in sections["api"]:
            out += [f"### {dot(name)}", "", *lines, ""]
    if sections["code"]:
        out += ["## Only the code changed", "", "Same members and signatures. Look here when behaviour differs, or when a mixin no longer applies.", ""]
        for name, lines in sections["code"]:
            out.append(f"- `{dot(name)}`: " + "; ".join(re.sub(r"^same signature, other code ?", "", s.strip()[2:]) if s.strip().startswith("- ") else s for s in lines))
        out.append("")


LEGEND = """How to read this: [26.2], [26.3] or [26.4] is the drop in which vanilla changed. [NeoForge] means vanilla is the same and NeoForge's patches differ.
[likely] marks a match found by similarity that nobody checked. Type names are short; members are listed with the names of their types only.
Members whose signature only changed because a class in it was renamed are not listed. See [README](../README.md#limits) for the method and its limits.
"""


def main():
    a = arguments(__doc__, "classes")
    m = load(a.ref, a.cache)
    if a.out.exists():
        shutil.rmtree(a.out)
    a.out.mkdir(parents=True)
    areas = defaultdict(dict)
    for name, parts in group(m.classes).items():
        areas[area_of(name)][name] = parts
    index = ["# Class changes by area", "", f"Generated by `tools/diff_classes.py`. Minecraft {OLD} → {NEW}, both with NeoForge's patches.", "",
             "| File | What | Added | Removed | Moved or renamed | API changed | Only code changed |", "|---|---|---|---|---|---|---|"]
    total = Counter()
    neo = [("neoforge", ("NeoForge's own API", None))]
    for area, (title, _) in [*AREAS.items(), *neo]:
        counts = Counter()
        out = [f"# {title}", "", f"Changes from {OLD} to {NEW}. Generated by `tools/diff_classes.py`; don't edit.", "", LEGEND]
        if area == "neoforge":
            out[-1] = LEGEND.replace("[26.2], [26.3] or [26.4] is the drop in which vanilla changed. [NeoForge] means vanilla is the same and NeoForge's patches differ.",
                                     "this compares two NeoForge builds only, so there is no information about the drop.").replace("How to read this: this", "How to read this: this file")
            tops = group(m.neo)
            for ds in tops.values():
                for d in ds:
                    d.drop = d.moved_drop = d.head_drop = ""
                    if d.components:
                        d.components = (*d.components[:2], "")
                    for c in d.changes:
                        c.drop = ""
            render(tops, m.neo, m.neo_member_moves, m.neo_old_names, out, counts)
        else:
            render(areas[area], m.classes, m.member_moves, m.old_names, out, counts)
        (a.out / f"{area}.md").write_text("\n".join(out).rstrip() + "\n", "utf-8")
        index.append(f"| [{area}]({area}.md) | {title} | {counts['added']} | {counts['removed']} | {counts['moved']} | {counts['api']} | {counts['code only']} |")
        if area != "neoforge":
            total.update(counts)
    index.append(f"| **Minecraft total** | | {total['added']} | {total['removed']} | {total['moved']} | {total['api']} | {total['code only']} |")
    index += ["", "Counts are top-level classes. A moved class that also changed is counted in both columns. "
              f"Another {total['moved nested']} nested classes were moved or renamed on their own.", ""]
    (a.out / "README.md").write_text("\n".join(index), "utf-8")
    print("\n".join(index[-40:]))


if __name__ == "__main__":
    main()
