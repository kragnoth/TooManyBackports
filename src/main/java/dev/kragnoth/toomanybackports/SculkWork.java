package dev.kragnoth.toomanybackports;

import dev.kragnoth.toomanybackports.mixin.fixes.VibrationListenerAccess;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CalibratedSculkSensorBlockEntity;
import net.minecraft.world.level.block.entity.SculkCatalystBlockEntity;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.entity.SculkShriekerBlockEntity;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Less work for sculk with the same result. Our own idea, not from a later Minecraft. See docs/fixes-and-performance.md. */
public final class SculkWork {
    private SculkWork() {
    }

    public static boolean isOn() {
        return Config.isLoaded() && Config.FASTER_SCULK.get();
    }

    /** No vibration is on its way and none was heard that waits to be sent. */
    public static boolean isQuiet(VibrationSystem.Data data) {
        return data.getCurrentVibration() == null && data.getSelectionStrategy().chosenCandidate(Long.MAX_VALUE).isEmpty();
    }

    /** Where the listeners of a part of a chunk are, and how far the best of them hears. */
    public record Reach(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int radius) {
        /** For parts with a listener that moves or that another mod added, whose radius may change. */
        public static final Reach UNKNOWN = new Reach(0, 0, 0, 0, 0, 0, -1);

        public static Reach of(List<GameEventListener> listeners) {
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            int radius = 0;
            for (GameEventListener listener : listeners) {
                BlockPos pos = fixedPlace(listener);
                if (pos == null) {
                    return UNKNOWN;
                }
                minX = Math.min(minX, pos.getX());
                minY = Math.min(minY, pos.getY());
                minZ = Math.min(minZ, pos.getZ());
                maxX = Math.max(maxX, pos.getX());
                maxY = Math.max(maxY, pos.getY());
                maxZ = Math.max(maxZ, pos.getZ());
                radius = Math.max(radius, listener.getListenerRadius());
            }
            return new Reach(minX, minY, minZ, maxX, maxY, maxZ, radius);
        }

        /** Whether none of the listeners is close enough to hear this. */
        public boolean isTooFarFrom(Vec3 sound) {
            if (radius < 0) {
                return false;
            }
            double x = outside(Math.floor(sound.x), minX, maxX);
            double y = outside(Math.floor(sound.y), minY, maxY);
            double z = outside(Math.floor(sound.z), minZ, maxZ);
            return x * x + y * y + z * z > (double) radius * radius;
        }

        private static double outside(double value, int min, int max) {
            return value < min ? min - value : value > max ? value - max : 0;
        }

        private static @Nullable BlockPos fixedPlace(GameEventListener listener) {
            boolean known = listener instanceof SculkCatalystBlockEntity.CatalystListener
                || listener instanceof VibrationListenerAccess access && isVanilla(access.toomanybackports$system());
            return known && listener.getListenerSource() instanceof BlockPositionSource source ? source.pos() : null;
        }
    }

    /** Not a block of another mod that builds on one of these. */
    private static boolean isVanilla(Object system) {
        Class<?> type = system.getClass();
        return type == SculkSensorBlockEntity.class || type == CalibratedSculkSensorBlockEntity.class || type == SculkShriekerBlockEntity.class;
    }

    public static boolean isVanillaQuiet(BlockEntity entity, VibrationSystem.Data data) {
        return isVanilla(entity) && isQuiet(data);
    }
}
