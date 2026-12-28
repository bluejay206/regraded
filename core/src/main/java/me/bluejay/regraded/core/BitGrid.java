package me.bluejay.regraded.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A sub-block grid for one column. Pure Java. Resolution is 2, 4, 8, or 16.
 * Material 0 is air. The mesh is a list of exposed faces for the renderer.
 */
public final class BitGrid {

    public final int resolution;
    public final int size;
    private final int[] material;
    private java.util.List<Face> cachedFaces;

    public BitGrid(int resolution) {
        if (resolution != 2 && resolution != 4 && resolution != 8 && resolution != 16) {
            throw new IllegalArgumentException("resolution must be 2, 4, 8, or 16");
        }
        this.resolution = resolution;
        this.size = resolution * resolution * resolution;
        this.material = new int[size];
    }

    public int get(int x, int y, int z) {
        return material[index(x, y, z)];
    }

    public void set(int x, int y, int z, int mat) {
        material[index(x, y, z)] = mat;
        cachedFaces = null;
    }

    public void fill(int mat) {
        for (int i = 0; i < size; i++) material[i] = mat;
    }

    public void clear() {
        for (int i = 0; i < size; i++) material[i] = 0;
    }

    /** Fill bits from the bottom up to the given local height (0..resolution). */
    public void fillTo(int height, int mat) {
        int h = Math.max(0, Math.min(resolution, height));
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < resolution; x++) {
                for (int z = 0; z < resolution; z++) {
                    set(x, y, z, mat);
                }
            }
        }
    }

    private int index(int x, int y, int z) {
        return (y * resolution + z) * resolution + x;
    }

    /**
     * Exposed faces. Each face is six floats: x0,y0,z0, x1,y1,z1 in local
     * 0..1 space, plus a face id (0=+Y, 1=-Y, 2=+X, 3=-X, 4=+Z, 5=-Z)
     * and the material. The renderer turns these into quads.
     */
    public List<Face> faces() {
        if (cachedFaces != null) return cachedFaces;
        List<Face> out = new ArrayList<>();
        float step = 1.0f / resolution;
        for (int y = 0; y < resolution; y++) {
            for (int z = 0; z < resolution; z++) {
                for (int x = 0; x < resolution; x++) {
                    int mat = get(x, y, z);
                    if (mat == 0) continue;
                    float x0 = x * step, y0 = y * step, z0 = z * step;
                    float x1 = x0 + step, y1 = y0 + step, z1 = z0 + step;
                    if (y == resolution - 1 || get(x, y + 1, z) == 0)
                        out.add(new Face(x0, y1, z0, x1, y1, z1, 0, mat));
                    if (y == 0 || get(x, y - 1, z) == 0)
                        out.add(new Face(x0, y0, z0, x1, y0, z1, 1, mat));
                    if (x == resolution - 1 || get(x + 1, y, z) == 0)
                        out.add(new Face(x1, y0, z0, x1, y1, z1, 2, mat));
                    if (x == 0 || get(x - 1, y, z) == 0)
                        out.add(new Face(x0, y0, z0, x0, y1, z1, 3, mat));
                    if (z == resolution - 1 || get(x, y, z + 1) == 0)
                        out.add(new Face(x0, y0, z1, x1, y1, z1, 4, mat));
                    if (z == 0 || get(x, y, z - 1) == 0)
                        out.add(new Face(x0, y0, z0, x1, y1, z0, 5, mat));
                }
            }
        }
        cachedFaces = out;
        return out;
    }

    public record Face(float x0, float y0, float z0, float x1, float y1, float z1, int face, int material) {}

    /**
     * Continuous surface from four corner elevations (local 0..1).
     * Emits two triangles that follow the TIN exactly, no bit steps.
     */
    public void surfaceQuad(float e00, float e10, float e01, float e11, int mat) {
        clear();
        // Store the four corners in the first four bits as a signal.
        // The renderer checks for this and draws a continuous quad.
        set(0, 0, 0, mat);
        // Encode elevations as material on a sentinel. Simpler: just
        // keep the elevations on the grid object.
        this.e00 = e00; this.e10 = e10; this.e01 = e01; this.e11 = e11;
        this.continuous = true;
        cachedFaces = null;
    }

    public boolean continuous() { return continuous; }
    public float e00() { return e00; }
    public float e10() { return e10; }
    public float e01() { return e01; }
    public float e11() { return e11; }

    private boolean continuous;
    private float e00, e10, e01, e11;
}
