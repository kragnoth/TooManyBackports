package dev.kragnoth.toomanybackports;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Lets data files load only while the feature that owns a block or item is on. */
public record EnabledCondition(Identifier id) implements ICondition {
    static final MapCodec<EnabledCondition> CODEC = Identifier.CODEC.fieldOf("id").xmap(EnabledCondition::new, EnabledCondition::id);
    static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS =
        DeferredRegister.create(NeoForgeRegistries.CONDITION_SERIALIZERS, TooManyBackports.MOD_ID);

    static {
        CONDITIONS.register("enabled", () -> CODEC);
    }

    @Override
    public boolean test(IContext context) {
        return Feature.of(id).isEnabled();
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
