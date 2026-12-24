package me.bluejay.regraded.core.bake;

import me.bluejay.regraded.core.ElevationGrid;
import me.bluejay.regraded.core.SurveyPoint;

import java.util.List;

/**
 * Selects a baker from the configured method.
 * CUDA is preferred when AUTO and a CUDA baker has been installed.
 * The shader and CPU bakers are always available.
 */
public final class Bakers {
    private static GridBaker cuda;
    private static GridBaker shader = new CpuBaker("shader");
    private static final GridBaker CPU = new CpuBaker("cpu");

    private Bakers() {}

    public static void setCuda(GridBaker baker) { cuda = baker; }
    public static void setShader(GridBaker baker) { shader = baker == null ? new CpuBaker("shader") : baker; }

    public static boolean cudaAvailable() { return cuda != null && cuda.available(); }

    public static GridBaker select(String method) {
        if ("CUDA".equals(method) && cudaAvailable()) return cuda;
        if ("SHADER".equals(method)) return shader;
        if ("AUTO".equals(method) && cudaAvailable()) return cuda;
        if ("AUTO".equals(method)) return shader;
        return CPU;
    }

    /** CPU nearest-neighbor bake. Used as the shader stand-in until the GL dispatch is wired. */
    static final class CpuBaker implements GridBaker {
        private final String name;
        CpuBaker(String name) { this.name = name; }

        @Override public String name() { return name; }
        @Override public boolean available() { return true; }

        @Override
        public ElevationGrid bake(List<SurveyPoint> points, double cellSize, Progress progress) {
            if (points == null || points.isEmpty() || cellSize <= 0) return null;
            double minE = points.get(0).easting(), maxE = minE;
            double minN = points.get(0).northing(), maxN = minN;
            for (SurveyPoint p : points) {
                minE = Math.min(minE, p.easting()); maxE = Math.max(maxE, p.easting());
                minN = Math.min(minN, p.northing()); maxN = Math.max(maxN, p.northing());
            }
            minE -= cellSize; maxE += cellSize;
            minN -= cellSize; maxN += cellSize;
            int width = Math.max(2, (int) Math.ceil((maxE - minE) / cellSize));
            int height = Math.max(2, (int) Math.ceil((maxN - minN) / cellSize));
            float[] data = new float[width * height];
            int total = width * height;
            for (int i = 0; i < total; i++) {
                int x = i % width;
                int y = i / width;
                double e = minE + (x + 0.5) * cellSize;
                double n = minN + (y + 0.5) * cellSize;
                double bestD = Double.MAX_VALUE;
                double bestZ = 0;
                for (SurveyPoint p : points) {
                    double de = p.easting() - e;
                    double dn = p.northing() - n;
                    double d = de * de + dn * dn;
                    if (d < bestD) { bestD = d; bestZ = p.elevation(); }
                }
                data[i] = (float) bestZ;
                if (progress != null && (i & 0x3fff) == 0) progress.report(i / (float) total);
            }
            if (progress != null) progress.report(1f);
            return ElevationGrid.from(minE, minN, cellSize, width, height, data);
        }
    }
}
