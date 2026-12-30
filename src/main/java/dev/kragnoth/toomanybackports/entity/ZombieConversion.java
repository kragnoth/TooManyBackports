package dev.kragnoth.toomanybackports.entity;

import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.IceContent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.LevelEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jspecify.annotations.Nullable;

/** Powder snow turns husks and drowned into zombies and zombies into Frostbites. Water turns a Frostbite back. Leaving in time stops it. */
public final class ZombieConversion {
    public static final int TICKS_IN_SNOW = 140;
    public static final int TICKS_IN_WATER = 600;
    /** Shakes this long before it changes. */
    public static final int TICKS_SHAKING = 300;

    private ZombieConversion() {
    }

    public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Zombie zombie) || !(zombie.level() instanceof ServerLevel level) || !zombie.isAlive() || zombie.isNoAi()) {
            return;
        }
        EntityType<? extends Zombie> result = result(zombie.getType());
        if (result == null) {
            return;
        }
        boolean frostbite = zombie.getType() == IceContent.FROSTBITE.get();
        boolean affected = frostbite ? zombie.getFluidInteraction().isEyeInFluidMatching(zombie, (state, type, height) -> type.getIsWaterLike())
            : zombie.isInPowderSnow && !isDressedWarmly(zombie);
        if (!affected) {
            if (zombie.hasData(IceContent.CONVERSION_TIME)) {
                zombie.removeData(IceContent.CONVERSION_TIME);
                zombie.setData(IceContent.IS_CONVERTING, false);
            }
            return;
        }
        int shakesAt = frostbite ? TICKS_IN_WATER : TICKS_IN_SNOW;
        int time = zombie.getData(IceContent.CONVERSION_TIME) + 1;
        zombie.setData(IceContent.CONVERSION_TIME, time);
        if (time >= shakesAt != zombie.getData(IceContent.IS_CONVERTING)) {
            zombie.setData(IceContent.IS_CONVERTING, time >= shakesAt);
        }
        if (time > shakesAt + TICKS_SHAKING && EventHooks.canLivingConvert(zombie, result,
            ticksLeft -> zombie.setData(IceContent.CONVERSION_TIME, shakesAt + TICKS_SHAKING - ticksLeft))) {
            zombie.convertToZombieType(level, result);
            if (!zombie.isSilent()) {
                playSound(level, zombie);
            }
        }
    }

    private static @Nullable EntityType<? extends Zombie> result(EntityType<?> type) {
        if (type == IceContent.FROSTBITE.get()) {
            return EntityType.ZOMBIE;
        }
        if (!Feature.FROSTBITE.isEnabled()) {
            return null;
        }
        return type == EntityType.ZOMBIE ? IceContent.FROSTBITE.get() : type == EntityType.HUSK || type == EntityType.DROWNED ? EntityType.ZOMBIE : null;
    }

    private static void playSound(ServerLevel level, Zombie before) {
        if (before.getType() == EntityType.HUSK) {
            level.levelEvent(null, LevelEvent.SOUND_HUSK_TO_ZOMBIE, before.blockPosition(), 0);
            return;
        }
        SoundEvent sound = (before.getType() == EntityType.ZOMBIE ? IceContent.ZOMBIE_CONVERTED_TO_FROSTBITE
            : before.getType() == EntityType.DROWNED ? IceContent.DROWNED_CONVERTED_TO_ZOMBIE : IceContent.FROSTBITE_CONVERTED_TO_ZOMBIE).get();
        level.playSound(null, before.blockPosition(), sound, SoundSource.HOSTILE, 2.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
    }

    public static boolean isDressedWarmly(LivingEntity entity) {
        for (EquipmentSlot slot : EquipmentSlotGroup.ARMOR) {
            if (entity.getItemBySlot(slot).is(ItemTags.FREEZE_IMMUNE_WEARABLES)) {
                return true;
            }
        }
        return false;
    }
}
