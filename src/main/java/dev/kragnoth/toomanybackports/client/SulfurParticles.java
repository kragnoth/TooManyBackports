package dev.kragnoth.toomanybackports.client;

import dev.kragnoth.toomanybackports.SulfurContent;
import dev.kragnoth.toomanybackports.SulfurCubes;
import dev.kragnoth.toomanybackports.block.PotentSulfurBlockEntity;
import dev.kragnoth.toomanybackports.particle.GeyserParticleOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BaseAshSmokeParticle;
import net.minecraft.client.particle.BreakingItemParticle;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Bubbles and gas of potent sulfur, and the steam of geysers. */
final class SulfurParticles {
    private SulfurParticles() {
    }

    static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(SulfurContent.BUBBLES.get(), sprites -> (options, level, x, y, z, dx, dy, dz, random) ->
            new Bubble(level, x, y, z, sprites.get(random)));
        event.registerSpriteSet(SulfurContent.NOXIOUS_GAS.get(), sprites -> (options, level, x, y, z, dx, dy, dz, random) ->
            new Gas(level, x, y, z, dx, dy, dz, sprites));
        event.registerSpriteSet(SulfurCubes.GOO.get(), sprites -> (options, level, x, y, z, dx, dy, dz, random) ->
            new Goo(level, x, y, z, sprites.first()));
        event.registerSpecial(SulfurContent.NOXIOUS_GAS_CLOUD.get(), (options, level, x, y, z, dx, dy, dz, random) ->
            new GasCloud(level, x, y, z));
        event.registerSpecial(SulfurContent.GEYSER.get(), (options, level, x, y, z, dx, dy, dz, random) ->
            new Eruption(level, x, y, z, options.waterBlocks()));
        event.registerSpriteSet(SulfurContent.GEYSER_BASE.get(), sprites -> (options, level, x, y, z, dx, dy, dz, random) ->
            new Steam(level, x + around(random, 0.5F), y + 0.2 + around(random, 0.5F), z + around(random, 0.5F), dx, dy, dz, options, sprites));
        event.registerSpriteSet(SulfurContent.GEYSER_POOF.get(), sprites -> (options, level, x, y, z, dx, dy, dz, random) ->
            new Steam(level, x + around(random, 0.5F), y + 0.2 + around(random, 0.5F), z + around(random, 0.5F), dx, dy, dz, options, sprites));
        event.registerSpriteSet(SulfurContent.GEYSER_PLUME.get(), sprites -> (options, level, x, y, z, dx, dy, dz, random) ->
            new Plume(level, x + around(random, 0.2F), y + random.nextFloat(), z + around(random, 0.2F), options.waterBlocks(), sprites));
    }

    private static float around(RandomSource random, float width) {
        return (random.nextFloat() - 0.5F) * width;
    }

    /** Rises and grows until it leaves the water, gets stuck, or has gone three blocks. */
    private static class Bubble extends SingleQuadParticle {
        private static final double RISE = 3.0;
        private static final float FULL_SIZE = 0.15F;

        private final double startY;
        private final float startSize;

        Bubble(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
            super(level, x, y, z, sprite);
            startY = y;
            startSize = 0.02F * (1.0F + random.nextFloat());
            quadSize = startSize;
            setSize(0.02F, 0.02F);
            gravity = -0.04F;
            friction = 0.85F;
            lifetime = Integer.MAX_VALUE;
            xd = around(random, 0.04F);
            zd = around(random, 0.04F);
        }

        @Override
        public void tick() {
            double before = y;
            super.tick();
            if (y <= before || y >= startY + RISE || !level.getFluidState(BlockPos.containing(x, y, z)).isSourceOfType(Fluids.WATER)) {
                remove();
            }
            xd += wiggle();
            zd += wiggle();
            move(xd, 0.0, zd);
            quadSize = Mth.lerp((float) ((y - startY) / RISE), startSize, FULL_SIZE);
        }

        private double wiggle() {
            return random.nextFloat() * (random.nextBoolean() ? 0.0015 : -0.0015);
        }

        @Override
        protected Layer getLayer() {
            return Layer.OPAQUE;
        }
    }

    /** Splashes from under a Sulfur Cube that lands. */
    private static class Goo extends BreakingItemParticle {
        Goo(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
            super(level, x, y, z, sprite);
        }
    }

    /** Fades in the second half of its life. */
    private static class Gas extends BaseAshSmokeParticle {
        private static final float SCALE = 3.0F;

        Gas(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
            super(level, x, y, z, 0.1F, 0.1F, 0.1F, dx, dy, dz, SCALE, sprites, 0.3F, 5, -0.02F, true);
            setColor(1.0F, 1.0F, 1.0F);
            lifetime = (int) (SCALE * 6.0 / (0.5 + 0.5 * random.nextFloat()));
        }

        @Override
        public void tick() {
            super.tick();
            float half = lifetime / 2.0F;
            if (age > half) {
                setAlpha(1.0F - (age - half) / lifetime);
            }
        }

        @Override
        public Layer getLayer() {
            return Layer.TRANSLUCENT;
        }
    }

    /** For a second, lets gas appear wherever the potent sulfur's gas can reach. */
    private static class GasCloud extends NoRenderParticle {
        GasCloud(ClientLevel level, double x, double y, double z) {
            super(level, x, y, z);
            lifetime = 20;
        }

        @Override
        public void tick() {
            super.tick();
            if (age % 2 != 0) {
                return;
            }
            BlockPos outlet = BlockPos.containing(x, y, z);
            Vec3 direction = new Vec3(around(random, 1.0F), 0.0, around(random, 1.0F)).normalize();
            Vec3 pos = Vec3.atCenterOf(outlet).add(direction.scale(random.nextFloat() * PotentSulfurBlockEntity.GAS_RANGE)).add(0.0, -0.25, 0.0);
            if (PotentSulfurBlockEntity.gasReaches(level, outlet, pos)) {
                level.addAlwaysVisibleParticle(SulfurContent.NOXIOUS_GAS.get(), pos.x, pos.y, pos.z, 0.0, 0.0, 0.0);
            }
        }
    }

    /** One second of a geyser. */
    private static class Eruption extends NoRenderParticle {
        private final int water;

        Eruption(ClientLevel level, double x, double y, double z, int water) {
            super(level, x, y, z);
            this.water = water;
            lifetime = 20;
        }

        @Override
        public void tick() {
            super.tick();
            emit(new GeyserParticleOptions(SulfurContent.GEYSER_PLUME.get(), water), water + 2);
            if (age % 2 == 0) {
                emit(new GeyserParticleOptions(SulfurContent.GEYSER_BASE.get(), water, 1.5F), 2);
            }
            if (age % 10 == 0) {
                emit(new GeyserParticleOptions(SulfurContent.GEYSER_POOF.get(), water, 2.0F), 20);
            }
        }

        private void emit(GeyserParticleOptions particle, int count) {
            for (int i = 0; i < count; i++) {
                level.addParticle(particle, x, y, z, 0.0, 0.0, 0.0);
            }
        }
    }

    /** The clouds at the foot of a geyser, thrown further the more water there is. */
    private static class Steam extends BaseAshSmokeParticle {
        Steam(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, GeyserParticleOptions options, SpriteSet sprites) {
            this(level, x, y, z, dx, dy, dz, options.burst() + 0.25F * options.waterBlocks(), 3.0F + options.waterBlocks() / 8.0F, sprites);
        }

        private Steam(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, float burst, float size, SpriteSet sprites) {
            super(level, x, y, z, burst, burst, burst, dx, dy, dz, size, sprites, 0.0F, 0, 0.0F, true);
            setColor(1.0F, 1.0F, 1.0F);
            friction = 0.725F;
            yd = Math.abs(yd);
            lifetime = (int) (20.0F + 5.0F * random.nextFloat());
        }
    }

    /** Shoots up, slows down near the top while spreading out and growing, and vanishes shortly after it stops. */
    private static class Plume extends SingleQuadParticle {
        private static final int LINGER = 5;

        private final SpriteSet sprites;
        private final double startY;
        private final double height;
        private final float push;
        private final float spreadX;
        private final float spreadZ;
        private final float startSize;
        private final float endSize;
        private boolean stopped;

        Plume(ClientLevel level, double x, double y, double z, int water, SpriteSet sprites) {
            super(level, x, y, z, 0.0, 0.0, 0.0, sprites.first());
            this.sprites = sprites;
            int blocks = 5 * Math.max(1, water);
            startY = y;
            height = blocks - 1.0;
            push = blocks * 1.45F * (water == 1 ? 1.5F : 1.0F);
            spreadX = around(random, 0.2F);
            spreadZ = around(random, 0.2F);
            startSize = quadSize * 0.75F * (2.0F + blocks / 8.0F);
            endSize = quadSize * 0.75F * (3.0F + blocks / 8.0F);
            quadSize = startSize;
            hasPhysics = true;
            speedUpWhenYMotionIsBlocked = true;
            friction = 1.0F;
            gravity = -push;
            yd = 0.0;
            lifetime = 5 * blocks;
            setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            if (!stopped && (yd < 0.0 || y == yo || y > startY + height)) {
                stopped = true;
                friction = 0.0F;
                lifetime = Math.min(lifetime, age + LINGER);
            }
            float progress = (float) Mth.clamp((y - startY) / height, 0.0, 1.0);
            gravity = push * progress * progress * progress * 0.12F;
            xd = progress * spreadX;
            zd = progress * spreadZ;
            quadSize = Mth.lerp(progress, startSize, endSize);
            setSpriteFromAge(sprites);
        }

        @Override
        protected Layer getLayer() {
            return Layer.OPAQUE;
        }
    }
}
