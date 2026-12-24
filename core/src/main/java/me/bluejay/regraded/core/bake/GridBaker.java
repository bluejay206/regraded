package me.bluejay.regraded.core.bake;

import me.bluejay.regraded.core.ElevationGrid;
import me.bluejay.regraded.core.SurveyPoint;

import java.util.List;

/**
 * Bakes a point list into an elevation grid.
 * Implementations may run on CUDA, a compute shader, or the CPU.
 * The call is expected to run off the game thread; the result is published
 * by the caller swapping it into TinSurface.
 */
public interface GridBaker {
    /** Human-readable name for the config screen and logs. */
    String name();

    /** True if this backend can run on the current machine. */
    boolean available();

    /**
     * Bake the points into a grid.
     * @param points survey points (easting, northing, elevation)
     * @param cellSize world units per cell
     * @param progress receives 0..1 as cells complete; may be null
     * @return the finished grid, or null if the bake could not run
     */
    ElevationGrid bake(List<SurveyPoint> points, double cellSize, Progress progress);

    @FunctionalInterface
    interface Progress {
        void report(float fraction);
    }
}
