package dev.kragnoth.toomanybackports;

/**
 * How much work the game saves on particles. Our own idea, not from a later Minecraft. The numbers were chosen from
 * measurements: see docs/fixes-and-performance.md.
 */
public enum ParticleLevel {
    /** Minecraft as it is. */
    OFF(0, 0, 0, 0, 0, 0, 0),
    /** Same particles, less work: looks the same. */
    IDENTICAL(0, 0, 0, 0, 0, 0, 0),
    /** Also fewer decorative particles far away and in a crowd. */
    BALANCED(12, 32, 0.35F, 32, 1500, 6000, 0.25F),
    /** Far fewer of them, and none beyond 24 blocks. */
    STRONG(6, 24, 0.1F, 24, 400, 2000, 0.1F);

    /** Up to this many blocks from the camera all decorative particles appear, then fewer, down to {@link #farShare} at {@link #far}. */
    public final float near;
    public final float far;
    public final float farShare;
    /** Beyond this many blocks none appear. Minecraft itself stops at 32. */
    public final float end;
    /** With up to this many particles in the world all new ones appear, then fewer, down to {@link #crowdedShare} at {@link #crowded}. */
    public final int calm;
    public final int crowded;
    public final float crowdedShare;

    ParticleLevel(float near, float far, float farShare, float end, int calm, int crowded, float crowdedShare) {
        this.near = near;
        this.far = far;
        this.farShare = farShare;
        this.end = end;
        this.calm = calm;
        this.crowded = crowded;
        this.crowdedShare = crowdedShare;
    }

    public boolean savesWork() {
        return this != OFF;
    }

    public boolean reduces() {
        return far > 0;
    }

    /** The share of new decorative particles that appear this far from the camera with this many particles around. */
    public float share(double distance, int particles) {
        if (!reduces()) {
            return 1;
        }
        if (distance > end) {
            return 0;
        }
        return falling(distance, near, far, farShare) * falling(particles, calm, crowded, crowdedShare);
    }

    private static float falling(double value, float from, float to, float least) {
        if (value <= from) {
            return 1;
        }
        return value >= to ? least : (float) (1 - (1 - least) * (value - from) / (to - from));
    }
}
