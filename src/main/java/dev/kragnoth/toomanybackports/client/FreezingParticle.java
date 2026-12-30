package dev.kragnoth.toomanybackports.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;

/** A flake that sinks slowly, spins less and less, and melts soon after it lands. */
class FreezingParticle extends SingleQuadParticle {
    private static final int TICKS_ON_GROUND = 20;

    private final float spin;
    private boolean landed;

    FreezingParticle(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, 0.0, 0.0, 0.0, sprite);
        xd = Mth.nextDouble(random, -0.01, 0.01);
        yd = Mth.nextDouble(random, -0.0025, 0.0025);
        zd = Mth.nextDouble(random, -0.01, 0.01);
        quadSize *= 0.81F;
        lifetime = Math.max((int) (32.0 / (random.nextFloat() * 0.8 + 0.2) * 0.9), 10);
        spin = (random.nextFloat() - 0.5F) * 0.1F;
        roll = spin * 5.0F;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        roll += Mth.TWO_PI * spin * (float) Math.exp(age / -8.0);
        if (onGround && !landed) {
            landed = true;
            lifetime = age + TICKS_ON_GROUND;
        }
        move(xd, yd, zd);
        yd = Math.max(yd - 0.003, -0.14);
    }

    @Override
    public Layer getLayer() {
        return Layer.OPAQUE;
    }
}
