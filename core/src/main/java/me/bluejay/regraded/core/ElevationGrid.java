package me.bluejay.regraded.core;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Pre-baked elevation grid produced by the offline CUDA (or CPU) pre-process.
 * When present, TinSurface.elevationAt can sample this instead of the live TIN.
 *
 * File format (little-endian):
 *   int32 magic = 0x52475244 ("RGRD")
 *   int32 version = 1
 *   double originEasting
 *   double originNorthing
 *   double cellSize
 *   int32 width
 *   int32 height
 *   float32[width * height] elevations (row-major, easting fastest)
 *
 * Empty cells are NaN (new bakes) or 0.0 (older bakes). A sample whose
 * corners are all NaN or all 0.0 is treated as no data so the caller can
 * fall back to the live TIN.
 */
public final class ElevationGrid {
    public static final int MAGIC = 0x52475244;

    private final double originEasting;
    private final double originNorthing;
    private final double cellSize;
    private final int width;
    private final int height;
    private final float[] data;

    public static ElevationGrid from(double originEasting, double originNorthing, double cellSize,
                                   int width, int height, float[] data) {
        return new ElevationGrid(originEasting, originNorthing, cellSize, width, height, data);
    }

    private ElevationGrid(double originEasting, double originNorthing, double cellSize,
                          int width, int height, float[] data) {
        this.originEasting = originEasting;
        this.originNorthing = originNorthing;
        this.cellSize = cellSize;
        this.width = width;
        this.height = height;
        this.data = data;
    }

    public static ElevationGrid load(Path path) throws IOException {
        try (DataInputStream in = new DataInputStream(Files.newInputStream(path))) {
            int magic = Integer.reverseBytes(in.readInt());
            if (magic != MAGIC) throw new IOException("bad magic");
            int version = Integer.reverseBytes(in.readInt());
            if (version != 1) throw new IOException("unsupported version");
            double originE = Double.longBitsToDouble(Long.reverseBytes(in.readLong()));
            double originN = Double.longBitsToDouble(Long.reverseBytes(in.readLong()));
            double cell = Double.longBitsToDouble(Long.reverseBytes(in.readLong()));
            int w = Integer.reverseBytes(in.readInt());
            int h = Integer.reverseBytes(in.readInt());
            float[] data = new float[w * h];
            for (int i = 0; i < data.length; i++) {
                data[i] = Float.intBitsToFloat(Integer.reverseBytes(in.readInt()));
            }
            return new ElevationGrid(originE, originN, cell, w, h, data);
        }
    }

    /** Bilinear sample. Returns NaN if outside the grid or the cell is empty. */
    public double elevationAt(double easting, double northing) {
        double fx = (easting - originEasting) / cellSize;
        double fz = (northing - originNorthing) / cellSize;
        int x0 = (int) Math.floor(fx);
        int z0 = (int) Math.floor(fz);
        if (x0 < 0 || z0 < 0 || x0 >= width - 1 || z0 >= height - 1) return Double.NaN;
        float e00 = data[z0 * width + x0];
        float e10 = data[z0 * width + x0 + 1];
        float e01 = data[(z0 + 1) * width + x0];
        float e11 = data[(z0 + 1) * width + x0 + 1];
        if (empty(e00) && empty(e10) && empty(e01) && empty(e11)) return Double.NaN;
        double tx = fx - x0;
        double tz = fz - z0;
        double e0 = e00 * (1 - tx) + e10 * tx;
        double e1 = e01 * (1 - tx) + e11 * tx;
        return e0 * (1 - tz) + e1 * tz;
    }

    private static boolean empty(float v) {
        return Float.isNaN(v) || v == 0.0f;
    }

    public double originEasting() { return originEasting; }
    public double originNorthing() { return originNorthing; }
    public double cellSize() { return cellSize; }
    public int width() { return width; }
    public int height() { return height; }
}
