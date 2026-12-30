package dev.kragnoth.toomanybackports.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kragnoth.toomanybackports.SulfurContent;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.Registry;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.valueproviders.FloatProvider;
import net.minecraft.util.valueproviders.FloatProviders;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.ConditionalEffect;
import net.minecraft.world.item.enchantment.effects.EnchantmentLocationBasedEffect;

/** What a group of blocks does to the Sulfur Cube that absorbed one. Data packs can add more, in the format of 26.4. */
public record SulfurCubeArchetype(HolderSet<Item> items, List<Modifier> modifiers, boolean buoyant, Optional<Explosion> explosion,
    Optional<ContactDamage> contactDamage, Knockback knockback, Sounds sounds, List<ConditionalEffect<EnchantmentLocationBasedEffect>> locationEffects) {
    public static final ResourceKey<Registry<SulfurCubeArchetype>> REGISTRY = ResourceKey.createRegistryKey(SulfurContent.id("sulfur_cube_archetype"));

    public static final Codec<SulfurCubeArchetype> CODEC = RecordCodecBuilder.create(i -> i.group(
        RegistryCodecs.homogeneousList(Registries.ITEM).fieldOf("items").forGetter(SulfurCubeArchetype::items),
        Modifier.CODEC.listOf().fieldOf("attribute_modifiers").forGetter(SulfurCubeArchetype::modifiers),
        Codec.BOOL.optionalFieldOf("buoyant", false).forGetter(SulfurCubeArchetype::buoyant),
        Explosion.CODEC.optionalFieldOf("explosion").forGetter(SulfurCubeArchetype::explosion),
        ContactDamage.CODEC.optionalFieldOf("contact_damage").forGetter(SulfurCubeArchetype::contactDamage),
        Knockback.CODEC.fieldOf("knockback_modifiers").forGetter(SulfurCubeArchetype::knockback),
        Sounds.CODEC.fieldOf("sound_settings").forGetter(SulfurCubeArchetype::sounds),
        ConditionalEffect.codec(EnchantmentLocationBasedEffect.CODEC).listOf().optionalFieldOf("location_based_effects", List.of())
            .forGetter(SulfurCubeArchetype::locationEffects)).apply(i, SulfurCubeArchetype::new));

    public record Modifier(Holder<Attribute> attribute, AttributeModifier modifier) {
        static final Codec<Modifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Attribute.CODEC.fieldOf("attribute").forGetter(Modifier::attribute),
            AttributeModifier.MAP_CODEC.forGetter(Modifier::modifier)).apply(i, Modifier::new));
    }

    public record Explosion(int power, boolean causesFire, int fuse) {
        static final Codec<Explosion> CODEC = RecordCodecBuilder.create(i -> i.group(
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("power").forGetter(Explosion::power),
            Codec.BOOL.fieldOf("causes_fire").forGetter(Explosion::causesFire),
            ExtraCodecs.POSITIVE_INT.fieldOf("fuse").forGetter(Explosion::fuse)).apply(i, Explosion::new));
    }

    public record ContactDamage(Holder<DamageType> type, FloatProvider amount, boolean attributeToSource) {
        static final Codec<ContactDamage> CODEC = RecordCodecBuilder.create(i -> i.group(
            DamageType.CODEC.fieldOf("damage_type").forGetter(ContactDamage::type),
            FloatProviders.codec(0.0F, Float.MAX_VALUE).fieldOf("amount").forGetter(ContactDamage::amount),
            Codec.BOOL.fieldOf("attribute_to_source").forGetter(ContactDamage::attributeToSource)).apply(i, ContactDamage::new));
    }

    public record Knockback(float horizontal, float vertical) {
        static final Knockback DEFAULT = new Knockback(0.33F, 0.06F);
        static final Codec<Knockback> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.fieldOf("horizontal_power").forGetter(Knockback::horizontal),
            Codec.FLOAT.fieldOf("vertical_power").forGetter(Knockback::vertical)).apply(i, Knockback::new));
    }

    /** The push sound needs a push stronger than the threshold, and then stays away for the cooldown, in seconds. */
    public record Sounds(Optional<Holder<SoundEvent>> hit, Optional<Holder<SoundEvent>> push, float pushThreshold, float pushCooldown) {
        static final Codec<Sounds> CODEC = RecordCodecBuilder.create(i -> i.group(
            SoundEvent.CODEC.optionalFieldOf("hit_sound").forGetter(Sounds::hit),
            SoundEvent.CODEC.optionalFieldOf("push_sound").forGetter(Sounds::push),
            Codec.FLOAT.fieldOf("push_sound_impulse_threshold").forGetter(Sounds::pushThreshold),
            Codec.FLOAT.fieldOf("push_sound_cooldown").forGetter(Sounds::pushCooldown)).apply(i, Sounds::new));
    }
}
