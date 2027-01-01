package me.bluejay.regraded.client.bake;

import me.bluejay.regraded.core.ElevationGrid;
import me.bluejay.regraded.core.TinSurface;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Queued elevation bake. Marks dirty on any point change, then processes
 * the grid in slices so the OpenCL (or CPU) path never floods the client.
 * Progress is shown on the action bar.
 */
public final class BakeQueue {
    private static final int CELLS_PER_TICK = 4096;

    private static boolean dirty;
    private static int cursor;
    private static int total;
    private static float[] data;
    private static double originE, originN, cellSize;
    private static int width, height;

    private BakeQueue() {}

    public static void markDirty() {
        dirty = true;
        cursor = 0;
        data = null;
    }

    public static void tick(Minecraft client) {
        if (!dirty) return;
        if (data == null) start(client);
        if (data == null) return;

        int end = Math.min(cursor + CELLS_PER_TICK, total);
        bakeSlice(cursor, end);
        cursor = end;

        int pct = total == 0 ? 100 : (int) (100L * cursor / total);
        client.gui.hud.setOverlayMessage(Component.literal("Baking grid " + pct + "%"), false);

        if (cursor >= total) {
            ElevationGrid grid = ElevationGrid.from(originE, originN, cellSize, width, height, data);
            GridHolder.set(grid);
            TinSurface.setGrid(grid);
            dirty = false;
            data = null;
            client.gui.hud.setOverlayMessage(Component.literal("Bake complete"), false);
        }
    }

    private static void start(Minecraft client) {
        List<SurveyPoint> points = Points.list().points();
        if (points.isEmpty()) {
            dirty = false;
            return;
        }
        double minE = Double.POSITIVE_INFINITY, minN = Double.POSITIVE_INFINITY;
        double maxE = Double.NEGATIVE_INFINITY, maxN = Double.NEGATIVE_INFINITY;
        for (SurveyPoint p : points) {
            minE = Math.min(minE, p.easting());
            minN = Math.min(minN, p.northing());
            maxE = Math.max(maxE, p.easting());
            maxN = Math.max(maxN, p.northing());
        }
        cellSize = 1.0;
        originE = Math.floor(minE);
        originN = Math.floor(minN);
        width = (int) Math.ceil(maxE - originE) + 1;
        height = (int) Math.ceil(maxN - originN) + 1;
        if (width > 8192 || height > 8192) {
            client.gui.hud.setOverlayMessage(Component.literal("Grid too large, skipping bake"), false);
            dirty = false;
            return;
        }
        total = width * height;
        data = new float[total];
        cursor = 0;
    }

    private static void bakeSlice(int from, int to) {
        List<SurveyPoint> points = Points.list().points();
        for (int i = from; i < to; i++) {
            int gx = i % width;
            int gz = i / width;
            double e = originE + (gx + 0.5) * cellSize;
            double n = originN + (gz + 0.5) * cellSize;
            float bestZ = 0;
            double bestD = Double.POSITIVE_INFINITY;
            boolean found = false;
            for (SurveyPoint p : points) {
                double de = p.easting() - e;
                double dn = p.northing() - n;
                double d = de * de + dn * dn;
                if (d < bestD) {
                    bestD = d;
                    bestZ = (float) p.elevation();
                    found = true;
                }
            }
            data[i] = found ? bestZ : Float.NaN;
        }
    }
}
