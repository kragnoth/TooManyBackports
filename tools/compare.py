"""Loads the versions, matches moved and renamed code and works out what changed. Used by diff_classes.py and build_data.py.

Needs private copies of the game (never committed). Point PORTING_REF, or --ref, at a folder with:
  jars/26.1.2.jar 26.2.jar 26.3.jar 26.4.jar     vanilla client jars, unobfuscated as Mojang ships them
  jars/patched-26.1.2.jar patched-26.4.jar       Minecraft with NeoForge's patches, compiled (ModDevGradle: build/moddev/artifacts)
  jars/neoforge-26.1.2.jar neoforge-26.4.jar     NeoForge's own classes (the "universal" jar)
Links are fine. A missing vanilla jar only costs the information in which drop something changed.
"""
import argparse
import json
import os
import pickle
from collections import Counter
from pathlib import Path

import classfile as cf
import matching

VERSIONS = ["26.1.2", "26.2", "26.3", "26.4"]
OLD, NEW = VERSIONS[0], VERSIONS[-1]
MC = ("net/minecraft/", "com/mojang/")
NEO = ("net/neoforged/",)
HERE = Path(__file__).resolve().parent
RANK = {"exact": 0, "likely": 1, "manual": 2}


def worst(*confs):
    return max(confs, key=RANK.get)


def arguments(doc, out):
    p = argparse.ArgumentParser(description=doc, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--ref", default=os.environ.get("PORTING_REF"), help="folder with jars/ (see compare.py), default $PORTING_REF")
    p.add_argument("--out", type=Path, default=HERE.parent / out)
    p.add_argument("--cache", type=Path, help="keep the comparison in this file, to share it between the scripts")
    a = p.parse_args()
    if not a.ref:
        p.error("set PORTING_REF or pass --ref")
    a.ref = Path(a.ref)
    return a


class Change:
    """One line of a class diff. kind: added removed renamed signature access generic constant body init"""
    __slots__ = ("kind", "member", "old", "new", "drop", "conf", "why", "private", "old_key", "new_key", "type")

    def __init__(self, kind, member, old=None, new=None, drop="", conf="", why="", private=False, old_key="", new_key="", type=""):
        self.kind, self.member, self.old, self.new, self.drop, self.conf, self.why = kind, member, old, new, drop, conf, why
        self.private, self.old_key, self.new_key, self.type = private, old_key, new_key, type


class ClassDiff:
    __slots__ = ("name", "old_name", "head_old", "head_new", "head_drop", "components", "changes", "conf", "why", "moved_drop", "status", "drop", "anon")

    @property
    def api(self):
        return bool(self.head_old or self.components or any(c.kind not in ("body", "init") for c in self.changes))


class Model:
    pass


def overrides():
    data = json.loads((HERE / "overrides.json").read_text())
    classes = {k.replace(".", "/"): v and [v[0].replace(".", "/"), v[1]] for k, v in data["classes"].items()}
    members = {}
    for k, v in data["members"].items():
        owner, _, name = k.rpartition(".")
        members[owner.replace(".", "/"), name] = v
    return classes, members


def successors():
    """{removed class: (names of the classes that do its job now, note)}, from overrides.json"""
    data = json.loads((HERE / "overrides.json").read_text())["successors"]
    return {k.replace(".", "/"): v for k, v in data.items()}


def chain_classes(jars):
    """Follows each class through neighbouring versions. Returns the end-to-end moves and, per version, the renames up to the last one."""
    steps = [matching.class_moves(a, b) for a, b in zip(jars, jars[1:])]
    total = {}
    for name in jars[0]:
        now, conf, why, drops = name, "exact", [], []
        for i, step in enumerate(steps):
            if now in step:
                now, c, w = step[now]
                conf = worst(conf, c)
                why.append(w)
                drops.append(VERSIONS[i + 1])
            elif now not in jars[i + 1]:
                now = None
                break
        if now and now != name:
            total[name] = [now, conf, "; ".join(why), "+".join(drops)]
    later = []
    for i in range(len(jars)):
        names = {}
        for name in jars[i]:
            now = name
            for j in range(i, len(steps)):
                if now in steps[j]:
                    now = steps[j][now][0]
                elif now not in jars[j + 1]:
                    break  # keeps the name it had when it went away
            if now != name:
                names[name] = now
        later.append(names)
    return total, later


def load(ref, cache=None):
    if cache and cache.exists():
        return pickle.loads(cache.read_bytes())
    fix_classes, fix_members = overrides()
    jar = lambda name: ref / "jars" / f"{name}.jar"
    have = [v for v in VERSIONS if jar(v).exists()]
    if have != VERSIONS:
        raise SystemExit(f"missing vanilla jars: {set(VERSIONS) - set(have)}")
    shared = {}
    jars = [cf.read_jar(jar(v), MC, shared) for v in VERSIONS]
    moves, later = chain_classes(jars)
    for old, new in fix_classes.items():
        if not old.startswith(MC):
            continue
        moves.pop(old, None)
        for i, names in enumerate(later):
            names.pop(old, None)
            if new and old in jars[i]:
                names[old] = new[0]
        if new:
            drop = next((VERSIONS[i] for i in range(1, 4) if old not in jars[i]), "")
            moves[old] = [new[0], new[1], "checked by hand", drop]
    # two old classes must not get the same new name while comparing
    for names in later:
        taken = Counter(names.values())
        for old in [o for o, n in names.items() if taken[n] > 1 and matching.simple(o) != matching.simple(n)]:
            taken[names.pop(old)] -= 1

    # second reading, with every version speaking the new class names
    vanilla = [cf.read_jar(jar(v), MC, shared, (matching.renamer(names), names)) if names else jars[i] for i, (v, names) in enumerate(zip(VERSIONS, later))]
    renames = {}
    steps = [matching.member_renames(a, b) for a, b in zip(vanilla, vanilla[1:])]
    for name, c in vanilla[0].items():
        for kind in (c.fields, c.methods):
            for key in kind:
                now, conf, why, drops = key, "exact", [], []
                for i, step in enumerate(steps):
                    if (name, now) in step:
                        now, k, w = step[name, now]
                        conf = worst(conf, k)
                        why.append(w)
                        drops.append(VERSIONS[i + 1])
                    elif name not in vanilla[i + 1] or not vanilla[i + 1][name].member(now):
                        now = None
                        break
                if now and now != key:
                    renames[name, key] = [now, conf, "; ".join(why), "+".join(drops)]
    base = {}
    first = (matching.renamer(later[0]), later[0])
    old = cf.read_jar(jar(f"patched-{OLD}"), MC, base, first)
    new = cf.read_jar(jar(f"patched-{NEW}"), MC)
    for (name, key), found in matching.member_renames(old, new).items():
        if (name, key) not in renames:
            in_vanilla = name in vanilla[0] and vanilla[0][name].member(key)
            renames[name, key] = [found[0], found[1], found[2], "" if in_vanilla else "NeoForge"]
    apply_fixes(renames, fix_members, old, new, vanilla)

    model = Model()
    model.moves = moves
    model.renames = renames
    model.later = later
    model.old_names = {b: a for a, b in later[0].items()}
    model.vanilla_names = [set(j) for j in jars]
    # third reading: callers of a renamed member didn't change
    ref_names = {f"{o}.{k if ':' in k else k.replace('(', ':(', 1)}": v[0] for (o, k), v in renames.items()}

    def fix_ref(text):
        now = ref_names.get(text)
        return f"{text.partition('.')[0]}.{now if ':' in now else now.replace('(', ':(', 1)}" if now else text
    back = {b: a for a, b in later[0].items()}
    callers = {back.get(n, n) + ".class" for n, c in old.items() if any(r in ref_names for m in c.methods.values() for r in m.refs)}
    old = cf.read_jar(jar(f"patched-{OLD}"), MC, base, first, (fix_ref, callers))
    model.classes = compare(old, new, vanilla, moves, renames, model.old_names)
    model.old, model.new = old, new
    model.member_moves = member_moves(old, new, model.classes)

    a, b = (cf.read_jar(jar(f"neoforge-{v}"), NEO) for v in (OLD, NEW))
    neo_moves = {k: [*v, "NeoForge"] for k, v in matching.class_moves(a, b).items()}
    for o, n in fix_classes.items():
        if o.startswith(NEO):
            neo_moves.pop(o, None)
            if n:
                neo_moves[o] = [n[0], n[1], "checked by hand", "NeoForge"]
    names = {**later[0], **{k: v[0] for k, v in neo_moves.items()}}
    a = cf.read_jar(jar(f"neoforge-{OLD}"), NEO, None, (matching.renamer(names), names), (fix_ref, {n + ".class" for n in a}))
    neo_renames = {k: [*v, "NeoForge"] for k, v in matching.member_renames(a, b).items()}
    apply_fixes(neo_renames, fix_members, a, b, None)
    model.neo_moves, model.neo_renames = neo_moves, neo_renames
    model.neo_old_names = {v[0]: k for k, v in neo_moves.items()}
    model.neo = compare(a, b, None, neo_moves, neo_renames, model.neo_old_names)
    model.neo_old, model.neo_new = a, b
    model.neo_member_moves = member_moves(a, b, model.neo)
    if cache:
        cache.write_bytes(pickle.dumps(model, pickle.HIGHEST_PROTOCOL))
    return model


def apply_fixes(renames, fixes, old, new, vanilla):
    for (owner, name), to in fixes.items():
        if owner not in old:
            continue
        for key, m in [*old[owner].fields.items(), *old[owner].methods.items()]:
            if m.name != name:
                continue
            renames.pop((owner, key), None)
            target = to and to[0] + key[len(name):]
            if target and new[owner].member(target):
                drop = next((VERSIONS[i] for i in range(1, 4) if vanilla and owner in vanilla[i] and not vanilla[i][owner].member(key)), "")
                renames[owner, key] = [target, to[1], "checked by hand", drop]


HIDDEN = cf.SYNTHETIC | cf.BRIDGE


def visible(c):
    """Members a person would see in the source: no synthetic ones, no generated enum and record members."""
    fields = {k: m for k, m in c.fields.items() if not m.access & HIDDEN and "$" not in m.name}
    methods = {k: m for k, m in c.methods.items() if not m.access & HIDDEN and m.name != "<clinit>"}
    if cf.kind_of(c) == "enum":
        methods = {k: m for k, m in methods.items() if m.name not in ("values", "valueOf")}
    if c.record is not None:
        parts = {name for name, _, _ in c.record}
        fields = {k: m for k, m in fields.items() if m.name not in parts or m.access & cf.STATIC}
        methods = {k: m for k, m in methods.items() if not (m.name in parts and "()" in k or
                   m.name in ("equals", "hashCode", "toString") and m.size <= 6)}
        canon = "(" + "".join(d for _, d, _ in c.record) + ")V"
        methods.pop("<init>" + canon, None)
    return fields, methods


def first_change(vanilla, name, test):
    """The drop(s) in which test(class) changed between neighbouring vanilla versions."""
    if vanilla is None:
        return ""
    values = [test(v.get(name)) for v in vanilla]
    return "+".join(VERSIONS[i] for i in range(1, len(values)) if values[i] != values[i - 1]) or "NeoForge"


def compare(old, new, vanilla, moves, renames, old_names):
    out = {}
    numbered = matching.NUMBERED
    anon_old, anon_new = {}, {}
    for names, store in ((old, anon_old), (new, anon_new)):
        for n, c in names.items():
            hit = numbered.search(n)
            if hit:
                store.setdefault(n[:hit.start()], []).extend(m.own for m in c.methods.values() if m.own)
    for name in sorted({n for n in (*old, *new) if not numbered.search(n)}):
        a, b = old.get(name), new.get(name)
        d = ClassDiff()
        d.name, d.old_name = name, old_names.get(name, name)
        d.head_old = d.head_new = d.components = None
        d.head_drop = d.conf = d.why = d.moved_drop = ""
        d.changes, d.anon = [], ""
        d.drop = ""
        if a and b and d.old_name != name:
            move = moves.get(d.old_name)
            if move:
                _, d.conf, d.why, d.moved_drop = move
        if not a or not b:
            d.status = "removed" if a else "added"
            present = lambda c: c is not None
            d.drop = first_change(vanilla, name, present)
            d.head_new = cf.show_class(b or a)
            out[name] = d
            continue
        d.status = "changed"
        if cf.show_class(a) != cf.show_class(b):
            d.head_old, d.head_new = cf.show_class(a), cf.show_class(b)
            d.head_drop = first_change(vanilla, name, lambda c: c and cf.show_class(c))
        if a.record != b.record and a.record is not None and b.record is not None:
            text = lambda r: ", ".join(f"{cf.Sig(s or t).type()} {n}" for n, t, s in r)
            if text(a.record) != text(b.record):
                d.components = (text(a.record), text(b.record), first_change(vanilla, name, lambda c: c and c.record))
        for kind, (left, right) in enumerate(zip(visible(a), visible(b))):
            members(d, name, kind, left, right, a, b, vanilla, renames)
        ia = a.methods.get("<clinit>()V")
        ib = b.methods.get("<clinit>()V")
        if (ia and ia.own) != (ib and ib.own) and not any(c.old_key and ":" in c.old_key or c.new_key and ":" in c.new_key for c in d.changes):
            d.changes.append(Change("init", "static initialiser", drop=first_change(
                vanilla, name, lambda c: c and "<clinit>()V" in c.methods and c.methods["<clinit>()V"].own)))
        if Counter(anon_old.get(name)) != Counter(anon_new.get(name)):
            d.anon = "yes"
        if d.head_old or d.components or d.changes or d.anon or d.old_name != name:
            out[name] = d
    return out


def member_moves(old, new, diffs):
    """Static members that went to another class: {(old class, key): (new class, confidence, reason)}"""
    where = {}
    for name, c in new.items():
        a = old.get(name)
        for key, m in [*c.fields.items(), *c.methods.items()]:
            if m.access & cf.STATIC and not m.access & (HIDDEN | cf.PRIVATE | cf.ENUM) and m.name[0] != "<" and not (a and a.member(key)):
                where.setdefault(key, []).append(name)
    found = {}
    for name, d in diffs.items():
        a = old.get(name)
        for c in d.changes if d.status == "changed" else ():
            if c.kind == "removed" and not c.private:
                found[name, c.old_key] = where.get(c.old_key, [])
        if d.status == "removed":
            for key, m in [*a.fields.items(), *a.methods.items()]:
                if m.access & cf.STATIC and not m.access & (HIDDEN | cf.PRIVATE | cf.ENUM) and m.name[0] != "<":
                    found[name, key] = where.get(key, [])
    pairs = Counter((name, to) for (name, _), options in found.items() for to in options)
    out = {}
    for (name, key), options in found.items():
        best = sorted(options, key=lambda to: -pairs[name, to])
        if not best or len(best) > 1 and pairs[name, best[0]] == pairs[name, best[1]]:
            continue
        to, m, n = best[0], old[name].member(key), new[best[0]].member(key)
        many = pairs[name, to]
        same = m.own and m.own == n.own and m.size > 5
        if not (many >= 3 or same or len(m.name) > 3 and len(options) == 1):
            continue
        out[name, key] = (to, "exact" if many >= 5 or same else "likely", f"{many} members went there" if many > 1 else "same code" if same else "only place with this member")
    return out


def calls(m):
    return Counter(r for r in m.refs if not r.startswith("java/util/Objects.requireNonNull") and "lambda$" not in r), Counter(m.strings)


def members(d, name, kind, left, right, a, b, vanilla, renames):
    face = bool(b.access & cf.INTERFACE)
    show = (lambda m: cf.show_method(m, name, face)) if kind else cf.show_field
    get = (lambda c: c.methods) if kind else (lambda c: c.fields)
    drop_of = lambda key: first_change(vanilla, name, lambda c: c is not None and key in get(c))
    hidden = lambda *ms: all(m.access & cf.PRIVATE for m in ms)
    gone = [k for k in left if k not in get(b)]
    come = [k for k in right if k not in get(a)]
    for k in list(gone):
        to = renames.get((name, k))
        if to and to[0] in come:
            m, n = left[k], right[to[0]]
            gone.remove(k)
            come.remove(to[0])
            d.changes.append(Change("renamed", m.name, show(m), show(n), to[3] or drop_of(k), to[1], to[2], hidden(m, n), k, to[0]))
    for k in list(gone):
        m = left[k]
        same_a = [x for x in gone if left[x].name == m.name]
        same_b = [x for x in come if right[x].name == m.name]
        if len(same_a) == 1 and len(same_b) == 1:
            n = right[same_b[0]]
            gone.remove(k)
            come.remove(same_b[0])
            drops = {*drop_of(k).split("+"), *drop_of(same_b[0]).split("+")} - {""}
            if len(drops) > 1:
                drops -= {"NeoForge"}
            d.changes.append(Change("signature", m.name, show(m), show(n), "+".join(sorted(drops)), "manual", "", hidden(m, n), k, same_b[0]))
    static = lambda m: "enum constant" if m.access & cf.ENUM else show(m).rpartition(" ")[0]
    for k in gone:
        d.changes.append(Change("removed", left[k].name, show(left[k]), None, drop_of(k), private=hidden(left[k]), old_key=k, type="" if kind else static(left[k])))
    for k in come:
        d.changes.append(Change("added", right[k].name, None, show(right[k]), drop_of(k), private=hidden(right[k]), new_key=k, type="" if kind else static(right[k])))
    for k in left:
        if k not in right:
            continue
        m, n = left[k], right[k]
        if show(m) != show(n) and ((m.access ^ n.access) & 0x41f or cf.canonical(m, a) != cf.canonical(n, b)):
            what = "access" if (m.access ^ n.access) & 0x41f else "generic"
            d.changes.append(Change(what, m.name, show(m), show(n), first_change(vanilla, name, lambda c: c and k in get(c) and show(get(c)[k])),
                                    private=hidden(m, n), old_key=k, new_key=k))
        elif m.const != n.const:
            d.changes.append(Change("constant", m.name, show(m), show(n), first_change(vanilla, name, lambda c: c and k in get(c) and get(c)[k].const),
                                    private=hidden(m, n), old_key=k, new_key=k))
        elif (m.access ^ n.access) & cf.DEPRECATED:
            d.changes.append(Change("deprecated" if n.access & cf.DEPRECATED else "undeprecated", m.name, show(m), show(n), first_change(
                vanilla, name, lambda c: c and k in get(c) and get(c)[k].access & cf.DEPRECATED), private=hidden(m, n), old_key=k, new_key=k))
        if kind and m.own != n.own:
            drop = first_change(vanilla, name, lambda c: c and k in get(c) and get(c)[k].own)
            if drop == "NeoForge" and calls(m) == calls(n):
                continue  # the game's code is the same, the patched code only compiled differently
            d.changes.append(Change("body", m.name, show(m), show(n), drop, private=hidden(m, n), old_key=k, new_key=k))
