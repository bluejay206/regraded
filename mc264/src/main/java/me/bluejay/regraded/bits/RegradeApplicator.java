package me.bluejay.regraded.bits;

import me.bluejay.regraded.core.BitColumns;
import me.bluejay.regraded.core.BitGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Standalone bit applicator. Writes into BitColumns so the mesh can draw
 * the surface without C&B or LittleTiles. Installed when neither is present.
 */
public final class RegradeApplicator implements BitApplicator {
    private BlockPos batchPos;
    private BitGrid batch;

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean setBit(Level world, BlockPos blockPos, int x, int y, int z, BlockState material) {
        BitGrid grid = BitColumns.getOrCreate(blockPos.getX(), blockPos.getY(), blockPos.getZ(), 16);
        int mat = material == null ? 0xFFCCCCCC : mapColor(material);
        grid.set(x, y, z, mat);
        return true;
    }

    @Override
    public boolean clearBit(Level world, BlockPos blockPos, int x, int y, int z) {
        BitGrid grid = BitColumns.get(blockPos.getX(), blockPos.getY(), blockPos.getZ());
        if (grid == null) return false;
        grid.set(x, y, z, 0);
        return true;
    }

    @Override
    public void beginBatch(Level world, BlockPos blockPos) {
        batchPos = blockPos;
        batch = BitColumns.getOrCreate(blockPos.getX(), blockPos.getY(), blockPos.getZ(), 16);
    }

    @Override
    public void endBatch() {
        batchPos = null;
        batch = null;
    }

    private static int mapColor(BlockState mat) {
        var color = mat.getBlock().defaultMapColor();
        if (color == null) return 0xFFCCCCCC;
        int rgb = color.col;
        return 0xFF000000 | rgb;
    }

    /** Clear all modified columns so the world reverts to vanilla. */
    public static void flush() {
        me.bluejay.regraded.core.BitColumns.clear();
    }
}
