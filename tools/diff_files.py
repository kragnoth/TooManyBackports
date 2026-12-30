"""Counts how the files in data/ and assets/ changed and writes the tables in data-and-assets.md, between the marker comments.

Usage: python3 diff_files.py --ref <folder with jars/>   (only 26.1.2.jar and 26.4.jar are read)
"""
import argparse
import json
import os
import re
import zipfile
from collections import defaultdict
from pathlib import Path

DOC = Path(__file__).resolve().parent.parent / "data-and-assets.md"
OLD, NEW = "26.1.2", "26.4"


def files(jar):
    with zipfile.ZipFile(jar) as z:
        return {i.filename: i.CRC for i in z.infolist() if i.filename.startswith(("data/minecraft/", "assets/minecraft/")) and not i.is_dir()}


def folder(name):
    parts = name.split("/")
    deep = 4 if parts[2] in ("worldgen", "tags", "textures", "models", "shaders", "advancement", "loot_table") else 3
    if parts[2:4] == ["tags", "worldgen"] or parts[2:4] == ["textures", "entity"]:
        deep = 5
    return "/".join(parts[2:min(deep, len(parts) - 1)]) or parts[2]


def same_json(a, b):
    """The files are formatted differently now and then; only the content counts."""
    try:
        return json.loads(a) == json.loads(b)
    except ValueError:
        return False


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--ref", default=os.environ.get("PORTING_REF"), required="PORTING_REF" not in os.environ)
    a = p.parse_args()
    jars = [Path(a.ref) / "jars" / f"{v}.jar" for v in (OLD, NEW)]
    old, new = map(files, jars)
    text = DOC.read_text("utf-8")
    with zipfile.ZipFile(jars[0]) as za, zipfile.ZipFile(jars[1]) as zb:
        for top in ("data", "assets"):
            rows = defaultdict(lambda: [0] * 5)
            for n in sorted({*old, *new}):
                if not n.startswith(top + "/"):
                    continue
                r = rows[folder(n)]
                r[0] += n in old
                r[1] += n in new
                r[2] += n not in old
                r[3] += n not in new
                if n in old and n in new and old[n] != new[n]:
                    r[4] += not (n.endswith(".json") and same_json(za.read(n), zb.read(n)))
            table = ["| Folder | 26.1.2 | 26.4 | Added | Removed | Changed |", "|---|---|---|---|---|---|"]
            table += [f"| `{k}` | {' | '.join(str(x or '–') for x in v)} |" for k, v in sorted(rows.items()) if any(v[2:])]
            same = [k for k, v in sorted(rows.items()) if not any(v[2:])]
            table += ["", "Unchanged: " + ", ".join(f"`{k}`" for k in same) + "."]
            mark = f"<!-- {top} table -->"
            text = re.sub(re.escape(mark) + ".*?" + re.escape(mark), lambda m: "\n".join([mark, "", *table, "", mark]), text, flags=re.S)
    DOC.write_text(text, "utf-8")


if __name__ == "__main__":
    main()
