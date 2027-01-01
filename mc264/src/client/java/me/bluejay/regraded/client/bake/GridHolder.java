package me.bluejay.regraded.client.bake;

import me.bluejay.regraded.core.ElevationGrid;

/** Current elevation grid. Replaced when a bake finishes. */
public final class GridHolder {
    private static ElevationGrid current;

    private GridHolder() {}

    public static ElevationGrid get() {
        return current;
    }

    public static void set(ElevationGrid grid) {
        current = grid;
    }
}
