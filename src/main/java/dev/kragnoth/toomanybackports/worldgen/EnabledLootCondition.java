package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/** For one entry of a loot table: only while the config has the feature that owns the id on. */
public record EnabledLootCondition(Identifier id) implements LootItemCondition {
    public static final MapCodec<EnabledLootCondition> CODEC =
        Identifier.CODEC.fieldOf("id").xmap(EnabledLootCondition::new, EnabledLootCondition::id);

    @Override
    public MapCodec<EnabledLootCondition> codec() {
        return CODEC;
    }

    @Override
    public boolean test(LootContext context) {
        return Feature.of(id).isEnabled();
    }
}
