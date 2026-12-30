# Porting notes: Minecraft 26.1.2 ↔ 26.4

What changed between Minecraft 26.1.2 and 26.4 for a NeoForge mod, and what goes wrong when porting in either direction.
Written while backporting content from 26.4, but independent of any mod. This branch holds only documentation and the scripts that generate it: no game code, no game files.

| | From | To |
|---|---|---|
| Minecraft | 26.1.2 | 26.4 (26.2 and 26.3 were read too, to say in which version something changed) |
| NeoForge | 26.1.2.130 | 26.4.0.34-beta |
| Data pack / resource pack format | 101.1 / 84.0 | 129.0 / 104.0 |

NeoForge for 26.4 was still a beta: its API may have moved since.

## What is where

| File | Use it for |
|---|---|
| [pitfalls.md](pitfalls.md) | **Read this first.** What breaks, how you notice, what to do forward and back |
| [data-and-assets.md](data-and-assets.md) | Folders and formats of data packs and resource packs |
| [classes/](classes/README.md) | Every class that was added, removed, moved or changed, with the changed members, one file for each area |
| [data/](data/README.md) | The same as JSON for scripts, with a confidence for every entry |
| [automation.md](automation.md) | What scripts can do in a port, what not, in which order, and how the ones in `tools/` did in tests |

## Porting a mod

```sh
python3 tools/port_data.py  <mod folder>                  # data packs and resource packs; add --apply to write
python3 tools/port_java.py  <mod folder> --report open.md # Java sources; add --apply to write
python3 tools/api_report.py <mod jar> --out changes.md    # what a finished jar uses of the changed API
```

All of them only show what they would do unless told otherwise. [automation.md](automation.md) has the order of work.

Looking something up:

```sh
grep -rn "PushReaction" classes pitfalls.md      # a class: what changed in it
grep -rn "canConnectRedstone" classes            # a method that no longer exists
```

In the class files `→` goes from 26.1.2 to 26.4, *added* means only in 26.4, *removed* only in 26.1.2. Porting back, read them the other way round.

## Generating it again

The scripts need Python 3.10 or newer and nothing else. They read **class files**, not decompiled code. Since 26.1 the game isn't obfuscated, so the names are the real ones.

1. Make a folder with a subfolder `jars`:
   - `26.1.2.jar`, `26.2.jar`, `26.3.jar`, `26.4.jar`: the game's client jars as the launcher downloads them
   - `patched-26.1.2.jar`, `patched-26.4.jar`: the game with NeoForge's patches; ModDevGradle leaves them in `build/moddev/artifacts`
   - `neoforge-26.1.2.jar`, `neoforge-26.4.jar`: NeoForge's own classes, the "universal" jar
2. ```sh
   python3 tools/diff_classes.py --ref <folder>     # classes/, about a minute and a half
   python3 tools/diff_files.py --ref <folder>       # the tables in data-and-assets.md
   python3 tools/build_data.py --ref <folder>       # data/, another one and a half minutes
   ```
   `--cache <file>` keeps the comparison for the next script. Optional for the list of sounds: `sounds/26.1.2.json` and `sounds/26.4.json`, the game's `sounds.json`.
3. `tools/overrides.json` holds corrections by hand: wrong matches, confirmed ones, and what replaced a removed class.

For another pair of versions change the version names at the top of `compare.py` and `diff_files.py`, and empty `overrides.json`.

## Limits

- Moves and renames are **guesses from the code**: the script compares what methods do, their names and who calls them. *exact* means the evidence leaves little doubt, *likely* means look before you trust it. A removed and an added class may still be one that was rewritten.
- A rename says that the code is alike, not that the meaning is. Known cases where it isn't are in [pitfalls.md](pitfalls.md) (units of biome lookups, `isEmpty` against `hasErrors`).
- "Only code changed" means that the behaviour may have changed, not that it did. Classes that only differ in debug information are left out.
- *Removed* means that the class itself no longer declares the member. It may be inherited now, for example when a new superclass was put in between.
- The version ("since 26.3") comes from the unpatched game. For changes made by NeoForge only the two ends were compared.
- Names of parameters aren't in the lists.
- The decompiled sources of both versions were used to check the notes. Statements that weren't checked are marked **(unverified)** or **(from the changelog)**. Nothing here replaces starting the game.
