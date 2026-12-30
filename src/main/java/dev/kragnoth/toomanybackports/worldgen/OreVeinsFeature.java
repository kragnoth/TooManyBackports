package dev.kragnoth.toomanybackports.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;

/** Several ores at the same place, each only if the one before found room. In ice a patch of stone comes first, then the ore in it. */
public class OreVeinsFeature extends Feature<OreVeinsFeature.Config> {
    public OreVeinsFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        for (Vein vein : context.config().veins()) {
            var targets = vein.targets().stream().filter(target -> target.reaches(context.origin().getY()))
                .map(target -> OreConfiguration.target(target.rule(), target.state())).toList();
            var ore = new OreConfiguration(targets, vein.size(), vein.discardChance());
            if (!Feature.ORE.place(ore, context.level(), context.chunkGenerator(), context.random(), context.origin())) {
                return false;
            }
        }
        return true;
    }

    public record Config(List<Vein> veins) implements FeatureConfiguration {
        static final Codec<Config> CODEC = Vein.CODEC.listOf().fieldOf("veins").xmap(Config::new, Config::veins).codec();
    }

    public record Vein(int size, float discardChance, List<Target> targets) {
        static final Codec<Vein> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 64).fieldOf("size").forGetter(Vein::size),
            Codec.floatRange(0.0F, 1.0F).fieldOf("discard_chance_on_air_exposure").forGetter(Vein::discardChance),
            Target.CODEC.listOf().fieldOf("targets").forGetter(Vein::targets)).apply(i, Vein::new));
    }

    /** What to replace with what, if the middle of the vein is between two heights. */
    public record Target(RuleTest rule, BlockState state, int minY, int maxY) {
        static final Codec<Target> CODEC = RecordCodecBuilder.create(i -> i.group(
            RuleTest.CODEC.fieldOf("target").forGetter(Target::rule),
            BlockState.CODEC.fieldOf("state").forGetter(Target::state),
            Codec.INT.optionalFieldOf("min_y", Integer.MIN_VALUE).forGetter(Target::minY),
            Codec.INT.optionalFieldOf("max_y", Integer.MAX_VALUE).forGetter(Target::maxY)).apply(i, Target::new));

        boolean reaches(int y) {
            return y >= minY && y <= maxY;
        }
    }
}
