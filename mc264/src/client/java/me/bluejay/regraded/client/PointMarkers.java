package me.bluejay.regraded.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
 * Point markers for 26.4.
 *
 * The 26.1.2 path drew lines immediately into a MultiBufferSource. 26.4
 * collects submits instead. LevelSubmitContext gives a SubmitNodeCollector
 * and a PoseStack; submitCustomGeometry hands back a VertexConsumer inside
 * the collector's callback. The same path works for LevelHeaded and Upheaval.
 */
public final class PointMarkers {

    private static boolean visible;
    private static boolean renderRegistered;
    private static int highlightIndex = -1;

    private static final double HALF = 0.05;
    private static final double HEIGHT = 0.5;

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
        if (renderRegistered) return;
        renderRegistered = true;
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
            double t = rayAabb(origin, dir,
                    x - HALF, y - HEIGHT, z - HALF,
                    x + HALF, y, z + HALF);
            if (t >= 0 && t < bestT) {
                bestT = t;
                best = i;
            }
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
                    box(p, lines, cam, x, y, z, 1.0f, 1.0f, 1.0f);
                    whiskers(p, lines, cam, x, y, z);
                }
            }
            if (hasHighlight) {
                SurveyPoint h = points.get(highlightIndex);
                box(p, lines, cam, h.easting(), h.elevation(), -h.northing(), 1.0f, 0.85f, 0.2f);
            }
        });
    }

    private static void box(PoseStack.Pose pose, VertexConsumer lines, Vec3 cam,
                            double x, double y, double z, float r, float g, float b) {
        float x0 = (float) (x - HALF - cam.x);
        float y0 = (float) (y - HEIGHT - cam.y);
        float z0 = (float) (z - HALF - cam.z);
        float x1 = (float) (x + HALF - cam.x);
        float y1 = (float) (y - cam.y);
        float z1 = (float) (z + HALF - cam.z);
        line(pose, lines, x0, y0, z0, x1, y0, z0, r, g, b);
        line(pose, lines, x1, y0, z0, x1, y0, z1, r, g, b);
        line(pose, lines, x1, y0, z1, x0, y0, z1, r, g, b);
        line(pose, lines, x0, y0, z1, x0, y0, z0, r, g, b);
        line(pose, lines, x0, y1, z0, x1, y1, z0, r, g, b);
        line(pose, lines, x1, y1, z0, x1, y1, z1, r, g, b);
        line(pose, lines, x1, y1, z1, x0, y1, z1, r, g, b);
        line(pose, lines, x0, y1, z1, x0, y1, z0, r, g, b);
        line(pose, lines, x0, y0, z0, x0, y1, z0, r, g, b);
        line(pose, lines, x1, y0, z0, x1, y1, z0, r, g, b);
        line(pose, lines, x1, y0, z1, x1, y1, z1, r, g, b);
        line(pose, lines, x0, y0, z1, x0, y1, z1, r, g, b);
    }

    private static void whiskers(PoseStack.Pose pose, VertexConsumer lines, Vec3 cam,
                                 double x, double y, double z) {
        float cx = (float) (x - cam.x);
        float cy = (float) (y - cam.y);
        float cz = (float) (z - cam.z);
        float len = 0.25f;
        float tilt = (float) Math.sin(Math.toRadians(30));
        float rise = (float) Math.cos(Math.toRadians(30));
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float dx = (float) (Math.cos(a) * len * tilt);
            float dz = (float) (Math.sin(a) * len * tilt);
            line(pose, lines, cx, cy, cz, cx + dx, cy + len * rise, cz + dz, 0.27f, 0.53f, 1.0f);
        }
    }

    private static void line(PoseStack.Pose pose, VertexConsumer lines,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float r, float g, float b) {
        lines.addVertex(pose, x0, y0, z0).setColor(r, g, b, 1.0f).setNormal(pose, 0, 1, 0);
        lines.addVertex(pose, x1, y1, z1).setColor(r, g, b, 1.0f).setNormal(pose, 0, 1, 0);
    }

    public static void tick(Minecraft client) {
        // Geometry is submitted in the render event.
    }
}
