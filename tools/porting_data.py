"""Reads ../data for the other tools."""
import json
from collections import defaultdict
from pathlib import Path

DATA = Path(__file__).resolve().parent.parent / "data"
SKIP_DIRS = {"build", ".git", ".gradle", ".idea", "out", "run", "node_modules", ".claude"}


def rows(name):
    with (DATA / name).open(encoding="utf-8") as f:
        next(f)
        for line in f:
            yield json.loads(line)


def dot(name):
    return name.replace("/", ".").replace("$", ".")


def ref_key(key):
    """hurt(F)Z -> hurt:(F)Z, the way class files refer to members"""
    return key if ":" in key else key.replace("(", ":(", 1)


class Api:
    """What changed, by old name."""

    def __init__(self):
        self.classes = {r["old"]: r for r in rows("classes.jsonl") if "old" in r}
        self.members = {}
        self.abstract = defaultdict(list)
        for r in rows("members.jsonl"):
            if r["kind"] == "added":
                if r.get("abstract"):
                    self.abstract[r["class"]].append(r)
            else:
                self.members[r["class"], ref_key(r["old"])] = r
        self.expressions = {(r["class"], r["old"]): r for r in rows("expressions.jsonl")}
        self.parents = {}
        with (DATA / "hierarchy.tsv").open(encoding="utf-8") as f:
            for line in f:
                if line[0] != "#":
                    name, sup, faces = line.rstrip("\n").split("\t")
                    self.parents[name] = [p for p in [sup, *faces.split(",")] if p]

    def ancestors(self, name, extra=None):
        """name and everything it extends or implements; `extra` holds the mod's own classes"""
        todo, seen = [name], []
        while todo:
            n = todo.pop(0)
            if n and n not in seen:
                seen.append(n)
                todo += (extra or {}).get(n) or self.parents.get(n, [])
        return seen

    def find(self, owner, key, extra=None):
        line = self.ancestors(owner, extra)
        for name in line:
            hit = self.members.get((name, key))
            if hit:
                return None if set(hit.get("still_in", ())) & set(line) else hit
        return None


def source_files(root, *suffixes):
    root = Path(root)
    if root.is_file():
        yield root
        return
    for path in sorted(root.rglob("*")):
        if path.suffix in suffixes and path.is_file() and not SKIP_DIRS & set(path.relative_to(root).parts[:-1]):
            yield path
