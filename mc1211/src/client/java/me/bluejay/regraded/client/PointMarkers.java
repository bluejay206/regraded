package me.bluejay.regraded.client;

import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import me.bluejay.regraded.core.TinSurface;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ctrl-Z overlay: white stake boxes hanging from survey points, TIN edge lines,
 * and eight blue whiskers from the top center of each stake.
 * Coordinates: x = easting, y = elevation, z = -northing.
 */
public final class PointMarkers {
    private static final double HALF = 0.05;
    private static final double HEIGHT = 0.5;
    private static final double WHISKER_LEN = 0.25;
    private static final double WHISKER_OFF_ZENITH = Math.toRadians(30.0);
    private static boolean visible;
    private static boolean renderRegistered;
    private static int highlightIndex = -1;

    private PointMarkers() {}

    public static boolean visible() { return visible; }

    public static void setHighlight(int index) { highlightIndex = index; }

    public static void toggle() {
        visible = !visible;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.inGameHud != null) {
            int count = Points.size();
            String msg = visible ? "ReGraded markers on (" + count + " points)" : "ReGraded markers off";
            client.inGameHud.setOverlayMessage(Text.literal(msg), false);
        }
        if (visible && !renderRegistered) {
            registerRender();
            renderRegistered = true;
        }
    }

    public static void registerRender() {
        WorldRenderEvents.AFTER_ENTITIES.register(PointMarkers::render);
    }

    private static void render(WorldRenderContext context) {
        if (!visible) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;
        if (context.matrixStack() == null || context.consumers() == null) return;
        List<SurveyPoint> pts = Points.list().points();
        if (pts.isEmpty()) return;

        Vec3d cam = context.camera().getPos();
        MatrixStack matrices = context.matrixStack();
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        VertexConsumer lines = context.consumers().getBuffer(RenderLayer.getLines());

        // Stakes + whiskers
        for (int i = 0; i < pts.size(); i++) {
            SurveyPoint p = pts.get(i);
            double x = p.easting() - cam.x;
            double y = p.elevation() - cam.y;
            double z = -p.northing() - cam.z;
            float r = (i == highlightIndex) ? 1f : 1f;
            float g = (i == highlightIndex) ? 0.3f : 1f;
            float b = (i == highlightIndex) ? 0.3f : 1f;
            drawBox(lines, matrix, x, y, z, r, g, b);
            drawWhiskers(lines, matrix, x, y, z);
        }

        // TIN edges
        if (pts.size() >= 2) {
            for (int[] e : tinEdges(pts)) {
                SurveyPoint a = pts.get(e[0]);
                SurveyPoint bpt = pts.get(e[1]);
                line(lines, matrix,
                        (float) (a.easting() - cam.x), (float) (a.elevation() - cam.y), (float) (-a.northing() - cam.z),
                        (float) (bpt.easting() - cam.x), (float) (bpt.elevation() - cam.y), (float) (-bpt.northing() - cam.z),
                        1f, 1f, 1f);
            }
        }
    }

    private static void drawBox(VertexConsumer lines, Matrix4f m, double x, double y, double z, float r, float g, float b) {
        float x0 = (float) (x - HALF), x1 = (float) (x + HALF);
        float y0 = (float) (y - HEIGHT), y1 = (float) y;
        float z0 = (float) (z - HALF), z1 = (float) (z + HALF);
        // bottom
        line(lines, m, x0, y0, z0, x1, y0, z0, r, g, b);
        line(lines, m, x1, y0, z0, x1, y0, z1, r, g, b);
        line(lines, m, x1, y0, z1, x0, y0, z1, r, g, b);
        line(lines, m, x0, y0, z1, x0, y0, z0, r, g, b);
        // top
        line(lines, m, x0, y1, z0, x1, y1, z0, r, g, b);
        line(lines, m, x1, y1, z0, x1, y1, z1, r, g, b);
        line(lines, m, x1, y1, z1, x0, y1, z1, r, g, b);
        line(lines, m, x0, y1, z1, x0, y1, z0, r, g, b);
        // uprights
        line(lines, m, x0, y0, z0, x0, y1, z0, r, g, b);
        line(lines, m, x1, y0, z0, x1, y1, z0, r, g, b);
        line(lines, m, x1, y0, z1, x1, y1, z1, r, g, b);
        line(lines, m, x0, y0, z1, x0, y1, z1, r, g, b);
    }

    private static void drawWhiskers(VertexConsumer lines, Matrix4f m, double x, double y, double z) {
        double elev = Math.sin(WHISKER_OFF_ZENITH);
        double horiz = Math.cos(WHISKER_OFF_ZENITH) * WHISKER_LEN;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4.0;
            float x1 = (float) (x + Math.cos(ang) * horiz);
            float z1 = (float) (z + Math.sin(ang) * horiz);
            float y1 = (float) (y + elev * WHISKER_LEN);
            line(lines, m, (float) x, (float) y, (float) z, x1, y1, z1, 0.2f, 0.4f, 1f);
        }
    }

    private static void line(VertexConsumer c, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float r, float g, float b) {
        c.vertex(m, x0, y0, z0).color(r, g, b, 1f).normal(0, 1, 0);
        c.vertex(m, x1, y1, z1).color(r, g, b, 1f).normal(0, 1, 0);
    }

    private static List<int[]> tinEdges(List<SurveyPoint> pts) {
        // Prefer the shared triangulation when available
        var tri = TinSurface.triangulation(pts);
        List<int[]> edges = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (tri != null && tri.triangles() != null) {
            for (var t : tri.triangles()) {
                addEdge(seen, edges, t.a(), t.b());
                addEdge(seen, edges, t.b(), t.c());
                addEdge(seen, edges, t.c(), t.a());
            }
            if (!edges.isEmpty()) return edges;
        }
        // Fallback: nearest-neighbor edges
        int n = pts.size();
        for (int i = 0; i < n; i++) {
            SurveyPoint p = pts.get(i);
            double d1 = Double.MAX_VALUE, d2 = Double.MAX_VALUE;
            int n1 = -1, n2 = -1;
            for (int j = 0; j < n; j++) {
                if (i == j) continue;
                SurveyPoint q = pts.get(j);
                double dx = p.easting() - q.easting();
                double dz = p.northing() - q.northing();
                double d = dx * dx + dz * dz;
                if (d < d1) { d2 = d1; n2 = n1; d1 = d; n1 = j; }
                else if (d < d2) { d2 = d; n2 = j; }
            }
            if (n1 >= 0) addEdge(seen, edges, i, n1);
            if (n2 >= 0) addEdge(seen, edges, i, n2);
        }
        return edges;
    }

    private static void addEdge(Set<String> seen, List<int[]> edges, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        String key = lo + ":" + hi;
        if (seen.add(key)) edges.add(new int[]{lo, hi});
    }

    /** Raycast against marker stake AABBs. Returns the index of the closest hit, or -1. */
    public static int raycast(Vec3d origin, Vec3d direction, double range) {
        List<SurveyPoint> pts = Points.list().points();
        int best = -1;
        double bestT = range;
        for (int i = 0; i < pts.size(); i++) {
            SurveyPoint p = pts.get(i);
            double x = p.easting(), y = p.elevation(), z = -p.northing();
            // AABB of the stake (top at the point)
            double t = rayAabb(origin, direction, x - HALF, y - HEIGHT, z - HALF, x + HALF, y, z + HALF);
            if (t >= 0 && t < bestT) { bestT = t; best = i; }
        }
        return best;
    }

    private static double rayAabb(Vec3d o, Vec3d d, double x0, double y0, double z0, double x1, double y1, double z1) {
        double tmin = 0, tmax = Double.MAX_VALUE;
        double[] oA = {o.x, o.y, o.z}, dA = {d.x, d.y, d.z};
        double[] min = {x0, y0, z0}, max = {x1, y1, z1};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(dA[i]) < 1e-8) {
                if (oA[i] < min[i] || oA[i] > max[i]) return -1;
            } else {
                double t1 = (min[i] - oA[i]) / dA[i];
                double t2 = (max[i] - oA[i]) / dA[i];
                if (t1 > t2) { double tmp = t1; t1 = t2; t2 = tmp; }
                tmin = Math.max(tmin, t1);
                tmax = Math.min(tmax, t2);
                if (tmin > tmax) return -1;
            }
        }
        return tmin;
    }

    public static void tick(MinecraftClient client) {
        if (!visible || client.world == null || client.player == null) return;
        Vec3d eye = client.player.getEyePos();
        for (SurveyPoint p : Points.list().points()) {
            double x = p.easting();
            double y = p.elevation();
            double z = -p.northing();
            if (eye.squaredDistanceTo(x, y, z) > 256 * 256) continue;
            client.world.addParticle(ParticleTypes.END_ROD, true, x, y, z, 0.0, 0.0, 0.0);
        }
    }
}
