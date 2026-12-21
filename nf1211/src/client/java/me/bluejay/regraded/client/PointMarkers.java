package me.bluejay.regraded.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.bluejay.regraded.ReGraded;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ctrl-Z overlay: white particle column at each point, plus TIN edge lines
 * drawn at the surface elevations of the endpoints.
 * Coordinate convention: easting = X, northing = -Z.
 */
@EventBusSubscriber(modid = ReGraded.MOD_ID, value = Dist.CLIENT)
public final class PointMarkers {
    private static boolean visible;

    private PointMarkers() {}

    public static boolean visible() { return visible; }

    public static void toggle() {
        visible = !visible;
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.gui != null) {
            int count = Points.size();
            String msg = visible ? "ReGraded markers on (" + count + " points)" : "ReGraded markers off";
            client.gui.setOverlayMessage(Component.literal(msg), false);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (!visible) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        List<SurveyPoint> pts = Points.list().points();
        if (pts.size() < 2) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack matrices = event.getPoseStack();
        Matrix4f matrix = matrices.last().pose();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        List<int[]> edges = tinEdges(pts);
        for (int[] e : edges) {
            SurveyPoint a = pts.get(e[0]);
            SurveyPoint b = pts.get(e[1]);
            float ax = (float) (a.easting() - cam.x);
            float ay = (float) (a.elevation() - cam.y);
            float az = (float) (-a.northing() - cam.z);
            float bx = (float) (b.easting() - cam.x);
            float by = (float) (b.elevation() - cam.y);
            float bz = (float) (-b.northing() - cam.z);
            float dx = bx - ax, dy = by - ay, dz = bz - az;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-4f) continue;
            float nx = dx / len, ny = dy / len, nz = dz / len;
            lines.addVertex(matrix, ax, ay, az).setColor(1f, 1f, 1f, 0.9f).setNormal(nx, ny, nz);
            lines.addVertex(matrix, bx, by, bz).setColor(1f, 1f, 1f, 0.9f).setNormal(nx, ny, nz);
        }
        buffers.endBatch(RenderType.lines());
    }

    /** Nearest-neighbor edges: each point connects to its two closest neighbors. */
    private static List<int[]> tinEdges(List<SurveyPoint> pts) {
        Set<String> seen = new HashSet<>();
        List<int[]> edges = new ArrayList<>();
        int n = pts.size();
        for (int i = 0; i < n; i++) {
            SurveyPoint p = pts.get(i);
            int n1 = -1, n2 = -1;
            double d1 = Double.MAX_VALUE, d2 = Double.MAX_VALUE;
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

    /** White particle column. */
    public static void tick(Minecraft client) {
        if (!visible || client.level == null || client.player == null) return;
        Vec3 eye = client.player.getEyePosition();
        for (SurveyPoint p : Points.list().points()) {
            double x = p.easting();
            double y = p.elevation();
            double z = -p.northing();
            if (eye.distanceToSqr(x, y, z) > 256 * 256) continue;
            for (int i = 0; i < 4; i++) {
                client.level.addParticle(
                        ParticleTypes.END_ROD,
                        true,
                        x, y + 0.2 + i * 0.4, z,
                        0.0, 0.02, 0.0);
            }
        }
    }
}
