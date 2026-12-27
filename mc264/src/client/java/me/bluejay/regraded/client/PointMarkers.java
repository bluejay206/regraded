package me.bluejay.regraded.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.bluejay.regraded.core.Delaunay;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Point markers for 26.4. Lines require the full LINES vertex format:
 * position, color, normal, and line width (the padding float).
 */
public final class PointMarkers {

    private static boolean visible;
    private static int highlightIndex = -1;
    private static final float LINE_WIDTH = 2.0f;

    private PointMarkers() {}

    public static boolean visible() { return visible; }

    public static void setHighlight(int index) { highlightIndex = index; }

    public static void toggle() {
        visible = !visible;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui == null || client.gui.hud == null) return;
        int count = Points.size();
        String msg = visible
                ? "ReGraded markers on (" + count + " points)"
                : "ReGraded markers off";
        client.gui.hud.setOverlayMessage(Component.literal(msg), false);
    }

    public static void registerRender() {
        LevelRenderEvents.BEFORE_GIZMOS.register(PointMarkers::render);
    }

    public static int raycast(Vec3 origin, Vec3 direction, double maxRange) {
        List<SurveyPoint> points = Points.list().points();
        if (points.isEmpty()) return -1;
        double bestT = maxRange;
        int best = -1;
        Vec3 dir = direction.normalize();
        for (int i = 0; i < points.size(); i++) {
            SurveyPoint p = points.get(i);
            double x = p.easting();
            double y = p.elevation();
            double z = -p.northing();
            double t = rayAabb(origin, dir, x - 0.1, y - 0.1, z - 0.1, x + 0.1, y + 0.1, z + 0.1);
            if (t >= 0 && t < bestT) { bestT = t; best = i; }
        }
        return best;
    }

    private static double rayAabb(Vec3 origin, Vec3 dir,
                                  double minX, double minY, double minZ,
                                  double maxX, double maxY, double maxZ) {
        double tmin = 0, tmax = Double.MAX_VALUE;
        double[] o = {origin.x, origin.y, origin.z};
        double[] d = {dir.x, dir.y, dir.z};
        double[] mn = {minX, minY, minZ};
        double[] mx = {maxX, maxY, maxZ};
        for (int a = 0; a < 3; a++) {
            if (Math.abs(d[a]) < 1e-9) {
                if (o[a] < mn[a] || o[a] > mx[a]) return -1;
            } else {
                double t1 = (mn[a] - o[a]) / d[a];
                double t2 = (mx[a] - o[a]) / d[a];
                if (t1 > t2) { double tmp = t1; t1 = t2; t2 = tmp; }
                tmin = Math.max(tmin, t1);
                tmax = Math.min(tmax, t2);
                if (tmax < tmin) return -1;
            }
        }
        return tmin >= 0 ? tmin : tmax;
    }

    private static void render(LevelSubmitContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        List<SurveyPoint> points = Points.list().points();
        boolean hasHighlight = highlightIndex >= 0 && highlightIndex < points.size();
        if (!visible && !hasHighlight) return;
        if (points.isEmpty()) return;

        Vec3 cam = client.player.getEyePosition();
        SubmitNodeCollector collector = context.submitNodeCollector();
        PoseStack pose = context.poseStack();

        collector.submitCustomGeometry(pose, RenderTypes.lines(), (p, lines) -> {
            if (visible) {
                for (SurveyPoint pt : points) {
                    double x = pt.easting();
                    double y = pt.elevation();
                    double z = -pt.northing();
                    if (cam.distanceToSqr(x, y, z) > 256 * 256) continue;
                    stake(p, lines, cam, x, y, z, 1.0f, 1.0f, 1.0f);
                }
                // TIN edges between nodes
                if (points.size() >= 3) {
                    Delaunay d = Delaunay.build(points);
                    for (int[] e : d.edges()) {
                        SurveyPoint a = points.get(e[0]);
                        SurveyPoint b = points.get(e[1]);
                        line(p, lines,
                             (float)(a.easting() - cam.x), (float)(a.elevation() - cam.y), (float)(-a.northing() - cam.z),
                             (float)(b.easting() - cam.x), (float)(b.elevation() - cam.y), (float)(-b.northing() - cam.z),
                             1.0f, 1.0f, 1.0f);
                    }
                }
            }
            if (hasHighlight) {
                SurveyPoint h = points.get(highlightIndex);
                stake(p, lines, cam, h.easting(), h.elevation(), -h.northing(), 1.0f, 0.85f, 0.2f);
            }
        });
    }

    private static void stake(PoseStack.Pose pose, VertexConsumer lines, Vec3 cam,
                              double x, double y, double z, float r, float g, float b) {
        float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
        float x0 = (float) (x - cx);
        float y0 = (float) (y - cy);
        float z0 = (float) (z - cz);
        // 0.5 box. The survey point sits at the top center, where the whiskers meet.
        float half = 0.05f;
        float top = y0;
        float bot = y0 - 0.5f;
        // Bottom face
        line(pose, lines, x0 - half, bot, z0 - half, x0 + half, bot, z0 - half, 1, 1, 1);
        line(pose, lines, x0 + half, bot, z0 - half, x0 + half, bot, z0 + half, 1, 1, 1);
        line(pose, lines, x0 + half, bot, z0 + half, x0 - half, bot, z0 + half, 1, 1, 1);
        line(pose, lines, x0 - half, bot, z0 + half, x0 - half, bot, z0 - half, 1, 1, 1);
        // Top face
        line(pose, lines, x0 - half, top, z0 - half, x0 + half, top, z0 - half, 1, 1, 1);
        line(pose, lines, x0 + half, top, z0 - half, x0 + half, top, z0 + half, 1, 1, 1);
        line(pose, lines, x0 + half, top, z0 + half, x0 - half, top, z0 + half, 1, 1, 1);
        line(pose, lines, x0 - half, top, z0 + half, x0 - half, top, z0 - half, 1, 1, 1);
        // Vertical edges
        line(pose, lines, x0 - half, bot, z0 - half, x0 - half, top, z0 - half, 1, 1, 1);
        line(pose, lines, x0 + half, bot, z0 - half, x0 + half, top, z0 - half, 1, 1, 1);
        line(pose, lines, x0 + half, bot, z0 + half, x0 + half, top, z0 + half, 1, 1, 1);
        line(pose, lines, x0 - half, bot, z0 + half, x0 - half, top, z0 + half, 1, 1, 1);
        // Eight blue whiskers from the top center, 0.25 long, 30 degrees off zenith.
        float len = 0.25f;
        float pitch = (float) Math.toRadians(30);
        float horiz = len * (float) Math.sin(pitch);
        float vert = len * (float) Math.cos(pitch);
        for (int i = 0; i < 8; i++) {
            float a = (float) (i * Math.PI / 4);
            float dx = horiz * (float) Math.cos(a);
            float dz = horiz * (float) Math.sin(a);
            line(pose, lines, x0, top, z0, x0 + dx, top + vert, z0 + dz, 0.3f, 0.6f, 1.0f);
        }
    }

    private static void line(PoseStack.Pose pose, VertexConsumer lines,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float r, float g, float b) {
        lines.addVertex(pose, x0, y0, z0)
             .setColor(r, g, b, 1.0f)
             .setNormal(pose, 0, 1, 0)
             .setLineWidth(LINE_WIDTH);
        lines.addVertex(pose, x1, y1, z1)
             .setColor(r, g, b, 1.0f)
             .setNormal(pose, 0, 1, 0)
             .setLineWidth(LINE_WIDTH);
    }

    public static void tick(Minecraft client) {
        // Line markers are drawn in the render callback.
    }
}
