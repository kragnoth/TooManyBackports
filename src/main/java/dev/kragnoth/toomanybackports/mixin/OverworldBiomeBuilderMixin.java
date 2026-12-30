package dev.kragnoth.toomanybackports.mixin;

import com.mojang.datafixers.util.Pair;
import dev.kragnoth.toomanybackports.Config;
import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.Feature;
import dev.kragnoth.toomanybackports.worldgen.IceCaves;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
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

    @Shadow
    @Final
    private Climate.Parameter FULL_RANGE;

    @Shadow
    @Final
    private Climate.Parameter deepOceanContinentalness;

    @Shadow
    @Final
    private Climate.Parameter oceanContinentalness;

    @Shadow
    private void addUndergroundBiome(Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> biomes, Climate.Parameter temperature,
        Climate.Parameter humidity, Climate.Parameter continentalness, Climate.Parameter erosion, Climate.Parameter weirdness, float offset,
        ResourceKey<Biome> biome) {
    }

    /** Below the coldest oceans. None of the vanilla cave biomes reaches there, so their ranges stay as they are. */
    @Inject(method = "addUndergroundBiomes", at = @At("TAIL"))
    private void toomanybackports$addIceCaves(Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> biomes, CallbackInfo info) {
        if (Config.isLoaded() && Feature.ICE_CAVES.isEnabled()) {
            addUndergroundBiome(biomes, Climate.Parameter.span(-1.0F, -0.8F), Climate.Parameter.span(-1.0F, 0.7F),
                Climate.Parameter.span(deepOceanContinentalness, oceanContinentalness), FULL_RANGE, Climate.Parameter.span(0.5F, 1.1F), 0.0F, IceCaves.BIOME);
        }
    }
}
