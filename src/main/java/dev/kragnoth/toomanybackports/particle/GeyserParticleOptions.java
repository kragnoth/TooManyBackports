package dev.kragnoth.toomanybackports.particle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;

/** All geyser particles grow with the water above the geyser. The clouds at its base also have a burst strength. */
public record GeyserParticleOptions(ParticleType<GeyserParticleOptions> type, int waterBlocks, float burst) implements ParticleOptions {
    public GeyserParticleOptions(ParticleType<GeyserParticleOptions> type, int waterBlocks) {
        this(type, waterBlocks, 0.0F);
    }

    public static MapCodec<GeyserParticleOptions> codec(ParticleType<GeyserParticleOptions> type, boolean hasBurst) {
        MapCodec<Integer> water = ExtraCodecs.POSITIVE_INT.fieldOf("water_blocks");
        if (!hasBurst) {
            return water.xmap(blocks -> new GeyserParticleOptions(type, blocks), GeyserParticleOptions::waterBlocks);
        }
        return RecordCodecBuilder.mapCodec(i -> i.group(water.forGetter(GeyserParticleOptions::waterBlocks),
            Codec.FLOAT.fieldOf("burst_impulse_base").forGetter(GeyserParticleOptions::burst))
            .apply(i, (blocks, burst) -> new GeyserParticleOptions(type, blocks, burst)));
    }

    public static StreamCodec<ByteBuf, GeyserParticleOptions> streamCodec(ParticleType<GeyserParticleOptions> type) {
        return StreamCodec.composite(ByteBufCodecs.INT, GeyserParticleOptions::waterBlocks, ByteBufCodecs.FLOAT, GeyserParticleOptions::burst,
            (blocks, burst) -> new GeyserParticleOptions(type, blocks, burst));
    }

    @Override
    public ParticleType<GeyserParticleOptions> getType() {
        return type;
    }
}
