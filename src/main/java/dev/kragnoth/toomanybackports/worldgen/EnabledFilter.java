package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.MapCodec;
import dev.kragnoth.toomanybackports.DappledForest;
import dev.kragnoth.toomanybackports.Feature;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/** Generates something only while the config has the feature that owns a block on. */
public class EnabledFilter extends PlacementFilter {
    public static final MapCodec<EnabledFilter> CODEC = Identifier.CODEC.fieldOf("id").xmap(EnabledFilter::new, filter -> filter.id);

    private final Identifier id;

    private EnabledFilter(Identifier id) {
        this.id = id;
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos origin) {
        return Feature.of(id).isEnabled();
    }

    @Override
    public PlacementModifierType<?> type() {
        return DappledForest.ENABLED_FILTER.get();
    }
}
