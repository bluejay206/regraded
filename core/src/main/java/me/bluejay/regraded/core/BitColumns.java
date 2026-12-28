package me.bluejay.regraded.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory store of BitGrid per column. Key is packed block coordinates.
 * Persistence comes later. This is enough for the 26.4 visual slice.
 */
public final class BitColumns {

    private static final Map<Long, BitGrid> COLUMNS = new ConcurrentHashMap<>();

    private BitColumns() {}

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) | (((long) y & 0xFFF) << 26) | (((long) z & 0x3FFFFFF) << 38);
    }

    public static BitGrid get(int x, int y, int z) {
        return COLUMNS.get(key(x, y, z));
    }

    public static BitGrid getOrCreate(int x, int y, int z, int resolution) {
        return COLUMNS.computeIfAbsent(key(x, y, z), k -> new BitGrid(resolution));
    }

    public static void put(int x, int y, int z, BitGrid grid) {
        COLUMNS.put(key(x, y, z), grid);
    }

    public static void remove(int x, int y, int z) {
        COLUMNS.remove(key(x, y, z));
    }

    public static void clear() {
        COLUMNS.clear();
    }

    public static int size() {
        return COLUMNS.size();
    }

    public static void save(java.nio.file.Path file) throws java.io.IOException {
        java.nio.file.Files.createDirectories(file.getParent());
        try (var out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(java.nio.file.Files.newOutputStream(file)))) {
            out.writeInt(COLUMNS.size());
            for (var e : COLUMNS.entrySet()) {
                out.writeLong(e.getKey());
                BitGrid g = e.getValue();
                out.writeBoolean(g.continuous());
                if (g.continuous()) {
                    out.writeFloat(g.e00());
                    out.writeFloat(g.e10());
                    out.writeFloat(g.e01());
                    out.writeFloat(g.e11());
                    out.writeInt(g.get(0, 0, 0));
                }
            }
        }
    }

    public static void load(java.nio.file.Path file) throws java.io.IOException {
        COLUMNS.clear();
        if (!java.nio.file.Files.exists(file)) return;
        try (var in = new java.io.DataInputStream(new java.io.BufferedInputStream(java.nio.file.Files.newInputStream(file)))) {
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                long key = in.readLong();
                boolean cont = in.readBoolean();
                if (cont) {
                    float e00 = in.readFloat(), e10 = in.readFloat(), e01 = in.readFloat(), e11 = in.readFloat();
                    int mat = in.readInt();
                    BitGrid g = new BitGrid(2);
                    g.surfaceQuad(e00, e10, e01, e11, mat);
                    COLUMNS.put(key, g);
                }
            }
        }
    }

    public static Iterable<Map.Entry<Long, BitGrid>> entries() {
        return COLUMNS.entrySet();
    }

    public static int unpackX(long key) { return (int) (key << 38 >> 38); }
    public static int unpackY(long key) { return (int) (key << 26 >> 52); }
    public static int unpackZ(long key) { return (int) (key >> 38); }
}
