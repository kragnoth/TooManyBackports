# What causes lag? A survey

Things people commonly blame for lag, built one at a time in an empty place and measured. Repeat with `./gradlew runSelfCheck -Ponly=lag` (about 3 minutes);
the environment variable `LAG_ONLY=cows,maps` measures only what has one of these words in its name.

Mean extra time per tick over 400 ticks, one run each on a 4 core cloud machine. Runs differ by up to a factor of two, so only big differences mean something. A tick has 50 ms.

| What | Vanilla | With Lithium 0.24.7 |
| --- | --- | --- |
| **Cartographer gets a level and a map to sell** | **a freeze of 0.3 to 3.3 s** | **the same** |
| 1000 dropped items that can't stack, in one 2x2 pile | 23 to 29 ms | 1.1 ms |
| The same items spread out | 6.5 ms | 1.3 ms |
| 1000 armor stands side by side | 11 to 17 ms | 4.0 ms |
| 1000 marker armor stands | 5.5 ms | 0.3 ms |
| 200 villagers in one pen | 9 to 13 ms | 3.6 ms |
| 100 villagers in cells, working | 3.3 ms | 1.7 ms |
| 100 villagers in cells, no job and no workstations anywhere | 3.1 ms | 1.1 ms |
| 100 villagers in cells, no job, workstations they can't reach | 3.4 to 4.0 ms | 1.2 ms |
| Iron farm: 20 villagers, beds, a zombie | 0.8 to 1.9 ms | 0.6 to 0.8 ms |
| 200 cows, packed | 5 to 6.5 ms | 2.1 to 2.6 ms |
| 200 husks in one pen | 5 ms | 2.4 to 2.9 ms |
| 100 piglins in one pen | 4 to 5 ms | 1.7 ms |
| 100 bees in one pen | 2.4 to 2.7 ms | 1.9 to 2.1 ms |
| 500 experience orbs | 4.5 to 6 ms | 0.9 ms |
| 20 redstone clocks with 15 dust each | 3.7 to 4.5 ms, peaks of 18 | 2.0 ms, peaks of 10 |
| 100 zombies that see a villager they can't reach | 2.3 ms | 0.9 ms |
| the same zombies without a villager | 2.2 ms | 0.8 ms |
| 1000 hoppers, empty | 0.2 ms | 0.1 ms |
| 500 full hoppers below barrels | 0.5 ms | 0.1 ms |
| 1000 item frames, 10 players | 0.2 ms | 0.2 ms |
| 1000 item frames with maps, 10 players | 1.3 ms, peaks of 10 | 0.9 ms, peaks of 8 |
| 1000 chests, or 1000 furnaces that don't burn | nothing | nothing |

## Where it comes from

- **Cartographers.** All of it happens in one tick. Painting the background of the map takes about 0.25 s: the biome of 16384 places is worked out from noise, one by one. 26.4 still does that.
  The rest is looking for the structure. For village maps that is most of it, because the whole village is laid out on another thread while the server waits.
  (An earlier version of this page said that painting was 82%. That profile only counted the server thread's own work, not its waiting.)
  Explorer maps in chests do the same when the chest is first opened, which wasn't measured.
  The numbers are with `faster_structure_search` both on and off, at different places, so they don't show what that switch gains.
- **Villagers without a job** look for one every 1 to 2 seconds, in every section of every chunk within 48 blocks, also when there is nothing to find: about a third of their time. 26.4 still does that.
- **Crowds.** Each entity asks for everything it touches, two or three times a tick. Twice as many in one place cost more than twice as much.

Not measured: clients (item frames and chests cost there, not on the server), chunk loading and generation, saving, lighting, raids, other mods, a real world with players.
