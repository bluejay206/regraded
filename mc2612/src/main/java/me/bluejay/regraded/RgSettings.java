package me.bluejay.regraded;

/**
 * Runtime settings for ReGraded. Held in memory; not persisted yet.
 */
public final class RgSettings {
    /** When true, the V key also adds a ReGraded node at the player. Off by default
     *  so LevelHeaded shot saves do not pollute the point list. */
    private static boolean addNodeOnShot = false;

    private RgSettings() {}

    public static boolean addNodeOnShot() { return addNodeOnShot; }

    public static void setAddNodeOnShot(boolean value) { addNodeOnShot = value; }

    public static void toggleAddNodeOnShot() { addNodeOnShot = !addNodeOnShot; }
}
