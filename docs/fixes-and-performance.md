# Fixes and performance

Notes for whoever continues this work.

## What there is

Every item has its own switch under "One by one" in the config, and a kind: `bug_fixes` or `performance`.
All are on by default. The code is our own, in `mixin/fixes`, and the names below are those of the switches.

| Switch | Mojang's report | What it does |
| --- | --- | --- |
| `faster_structure_search` | | Looks at the biomes before the terrain. About half the time for the same structures |
| `feature_order` | MC-252369 | No false "Feature order cycle found" when two features have the same contents |
| `furnace_recipes` | MC-313398 | No disconnect from a furnace whose recipe changed to another kind |
| `waypoint_updates` | MC-305422 | No disconnect from news about an unknown waypoint |
| `inhabited_time` | MC-304719 | Opening a world doesn't add its whole age to the chunks |
| `empty_region_files` | MC-311323 | Looking for a structure makes no empty region files |
| `lost_fireballs` | MC-297931 | Fireballs disappear 30 blocks above the world |
| `pets_and_portals` | MC-303468 | Pets don't teleport after an owner in another dimension |
| `villager_shearing` | MC-312398 | Shears don't take what a villager shows |
| `button_highlight` | MC-259387 | Buttons and sliders don't stay lit after a click |
| `riding_camera` | MC-259512, MC-206540 | The view follows the mouse while riding, also in boats |
| `particle_limit` | MC-223248 | Kinds of particles with a limit of their own keep appearing after a crowd of particles |

## Choices made without asking

- **All on by default.** To change one: `false` as the third value of its line in `Feature.java`.
- **`feature_order` can move decorations in new chunks.** It is what later versions do, but new chunks can differ a little from ones made without it.
- **`toomanybackports.fixes.mixins.json` isn't required.** If another mod changed the same code, that one fix is left out and the game still starts.
  Such a fix fails silently, so test with the real pack.
- **The ocean monument part isn't in Minecraft.** It is only used with the normal biome source, so not with mods that replace that.
- **Client fixes use the common config** like everything else, not a client file.
- **`particle_limit` changes which particles are lost in a crowd.** A group holds 16384 particles. Without the fix the oldest make room,
  with it the newest are refused: more and more of them from 12288 on. It is what 26.4 does. It doesn't make the game faster.
- **Boats needed one more change**, or steering would have turned the view in steps: see `AbstractBoatMixin`.

To take something out, revert its commit. The searches, the fixes and the particles are separate commits.

## Checking

- `./gradlew runSelfCheck -Ponly=fixes` (under a minute) shows each server bug with its fix off and none with it on, and compares structure searches both ways.
- `./gradlew runClientCheck` does the same for waypoints, buttons and the particle limit.
- `./gradlew runShotsRides` measures how far the view trails the mouse. Look for `SELFCHECK ride` in its log.
  Riding a pig it was 6.2 degrees without the fix and 0 with it, in a boat 1.3 and 0.

Not tested: a real server with players, and other mods in the same game.
