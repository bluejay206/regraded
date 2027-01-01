package me.bluejay.regraded.block;

import me.bluejay.regraded.core.BitColumns;
import me.bluejay.regraded.core.BitGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Looks up the bit grid for this position from BitColumns. */
public final class BitBlockEntity extends BlockEntity {
    public BitBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.BIT_BLOCK_ENTITY, pos, state);
    }

    public BitGrid grid() {
        return BitColumns.get(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
    }
}
