package me.bluejay.regraded.block;

import me.bluejay.regraded.core.BitColumns;
import me.bluejay.regraded.core.BitGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Block that holds a bit grid. Collision follows the filled bits. */
public final class BitBlock extends BaseEntityBlock {
    public BitBlock(Properties props) {
        super(props);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BitBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        BitGrid grid = BitColumns.get(pos.getX(), pos.getY(), pos.getZ());
        if (grid == null) return Shapes.block();
        int res = grid.resolution;
        float step = 1.0f / res;
        VoxelShape shape = Shapes.empty();
        for (int x = 0; x < res; x++) {
            for (int z = 0; z < res; z++) {
                int h = 0;
                for (int y = 0; y < res; y++) {
                    if (grid.get(x, y, z) != 0) h = y + 1;
                    else break;
                }
                if (h > 0) {
                    shape = Shapes.or(shape, Shapes.box(
                            x * step, 0, z * step,
                            (x + 1) * step, h * step, (z + 1) * step));
                }
            }
        }
        return shape.isEmpty() ? Shapes.block() : shape;
    }
}
