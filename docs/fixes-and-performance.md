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

To take something out, revert its commit. The searches, the fixes, the particle limit and the particle levels are separate commits.

## Checking

- `./gradlew runSelfCheck -Ponly=fixes` (under a minute) shows each server bug with its fix off and none with it on, and compares structure searches both ways.
- `./gradlew runClientCheck` does the same for waypoints, buttons and the particle limit.
- `./gradlew runShotsRides` measures how far the view trails the mouse. Look for `SELFCHECK ride` in its log.
  Riding a pig it was 6.2 degrees without the fix and 0 with it, in a boat 1.3 and 0.

### With other mods

Both checks above were also run with Create 6.0.11.11, Lithium 0.24.7, ModernFix 5.29.2, FerriteCore 9.0.0, C2ME 0.4.0-alpha.0.103, TerraBlender 26.1.2.0.3,
Structure Layout Optimizer 1.1.7, Kreno 26.3.2, Clumps 26.1.2.1 and spark, the client also with Sodium 0.9.4, ImmediatelyFast 1.15.5, Entity Culling 1.12.3
and More Culling 1.7.4. The game starts, and all fixes work but one:

- **`empty_region_files` does nothing with C2ME**, which reads chunk files in its own way. Harmless: it is as without the fix. Without C2ME it works.

Structure searches found the same structures there too, in 1.3 seconds instead of 2.2 with C2ME and 2.5 instead of 4.7 without.
To repeat it, put the jars in `build/selfcheck/mods` and `build/clientcheck/mods`, and take them out again after.

Not tested: a real server with players, Iris (see below), and the riding camera together with other mods.

## Particle levels

Our own idea, not from a later Minecraft. One setting, `level` under `[particles]` in the config, applied at once without a restart.

| Level | What it does |
| --- | --- |
| `OFF` | Minecraft as it is |
| `IDENTICAL` (default) | The same particles with less work. A particle in open air doesn't ask the world what it collides with, and it asks for the light at its place once a tick, not once a frame |
| `BALANCED` | Also fewer decorative particles: all within 12 blocks of the camera, falling to 35% at 32, and all up to 1500 particles in the world, falling to 25% at 6000 |
| `STRONG` | All only within 6 blocks, 10% at 24 and none beyond. All up to 400 particles, 10% from 2000 |

**What is never left out.** Only particles that the client itself adds for decoration get fewer (flames, smoke, drips, what blocks and machines give off).
Never: particles the server sends (so `/particle`, with or without `force`), forced ones, always visible ones (campfire smoke),
those that go straight to the engine (block breaking, item pickup, fireworks), and the kinds listed in `never_reduced` (critical hits, hearts,
villager moods, notes, vibrations, potion swirls and more). Sizes and lifetimes are never changed.

### The question was: are particles why nine blaze burners with steam engines lag?

No, not as far as this could be measured. The test world has boilers of the Create port (6.0.11.11), each 3 by 3 by 8 tanks on nine blaze burners
at the hottest level with 18 steam engines at full speed, the most one boiler can drive. Four of them 14 blocks apart show about 310 particles.
Minecraft shows no particles beyond 32 blocks, so nine boilers is about what fits around a player.

| Scene | Frame, no particles | Frame, with | Client tick, of that block entities | Particles a tick | Particles a frame |
| --- | --- | --- | --- | --- | --- |
| No boilers | 62 ms (25 on the processor) | | 3.8 ms, 0.1 | | |
| 4 boilers | 91 ms (31) | 93 ms (32) | 3.7 ms, 1.0 | 0.15 ms | 0.2 ms collecting, at most 0.3 drawing |
| 9 boilers | 101 ms (36) | 96 ms (35) | 4.9 ms, 2.3 | 0.24 ms | 0.3 ms collecting, at most 0.3 drawing |

Frame times are from a software graphics card (llvmpipe) on 4 cores and say nothing about a real one. They differ by 5 to 10 ms from one run to the next,
which is more than the particles cost. What can be said:

- The boilers themselves make a frame 30 ms longer here. Most of that is in two places: drawing the blocks, and the step where Flywheel draws
  the engines, shafts and burners (`submitFeatures` in the profiler: under 1 ms without boilers, 17 ms with four). Flywheel runs its fastest way here
  (indirect drawing, not the fallback), so that is the software card drawing, not a sign of something broken. Of the Java time on the render thread,
  Flywheel takes 13 to 15%, ticking Create's block entities 7% with four boilers and 9% with nine, and all particle work together, with Create's own
  code for steam, about 8% and 12% (700 to 900 samples each, so give or take 2).
- Among those block entities the tank blocks take the most (4.6% with nine boilers), then engines (2.6%), burners (1.1%) and shafts (0.9%).
- Ticking the tanks, burners and engines on the client costs 0.25 ms a tick for each boiler.
- With nine boilers the 162 engines ask for more sounds than the game has channels for (247). It then writes about 100 warnings a second to the log.
  On the render thread sounds and log together cost 1 to 2% here. What it costs the sound thread and a real sound card was not measured.
- Not measured at all: what the flames and steam cost a real graphics card. They cover 9% of the screen with four boilers and 32% with nine
  (added up as if none hid another), and they are opaque, which is the cheap kind.

### What the levels save

Each line is the mean of two or three rounds; the rounds differ by up to 10%. "More" are places that give off smoke and flames like a burner with nothing on top,
spread over the ground, to see what happens with more particles than boilers can make. A tick is 20 times a second whatever the frame rate.
"A frame" is the time to collect the particles for a frame that follows another frame without a tick in between, as most frames do on a real graphics card.
Drawing isn't in the table: on the software card it is noise.

| Scene | Level | Particles | Ticking them | A frame | Quads in view | Screens covered |
| --- | --- | --- | --- | --- | --- | --- |
| 4 boilers | `OFF` | 310 | 0.15 ms | 0.16 ms | 563 | 0.09 |
| | `IDENTICAL` | 319 | 0.16 ms | 0.12 ms | 573 | 0.09 |
| | `BALANCED` | 215 | 0.13 ms | 0.08 ms | 395 | 0.08 |
| | `STRONG` | 80 | 0.08 ms | 0.03 ms | 153 | 0.05 |
| 9 boilers | `OFF` | 708 | 0.24 ms | 0.34 ms | 1212 | 0.32 |
| | `IDENTICAL` | 712 | 0.26 ms | 0.24 ms | 1225 | 0.33 |
| | `BALANCED` | 543 | 0.21 ms | 0.18 ms | 926 | 0.29 |
| | `STRONG` | 272 | 0.12 ms | 0.09 ms | 452 | 0.21 |
| 4 boilers and 150 more | `OFF` | 2606 | 1.90 ms | 0.39 ms | 1227 | 0.34 |
| | `IDENTICAL` | 2612 | 0.74 ms | 0.20 ms | 1230 | 0.33 |
| | `BALANCED` | 1697 | 0.51 ms | 0.13 ms | 820 | 0.28 |
| | `STRONG` | 560 | 0.21 ms | 0.04 ms | 284 | 0.16 |
| 4 boilers and 600 more | `OFF` | 9521 | 6.26 ms | 0.96 ms | 3552 | 1.06 |
| | `IDENTICAL` | 9490 | 1.93 ms | 0.54 ms | 3536 | 1.04 |
| | `BALANCED` | 3850 | 0.98 ms | 0.20 ms | 1447 | 0.52 |
| | `STRONG` | 1214 | 0.36 ms | 0.06 ms | 459 | 0.25 |

Read honestly:

- **For boilers alone no level matters.** Their particles cost 0.15 to 0.25 ms a tick and about as much a frame. `STRONG` saves 0.1 ms of each.
  Nobody will feel that.
- **`IDENTICAL` doesn't make boiler particles tick faster.** The flames sit against the burners, where the game must still be asked, and the steam doesn't move.
  It saves a quarter to a third of the per-frame work there (light). It pays off where particles drift through open air:
  ticking takes 0.74 ms instead of 1.90 at 2600 particles and 1.93 instead of 6.26 at 9500.
  Three quarters of the game's ticking time was asking the world for collisions.
- **`BALANCED` and `STRONG` save in proportion to what they leave out**, on top of `IDENTICAL`. That is worth it from a few thousand particles on,
  so in bases with many campfires, torches, lava, leaves, or mods that are generous with smoke. Not for nine burners.

### Choices made without asking

- **Default `IDENTICAL`.** It changes nothing to see, so nobody can be surprised by it, and it is where most of the saving is.
  The check below compares it with the game on 100000 boxes: none moved differently. The light at a particle's place can now show a change up to a tick late.
- **Recommended for big bases: `BALANCED`.** In the pictures it reads as the same scene with thinner clouds. `STRONG` looks sparse and is for weak machines.
- **Crowding counts all particles in the world**, not those near the new one. Simple, and a crowd anywhere costs the same.
- **The dead-particle removal of the game was left alone.** It takes about 3% of the ticking time with 14000 particles, and changing it means replacing the loop other mods hook into.
- **Steam jets of Create ask for their light four times a frame in their own way.** `IDENTICAL` only remembers the light the game works out itself, because other kinds change theirs with age.
- **`particle_limit` and the levels are separate.** With the levels on and over 12288 particles in a group, the fix still refuses new ones.

### Checking and measuring again

- `./gradlew runShotsParticles -Ponly=checks` (needs `build/shots/particles/options.txt` as for the other pictures). For each level it logs `SELFCHECK particles ok`
  or `FAIL` for: boxes that move freely compared with the game, and how many of 1000 flames appear when they are decorative, forced, always visible, in the list,
  block breaking, or sent by the server. Needs no other mod.
- For the tables put the Create jar in `build/shots/particles/mods` (build it from its sources; never commit it), then
  `./gradlew runShotsParticles -Ponly=measure -Psetups=4 -Pcrowd=0 -Prounds=3`. `-Psetups` is the number of boilers, `-Pcrowd` the number of "more" places,
  `-Pmodes=none,off,identical,balanced,strong` what to compare (`none` removes all particles every tick). Look for `SELFCHECK particles off:` and so on in the log.
  The profiler's full output for each round goes to `build/shots/particles/shots/profile-*.txt`.
- `-Ponly=shots` takes a picture at each level. `-Pjfr=/some/file.jfr` records where Java time goes.

Run together and working: this mod, Create 6.0.11.11 (with its Flywheel 1.0.7), Sodium 0.9.4 and ImmediatelyFast 1.15.5 on 26.1.2: all checks pass and no mixin was refused.
Sodium and Iris change how particles are drawn, not how they are added, ticked or collected, which is all this touches.

Not tested: Iris (1.11.4, the newest for 26.1.2, doesn't start with Sodium 0.9.4 and crashes by itself with 0.8.9), a real graphics card, a real sound card,
a server other than the built-in one, and frame rates above 12 a second other than by collecting twice in one frame.

## Sculk

Our own idea, not from a later Minecraft: 26.4 still does this as 26.1.2. One switch, `faster_sculk` under `[sculk]`, on by default, applied at once.
Sculk reacts exactly as before. It saves work in three places:

- **Quiet sculk doesn't tick.** A sensor, shrieker or catalyst that has nothing to do is passed over, before its chunk and block are looked up. It keeps its place in the order.
- **Sculk that is too far away isn't asked.** Each step of each mob asked every sculk block in up to 27 parts of chunks how far away it is.
  Now such a part remembers where its sculk is and how far it hears, and is passed over as a whole.
- **A sound that can't win isn't followed.** A sensor keeps the closest sound of a tick. Sounds further away than that are no longer traced through the blocks in search of wool.

Measured on a server with 14152 sculk blocks (74% sensors, 19% catalysts, 7% shriekers) in 64 chunks, medians, one run each. They differ by up to a third from run to run,
some "too far" lines by more:

| What | Without | With | Without, Lithium | With, Lithium |
| --- | --- | --- | --- | --- |
| Quiet sculk, each tick | 1.5 ms | 0.44 ms | 0.04 ms | 0.04 ms |
| 100 steps right next to sculk | 2.0 ms | 0.82 ms | 3.0 ms | 0.88 ms |
| 100 steps 10 blocks away, too far to hear | 2.0 ms | 0.21 ms | 2.4 ms | 0.08 ms |

- **Lithium already lets quiet sculk sleep**, better than this does, but not the listening. So with Lithium only the last two help.
- A mob that walks takes a step every several ticks, so 100 steps a tick is a very big crowd. With few mobs the first line matters most.
- **What is left:** sensors that do hear something change their block, make their own sound and redstone signal. The tick after 100 steps next to sculk still takes 5 to 6 ms (8 to 10 without).
  Less of that would mean sculk that behaves differently, so it was left alone.
- Sculk blocks of other mods that build on these are asked as before, because their range may change.

`./gradlew runSelfCheck -Ponly=sculk` (under a minute) measures this again and plays 100 ticks of the same sounds with wool in the way: twice without, to show that the test repeats itself, and once with.
All 14152 blocks were the same at every tick. The same with Lithium 0.24.7, and with all the mods listed above and C2ME.
Not tested: a real ancient city with players and wardens.

## Explorer maps

Our own idea, not from a later Minecraft: 26.4 still paints them as 26.1.2. One switch, `paint_in_background` under `[maps]`, on by default, applied at once.

When a cartographer reaches a level at which it sells an explorer map, or a chest with one is opened, the game makes the map in a single tick, and the whole server stands still:

- **Painting the land on it**, about 0.25 s for each map. The biome of 16384 places is worked out one by one. **This now happens on another thread**, and the game paints the map when that is done,
  about 0.3 s later. Until then the map is empty except for its marks.
- **Looking for the structure.** This has to be done at once, because without a structure there is no map to sell. `faster_structure_search` helps with that.
  Most of what is left for village maps is that the game lays out the whole village it found, 0.5 to 2 s. With all the mods
  below it took about a fifth of that. Structure Layout Optimizer alone made little difference, so it is one of the others or several together.

How long the server stands still, median of 6 cartographers in different places (one run):

| Level | Before | After | Before, with other mods | After, with other mods |
| --- | --- | --- | --- | --- |
| 2, village maps | 2.0 s | 1.8 s | 0.57 s | 0.35 s |
| 3, ocean and trial maps | 0.54 s | 0.15 s | 0.28 s | 0.15 s |
| 5, mansion map | 0.45 s | 0.08 s | 0.26 s | 0.03 s |
| Painting alone | 0.25 s | 0.01 s | 0.17 s | 0.003 s |

The other mods are the server mods listed above, with Lithium, Structure Layout Optimizer and C2ME. "Before" and "after" are places 3000 blocks apart, so the first three lines differ by chance too.

- The land looks the same at every point: `./gradlew runSelfCheck -Ponly=maps` compares 20 maps at all five scales. The biomes are looked up in the game's order, because where two fit equally well,
  the game takes the one it found last.
- Waiting maps are finished before the server stops, and before a map is locked, which copies it. What a player explored in the meantime stays.
- If the server **crashes** within that third of a second after the map was saved in a chest or villager, the map stays without land. It still shows the way.
- Not tested: a real client that opens the trades while the map is painted.
