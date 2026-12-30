# The comparison as data

For scripts. Everything goes from 26.1.2 to 26.4 and can be read backwards: swap `old` and `new`.
Class names are written as in class files (`net/minecraft/world/entity/Entity$RemovalReason`). `.jsonl` files hold one JSON object per line; the first line describes the file. Empty fields are left out.

| File | Content | Made by |
|---|---|---|
| `classes.jsonl` | moved, removed and added classes | `tools/build_data.py` |
| `members.jsonl` | changed, moved, removed and added methods and fields | `tools/build_data.py` |
| `expressions.jsonl` | constants that became part of a collection, `Blocks.WHITE_WOOL` → `Blocks.WOOL.white()` | `tools/build_data.py` |
| `registries.json` | IDs added and removed: blocks, items, entities, components, attributes, particles, sounds, tags … | `tools/build_data.py` |
| `hierarchy.tsv` | class, superclass, interfaces in 26.1.2: to find what a mod class inherits | `tools/build_data.py` |
| `formats.json` | renamed folders, fields and type IDs in data packs and resource packs | by hand |
| `rules.json` | regular expressions for Java | by hand |

## Confidence

| Value | Meaning | A script may |
|---|---|---|
| `exact` | the code of both sides is alike and nothing else fits, or a person confirmed it | apply it |
| `likely` | the best match, not certain | apply it when asked to, for a person to read the diff |
| `manual` | needs a person: other parameters, or no replacement | report it |

## classes.jsonl

`kind` (`moved`, `removed`, `added`), `old`, `new`, `confidence`, `drop` (the version in which vanilla changed, or `NeoForge`), `why`.
Removed classes may have `see` (classes that do the job now, with another API) and `note`.

## members.jsonl

| Field | |
|---|---|
| `class` | the owner by its **26.1.2** name |
| `new_class` | its 26.4 name when that differs; for `moved` the class that has the member now |
| `kind` | `renamed`, `moved`, `signature` (parameters or type changed), `generic` (only generics), `access` (less visible), `deprecated`, `removed`, `added` |
| `old`, `new` | `name(descriptor)return` or `field:type`. `old` uses 26.1.2 class names, `new` 26.4 ones |
| `old_text`, `new_text` | the same as readable text |
| `overloaded` | another method with the old name and as many parameters exists in 26.4: a script can't tell by counting which one is meant |
| `still_in` | subclasses that still have the member |
| `callers_use` | what the game's own callers of a removed member use now. A hint |
| `abstract`, `implemented_by` | a new method that subclasses have to write, and the game classes that already do |

## expressions.jsonl

`class`, `old` (the constant), `new` (the expression), `import` (a class to import), `after` (only valid directly after this text: `.sound(SoundType.WOOD)`).

## rules.json

A list of `id`, `regex`, `repl` (null: only report), `imports`, `note`, `confidence`, `anchor` (chapter in [pitfalls.md](../pitfalls.md)).

## Example

```python
import json
moved = {}
with open("data/classes.jsonl", encoding="utf-8") as f:
    next(f)
    for row in map(json.loads, f):
        if row["kind"] == "moved" and row["confidence"] == "exact":
            moved[row["old"]] = row["new"]
```
