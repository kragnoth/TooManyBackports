# Automating a port 26.1.2 → 26.4

What a script can do safely, what it can't, and in which order to work. The scripts are in `tools/`, need only Python 3.10 and work on any mod folder.

## What the scripts do

| Script | Does | Doesn't |
|---|---|---|
| `port_data.py` | Loot tables, predicates, item modifiers, advancements, enchantments, recipes, villager trades, trim materials, features, placed features, processors, biomes, structures' and NeoForge's spawn lists, global loot modifiers, tag names, model `shade`; moves renamed folders. `--reverse` goes back | Noises, density functions, noise settings, surface rules, carvers, textures, shaders, data maps for fuel, compost and stripping. It lists them |
| `port_java.py` | Imports and names of moved classes, constants in other classes or collections, renamed constants, renamed methods when the receiver's type is written in the file, `data/rules.json` | Everything with new parameters, everything redesigned. It lists the places with a link into the pitfalls |
| `api_report.py` | Reads a **jar**: most used changed members, removed classes, overrides the game no longer calls, methods to add, classes by effort | Change anything |
| `export_mapdb.py` | Writes the comparison in the format of rule-based porting kits, see below | |

The first two only show what they would do. `--apply` writes. They skip `build/`, `.git/`, `.gradle/`, `run/`, `out/`.

## Why not more

| Can't be automated | Reason |
|---|---|
| Method calls on expressions: `level.getBlockState(pos).getSoundType()` | needs a compiler to know the type. The scripts only look at declarations in the same file |
| New parameters: `knockback`, `swing`, `BonemealSource`, `DamageSource` | the value is a decision |
| Item handlers, `FluidType`, features, codecs of block classes, surface rules | another design, not another name |
| `isEmpty()` → `hasErrors()`, quarts → blocks, `Math.clamp` | the name is mechanical, the meaning isn't. They are left out or marked `likely` |
| Fuel, compost, stripping | go from data into code |
| Noises | the amplitudes are scaled differently, the terrain has to be compared |

## Order of work, forward

1. **On 26.1.2**: remove every use of what is deprecated for removal (item, fluid and energy handlers), put `@Override` on every overriding method, commit. Both can be tested while the game still runs.
2. `api_report.py` on the finished jar. The chapter "Classes by effort" shows what the port will cost; removed classes with many uses are the real work.
3. `port_data.py --apply` **once** (a second run would double cooking times again), then its list of open work.
4. `port_java.py --apply`, commit, then again with `--likely` and read that diff.
5. Change the versions in the build, compile, and work through the errors by chapter of [pitfalls.md](pitfalls.md), not by file.
6. Only then the silent ones: go through [that table](pitfalls.md#silent) and test each in the game. Compiling proves nothing about them.

## Order of work, back

1. `port_data.py --reverse --apply`. New folders (`block_sound_set`, `material_rule` …) are listed, not converted.
2. Java by hand with the table [Not available](pitfalls.md#not-available). `port_java.py` only goes forward; the data can be read backwards for lookups.
3. Leave out what the old version doesn't have: IDs in `data/registries.json` under `added`.

## How well it works

**Data.** The game's 26.1.2 files were converted and compared with the game's 26.4 files. Order in lists of IDs, recipe groups, and block state properties that have their default value were ignored.

| Folder | Same | Files | Differ only in defaults left out |
|---|---|---|---|
| `loot_table` | 1305 | 1326 | 15 |
| `advancement` | 1585 | 1617 | – |
| `recipe` | 1495 | 1515 | – |
| `enchantment` | 42 | 43 | – |
| `villager_trade` | 374 | 385 | – |
| `trim_material` | 11 | 11 | – |
| `dimension_type` | 0 | 4 | – |
| `worldgen/configured_feature` | 146 | 217 | 20 |
| `worldgen/placed_feature` | 227 | 258 | 1 |
| `worldgen/processor_list` | 39 | 40 | 1 |
| `worldgen/biome` | 48 | 65 | – |
| `worldgen/structure` | 30 | 34 | – |
| all other folders the script handles or leaves alone | 585 | 587 | – |
| **together** | **5887** | **6102** (96.5%) | 37 |
| not converted: carvers, noises, density functions, noise settings | 3 | 108 | – |

- The rest was looked at: other content (new mobs in a biome, other map items, "any two mushrooms", renamed criteria, ores with a new target) or fields that 26.4 leaves out because they have the default value. No conversion mistake was found among them, but only what the game itself uses is tested this way. Value checks, `limit_count` and scores don't occur in its files and were checked against the codecs only.
- Back (26.4 → 26.1.2) 5882 of 6210 files are the same.
- 26.1.2 → 26.4 → 26.1.2 gives the same file for 6196 of 6216. The others are trim overrides, noise settings, carvers and defaults that are written out.
- Applied to copies of five mods for 26.1.2 (about 20,000 JSON files): a second run found nothing left to convert but cooking times.

**Java.** Copies of three mods were converted and compiled with javac against 26.4, without their other dependencies. Errors:

| Source files | missing dependencies only (on 26.1.2) | on 26.4, unchanged | after `port_java.py` | with `--likely` |
|---|---|---|---|---|
| 48 | 30 | 151 | 129 | 124 |
| 43 | 19 | 170 | 131 | 127 |
| 69 | 167 | 282 | 266 | 262 |

Leaving the dependencies aside, the script takes 14 to 28 % of the errors, and the compiler shows some only after others are fixed. The rewriting caused no new errors except on lines that were already broken. The value is more in the list: every open place with its pitfall.

## Use with a rule-based porting kit

`export_mapdb.py <folder> --ref <folder with jars>` writes `26.1.2-26.4.jsonl.gz`, `.hier.tsv.gz` and `.same.tsv.gz` in the *mapdb* format: old members with scored candidates, the class hierarchy, and unchanged members with how often the game uses them. Tested: such a kit loads and searches them.

| Confidence here | Score there |
|---|---|
| `exact` | 0.95 |
| signature changed, same name | 0.8 |
| `likely` | 0.75 |
| what the game's callers use now | 0.6 |
| `see` of a removed class | 0.5 |

- `data/rules.json` has the fields of such kits (`id`, `regex`, `repl`, `note`, `imports`) and two more, `confidence` and `anchor`. A kit that applies every rule should leave out those that aren't `exact`.
- Collections don't fit completely: a candidate like `Blocks.WOOL.white()` is an expression, not a member, and has no `key`. Use `expressions.jsonl` for them.
- `evidence` is always 0: the matches here come from comparing code, not from counting call sites.
