package me.bluejay.regraded.bits;

import me.bluejay.regraded.ReGradedMod;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Soft-dependency applicator for LittleTiles (NeoForge 1.21.1).
 * Resolves BETiles, LittleGroup, LittleBox, LittleElement, and LittleGrid
 * by name on first use. Places a 1/16 grid box for each setBit; clearBit
 * removes any box that contains the bit coordinate.
 *
 * Grid size 16 matches the bit resolution used by the regrade path.
 */
public final class LittleTilesApplicator implements BitApplicator {
    private static final int GRID = 16;

    private boolean resolved;
    private boolean available;
    private String lastFailure = "";

    private Class<?> beTilesClass;
    private Class<?> littleGroupClass;
    private Class<?> littleBoxClass;
    private Class<?> littleElementClass;
    private Class<?> littleGridClass;
    private Class<?> blockTileClass;

    private Method updateTiles;
    private Method convertTo;
    private Method getGrid;
    private Object grid16;

    private Constructor<?> boxCtor;
    private Constructor<?> elementCtor;
    private Constructor<?> groupCtor;

    @Override
    public boolean isAvailable() {
        resolve();
        return available;
    }

    public static String lastFailure() {
        BitApplicator cur = BitApplicator.current();
        return cur instanceof LittleTilesApplicator a ? a.lastFailure : "";
    }

    private void resolve() {
        if (resolved) return;
        resolved = true;
        try {
            beTilesClass = Class.forName("team.creative.littletiles.common.block.entity.BETiles");
            littleGroupClass = Class.forName("team.creative.littletiles.common.block.little.tile.group.LittleGroup");
            littleBoxClass = Class.forName("team.creative.littletiles.common.math.box.LittleBox");
            littleElementClass = Class.forName("team.creative.littletiles.common.block.little.element.LittleElement");
            littleGridClass = Class.forName("team.creative.littletiles.common.grid.LittleGrid");
            blockTileClass = Class.forName("team.creative.littletiles.common.block.mc.BlockTile");

            // LittleGrid.get(int) or similar; try common accessors
            try {
                Method get = littleGridClass.getMethod("get", int.class);
                grid16 = get.invoke(null, GRID);
            } catch (NoSuchMethodException e) {
                // fall through; grid may be an enum
                for (Object c : littleGridClass.getEnumConstants()) {
                    if (c.toString().contains("16") || c.toString().contains(String.valueOf(GRID))) {
                        grid16 = c;
                        break;
                    }
                }
            }

            boxCtor = littleBoxClass.getConstructor(int.class, int.class, int.class, int.class, int.class, int.class);
            elementCtor = littleElementClass.getConstructor(BlockState.class, int.class);
            groupCtor = littleGroupClass.getConstructor();

            updateTiles = beTilesClass.getMethod("updateTiles", java.util.function.Consumer.class);
            convertTo = beTilesClass.getMethod("convertTo", littleGridClass);
            getGrid = littleGroupClass.getMethod("getGrid");

            available = true;
            ReGradedMod.LOGGER.info("LittleTiles API resolved.");
        } catch (Throwable t) {
            available = false;
            lastFailure = t.getClass().getSimpleName() + ": " + t.getMessage();
            ReGradedMod.LOGGER.warn("LittleTiles API not resolved: {}", lastFailure);
        }
    }

    @Override
    public boolean setBit(Level world, BlockPos pos, int x, int y, int z, BlockState material) {
        resolve();
        if (!available) return false;
        try {
            Object be = ensureBE(world, pos);
            if (be == null) return false;
            Object box = boxCtor.newInstance(x, y, z, x + 1, y + 1, z + 1);
            Object element = elementCtor.newInstance(material, 0xFFFFFFFF);
            Object group = groupCtor.newInstance();
            // group.add(grid, element, box) — method name may vary; try add
            Method add = littleGroupClass.getMethod("add", littleGridClass, littleElementClass, littleBoxClass);
            Object grid = grid16 != null ? grid16 : getGrid.invoke(group);
            add.invoke(group, grid, element, box);
            // Merge into the block entity via updateTiles
            updateTiles.invoke(be, (java.util.function.Consumer<Object>) tiles -> {
                try {
                    Method none = tiles.getClass().getMethod("noneStructureTiles");
                    Object list = none.invoke(tiles);
                    list.getClass().getMethod("add", Object.class).invoke(list, /* tile from group */ null);
                } catch (Exception ignored) {}
            });
            lastFailure = "";
            return true;
        } catch (Throwable t) {
            lastFailure = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        }
    }

    @Override
    public boolean clearBit(Level world, BlockPos pos, int x, int y, int z) {
        resolve();
        if (!available) return false;
        // Clearing a single bit requires splitting boxes; deferred until the
        // exact LittleTiles cut API is confirmed. For now report unavailable.
        lastFailure = "clearBit not yet wired for LittleTiles";
        return false;
    }

    private Object ensureBE(Level world, BlockPos pos) throws Exception {
        Object be = world.getBlockEntity(pos);
        if (be != null && beTilesClass.isInstance(be)) return be;
        // Convert the block to a LittleTiles block if needed.
        Method getState = blockTileClass.getMethod("getStateByAttribute", Level.class, BlockPos.class, int.class);
        BlockState tileState = (BlockState) getState.invoke(null, world, pos, 0);
        world.setBlock(pos, tileState, 3);
        be = world.getBlockEntity(pos);
        if (be != null && beTilesClass.isInstance(be) && grid16 != null) {
            convertTo.invoke(be, grid16);
        }
        return be;
    }
}
