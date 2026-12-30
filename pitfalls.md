# Pitfalls: 26.1.2 ↔ 26.4

What goes wrong when code or data moves between Minecraft 26.1.2 (NeoForge 26.1.2.130) and 26.4 (NeoForge 26.4.0.34-beta), sorted by topic.
Every line was compared with the code or data of both versions, except those marked **(unverified)**.
"Forward" is 26.1.2 → 26.4, "back" is 26.4 → 26.1.2. "Compile" as symptom means the compiler tells you; the dangerous ones say **silent**.

Contents: [The silent ones](#silent) · [Names](#names) · [Registering blocks and items](#registration) · [Properties and block behaviour](#properties) · [Sounds](#sounds) ·
[Beds and sleeping](#beds) · [Signs](#signs) · [Entities, damage, movement](#entities) · [Biomes and terrain](#worldgen-java) · [Features](#features) · [Fluids](#fluids) ·
[Rendering](#rendering) · [Screens and input](#screens) · [Commands](#commands) · [Loot tables, predicates, functions](#loot) · [Entity predicates and advancements](#advancements) ·
[Recipes, fuel, compost, brewing](#recipes) · [Worldgen data](#worldgen-data) · [Other data](#other-data) · [Models, textures, shaders](#assets) · [NeoForge](#neoforge) ·
[NeoForge traps in both versions](#neoforge-both) · [Gameplay changes](#gameplay) · [Not available: write around it](#not-available)

<a id="silent"></a>
## The silent ones

Most codecs ignore fields they don't know. A file in the other version's format often loads without a word and does something else.

| Trap | 26.1.2 | 26.4 | What happens | Fix |
|---|---|---|---|---|
| <a id="loot-conditions"></a>Loot conditions and functions | lists `conditions`, `functions` | single `condition`, `modifier` | Wrong name = ignored: the pool **always drops**, counts and enchantments are missing | Convert both names in every pool, entry and function, see [loot](#loot) |
| <a id="loot-modifiers"></a>NeoForge global loot modifiers | `conditions` (list, required) | `condition` (one, optional) | Wrong name = ignored: the modifier applies to **every** loot table in the game | Rename |
| <a id="trigger-fields"></a>Advancement triggers | `block`, `recipe`, `loot_table`, `recipe_id` | `blocks`, `recipes`, `loot_tables`, `recipes` | An optional field with the old name is ignored: the criterion fires for **any** block. A required one makes the file fail | Rename, see [advancements](#advancements) |
| <a id="entity-type-key"></a>Entity predicates, going back | `type`, unknown keys ignored | `minecraft:entity_type`, unknown keys are errors | In 26.1.2 the new keys are ignored: the predicate matches **every** entity | Rename the keys |
| <a id="cooking-time"></a>Blasting and smoking recipes | `cookingtime` is the real time (100) | `cookingtime` is the furnace time (200); fast furnaces work through it at double speed | Forward without a change: twice too fast. Back: twice too slow | Double or halve it for `blasting` and `smoking` only |
| <a id="biome-coordinates"></a>Biome lookups | `getNoiseBiome(quartX, quartY, quartZ)`, one biome per 4×4×4 | `getBiome(x, y, z)` in blocks, one biome per block | Same parameter types, so it compiles with the wrong unit and reads a biome elsewhere | Forward: `QuartPos.toBlock` or drop the `fromBlock` around the arguments. Back: `QuartPos.fromBlock` |
| <a id="problem-reporter"></a>`ProblemReporter.Collector` | `isEmpty()` | `hasErrors()` | The meaning is the **opposite**: a plain rename inverts the check | `!hasErrors()` |
| <a id="math-clamp"></a>`Mth.clamp` | exists, quietly returns something when min > max | gone; the game uses `Math.clamp` | `Math.clamp` throws `IllegalArgumentException` when min > max, and `Math.clamp(long, int, int)` returns an int | Check that the bounds can't cross |
| <a id="key-codes"></a>Key numbers | GLFW: `KEY_A` 65, Escape 256, Space 32 | SDL: `KEY_A` 4, Escape 41, Space 44 | Numbers written into code or saved in a config mean another key | Use `InputConstants.KEY_*`, save key names, not numbers |
| <a id="overrides"></a>Overridden methods with another signature | | | Without `@Override` the game just stops calling them | Put `@Override` everywhere before porting, or run `tools/api_report.py` on the jar |
| <a id="cuboid"></a>Placement modifier `cuboid` | not there | `xz_size` 2 is 2 blocks wide in 26.4; in 26.3 it was 3 **(unverified)** | Packs made for 26.3 place smaller areas | Add 1 |

<a id="names"></a>
## Names

Class moves are in [data/classes.jsonl](data/README.md), and `tools/port_java.py` applies the certain ones. The ones met most:

| 26.1.2 | 26.4 | Notes |
|---|---|---|
| `EntityType.ZOMBIE` | `EntityTypes.ZOMBIE` | the class `EntityType` stays, only the constants moved. Same for `BlockEntityType` → `BlockEntityTypes` |
| <a id="color-collection"></a>`Blocks.WHITE_WOOL`, `Items.RED_DYE` | `Blocks.WOOL.white()`, `Items.DYE.red()`, or `.pick(dyeColor)` | `ColorCollection`. Terracotta, shulker boxes, candles and bundles are `DYED_…` because the plain one has the short name |
| `Blocks.EXPOSED_CUT_COPPER`, `Blocks.WAXED_COPPER_BLOCK` | `Blocks.CUT_COPPER.weathering().exposed()`, `Blocks.COPPER_BLOCK.waxed().unaffected()` | `WeatheringCopperCollection`. Trap: `Blocks.COPPER_BLOCK` still exists, but is a collection now |
| `Tags.Blocks.STONES`, `Tags.Items.STONES` | `Tags.BlockItems.STONES.block()`, `.item()` | NeoForge tags that exist for both |
| `poseStack.mulPose(quaternion)` | `poseStack.rotate(quaternion)` | `mulPose` with a matrix or a `Transformation` stays |
| `minecraft.setScreen(s)`, `minecraft.screen` | `minecraft.gui.setScreen(s)`, `minecraft.gui.screen()` | |
| `minecraft.getMainRenderTarget()`, `gameRenderer.getMainCamera()` | `gameRenderer.mainRenderTarget()`, `gameRenderer.mainCamera()` | |
| `Gui` (the HUD), `RegisterGuiLayersEvent`, `RenderGuiEvent` | `Hud`, `RegisterHudLayersEvent`, `RenderHudEvent` | a class `Gui` exists in 26.4 too and holds screens and overlays |
| `Entity.hurtMarked` | `Entity.syncVelocity` | |
| `Entity.setInvulnerable(b)` | `setPermanentlyInvulnerable(b)` | `setInvulnerableTime(ticks)` is something else |
| `holder.getKey()` on `Holder.Reference` / `DeferredHolder` | `keyOrNull()`, or `key()` when it must exist | |
| `Commands.LEVEL_GAMEMASTERS` | `CommandPermissionLevels.LEVEL_GAMEMASTERS` | |
| `HolderLookup.Provider` in saving and loading | mostly `HolderGetter.Provider` | `getUpdateTag`, `TagValueOutput.createWithContext`, `loadStatic` … |
| `SoundEvents.X` (`SoundEvent` or `Holder.Reference<SoundEvent>`) | `SoundEvents.X` (`Holder<SoundEvent>`) | add or drop `.value()` |
| `ChatFormatting.getByName`, `isColor` | gone; team colours are the enum `world.scores.TeamColor` | |
| package `advancements.criterion` | `advancements.triggers`, `advancements.predicates` | |
| `SurfaceRules` | `levelgen.material.rule.*`, `levelgen.material.condition.*` | see [biomes](#worldgen-java) |
| `com.mojang.blaze3d` pipelines, GPU classes | `com.mojang.renderpearl` | about 50 classes |

- Enum constants of `PushReaction` were renamed: `NORMAL` → `PUSH_PULL`, `DESTROY` → `POPPED`, `BLOCK` → `IMMOVEABLE`, `PUSH_ONLY` → `PUSH`, `IGNORE` → `IGNORE_ENTITY`.
- `BlockSetType.OAK` and the other plain woods (not cherry, bamboo, crimson, warped) are `BlockSetType.DEFAULT_WOOD` now, or `WoodType.OAK.setType()`.
- `LevelChunkSection.SECTION_SIZE` is gone (4096).
- `DyeColor` lost its colour getters (`getTextureDiffuseColor`, `getMapColor`, `getFireworkColor`, `getTextColor`). For map colours 26.4 has `MapColor.DYE_TO_DEFAULT_COLOR.pick(color)`.
- Slime and magma cube moved to `world.entity.monster.cubemob`.

<a id="registration"></a>
## Registering blocks and items

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="block-item-ids"></a>IDs of vanilla content | strings inside `Blocks` and `Items` | constants in `net.minecraft.references`: `BlockItemIds`, and `BlockIds`, `ItemIds` (which had only a few entries before) | compile | Mods keep using `DeferredRegister`, which looks the same in both. Only code that copies from vanilla is affected |
| <a id="codec"></a>`Block.codec()` | `codec()`, `simpleCodec`, abstract in classes such as `BaseEntityBlock`, `HorizontalDirectionalBlock`, `FaceAttachedHorizontalDirectionalBlock` | gone, with the registry `block_type` | forward: compile error only where it says `@Override`. Back: abstract method missing | Forward: delete the method and the `CODEC`. Back: add `simpleCodec(MyBlock::new)`; blocks with extra constructor parameters need a `RecordCodecBuilder` with `propertiesCodec()` |
| <a id="tool-items"></a>Axe, hoe, shovel, sign, bed items | classes `AxeItem`, `HoeItem`, `ShovelItem`, `SignItem`, `BedItem` | gone: `new Item(props.axe(...))` with the component `block_transformer`; signs are `StandingAndWallBlockItem` | compile; `instanceof AxeItem` checks too | Forward: use the item tags (`#minecraft:axes`) or the component. Back: subclass the item classes |
| <a id="collections-block-set"></a>`BlockSetType.register`, `WoodType.register` | must be called, or sign textures and codecs don't find the type | gone, the records are just constructed | compile | Delete or add the call |
| <a id="boat-items"></a>`BoatItem` | constructor takes the entity type | the item component `entity_data` names it | compile | `new BoatItem(props.…)` with the component |
| <a id="spawn-eggs"></a>Spawn eggs | `Item.Properties.spawnEgg(type)` | `Item.Properties.spawns(type)` | compile | rename |
| <a id="slots"></a>`Slot`, `ResourceHandlerSlot` | `(container, index, x, y)` | one more argument, `Slot.Section` | compile | The section groups slots for keyboard navigation |

<a id="properties"></a>
## Properties and block behaviour

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="fuel"></a>Furnace fuel | NeoForge data map `neoforge:furnace_fuels`, `getBurnTime`, `FuelValues`, `FurnaceFuelBurnTimeEvent` | item component `cooking_fuel` (`Item.Properties.cookingFuel(key)`), times are entries of `context_int_provider` | **silent**: the data map file is ignored and nothing burns | Forward: component with one of the vanilla keys such as `cooking/time_wood_blocks`, or your own entry. Back: write the data map |
| <a id="compost"></a>Composting | NeoForge data map `neoforge:compostables` | item component `compostable` (`.compostable(key)`); the data map `villager_compostables` only says what farmers may compost | **silent** | as above, keys `compostable/low` … `always_add_one` |
| <a id="flammable"></a>Flammability | override `getFlammability` and `getFireSpreadSpeed` (NeoForge), or `FireBlock.setFlammable` with an access transformer | both overrides are gone; data map `neoforge:flammable`; `setFlammable` still works but is deprecated | **silent** without `@Override`: the block doesn't burn | Forward: write the data map |
| <a id="block-hooks"></a>Other NeoForge hooks of blocks and items | `isConduitFrame`, `isPortalFrame`, `isBed`, `getBedDirection`, `setBedOccupied`, `onNeighborChange`, `getWeakChanges`, `getSoundType(state, level, pos, entity)`; `getBurnTime`, `getEquipmentSlot` of items | gone. With other parameters: `onCaughtFire`, `onTreeGrow`, `canBeHydrated`, `getCreatorModId` | **silent** without `@Override` | See `IBlockExtension` and `IItemExtension` in [classes/neoforge.md](classes/neoforge.md) |
| <a id="strippable"></a>Stripping, tilling, paths | data map `neoforge:strippables`, tool modification event | `block_transformer` registry (axe, hoe, shovel, honeycomb), data maps `transformables` and `block_transform_appenders` | **silent**: logs can't be stripped | Move the entries. `oxidizables` and `waxables` stay |
| <a id="bounce"></a>Bouncing and soft landings | override `fallOn` and `updateEntityMovementAfterFallOn` | `bounceRestitution(f)` and `fallDistanceReduction(f)` in the properties; the second method is gone, `bounceOn` is new | the override is never called | Beds are 0.75 and 0.5, slime blocks 1.0 |
| <a id="view-blocking"></a>`isViewBlocking`, `emissiveRendering` | `StatePredicate` (state, level, pos) | view blocking also gets the camera box; emissive only gets the state | compile | change the lambda |
| <a id="redstone-connect"></a>Redstone wire connections | NeoForge's `canConnectRedstone(state, level, pos, direction)` | vanilla's `shouldRedstoneWireConnectTo(state, level, pos, direction)` | **silent** without `@Override` | rename; check visibility (`protected`) |
| <a id="spawn-after-break"></a>`spawnAfterBreak` | 5 parameters | one more: the breaking entity | the override is never called | add it |
| <a id="bonemeal"></a>`BonemealableBlock` | | every method has an extra `BonemealSource` | compile | add it |
| <a id="blocks-motion"></a>`state.blocksMotion()` | method | tag `#minecraft:blocks_motion` and relatives | compile | Custom blocks that should block motion must be in the tag |
| <a id="set-value"></a>`state.setValue(property, value)` | `<T, V extends T>` | `<T>` | nothing in source; old jars still need recompiling for other reasons | – |

<a id="sounds"></a>
## Sounds

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="sound-sets"></a>Block sounds | class `SoundType`, `.sound(SoundType.WOOD)` | data pack registry `block_sound_set`, `.sound(BlockSoundSets.WOOD)`: a `ResourceKey<BlockSoundSet>` | compile | Forward: each own `SoundType` becomes a JSON file and a key. Back: build a `SoundType` (NeoForge: `DeferredSoundType`) from the JSON |
| <a id="sound-type-getter"></a>Reading them | `state.getSoundType(level, pos, entity)` | `state.getSounds(level, pos, entity)`; without a level only the key is available | compile | Vanilla's getters without position still exist, in both |
| <a id="sound-key-missing"></a>A sound set that isn't in the data pack | – | falls back to an empty set | **silent**: the block makes no sound | Check that the JSON is in `data/<ns>/block_sound_set/` |
| <a id="sound-events"></a>`SoundEvents.STONE_BREAK` and similar | one constant per sound | part of a collection such as `SoundEvents.STONE` | compile | Sound IDs (`block.stone.break`) did not change |
| <a id="intentionally-empty"></a>`minecraft:intentionally_empty` | exists | gone, sound fields are optional | data error | leave the field out |

<a id="beds"></a>
## Beds and sleeping

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="bed-class"></a>Base class | `BedBlock` with a block entity and a colour | `AbstractBedBlock` without either; `BedBlock` adds the colour. No `BedBlockEntity`, no `BedRenderer` | compile | Back: extend `BedBlock`, return null from `newBlockEntity` if it is drawn as a model |
| <a id="bed-rule"></a>`BedRule` | `explodes` | `destroy_on_use` (same meaning) and `destroy_on_leave`; the straw bed has its own attribute `gameplay/straw_bed_rule` | **silent** in data: beds stop exploding in custom dimensions | rename the field in `dimension_type` and biome attributes |
| <a id="sleep-height"></a>Height of a sleeper | the same for every bed, in the private `LivingEntity.setPosToBed` | from the block's shape, `getSleepHeight` | sleepers float or sink | Back: a mixin at the end of `setPosToBed` |
| <a id="bed-leave"></a>Reacting to getting up | nothing on the block; `setBedOccupied(..., false)` (NeoForge) is the nearest | `onStopSleeping` → `destroyOnLeave` | – | |
| <a id="bed-stat"></a>Statistic | always `sleep_in_bed` | `getSleptInBedStatType()` | – | Back: take one off the vanilla statistic and award your own |
| <a id="start-sleeping"></a>`LivingEntity.startSleeping` | void | returns whether it worked | compile for overrides | |

- `PlayerSetSpawnEvent` can be cancelled in both versions. That is the way to make a bed that doesn't set the spawn point.

<a id="signs"></a>
## Signs

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="sign-textures"></a>Textures | 64×32 in `textures/entity/signs/<wood>.png` and `signs/hanging/<wood>.png` | 32×32 in `textures/block/<wood>_sign.png` and `<wood>_hanging_sign.png`, other layout | missing texture | Every face must be cut out and moved, some are flipped. It is lossless |
| <a id="sign-models"></a>Models | drawn by a renderer, block model has only particles | block models `<wood>_sign_rot_0` … `_rot_3`, `_hanging_sign[_attached]_rot_n` from templates, blockstates turn them | invisible sign | Write or delete those models |
| <a id="sign-text"></a>Text | `getFrontText()`, `getText(boolean)`, `setText(text, boolean)`, `SignText.setColor` | `getText(SignTextSlot)`, `setText(text, slot)`, `SignText.withColor` | compile | Items can carry `sign_text_front`, `sign_text_back` and `waxed` |

<a id="entities"></a>
## Entities, damage, movement

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="damage-cooldown"></a>Damage cooldown | public field `invulnerableTime` is the cooldown after a hit | `LivingEntity.damageCooldownTime` is the cooldown; `invulnerableTime` is private and means "can't be hurt at all" (`setInvulnerableTime`) | `setInvulnerableTime(0)` compiles but doesn't let a second hit through: **silent** | Use the field with the matching meaning |
| <a id="knockback"></a>Knockback | `knockback(power, x, z)` | plus `DamageSource`, `float damage` (and optionally whether it comes from an effect) | compile; overrides are never called | |
| <a id="block-attached"></a>`BlockAttachedEntity` | hurting it is handled in `hurtServer` | `kill(level, source)`, `lastDamageSource`, `tickAtCheckInterval`, `TAG_BLOCK_POS` | – | Check that own subclasses still break once, and drop once |
| <a id="post-spawn"></a>`EntityType.spawn`, `create` | take a `Consumer<T>` | take a `PostSpawnProcessor<T>` | compile | |
| <a id="swing"></a>Swinging the arm | `swing(hand)`, `swingTime`, `attackAnim`, component `swing_animation` | `swing(hand, SwingAnimation, sendToSelf)`; components `attack_animation`, `interact_animation` | compile; the old component is unknown | |
| <a id="prediction"></a>Dropping and returning items | `drop(stack, thrown)`, `placeItemBackInInventory(stack)` | plus a `Prediction` | compile | say whether the client already did it |
| <a id="swing-source"></a>`InteractionResult.SwingSource` | `CLIENT`, `SERVER` | `PREDICTED`, `SERVER_ONLY` | compile | `SUCCESS`, `SUCCESS_SERVER`, `CONSUME` stay |
| <a id="entity-loop"></a>`EntityType.Builder.setShouldReceiveVelocityUpdates` | NeoForge method | gone | compile | an `updateInterval` of `Integer.MAX_VALUE` means no updates |
| <a id="new-attributes"></a>Attributes | – | new: `air_drag_modifier`, `bounciness`, `friction_modifier`, `name_tag_distance`, `below_name_distance` | unknown attribute going back | leave them out |
| <a id="opt-components"></a>`DataComponentPatch.get/getPatch` | returns an `Optional` | the value or null | compile | |

<a id="worldgen-java"></a>
## Biomes and terrain in code

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="surface-rules"></a>Surface rules | `SurfaceRules`, inside the noise settings (`surface_rule`) | records in `levelgen.material`, registry `worldgen/material_rule`, `noise_settings` names one (`material_rule`) | compile / load error | See [worldgen data](#worldgen-data). Going back: when only a few blocks change, a small feature in the biome is safer, because other mods and packs replace the whole surface rule |
| <a id="overworld-builder"></a>`OverworldBiomeBuilder` | biome tables are private arrays, empty cells are null | same, one more biome (`DAPPLED_FOREST` in the cool, driest variant cell) | – | To add a biome in the vanilla way, fill an empty cell at the end of the constructor. It is also built **before configs are loaded**: at bootstrap for the noise settings and the parameter list presets, so ask whether the config is loaded first |
| <a id="biome-resolver"></a>`BiomeSource.getNoiseBiome` with a sampler | abstract method | `createResolver(sampler)` gives a `NoiseBiomeResolver` | compile | |
| <a id="biome-mobs"></a>Mob spawns | `MobSpawnSettings` in the biome | environment attribute `gameplay/natural_mob_spawns` | **silent** in data | NeoForge biome modifiers still exist in both |
| <a id="level-reader"></a>Own `LevelReader` implementations | `getUncachedNoiseBiome` | `getUncachedBiome` in blocks | compile, then wrong unit | see [biome lookups](#biome-coordinates) |

<a id="features"></a>
## Features and placement in code

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="feature-class"></a>`Feature` | class `Feature<Config>`, constructor takes a codec, `place(FeaturePlaceContext)` | interface; the implementation is a record holding its settings, `codec()` and `place(level, generator, random, origin)` | compile | Forward: turn the configuration class into the feature record. Back: split it again |
| <a id="feature-registry"></a>What gets registered | the `Feature` in `Registries.FEATURE`, a `ConfiguredFeature` in data | the `MapCodec` in `FEATURE_TYPE`, the finished `Feature` in data | wrong registry, crash at registration | |
| <a id="placement-modifier"></a>`PlacementModifier` | `getPositions` returns a stream, `type()` | `modify(context, random, origin, output)`, `codec()`, `modifyXzDomain` | compile | |
| <a id="state-provider"></a>`BlockStateProvider.simple(...)` | | `BlockStateProvider.of(...)` | compile | |
| <a id="trunk-below"></a>Block under a tree trunk | `below_trunk_provider` | the same field, without a default since 26.2 | load error | name it, for example the provider `minecraft:soil_beneath_tree` |

<a id="fluids"></a>
## Fluids

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="fluid-type"></a>`FluidType` | NeoForge registry, `getFluidType()`, `isInFluidType` | gone: `Fluid.Properties` (vanilla) with NeoForge's additions | compile, a redesign | Rewrite by hand. `BaseFlowingFluid` takes `Fluid.Properties` and a block supplier |
| <a id="flowing-fluids"></a>Flowing fluids | `flowing_water` and `flowing_lava`, property `falling` | one fluid with the property `source` | tags and predicates that name them fail to load or don't match | `matching_fluids` with `"state": {"source": "true"}` for sources |
| <a id="matching-fluids"></a>`"fluids": "minecraft:water"` in block predicates | only sources | sources and flowing water | **silent**: things are placed in flowing water | forward: add `"state": {"source": "true"}`. Back: name both fluids unless the state asks for sources |
| <a id="fluid-same"></a>`fluid.isSame(other)` | | `fluidState.is(fluid)` | compile | |

<a id="rendering"></a>
## Rendering

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="buffer-source"></a>`MultiBufferSource`, `Tesselator` | still there next to submit nodes | gone, everything is submitted to a `SubmitNodeCollector` | compile | Move to `submitCustomGeometry` and friends in 26.1.2 first: they exist in both |
| <a id="renderer-registration"></a>Registering renderers | `EntityRenderersEvent.RegisterRenderers` | client registries, see [NeoForge](#client-registries) | compile | |
| <a id="block-sheets"></a>`Sheets.cutoutBlockSheet()`, `translucentBlockSheet()` | | gone | compile | |
| <a id="block-entity-models"></a>Beds and signs | block entity renderers, atlases `beds` and `signs` | block models | invisible or missing texture | |
| <a id="gui-pipelines"></a>`RenderPipelines.GUI_TEXTURED` in `blit` | | `GuiPipeline.TEXTURED` | compile | |
| <a id="textures-java"></a>`AbstractTexture`, `DynamicTexture`, `SimpleTexture` | | `TextureProvider` family | compile, a redesign | |
| <a id="should-render"></a>`EntityRenderer.shouldRender`, `getBoundingBoxForCulling` | | one more `float` | the override is never called | |
| <a id="oit"></a>Translucency | sorted | order-independent; `RenderSetup.builder` splits into variants with and without it | blending looks different | |

<a id="screens"></a>
## Screens and input

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="mouse-args"></a>Drawing methods | `extractRenderState(graphics, mouseX, mouseY, partialTick)`, same for `extractBackground`, `extractContents`, `extractLabels` | only `(graphics)`; `graphics.mouseX()`, `graphics.mouseY()` | the override is never called | In `extractLabels` the mouse position isn't relative to the window corner in either version |
| <a id="widget-visible"></a>`widget.visible` | public field | protected, `setVisible(b)` | compile | |
| <a id="button-builder"></a>`Button.Builder` | plain class | generic, `Button.Builder<?>` | compile when stored in a variable | |
| <a id="hide-gui"></a>`options.hideGui` | | `Hud.isHidden()` | compile | |
| <a id="keyboard-navigation"></a>Slots | | slot widgets and sections that the keyboard can reach | custom slot drawing may be skipped **(unverified)** | |

<a id="commands"></a>
## Commands

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="argument-types"></a>Own argument types | `ArgumentTypeInfo`, `ArgumentTypeInfos` | the argument implements `SerializableArgument` and has a `Type` | compile | |
| <a id="argument-return"></a>`EntityArgument.players()` and most others | return their own class | return `ArgumentType<…>` | only when stored with the old type | |
| <a id="command-ids"></a>Argument IDs | `color`, `resource_key`, `resource_or_tag_key`; Brigadier types with the namespace `brigadier` | `team_color`; own types for `bool`, `integer`, `word` … | only matters to tools that read the command report | |
| <a id="new-commands"></a>Commands | `/item`, `/publish`, `/swing` | `/item` also takes slot sources; new: `/unpublish`, `/posteffect`, `/compute` | functions that use them fail to load going back | |
| <a id="registry-access"></a>`source.registryAccess()` | | `source.holderGetters()` | compile | |

<a id="loot"></a>
## Loot tables, predicates and item modifiers

`tools/port_data.py` does all of these, in both directions where nothing gets lost.

| 26.1.2 | 26.4 |
|---|---|
| `"conditions": [a]` in pools, entries, functions | `"condition": a` |
| `"conditions": [a, b]` | `"condition": {"type": "minecraft:all_of", "terms": [a, b]}` |
| `"functions": [f]` | `"modifier": f` or `"modifier": [f, g]` |
| `{"condition": "minecraft:x"}` | `{"type": "minecraft:x"}` |
| `{"function": "minecraft:x"}` | `{"type": "minecraft:x"}` |
| `minecraft:block_state_property`, `block`, `properties` | `minecraft:match_block`, `blocks`, `state` |
| `minecraft:value_check`: `range` | `minecraft:int_value_check` or `minecraft:float_value_check`: `test` |
| `minecraft:reference` (condition, function) | the ID itself, as a string |
| a list as predicate file | `all_of` |
| `damage_source_properties`: tag `"id": "minecraft:is_fire"` | `"id": "#minecraft:is_fire"`, a plain ID is a damage type |
| `exploration_map`: `"destination": "minecraft:x"` (a tag) | `"#minecraft:x"`, and it is required: `#minecraft:on_treasure_maps` was the default |
| `limit_count`: `"limit": 5` | `"limit": {"min": 5, "max": 5}` |
| number provider `score`: `scale` | gone, use `mul` |
| `set_loot_table`: `name`, `type` | `loot_table_id` |
| entry type `minecraft:tag`: `"name": "minecraft:x"` | `"items": "#minecraft:x"`, with the `#` |
| `sum` / `summands` | `add` / `inputs` |
| `"rolls": 1.0`, `"count": 2.0` | whole numbers: `1`, `2` |

- Number providers are split. Where 26.4 wants a whole number (`rolls`, `count`, `max_uses`, `xp`, `binomial.n`) it uses `context_int_provider`; elsewhere `context_float_provider`. `1.5` rolls can't be written any more.
- `set_count.add` and `bonus_rolls` may be left out in both.
- The game's own tables use named predicates: `"condition": "minecraft:tool/can_silk_touch"`, `"minecraft:tool/can_shear"`. Going back these must be written out as `match_tool`.
- 26.4 reports missing context (for example `match_tool` where there is no tool) as an error when the file loads; most other problems no longer stop a file from loading **(from the changelog)**.
- `apply_bonus`, `table_bonus`, `survives_explosion`, `explosion_decay` only changed their `type` key.

<a id="advancements"></a>
## Entity predicates and advancements

| 26.1.2 | 26.4 |
|---|---|
| `"type": "minecraft:pig"` | `"minecraft:entity_type": "minecraft:pig"` |
| `"location"`, `"flags"`, `"equipment"`, `"effects"`, `"vehicle"` … | same with `minecraft:` in front (short names are still read) |
| `"type_specific": {"type": "minecraft:player", …}` | `"minecraft:type_specific/player": {…}` |
| `type_specific` of type `slime` | `minecraft:type_specific/cube_mob` |
| `"components"`, `"predicates"` in an entity predicate | `"minecraft:components"`, `"minecraft:predicates"` |
| criterion field `"entity": [conditions]`, `"player": [conditions]` | one condition: `"entity": {"type": "minecraft:entity_properties", …}` |
| `recipe_unlocked`: `recipe` | `recipes` |
| `recipe_crafted`: `recipe_id` | `recipes` |
| `enter_block`, `slide_down_block`, `bee_nest_destroyed`: `block` | `blocks` |
| `player_generates_container_loot`: `loot_table` | `loot_tables` |

- An entity predicate where `minecraft:type` was used inside a condition (`"type": "minecraft:entity_properties"`) is a different `type`: only rename it **inside** the predicate object.
- 26.4 refuses unknown keys in entity predicates, 26.1.2 ignores them.
- An advancement without a parent needs a background, and one with a parent mustn't have one **(from the changelog)**.

<a id="recipes"></a>
## Recipes, fuel, compost, brewing

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| Cooking time | | | **silent** | see [above](#cooking-time) |
| <a id="cookingtime-required"></a>`cookingtime` missing | 200, or 100 for the fast ones | an error | the recipe is gone | write 200 |
| <a id="brewing"></a>Brewing | code: `PotionBrewing`, NeoForge's `RegisterBrewingRecipesEvent` | recipes of the type `minecraft:brewing` | compile | one JSON file for each recipe and container |
| <a id="recipe-ids"></a>Ingredients, results | | same format | – | Recipes for new vanilla items must be left out going back |
| <a id="furnace-data"></a>Saved furnaces | | adds `speed_multiplier` | – | worlds can't be taken back anyway |

<a id="worldgen-data"></a>
## Worldgen data

| 26.1.2 | 26.4 |
|---|---|
| `worldgen/configured_feature/x.json`: `{"type": t, "config": {…}}` | `worldgen/feature/x.json`: `{"type": t, …}` |
| `worldgen/configured_carver` | `worldgen/carver`, flattened, and restructured |
| <a id="carvers"></a>carver fields `yScale`, `lava_level`, `replaceable`, `debug_settings` | `room_vertical_radius_multiplier`, the others are gone; new: `count`, `thickness`, `weird_thickness_bias`. No type `nether_cave`. Copy from the game's `cave.json` |
| tags in `tags/worldgen/configured_feature` | `tags/worldgen/feature` |
| `{"Name": "minecraft:oak_log", "Properties": {"axis": "y"}}` | `{"id": "minecraft:oak_log", "properties": {"axis": "y"}}`, or just `"minecraft:oak_log"` |
| `{"type": "minecraft:simple_state_provider", "state": s}` | the state itself |
| `weighted_state_provider`, `rotated_block_provider`, `noise_provider` … | without `_provider` / `_state_provider` |
| placement `random_offset`: `xz_spread`, `y_spread` | `offset`: `x`, `y`, `z` |
| `random_patch`-like spread through `random_offset` with a trapezoid | written out as `offset` with `trapezoid` values |
| noise: `firstOctave`, `amplitudes` | `base_octave`, `octave_count`, `amplitude_modifiers`, `base_amplitude` |
| biome: `spawners`, `spawn_costs`, `creature_spawn_probability` | attributes `gameplay/natural_mob_spawns`, `gameplay/creature_world_gen_spawn_probability` |
| spawner `minCount`, `maxCount` (biomes, structures, NeoForge's `add_spawns`) | `count`: a number or an int provider |
| noise settings: `surface_rule`, `default_block`, `aquifers_enabled`, `ore_veins_enabled` | `material_rule`, –, `aquifers` (an object), – |
| density functions: `argument`, `argument1`, `argument2` | `input`, `left`, `right` |
| `y_clamped_gradient`, `shifted_noise`, `interpolated`, `cache_once`, `weird_scaled_sampler` | `gradient`, `noise`, `upscale`, `cache`, `interval_select` |
| `pointed_dripstone`, `dripstone_cluster`, `large_dripstone` | `speleothem`, `speleothem_cluster`, `large_speleothem`, with new fields for the blocks |

- <a id="block-states"></a>The keys are case-sensitive and unknown ones are ignored: `Properties` in 26.4 gives the **default state**, silently.
- <a id="spawners-attribute"></a>In 26.4 `spawners` in a biome is ignored: the biome has no mobs. NeoForge's biome modifiers are the way that works in both.
- <a id="noise-math"></a>Noise settings aren't one to one: 26.4 scales the amplitudes differently. Compare the terrain, or don't convert own noises by script.
- <a id="placed-domain"></a>26.4 checks that placed features stay within the 3×3 chunks around the origin **(from the changelog)**.
- <a id="retired-features"></a>Gone feature types: `coral_mushroom`, `kelp`, `seagrass`, `sea_pickle`, `nether_forest_vegetation`, `twisting_vines`, `weeping_vines`, `desert_well`, `basalt_columns`, `basalt_pillar`, `glowstone_blob`. The game builds the same things from general types.
- <a id="changed-features"></a>Same name, other fields: `lake` (needs three predicates for what it may replace), `coral_tree` and `coral_claw` (need the feature they are built from), `root_system` (two required fields more), `sculk_patch` (no catalyst). A file without them fails to load.
- <a id="structure-tags"></a>Structure tags for explorer maps were renamed (`on_woodland_explorer_maps` → `on_woodland_mansion_maps` …).

<a id="other-data"></a>
## Other data

| Trap | 26.1.2 | 26.4 | If you miss it |
|---|---|---|---|
| <a id="trades"></a>Villager trades | `given_item_modifiers` (list), numbers may be fractions | `given_item_modifier`, whole numbers | **silent**: the traded item isn't enchanted |
| <a id="tags"></a>Block and item tags | `concrete_powder`, `convertable_to_mud`, `overworld_carver_replaceables`, `nether_carver_replaceables`, item `brewing_fuel` | `concrete_powders`, `convertible_to_mud`, `uncarvable` (the opposite list), –, – | **silent**: the old tag is just an unused tag |
| <a id="entity-tags"></a>Entity tags | `freeze_immune_entity_types`, `ignores_poison_and_regen` | `immune_to_freezing`, `immune_to_poison` + `immune_to_regeneration` | **silent** |
| <a id="trim"></a>Trim materials | `asset_name`, `override_armor_assets` | `palette_id`; the overrides are `trim_overrides` in `assets/<ns>/equipment/*.json` | load error; darker trims missing |
| <a id="palettes"></a>Trim palettes | `textures/trims/color_palettes/` | `textures/palettes/trim/` | missing texture |
| <a id="jukebox"></a>Jukebox songs | same format in both | | – |
| <a id="timelines"></a>Timelines | clock marker values are numbers | some are strings | load error **(seen in the game's files only)** |
| <a id="pack-format"></a>`pack.mcmeta` | data 101.1, resources 84.0 | data 129.0, resources 104.0 | the pack counts as outdated |
| <a id="new-registries"></a>Folders that are new | – | `block_sound_set`, `block_transformer`, `context_int_provider`, `context_float_provider`, `decorated_pot_pattern`, `dispense_behavior`, `sulfur_cube_archetype`, `worldgen/block_state_provider`, `worldgen/material_rule`, `worldgen/material_condition` | ignored going back |

<a id="assets"></a>
## Models, textures, shaders

| Trap | 26.1.2 | 26.4 | If you miss it |
|---|---|---|---|
| <a id="shade"></a>Model elements | `"shade": false` | `"shade_direction_override": "up"` | **silent**: `shade` is ignored |
| <a id="cube-top"></a>Parent `block/cube_top` | exists | gone, `block/cube_bottom_top` with both textures | missing model |
| <a id="pillar-textures"></a>`block/quartz_pillar`, `block/purpur_pillar` textures | | `…_side` | missing texture |
| <a id="bed-models"></a>Bed items | special model `minecraft:bed` | plain models `<colour>_bed_head` and `_foot` | the item is invisible |
| <a id="atlases"></a>Atlases `beds`, `signs`, `armor_trims` | exist | gone | the sprites aren't found |
| <a id="shader-include"></a>Shaders | `#moj_import <…>` | `#include <…>`; text shaders merged into `text`, `screenquad` → `screentriangle` | the shader doesn't compile |

<a id="neoforge"></a>
## NeoForge: 26.1.2 against 26.4

| Trap | 26.1.2 | 26.4 | If you miss it | Forward / back |
|---|---|---|---|---|
| <a id="item-handlers"></a>`IItemHandler`, `IFluidHandler`, `IEnergyStorage` and their helpers | deprecated for removal | gone: `ResourceHandler<ItemResource>`, `ResourceHandler<FluidResource>`, `EnergyHandler` with transactions | compile, a redesign | The new API exists in 26.1.2 as well. Move there first, then change versions |
| <a id="client-registries"></a>Client registration events | `RegisterMenuScreensEvent`, `RegisterParticleProvidersEvent`, `EntityRenderersEvent.RegisterRenderers`, `RegisterItemModelsEvent`, `RegisterSpecialModelRendererEvent` … | client registries: `DependentDeferredRegister.createMenuScreens`, `createEntityRenderers`, `createBlockEntityRenderers`, `createParticleProviders`; others with `DeferredRegister` for a key in `ClientRegistries` or `NeoForgeClientRegistries.Keys` | compile | Create the registers in a client-only class, or a dedicated server crashes |
| <a id="open-menu"></a>Opening menus with data | `player.openMenu(provider, buf -> …)`, `IContainerFactory` | `MenuProvider.writeClientSideData(player, menu, buffer)`, `ExtendedMenuSupplier` | compile | `writeClientSideData(menu, buffer)` works in both |
| <a id="datapack-registries"></a>`DataPackRegistryEvent.NewRegistry` | `dataPackRegistry(key, codec, networkCodec)` | `NewDatapackRegistryEvent.worldRegistry(...)`, or `reloadableRegistry(...)` | compile | |
| <a id="deferred-holder"></a>`DeferredHolder` | implements `Holder` | extends `Holder.Reference` | `getKey()` is gone | [names](#names) |
| <a id="datamap-changes"></a>Data maps | `compostables`, `furnace_fuels`, `strippables` | gone; new: `villager_compostables`, `transformables`, `block_transform_appenders`, `flammable`, `fluid_temperatures` | **silent**, the files are ignored | [properties](#properties) |
| <a id="set-spawn-event"></a>`PlayerSetSpawnEvent.getEntity()` | `Player` | `ServerPlayer` | – | |
| <a id="fluid-extensions"></a>`IClientFluidTypeExtensions` | by `FluidType` | `IClientFluidExtensions`, by `Fluid` | compile | |

<a id="neoforge-both"></a>
## NeoForge traps in both versions

- <a id="duplicate-ids"></a>**Two mods with the same ID crash the game** ("Adding duplicate key"). A backport must not register under `minecraft:` and should expect other backports; use an own namespace.
- <a id="late-register"></a>**"Cannot register new entries to DeferredRegister after RegisterEvent has been fired"**: a `DeferredRegister.register` call inside a supplier (block properties, a lazily loaded class) runs too late. Load every class with registers in the mod constructor.
- <a id="ambiguous-stack"></a>**`new ItemStack(deferredItem)` doesn't compile**: `DeferredItem` is both an `ItemLike` and a `Holder<Item>`. Use `deferredItem.toStack()` or a cast.
- <a id="tabs-cached"></a>**Creative tabs are cached.** They are rebuilt when the features, the permission or the registries change, not on `/reload`. Config switches that hide items need a rejoin.
- <a id="tab-insert"></a>`BuildCreativeModeTabContentsEvent.insertAfter` throws when the anchor item isn't in the tab, or the new one already is. Another mod may have removed it: check `getParentEntries()` and `getSearchEntries()`, and use `accept` otherwise.
- <a id="config-early"></a>Code that also runs at bootstrap (biome tables, registries, mixins into vanilla constructors) runs before configs load. Reading a config value there throws.
- <a id="conditions-everywhere"></a>`neoforge:conditions` works in global loot modifiers, recipes, advancements, loot tables and data maps. It doesn't work in tags; use `"required": false` there.
- <a id="modifier-list"></a>Every file in `data/<ns>/loot_modifiers/` is loaded as a global loot modifier. The list `global_loot_modifiers.json` of older versions isn't read any more, in either version, and in that folder it would count as a broken modifier.
- <a id="post-effect-missing"></a>Setting a post effect that doesn't exist makes the game turn off all resource packs. Check that the ID exists first.

<a id="gameplay"></a>
## Gameplay changes to vanilla content

From the changelogs; those with a code or data change behind them are marked ✔. Useful when a mod relies on the old behaviour, or a backport wants the new one.

- ✔ Beds bounce more, slime blocks bounce through the same property.
- ✔ Furnaces work through a recipe at a speed given by the fuel and the block.
- ✔ Biomes are stored per block, so `/fillbiome` is exact.
- ✔ Suspicious stew and mushroom stew take any two mushrooms (26.3).
- ✔ `knockback_resistance` can be negative, down to −2 (26.2).
- ✔ Strays spawn in more cold biomes (26.4).
- Mushrooms can be placed on any solid top whatever the light; snow can be placed on packed ice (26.4).
- Snowballs knock players back; zombies, husks and drowned are immune to freezing (26.4).
- Hoglins count as hostile and don't spawn on peaceful (26.2).
- Endermen and shulkers don't teleport onto bedrock; an ender pearl resets momentum (26.3).
- A raised shield wins over tilling and path making (26.3).

<a id="not-available"></a>
## Not available: write around it

**In 26.4** (forward): `MultiBufferSource`, `Tesselator`, `DynamicTexture`; `FluidType`; `IItemHandler`, `IFluidHandler`, `IEnergyStorage`; `FuelValues`, `PotionBrewing`; `AxeItem`, `HoeItem`, `ShovelItem`; `SoundType`;
`Block.codec()`; `FeatureConfiguration`, `ConfiguredFeature`; `SurfaceRules`; `ArgumentTypeInfo`; `Mth.clamp`.

**In 26.1.2** (back), and what worked instead:

| 26.4 | In 26.1.2 |
|---|---|
| `block_sound_set` | a `SoundType` in code |
| `cooking_fuel`, `compostable` components | NeoForge data maps `furnace_fuels`, `compostables` |
| `AbstractBedBlock`, `destroy_on_leave` | subclass of `BedBlock`, `setBedOccupied` |
| material rules for one biome | a small feature in that biome, or a complete surface rule |
| `block_transformer` | data map `strippables`, the tool modification event |
| `dispense_behavior` | `DispenserBlock.registerBehavior` |
| brewing recipes | `RegisterBrewingRecipesEvent` |
| sign and bed block models | the entity textures and renderers |
| `swing(hand, animation, …)` | the `swing_animation` component |
| named predicates (`tool/can_shear`) | the condition written out |
| `worldgen/block_state_provider` files | the provider written out |
