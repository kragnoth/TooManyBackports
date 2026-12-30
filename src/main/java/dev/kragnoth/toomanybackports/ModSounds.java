package dev.kragnoth.toomanybackports;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.neoforge.common.util.DeferredSoundType;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, TooManyBackports.MOD_ID);

    public static final SoundType SULFUR = blockSounds("sulfur");
    public static final SoundType CINNABAR = blockSounds("cinnabar");
    public static final SoundType PACKED_ICE = blockSounds("packed_ice");
    public static final SoundType CHISELED_SOULSHALE = blockSounds("chiseled_soulshale");

    private ModSounds() {
    }

    private static SoundType blockSounds(String block) {
        return new DeferredSoundType(1.0F, 1.0F, sound(block, "break"), sound(block, "step"), sound(block, "place"), sound(block, "hit"),
            sound(block, "fall"));
    }

    private static Supplier<SoundEvent> sound(String block, String action) {
        String name = "block." + block + "." + action;
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, name)));
    }
}
