package me.bluejay.regraded.client;

import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import me.bluejay.regraded.core.TinSurface;
import me.bluejay.regraded.ReGraded;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.List;

/**
 * White 0.1 x 0.5 outline boxes hanging down from imported survey points,
 * plus white lines for the edges of the shared Delaunay triangulation used
 * by TinSurface. Eight blue whiskers splay from the top center of each stake
 * (the actual point coordinates): 0.25 long, 30 degrees off zenith, in the
 * eight cardinal directions.
 * Coordinates: x = easting, y = elevation, z = -northing (same as LevelHeaded).
 */
@EventBusSubscriber(modid = ReGraded.MOD_ID, value = Dist.CLIENT)
public final class PointMarkers {
    private static final double HALF = 0.05;
    private static final double HEIGHT = 0.5;
    private static final double WHISKER_LEN = 0.25;
    private static final double WHISKER_OFF_ZENITH = Math.toRadians(30.0);
    private static boolean visible;
    private static boolean renderRegistered;
    /** Index of the node under the delete-tool crosshair, or -1. */
    private static int highlightIndex = -1;

    private PointMarkers() {}

    public static boolean visible() { return visible; }

    public static void setHighlight(int index) {
        highlightIndex = index;
    }

    public static void toggle() {
        visible = !visible;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui == null) return;
        int count = Points.size();
        String msg = visible
                ? "ReGraded markers on (" + count + " points)"
                : "ReGraded markers off";
        client.gui.setOverlayMessage(Component.literal(msg), false);
    }

    public static void registerRender() {
        renderRegistered = true;
    }

    /**
     * Raycast against marker stakes. Returns the index of the nearest stake
     * the ray intersects, or -1. The stake is the 0.1 x 0.5 box hanging down
     * from the point.
     */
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
        double tmin = 0.0;
        double tmax = Double.MAX_VALUE;
        if (Math.abs(dir.x) < 1e-8) {
            if (origin.x < minX || origin.x > maxX) return -1;
        } else {
            double inv = 1.0 / dir.x;
            double t1 = (minX - origin.x) * inv;
            double t2 = (maxX - origin.x) * inv;
            tmin = Math.max(tmin, Math.min(t1, t2));
            tmax = Math.min(tmax, Math.max(t1, t2));
        }
        if (Math.abs(dir.y) < 1e-8) {
            if (origin.y < minY || origin.y > maxY) return -1;
        } else {
            double inv = 1.0 / dir.y;
            double t1 = (minY - origin.y) * inv;
            double t2 = (maxY - origin.y) * inv;
            tmin = Math.max(tmin, Math.min(t1, t2));
            tmax = Math.min(tmax, Math.max(t1, t2));
        }
        if (Math.abs(dir.z) < 1e-8) {
            if (origin.z < minZ || origin.z > maxZ) return -1;
        } else {
            double inv = 1.0 / dir.z;
            double t1 = (minZ - origin.z) * inv;
            double t2 = (maxZ - origin.z) * inv;
            tmin = Math.max(tmin, Math.min(t1, t2));
            tmax = Math.min(tmax, Math.max(t1, t2));
        }
        if (tmax < tmin || tmax < 0) return -1;
        return tmin >= 0 ? tmin : tmax;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gameRenderer == null) return;
        List<SurveyPoint> points = Points.list().points();
        boolean hasHighlight = highlightIndex >= 0 && highlightIndex < points.size();
        if (!visible && !hasHighlight) return;
        if (points.isEmpty()) return;

        Vec3 cam = client.gameRenderer.getMainCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        if (visible) {
            for (SurveyPoint p : points) {
                double x = p.easting();
                double y = p.elevation();
                double z = -p.northing();
                if (cam.distanceToSqr(x, y, z) > 256 * 256) continue;
                box(pose, lines, cam, x, y, z, 1.0f, 1.0f, 1.0f);
                whiskers(pose, lines, cam, x, y, z);
            }
            drawTin(points, cam, pose, lines);
        }

        if (hasHighlight) {
            SurveyPoint h = points.get(highlightIndex);
            double x = h.easting();
            double y = h.elevation();
            double z = -h.northing();
            box(pose, lines, cam, x, y, z, 1.0f, 0.85f, 0.2f);
            whiskers(pose, lines, cam, x, y, z);
        }

        buffers.endBatch(RenderType.lines());
    }

    /**
     * Eight blue rays from the top center of the stake (the point coordinates).
     * Each is 0.25 long and 30 degrees off zenith, spaced at 45 degrees
     * (N, NE, E, SE, S, SW, W, NW).
     */
    private static void whiskers(PoseStack pose, VertexConsumer lines, Vec3 cam,
                                 double x, double y, double z) {
        double dy = WHISKER_LEN * Math.cos(WHISKER_OFF_ZENITH);
        double horiz = WHISKER_LEN * Math.sin(WHISKER_OFF_ZENITH);
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4.0;
            double dx = horiz * Math.sin(ang);
            double dz = horiz * Math.cos(ang);
            line(pose, lines, cam, x, y, z, x + dx, y + dy, z + dz, 0.25f, 0.55f, 1.0f);
        }
    }

    /** White lines for the edges of the shared Delaunay triangulation. */
    private static void drawTin(List<SurveyPoint> points, Vec3 cam, PoseStack pose, VertexConsumer lines) {
        List<int[]> edges = TinSurface.triangulation(points).edges();
        int n = points.size();
        for (int[] e : edges) {
            if (e[0] < 0 || e[0] >= n || e[1] < 0 || e[1] >= n) continue;
            SurveyPoint a = points.get(e[0]);
            SurveyPoint b = points.get(e[1]);
            double ax = a.easting(), ay = a.elevation(), az = -a.northing();
            double bx = b.easting(), by = b.elevation(), bz = -b.northing();
            if (cam.distanceToSqr(ax, ay, az) > 256 * 256 && cam.distanceToSqr(bx, by, bz) > 256 * 256) continue;
            line(pose, lines, cam, ax, ay, az, bx, by, bz);
        }
    }

    /** White 0.1 x 0.5 outline box hanging down from the point. Color is per-call so the hover can be yellow. */
    private static void box(PoseStack pose, VertexConsumer lines, Vec3 cam,
                            double x, double y, double z, float r, float g, float b) {
        double x0 = x - HALF, x1 = x + HALF;
        double y0 = y - HEIGHT, y1 = y;
        double z0 = z - HALF, z1 = z + HALF;
        line(pose, lines, cam, x0, y0, z0, x1, y0, z0, r, g, b);
        line(pose, lines, cam, x1, y0, z0, x1, y0, z1, r, g, b);
        line(pose, lines, cam, x1, y0, z1, x0, y0, z1, r, g, b);
        line(pose, lines, cam, x0, y0, z1, x0, y0, z0, r, g, b);
        line(pose, lines, cam, x0, y1, z0, x1, y1, z0, r, g, b);
        line(pose, lines, cam, x1, y1, z0, x1, y1, z1, r, g, b);
        line(pose, lines, cam, x1, y1, z1, x0, y1, z1, r, g, b);
        line(pose, lines, cam, x0, y1, z1, x0, y1, z0, r, g, b);
        line(pose, lines, cam, x0, y0, z0, x0, y1, z0, r, g, b);
        line(pose, lines, cam, x1, y0, z0, x1, y1, z0, r, g, b);
        line(pose, lines, cam, x1, y0, z1, x1, y1, z1, r, g, b);
        line(pose, lines, cam, x0, y0, z1, x0, y1, z1, r, g, b);
    }

    private static void line(PoseStack pose, VertexConsumer lines, Vec3 cam,
                             double x1, double y1, double z1, double x2, double y2, double z2) {
        line(pose, lines, cam, x1, y1, z1, x2, y2, z2, 1.0f, 1.0f, 1.0f);
    }

    private static void line(PoseStack pose, VertexConsumer lines, Vec3 cam,
                             double x1, double y1, double z1, double x2, double y2, double z2,
                             float r, float g, float b) {
        float dx = (float) (x2 - x1);
        float dy = (float) (y2 - y1);
        float dz = (float) (z2 - z1);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4f) return;
        float nx = dx / len, ny = dy / len, nz = dz / len;
        var poseEntry = pose.last();
        lines.addVertex(poseEntry, (float) (x1 - cam.x), (float) (y1 - cam.y), (float) (z1 - cam.z))
                .setColor(r, g, b, 1.0f)
                .setNormal(poseEntry, nx, ny, nz)
                ;
        lines.addVertex(poseEntry, (float) (x2 - cam.x), (float) (y2 - cam.y), (float) (z2 - cam.z))
                .setColor(r, g, b, 1.0f)
                .setNormal(poseEntry, nx, ny, nz)
                ;
    }

    public static void tick(Minecraft client) {
        // Overlay only. Boxes and TIN lines are drawn in the render event.
    }
}
