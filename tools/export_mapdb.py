#!/usr/bin/env python3
"""Writes the comparison in the "mapdb" format some porting tools read: jsonl.gz with scored candidates for each old class and member.

  python3 export_mapdb.py <folder>      -> 26.1.2-26.4.jsonl.gz, .hier.tsv.gz and, with --ref, .same.tsv.gz

--ref is the folder with jars/ that build_data.py uses. It adds the members that did not change, so that a lookup can say so.
"""
import argparse
import gzip
import json
import sys
from pathlib import Path

import classfile as cf
from porting_data import DATA, dot, ref_key, rows

LABEL = "26.1.2-26.4"
SCORE = {"exact": 0.95, "likely": 0.75, "manual": 0.5}
STATUS = {"signature": "resignatured", "generic": "resignatured", "access": "private", "deprecated": "deprecated"}


def show(owner, key):
    """Entity.hurt(DamageSource, float) -> boolean"""
    simple = dot(owner).rpartition(".")[2]
    if "(" not in key:
        return f"{simple}.{key.partition(':')[0]}"
    name, _, desc = key.partition("(")
    _, args, ret = cf.Sig("(" + desc).method()
    return f"{simple}.{name}({', '.join(args)}) -> {ret}"


def reference(owner, key):
    """The format names methods with a descriptor and fields without."""
    return f"{owner}.{ref_key(key)}" if "(" in key else f"{owner}.{key.partition(':')[0]}"


def params(key):
    return len(cf.Sig("(" + key.partition("(")[2]).method()[1]) if "(" in key else None


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("out", type=Path)
    p.add_argument("--ref", type=Path)
    a = p.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)
    used, declared = {}, []
    if a.ref:
        for jar in ("patched-26.1.2.jar", "neoforge-26.1.2.jar"):
            path = a.ref / "jars" / jar
            if not path.exists():
                sys.exit(f"{path} is missing")
            for name, c in cf.read_jar(path, ("net/minecraft/", "com/mojang/", "net/neoforged/")).items():
                for m in [*c.fields.values(), *c.methods.values()]:
                    if not m.access & (cf.PRIVATE | cf.SYNTHETIC):
                        declared.append(reference(name, m.key))
                    for ref in set(m.refs):
                        owner, _, key = ref.partition(".")
                        k = reference(owner, key.replace(":(", "(", 1))
                        used[k] = used.get(k, 0) + 1
    out = []
    for r in rows("classes.jsonl"):
        if r["kind"] == "moved":
            out.append({"kind": "class", "old": r["old"], "new": [{"to": r["new"], "conf": SCORE[r["confidence"]], "why": "moved: " + r["why"]}]})
        elif r["kind"] == "removed":
            out.append({"kind": "class", "old": r["old"], "new": [{"to": s, "conf": 0.5, "why": "does its job now, other API"} for s in r.get("see", [])]})
    classes = len(out)
    changed = set()
    collections = {(r["class"], r["old"]): r for r in rows("expressions.jsonl")}
    for r in rows("members.jsonl"):
        if r["kind"] == "added":
            continue
        owner, key = r["class"], r["old"]
        changed.add(reference(owner, key))
        new = []
        e = collections.get((owner, key.partition(":")[0]))
        if e:
            new.append({"to": e["new"], "key": "", "np": None, "conf": SCORE["exact"], "why": "part of a collection now"})
        elif r.get("new"):
            to = r.get("new_class") or owner
            # a changed signature keeps its name: a sure answer, unlike the 0.5 of other manual rows
            conf = 0.8 if r["kind"] in STATUS else SCORE[r["confidence"]]
            new.append({"to": show(to, r["new"]), "key": reference(to, r["new"]), "np": params(r["new"]), "conf": conf, "why": r.get("why") or r["kind"]})
        elif r.get("callers_use"):
            to, _, rest = r["callers_use"].partition(" (")
            to_owner, _, to_key = to.partition(".")
            plain = to_key.replace(":(", "(", 1)
            new.append({"to": show(to_owner, plain), "key": reference(to_owner, plain), "np": params(plain), "conf": 0.6, "why": "callsite " + rest.rstrip(")")})
        out.append({"kind": "method" if "(" in key else "field", "old": show(owner, key), "key": reference(owner, key), "evidence": 0, "np": params(key),
                    "status": STATUS.get(r["kind"], "removed"), "used": used.get(reference(owner, key), 0), "new": new})
    with gzip.open(a.out / f"{LABEL}.jsonl.gz", "wt", encoding="utf-8") as f:
        f.write(json.dumps({"mapdb": "26.1.2->26.4", "classes": classes, "members": len(out) - classes}) + "\n")
        for r in out:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")
    with (DATA / "hierarchy.tsv").open(encoding="utf-8") as src, gzip.open(a.out / f"{LABEL}.hier.tsv.gz", "wt", encoding="utf-8") as f:
        f.writelines(line for line in src if line[0] != "#")
    print(f"{classes} classes, {len(out) - classes} members")
    if a.ref:
        gone = {r["old"] for r in rows("classes.jsonl") if r["kind"] == "removed"}
        n = 0
        with gzip.open(a.out / f"{LABEL}.same.tsv.gz", "wt", encoding="utf-8") as f:
            for k in sorted(set(declared) - changed):
                if used.get(k) and k.partition(".")[0] not in gone:
                    f.write(f"{k}\t{used[k]}\n")
                    n += 1
        print(f"{n} unchanged members in use")


if __name__ == "__main__":
    main()
