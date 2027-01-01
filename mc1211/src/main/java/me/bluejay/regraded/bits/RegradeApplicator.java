package me.bluejay.regraded.bits;

import me.bluejay.regraded.core.BitColumns;
import me.bluejay.regraded.core.BitGrid;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Standalone applicator for 1.21.1 (Yarn). Writes into BitColumns. */
public final class RegradeApplicator implements BitApplicator {
    @Override public boolean isAvailable() { return true; }

    @Override
    public boolean setBit(World world, BlockPos pos, int x, int y, int z, BlockState material) {
        BitGrid grid = BitColumns.getOrCreate(pos.getX(), pos.getY(), pos.getZ(), 16);
        grid.set(x, y, z, material == null ? 0xFFCCCCCC : 0xFFCCCCCC);
        return true;
    }

    @Override
    public boolean clearBit(World world, BlockPos pos, int x, int y, int z) {
        BitGrid grid = BitColumns.get(pos.getX(), pos.getY(), pos.getZ());
        if (grid == null) return false;
        grid.set(x, y, z, 0);
        return true;
    }

    /** Clear all modified columns so the world reverts to vanilla. */
    public static void flush() {
        me.bluejay.regraded.core.BitColumns.clear();
    }
}
