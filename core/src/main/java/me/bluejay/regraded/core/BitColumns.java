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

    public static Iterable<Map.Entry<Long, BitGrid>> entries() {
        return COLUMNS.entrySet();
    }

    public static int unpackX(long key) { return (int) (key << 38 >> 38); }
    public static int unpackY(long key) { return (int) (key << 26 >> 52); }
    public static int unpackZ(long key) { return (int) (key >> 38); }
}
