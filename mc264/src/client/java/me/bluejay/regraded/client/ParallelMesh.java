package me.bluejay.regraded.client;

import me.bluejay.regraded.core.BitColumns;
import me.bluejay.regraded.core.BitGrid;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Builds the continuous-surface mesh off the render thread.
 * The render thread only submits the finished buffer.
 */
public final class ParallelMesh {
    private static final ForkJoinPool POOL = new ForkJoinPool(
            Math.max(2, Runtime.getRuntime().availableProcessors() - 1));
    private static final AtomicReference<List<float[]>> READY = new AtomicReference<>(List.of());
    private static volatile boolean building;

    private ParallelMesh() {}

    /** Kick a rebuild if one is not already running. */
    public static void request(Vec3 cam) {
        if (building) return;
        building = true;
        POOL.submit(() -> {
            try {
                READY.set(build(cam));
            } finally {
                building = false;
            }
        });
    }

    /** Finished quads from the last completed build. Empty until the first finishes. */
    public static List<float[]> ready() {
        return READY.get();
    }

    private static List<float[]> build(Vec3 cam) {
        List<Map.Entry<Long, BitGrid>> visible = new ArrayList<>();
        for (Map.Entry<Long, BitGrid> e : BitColumns.entries()) {
            long key = e.getKey();
            int bx = BitColumns.unpackX(key);
            int by = BitColumns.unpackY(key);
            int bz = BitColumns.unpackZ(key);
            if (cam.distanceToSqr(bx + 0.5, by + 0.5, bz + 0.5) > 32 * 32) continue;
            if (!e.getValue().continuous()) continue;
            visible.add(e);
        }
        // Parallel walk of the visible set
        return POOL.submit(() ->
                visible.parallelStream().map(e -> quad(cam, e)).toList()
        ).join();
    }

    private static float[] quad(Vec3 cam, Map.Entry<Long, BitGrid> e) {
        long key = e.getKey();
        int bx = BitColumns.unpackX(key);
        int by = BitColumns.unpackY(key);
        int bz = BitColumns.unpackZ(key);
        BitGrid g = e.getValue();
        float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
        float x0 = bx - cx, z0 = bz - cz;
        float x1 = x0 + 1, z1 = z0 + 1;
        float y00 = by + g.e00() - cy;
        float y10 = by + g.e10() - cy;
        float y01 = by + g.e01() - cy;
        float y11 = by + g.e11() - cy;
        int mat = g.get(0, 0, 0);
        float r = ((mat >> 16) & 0xFF) / 255f;
        float gg = ((mat >> 8) & 0xFF) / 255f;
        float b = (mat & 0xFF) / 255f;
        if (mat < 0x100) { r = 0.8f; gg = 0.8f; b = 0.8f; }
        // 6 vertices × (x,y,z,r,g,b)
        return new float[] {
                x0, y00, z0, r, gg, b,
                x1, y10, z0, r, gg, b,
                x1, y11, z1, r, gg, b,
                x0, y00, z0, r, gg, b,
                x1, y11, z1, r, gg, b,
                x0, y01, z1, r, gg, b
        };
    }
}
