package me.bluejay.regraded.core;

import java.util.List;

/**
 * Surface elevation from a Delaunay triangulation of the survey points.
 * When an ElevationGrid is loaded, queries prefer it and fall back to the
 * live TIN only when the sample is outside the grid.
 * Queries use barycentric interpolation inside the triangle that contains
 * the sample; outside the convex hull the nearest-point elevation is used
 * via the point spatial index.
 */
public final class TinSurface {
    private static List<SurveyPoint> cachedPoints = List.of();
    private static Delaunay cached = null;
    private static ElevationGrid grid = null;
    /** "grid" or "tin" for the most recent elevationAt call. */
    private static String lastSource = "tin";

    private TinSurface() {}

    public static void setGrid(ElevationGrid g) {
        grid = g;
    }

    public static ElevationGrid grid() { return grid; }

    public static String lastSource() { return lastSource; }

    public static double elevationAtTin(List<SurveyPoint> points, double easting, double northing) {
        if (points == null || points.isEmpty()) return Double.NaN;
        if (points.size() == 1) return points.get(0).elevation();
        Delaunay d = triangulation(points);
        double e = d.elevationAt(easting, northing);
        if (!Double.isNaN(e)) return e;
        return d.nearestElevation(easting, northing);
    }

    public static double elevationAt(List<SurveyPoint> points, double easting, double northing) {
        if (grid != null) {
            double g = grid.elevationAt(easting, northing);
            if (!Double.isNaN(g)) {
                lastSource = "grid";
                return g;
            }
        }
        lastSource = "tin";
        if (points == null || points.isEmpty()) return Double.NaN;
        if (points.size() == 1) return points.get(0).elevation();

        Delaunay d = triangulation(points);
        double e = d.elevationAt(easting, northing);
        if (!Double.isNaN(e)) return e;
        return d.nearestElevation(easting, northing);
    }

    /** Triangle containing (easting, northing), or null if outside the convex hull. */
    public static Delaunay.Triangle triangleAt(List<SurveyPoint> points, double easting, double northing) {
        if (points == null || points.size() < 3) return null;
        return triangulation(points).triangleAt(easting, northing);
    }

    /** Elevation range of the loaded points, or NaN if empty. */
    public static double[] range(List<SurveyPoint> points) {
        if (points == null || points.isEmpty()) return new double[]{Double.NaN, Double.NaN};
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (SurveyPoint p : points) {
            double e = p.elevation();
            if (e < min) min = e;
            if (e > max) max = e;
        }
        return new double[]{min, max};
    }

    /** Shared triangulation so markers and elevation queries stay consistent. */
    public static Delaunay triangulation(List<SurveyPoint> points) {
        if (points == cachedPoints && cached != null) return cached;
        cachedPoints = points;
        cached = Delaunay.build(points);
        return cached;
    }
}
