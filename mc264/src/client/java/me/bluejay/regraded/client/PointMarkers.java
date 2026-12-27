package me.bluejay.regraded.client;

import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Point markers for 26.4. Particles are the stable path.
 * Line geometry through submitCustomGeometry needs a padded vertex
 * format that the current lines() type rejects.
 */
public final class PointMarkers {

    private static boolean visible;
    private static int highlightIndex = -1;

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
        // Particles are spawned from tick.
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

    public static void tick(Minecraft client) {
        if (client.level == null || client.player == null) return;
        List<SurveyPoint> points = Points.list().points();
        Vec3 cam = client.player.getEyePosition();
        if (visible) {
            for (SurveyPoint p : points) {
                double x = p.easting(), y = p.elevation(), z = -p.northing();
                if (cam.distanceToSqr(x, y, z) > 128 * 128) continue;
                client.level.addParticle(new DustParticleOptions(0xFF4488FF, 1.2f), x, y, z, 0, 0, 0);
            }
        }
        if (highlightIndex >= 0 && highlightIndex < points.size()) {
            SurveyPoint h = points.get(highlightIndex);
            client.level.addParticle(new DustParticleOptions(0xFFFFD900, 1.5f),
                    h.easting(), h.elevation(), -h.northing(), 0, 0, 0);
        }
    }
}
