"""Lists which changed or removed game API a mod uses, most used first, and which of its classes need the most work.

Usage: python3 api_report.py <mod.jar | folder with .class files> [--out report.md] [--all]
       python3 api_report.py <mod.jar> --prefix com/example/mod   only count classes under this package
Works on compiled mods for 26.1.2, because class files name every member exactly. For source code use port_java.py,
which reports file and line. Nothing is changed. Needs only Python and ../data.
"""
import argparse
import io
import sys
import zipfile
from collections import Counter, defaultdict
from pathlib import Path

import classfile as cf
from pitfall_links import link
from porting_data import Api, dot, ref_key

GAME = ("net/minecraft/", "com/mojang/", "net/neoforged/")


def read(path, prefix):
    path = Path(path)
    if path.is_dir():
        files = ((str(p.relative_to(path)), p.read_bytes()) for p in path.rglob("*.class"))
    else:
        z = zipfile.ZipFile(path)
        files = ((n, z.read(n)) for n in z.namelist() if n.endswith(".class"))
    for name, data in files:
        if name.endswith("-info.class") or name.startswith("META-INF/"):
            continue
        c = cf.parse(data)
        if c.name.startswith(prefix or "") and not c.name.startswith(GAME):
            yield c


def types(text):
    import re
    return {t for t in re.findall(r"(?:net/minecraft|com/mojang|net/neoforged)/[\w/$]+", text)}


def describe(r):
    """What to use now, in one cell."""
    if r["kind"] in ("renamed", "signature", "generic", "access", "deprecated"):
        return f"`{r['new_text']}`" + (f" ({r['confidence']})" if r["kind"] == "renamed" else "") + (" (deprecated)" if r["kind"] == "deprecated" else "")
    if r["kind"] == "moved":
        return f"in `{dot(r['new_class'])}`"
    if r.get("callers_use"):
        ref, _, rest = r["callers_use"].partition(" (")
        owner, _, member = ref.partition(".")
        return f"callers now use `{dot(owner).rsplit('.', 1)[-1]}.{member.partition(':')[0]}` ({rest}"
    return "**no direct replacement**"


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("mod")
    p.add_argument("--prefix", help="only classes whose name starts with this")
    p.add_argument("--out", type=Path, help="write the report here instead of printing it")
    p.add_argument("--all", action="store_true", help="every row instead of the top 60")
    a = p.parse_args()
    api = Api()
    mod = list(read(a.mod, a.prefix and a.prefix.replace(".", "/")))
    if not mod:
        sys.exit("no classes found")
    own = {c.name: [c.super, *c.interfaces] for c in mod}
    methods = {c.name: [m.key for m in c.methods.values() if not m.access & cf.ABSTRACT] for c in mod}
    members, classes, per_class, status = Counter(), Counter(), defaultdict(Counter), Counter()
    found, overrides, abstract = {}, {}, {}
    for c in mod:
        top = c.name.split("$")[0]
        seen = set()
        text = [c.super or "", *c.interfaces, c.sig or ""]
        for m in [*c.fields.values(), *c.methods.values()]:
            text += [m.desc, m.sig or ""]
            for ref in m.refs:
                owner, _, key = ref.partition(".")
                text.append(ref)
                if not key or not (owner.startswith(GAME) or owner in own):
                    continue
                name = key.partition(":")[0]
                hit = api.find(owner, key, own)
                if hit and not (owner in own and owner == top):
                    id = (hit["class"], ref_key(hit["old"]))
                    found[id] = hit
                    members[id] += 1
                    per_class[top][hit["kind"] if hit["kind"] != "moved" or hit["confidence"] != "exact" else "mechanical"] += 1
                    status[hit["kind"]] += 1
        for t in types(" ".join(text)):
            r = api.classes.get(t)
            if r:
                classes[t] += 1
                per_class[top]["mechanical" if r["kind"] == "moved" and r["confidence"] == "exact" else "class " + r["kind"]] += 1
                status["class " + r["kind"]] += 1
        # methods that override something that changed
        supers = [n for n in api.ancestors(c.name, own) if n != c.name and n not in own]
        for m in c.methods.values():
            if m.access & (cf.PRIVATE | cf.STATIC) or m.name[0] == "<":
                continue
            for s in supers:
                hit = api.members.get((s, ref_key(m.key)))
                if hit and hit["kind"] in ("removed", "signature", "renamed"):
                    overrides.setdefault((s, ref_key(m.key)), (hit, []))[1].append(dot(c.name).rsplit(".", 1)[-1])
                    per_class[top]["override"] += 1
                    status["override"] += 1
                    break
        if not c.access & (cf.ABSTRACT | cf.INTERFACE):
            have = {m.partition("(")[0] for n in api.ancestors(c.name, own) for m in methods.get(n, ())}
            for s in supers:
                for r in api.abstract.get(s, ()):
                    if set(r.get("implemented_by", ())) & set(supers):
                        continue
                    if r["new"].partition("(")[0] not in have:
                        abstract.setdefault((s, r["new"]), (r, []))[1].append(dot(c.name).rsplit(".", 1)[-1])
    top = None if a.all else 60
    out = [f"# Changed API used by {Path(a.mod).name} (26.1.2 → 26.4)", "", f"{len(mod)} classes, {sum(bool(v) for v in per_class.values())} top-level classes use something that changed.", "",
           "Uses by kind: " + ", ".join(f"{k} {n}" for k, n in status.most_common()), "", "## Members", "", "| Uses | 26.1.2 | 26.4 | Notes |", "|---|---|---|---|"]
    for id, n in members.most_common(top):
        r = found[id]
        out.append(f"| {n} | `{dot(r['class']).rsplit('.', 1)[-1]}`: `{r.get('old_text') or r['old']}` | {expression(api, r) or describe(r)} | {link(r['class'], r['old'])} |")
    out += ["", "## Classes", "", "| Mod classes | 26.1.2 | 26.4 | Notes |", "|---|---|---|---|"]
    for t, n in classes.most_common(top):
        r = api.classes[t]
        new = f"`{dot(r['new'])}` ({r['confidence']})" if r["kind"] == "moved" else ", ".join(f"see `{dot(s)}`" for s in r.get("see", [])) or "**removed**"
        out.append(f"| {n} | `{dot(t)}` | {new} | {r.get('note', '')} {link(t)} |")
    if overrides:
        out += ["", "## Overridden methods that changed", "", "These don't fail to load: without `@Override` the game just never calls them any more.", "", "| 26.1.2 | 26.4 | In |", "|---|---|---|"]
        for (s, _), (r, names) in sorted(overrides.items(), key=lambda x: -len(x[1][1])):
            out.append(f"| `{dot(s).rsplit('.', 1)[-1]}`: `{r['old_text']}` | {describe(r)} | {', '.join(names[:6])}{' …' if len(names) > 6 else ''} |")
    if abstract:
        out += ["", "## Methods that must be added", "", "| 26.4 | In |", "|---|---|"]
        for (s, _), (r, names) in sorted(abstract.items(), key=lambda x: -len(x[1][1])):
            out.append(f"| `{dot(s).rsplit('.', 1)[-1]}`: `{r['new_text']}` | {', '.join(names[:6])}{' …' if len(names) > 6 else ''} |")
    effort = {n: sum(k * {"mechanical": 0.1, "generic": 0.05, "renamed": 0.2, "deprecated": 0.1, "class moved": 0.2}.get(w, 1) for w, k in v.items()) for n, v in per_class.items()}
    out += ["", "## Classes by effort", "", "Points: 1 for each use that needs thought, 0.1 to 0.2 for one a script can rewrite.", "", "| Points | Class | Uses |", "|---|---|---|"]
    for n, points in sorted(effort.items(), key=lambda x: -x[1])[:top]:
        if points:
            out.append(f"| {points:.1f} | `{dot(n)}` | {', '.join(f'{k} {v}' for k, v in per_class[n].most_common())} |")
    text = "\n".join(out) + "\n"
    if a.out:
        a.out.write_text(text, "utf-8")
        print(f"wrote {a.out}")
    else:
        print(text)


def expression(api, r):
    e = api.expressions.get((r["class"], r["old"].partition(":")[0]))
    return e and f"`{e['new']}`"


if __name__ == "__main__":
    main()
