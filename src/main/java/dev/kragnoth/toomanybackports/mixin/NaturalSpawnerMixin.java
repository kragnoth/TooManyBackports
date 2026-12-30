package dev.kragnoth.toomanybackports.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.kragnoth.toomanybackports.VanillaTweaks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** See ServerChunkCacheMixin. */
@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
    @ModifyReturnValue(method = "isValidSpawnPostitionForType", at = @At("RETURN"))
    private static boolean toomanybackports$onlyHoglins(boolean valid, @Local(argsOnly = true) ServerLevel level,
        @Local(argsOnly = true) MobSpawnSettings.SpawnerData spawn) {
        return valid && (spawn.type() == EntityType.HOGLIN || spawn.type().getCategory() != MobCategory.MONSTER || !VanillaTweaks.onlyHoglinsSpawn(level));
    }
}
