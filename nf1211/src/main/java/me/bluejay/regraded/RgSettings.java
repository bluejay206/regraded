package me.bluejay.regraded;

/**
 * Runtime settings for ReGraded. Held in memory; not persisted yet.
 */
public final class RgSettings {
    /** When true, the V key also adds a ReGraded node at the player. Off by default
     *  so LevelHeaded shot saves do not pollute the point list. */
    private static boolean addNodeOnShot = false;

    /** When true, Add Node snaps the hit to the block center (x.5, y.0, z.5).
     *  Off by default so nodes land on the exact raycast location. */
    private static boolean snapToBlock = false;

    /** When true, status messages are sent. Off for silent gameplay. */
    private static boolean verbose = true;

    private RgSettings() {}

    public static boolean addNodeOnShot() { return addNodeOnShot; }

    public static void setAddNodeOnShot(boolean value) { addNodeOnShot = value; }

    public static void toggleAddNodeOnShot() { addNodeOnShot = !addNodeOnShot; }

    public static boolean snapToBlock() { return snapToBlock; }

    public static void setSnapToBlock(boolean value) { snapToBlock = value; }

    public static void toggleSnapToBlock() { snapToBlock = !snapToBlock; }

    public static boolean verbose() { return verbose; }
    public static void setVerbose(boolean value) { verbose = value; }
    public static void toggleVerbose() { verbose = !verbose; }

    public enum BakeMethod { AUTO, CUDA, SHADER }

    /** Preferred bake backend. AUTO uses CUDA when the runtime is present, else shader. */
    private static BakeMethod bakeMethod = BakeMethod.AUTO;

    public static BakeMethod bakeMethod() { return bakeMethod; }
    public static void setBakeMethod(BakeMethod value) { bakeMethod = value == null ? BakeMethod.AUTO : value; }
    public static void cycleBakeMethod() {
        BakeMethod[] v = BakeMethod.values();
        bakeMethod = v[(bakeMethod.ordinal() + 1) % v.length];
    }

    public enum BitResolution { R2(2), R4(4), R8(8), R16(16);
        public final int bits;
        BitResolution(int bits) { this.bits = bits; }
    }

    /** Bits per block edge. 16 is the C&B/LittleTiles default; coarser is faster. */
    private static BitResolution bitResolution = BitResolution.R16;

    public static BitResolution bitResolution() { return bitResolution; }
    public static int bits() { return bitResolution.bits; }
    public static void setBitResolution(BitResolution value) { bitResolution = value == null ? BitResolution.R16 : value; }
    public static void cycleBitResolution() {
        BitResolution[] v = BitResolution.values();
        bitResolution = v[(bitResolution.ordinal() + 1) % v.length];
    }
}
