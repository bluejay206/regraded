package me.bluejay.regraded.regrade;

import me.bluejay.regraded.RgSettings;
import me.bluejay.regraded.core.Delaunay;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import me.bluejay.regraded.core.TinSurface;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Tick-driven column queue. Regrade work is enqueued and drained a few
 * columns per server tick so C&B's mutator buffer stays empty between
 * targets. Each column opens one batch, writes its bits, and closes it
 * before the next column starts.
 *
 * Continuity across block boundaries is handled inline inside Regrade.column,
 * so the queue only drives primary (x,z) columns.
 *
 * Triangle jobs carry a clip so bits outside the TIN edges are skipped.
 * Chunk-surface jobs carry a TinClip that tests against every triangle.
 */
public final class RegradeQueue {
    private static final int COLUMNS_PER_TICK = 4;
    private static final Queue<Job> QUEUE = new ArrayDeque<>();
    private static final Set<String> ENQUEUED = new HashSet<>();
    private static boolean registered;
    private static int written;
    private static ServerPlayer reporter;

    private RegradeQueue() {}

    public static int size() { return QUEUE.size(); }
    public static boolean isEmpty() { return QUEUE.isEmpty(); }

    public static void enqueueColumn(ServerLevel world, int x, int z, ServerPlayer reporter) {
        captureOffhand(reporter);
        add(world, x, z, null);
        RegradeQueue.reporter = reporter;
        ensureRegistered();
    }

    public static void enqueueChunk(ServerLevel world, ChunkPos chunk, ServerPlayer reporter) {
        captureOffhand(reporter);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                add(world, (chunk.x() << 4) + x, (chunk.z() << 4) + z, null);
            }
        }
        RegradeQueue.reporter = reporter;
        ensureRegistered();
    }

    /**
     * Queue columns in the chunk that intersect the TIN. Whole blocks whose
     * footprint lies completely outside every triangle are skipped. Bits
     * outside the TIN are skipped by the TinClip.
     * Returns the number of columns queued.
     */
    public static int enqueueChunkSurfaces(ServerLevel world, ChunkPos chunk, ServerPlayer reporter) {
        captureOffhand(reporter);
        List<SurveyPoint> pts = Points.list().points();
        if (pts.size() < 3) return 0;
        Delaunay d = TinSurface.triangulation(pts);
        TinClip clip = new TinClip(d);
        int baseX = chunk.x() << 4;
        int baseZ = chunk.z() << 4;
        int queued = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = baseX + x;
                int wz = baseZ + z;
                if (!blockIntersectsTin(clip, wx, wz)) continue;
                add(world, wx, wz, clip);
                queued++;
            }
        }
        RegradeQueue.reporter = reporter;
        ensureRegistered();
        return queued;
    }

    /** True if any corner or the center of the block is inside the TIN. */
    private static boolean blockIntersectsTin(TinClip clip, int x, int z) {
        double[] xs = {x, x + 1, x + 0.5};
        double[] zs = {z, z + 1, z + 0.5};
        for (double ex : xs) {
            for (double ez : zs) {
                if (clip.contains(ex, -ez)) return true;
            }
        }
        return false;
    }

    /**
     * Queue columns covering the TIN triangle that contains (easting, northing).
     * Bits outside the triangle edges are skipped.
     * Returns the number of columns queued, or -1 if no triangle contains the point.
     */
    public static int enqueueTriangle(ServerLevel world, double easting, double northing, ServerPlayer reporter) {
        captureOffhand(reporter);
        List<SurveyPoint> pts = Points.list().points();
        Delaunay d = TinSurface.triangulation(pts);
        Delaunay.Triangle t = d.triangleAt(easting, northing);
        if (t == null) return -1;

        SurveyPoint pa = pts.get(t.a());
        SurveyPoint pb = pts.get(t.b());
        SurveyPoint pc = pts.get(t.c());
        TriangleClip clip = new TriangleClip(
                pa.easting(), pa.northing(),
                pb.easting(), pb.northing(),
                pc.easting(), pc.northing());

        int minX = (int) Math.floor(Math.min(pa.easting(), Math.min(pb.easting(), pc.easting())));
        int maxX = (int) Math.floor(Math.max(pa.easting(), Math.max(pb.easting(), pc.easting())));
        int minZ = (int) Math.floor(Math.min(-pa.northing(), Math.min(-pb.northing(), -pc.northing())));
        int maxZ = (int) Math.floor(Math.max(-pa.northing(), Math.max(-pb.northing(), -pc.northing())));

        int queued = 0;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                double ce = x + 0.5;
                double cn = -(z + 0.5);
                if (!clip.contains(ce, cn)) continue;
                add(world, x, z, clip);
                queued++;
            }
        }
        RegradeQueue.reporter = reporter;
        ensureRegistered();
        return queued;
    }

    private static void add(ServerLevel world, int x, int z, Clip clip) {
        String key = x + "," + z + (clip == null ? "" : ":c");
        if (!ENQUEUED.add(key)) return;
        QUEUE.add(new Job(world, x, z, clip));
    }

    public static void clear() {
        QUEUE.clear();
        ENQUEUED.clear();
        written = 0;
    }

    private static void ensureRegistered() {
        if (registered) return;
        registered = true;
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
    }

    private static void tick(MinecraftServer server) {
        if (QUEUE.isEmpty()) return;
        if (written == 0) Regrade.resetStats();
        int done = 0;
        while (!QUEUE.isEmpty() && done < COLUMNS_PER_TICK) {
            Job job = QUEUE.poll();
            try {
                written += Regrade.column(job.world, job.x, job.z, job.clip);
            } catch (Exception e) {
                if (reporter != null) {
                    reporter.sendSystemMessage(Component.literal(
                            "Regrade error at " + job.x + "," + job.z + ": " + e.getMessage()));
                }
            }
            done++;
        }
        if (QUEUE.isEmpty() && reporter != null) {
            String range = Regrade.elevationRange();
            String fail = Regrade.failure();
            String src = TinSurface.lastSource();
            String msg = "Regrade complete (" + written + " bits) [" + src + "]" + range
                    + (fail.isEmpty() ? "" : " [" + fail + "]") + ".";
            if (RgSettings.verbose()) reporter.sendSystemMessage(Component.literal(msg));
            written = 0;
            ENQUEUED.clear();
            reporter = null;
            Regrade.setMaterialOverride(null);
        }
    }

    private static void captureOffhand(ServerPlayer player) {
        if (player == null) return;
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof BlockItem bi) {
            Regrade.setMaterialOverride(bi.getBlock().defaultBlockState());
        } else {
            Regrade.setMaterialOverride(null);
        }
    }

    private record Job(ServerLevel world, int x, int z, Clip clip) {}

    /** Clip that skips bits outside a region. */
    public interface Clip {
        boolean contains(double easting, double northing);
    }

    /** Axis-aligned barycentric clip for one TIN triangle. */
    public record TriangleClip(double ax, double az, double bx, double bz, double cx, double cz) implements Clip {
        @Override
        public boolean contains(double easting, double northing) {
            double v0x = cx - ax, v0z = cz - az;
            double v1x = bx - ax, v1z = bz - az;
            double v2x = easting - ax, v2z = northing - az;
            double den = v0x * v1z - v1x * v0z;
            if (Math.abs(den) < 1e-12) return false;
            double w1 = (v2x * v1z - v1x * v2z) / den;
            double w2 = (v0x * v2z - v2x * v0z) / den;
            double w0 = 1.0 - w1 - w2;
            double eps = -1e-6;
            return w0 >= eps && w1 >= eps && w2 >= eps;
        }
    }

    /** Clip that accepts a point if it is inside any TIN triangle. */
    public record TinClip(Delaunay triangulation) implements Clip {
        @Override
        public boolean contains(double easting, double northing) {
            return triangulation.triangleAt(easting, northing) != null;
        }
    }
}
