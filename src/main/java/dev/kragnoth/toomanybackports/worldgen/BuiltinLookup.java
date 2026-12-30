package dev.kragnoth.toomanybackports.worldgen;

/** Whether this thread is building the game's built-in registries, which only know the vanilla biomes. Naming one of ours there is an error. */
public final class BuiltinLookup {
    private static final ThreadLocal<Boolean> BUILDING = ThreadLocal.withInitial(() -> false);

    private BuiltinLookup() {
    }

    public static boolean isBuilding() {
        return BUILDING.get();
    }

    /** Returns the value from before, to put back afterwards. */
    public static boolean setBuilding(boolean building) {
        boolean before = BUILDING.get();
        BUILDING.set(building);
        return before;
    }
}
