package dev.kragnoth.toomanybackports.mixin.fixes;

import dev.kragnoth.toomanybackports.Feature;
import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Two features with the same contents but different names were taken for one, which made biomes that use both seem to contradict each other. */
@Mixin(FeatureSorter.class)
abstract class FeatureSorterMixin {
    @Unique
    private static final Hash.Strategy<PlacedFeature> toomanybackports$SAME_OBJECT = new Hash.Strategy<>() {
        @Override
        public int hashCode(PlacedFeature feature) {
            return System.identityHashCode(feature);
        }

        @Override
        public boolean equals(PlacedFeature first, PlacedFeature second) {
            return first == second;
        }
    };

    @ModifyVariable(method = "buildFeaturesPerStep", at = @At("STORE"))
    private static Object2IntMap<PlacedFeature> toomanybackports$tellTwinsApart(Object2IntMap<PlacedFeature> indexes) {
        return Feature.FEATURE_ORDER.isEnabled() ? new Object2IntOpenCustomHashMap<>(toomanybackports$SAME_OBJECT) : indexes;
    }
}
