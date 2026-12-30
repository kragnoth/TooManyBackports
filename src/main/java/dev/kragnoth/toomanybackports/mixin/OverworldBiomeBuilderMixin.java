package dev.kragnoth.toomanybackports.mixin;

import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.OverworldBiomeBuilder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts our biomes in the overworld where 26.4 has them. TerraBlender builds its vanilla region from this class too. */
@Mixin(OverworldBiomeBuilder.class)
abstract class OverworldBiomeBuilderMixin {
    @Shadow
    @Final
    private ResourceKey<Biome>[][] MIDDLE_BIOMES_VARIANT;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void toomanybackports$addBiomes(CallbackInfo info) {
        // The game also builds this before configs load, for lookups that only know vanilla biomes.
        int cool = 1;
        int driest = 0;
        if (Config.isLoaded() && Feature.DAPPLED_FOREST.isEnabled() && MIDDLE_BIOMES_VARIANT[cool][driest] == null) {
            MIDDLE_BIOMES_VARIANT[cool][driest] = DappledForest.BIOME;
        }
    }
}
