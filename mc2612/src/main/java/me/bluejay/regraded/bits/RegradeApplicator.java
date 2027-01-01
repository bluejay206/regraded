package me.bluejay.regraded.bits;

import me.bluejay.regraded.core.BitColumns;
import me.bluejay.regraded.core.BitGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Standalone applicator for 26.1.2 (Mojang). Writes into BitColumns. */
public final class RegradeApplicator implements BitApplicator {
    @Override public boolean isAvailable() { return true; }

    @Override
    public boolean setBit(Level world, BlockPos pos, int x, int y, int z, BlockState material) {
        BitGrid grid = BitColumns.getOrCreate(pos.getX(), pos.getY(), pos.getZ(), 16);
        int mat = material == null ? 0xFFCCCCCC : 0xFFCCCCCC;
        grid.set(x, y, z, mat);
        return true;
    }

    @Override
    public boolean clearBit(Level world, BlockPos pos, int x, int y, int z) {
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
