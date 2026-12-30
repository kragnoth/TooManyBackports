"""Which chapter of pitfalls.md explains a class or member that changed."""
import re

# regex on "package/Class.member", first hit wins
TOPICS = [
    (r"\.codec\(\)|\.codec\(|\.(simple|properties)Codec|\.CODEC:Lcom/mojang/serialization/MapCodec", "codec"),
    (r"(ProblemReporter)", "problem-reporter"), (r"Mth\.clamp", "math-clamp"),
    (r"getNoiseBiome|getUncachedNoiseBiome", "biome-coordinates"),
    (r"SoundType|SoundSet|SoundEvents|getSound", "sounds"),
    (r"PushReaction|setInvulnerable|hurtMarked|EntityType\.[A-Z_]+:|BlockEntityType\.[A-Z_]+:|PoseStack\.mulPose|DyeColor|ChatFormatting", "names"),
    (r"(level/block/Blocks|item/Items)\.", "color-collection"),
    (r"KEY_|InputConstants", "key-codes"), (r"BedBlock|BedRule|[sS]leeping|BedItem|setPosToBed", "beds"),
    (r"Sign(Block|Item|Text|Renderer)|/SignText", "signs"), (r"knockback", "knockback"), (r"invulnerableTime|damageCooldown", "damage-cooldown"),
    (r"BlockAttachedEntity", "block-attached"), (r"\.swing|SwingAnimation|attackAnim|swingTime", "swing"),
    (r"PotionBrewing|BrewingRecipe", "brewing"), (r"FuelValues|getBurnTime|FurnaceFuel", "fuel"), (r"(Axe|Hoe|Shovel)Item", "tool-items"),
    (r"FluidType|FluidTypes|/material/|/fluids/", "fluids"), (r"IItemHandler|IFluidHandler|IEnergyStorage|/items/|/energy/|/transfer/", "item-handlers"),
    (r"SurfaceRules|SurfaceSystem|/levelgen/material/", "surface-rules"), (r"BiomeSource|Climate", "biome-resolver"), (r"MobSpawnSettings", "biome-mobs"),
    (r"levelgen/(feature|placement|carver)|data/worldgen", "features"), (r"BlockSetType|WoodType", "collections-block-set"),
    (r"ArgumentTypeInfo", "argument-types"), (r"commands/|SuggestionProvider|command/", "commands"),
    (r"storage/loot|/loot/|LootTable", "loot"), (r"advancements/", "advancements"), (r"EntityRenderersEvent|Register\w+Event|client/registr", "client-registries"),
    (r"openMenu|IContainerFactory|MenuProvider", "open-menu"), (r"DataPackRegistryEvent", "datapack-registries"), (r"DataMaps", "datamap-changes"),
    (r"Deferred(Holder|Item|Block)|core/Holder", "deferred-holder"), (r"MultiBufferSource|Tesselator|BufferUploader", "buffer-source"),
    (r"client/gui/|/inventory/\w*Screen|client/Options|KeyMapping", "screens"), (r"/Slot\b|ResourceHandlerSlot", "slots"),
    (r"client/|blaze3d|renderpearl", "rendering"), (r"BonemealableBlock|BoneMeal", "bonemeal"), (r"spawnAfterBreak", "spawn-after-break"),
    (r"getFlammability|getFireSpreadSpeed", "flammable"), (r"I(Block|BlockState|Item|ItemStack)Extension\.", "block-hooks"),
    (r"canConnectRedstone", "redstone-connect"), (r"updateEntityMovementAfterFallOn", "bounce"), (r"blocksMotion", "blocks-motion"), (r"setValue", "set-value"),
    (r"BoatItem", "boat-items"), (r"spawnEgg", "spawn-eggs"), (r"Prediction|placeItemBackInInventory|Player\.drop", "prediction"),
    (r"levelgen/", "worldgen-java"), (r"world/entity/", "entities"), (r"world/level/block/|world/item/", "properties"),
]


def anchor(owner, member=""):
    text = f"{owner}.{member}"
    return next((a for rx, a in TOPICS if re.search(rx, text)), "")


def link(owner, member=""):
    a = anchor(owner, member)
    return f"[{a}](pitfalls.md#{a})" if a else ""
