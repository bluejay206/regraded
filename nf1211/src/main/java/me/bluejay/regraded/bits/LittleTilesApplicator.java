package me.bluejay.regraded.bits;

import net.minecraft.core.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Soft-dependency applicator for LittleTiles (NeoForge 1.21.1).
 *
 * Real API (CreativeMD/LittleTiles 1.21):
 *   BETiles.updateTiles(Consumer<BlockEntityInteractor>)
 *   interactor.noneStructureTiles() -> ParentCollection
 *   collection.add(LittleElement, LittleBox)
 *   collection.exclude(LittleGrid, List<LittleBox>)   // cut
 *
 * Grid size 16 matches the bit resolution used by the regrade path.
 */
public final class LittleTilesApplicator implements BitApplicator {
    private static final Logger LOGGER = LoggerFactory.getLogger("regraded");
    private static final int GRID = 16;
    private static final int WHITE = 0xFFFFFFFF;

    private boolean resolved;
    private boolean available;
    private String lastFailure = "";

    private Class<?> beTilesClass;
    private Class<?> littleBoxClass;
    private Class<?> littleElementClass;
    private Class<?> littleTileClass;
    private Class<?> littleGridClass;
    private Class<?> blockTileClass;
    private Class<?> interactorClass;
    private Class<?> parentCollectionClass;

    private Object grid16;
    private Constructor<?> boxCtor;
    private Constructor<?> elementCtor;
    private Constructor<?> tileCtor;
    private Method updateTiles;
    private Method noneStructureTiles;
    private Method collectionAdd;
    private Method collectionExclude;
    private Method convertTo;
    private Method getStateByAttribute;

    // Batch: collect all boxes for one column, apply in a single updateTiles.
    private Level batchWorld;
    private BlockPos batchPos;
    private Object batchBE;
    private final List<Object> pendingAdds = new ArrayList<>();
    private final List<Object> pendingCuts = new ArrayList<>();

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
            littleBoxClass = Class.forName("team.creative.littletiles.common.math.box.LittleBox");
            littleElementClass = Class.forName("team.creative.littletiles.common.block.little.element.LittleElement");
            littleTileClass = Class.forName("team.creative.littletiles.common.block.little.tile.LittleTile");
            littleGridClass = Class.forName("team.creative.littletiles.common.grid.LittleGrid");
            blockTileClass = Class.forName("team.creative.littletiles.common.block.mc.BlockTile");
            interactorClass = Class.forName("team.creative.littletiles.common.block.entity.BETiles$BlockEntityInteractor");
            parentCollectionClass = Class.forName("team.creative.littletiles.common.block.little.tile.parent.ParentCollection");

            Method gridGet = littleGridClass.getMethod("get", int.class);
            grid16 = gridGet.invoke(null, GRID);

            boxCtor = littleBoxClass.getConstructor(int.class, int.class, int.class, int.class, int.class, int.class);
            elementCtor = littleElementClass.getConstructor(BlockState.class, int.class);
            tileCtor = littleTileClass.getConstructor(BlockState.class, int.class, littleBoxClass);

            updateTiles = beTilesClass.getMethod("updateTiles", Consumer.class);
            noneStructureTiles = interactorClass.getMethod("noneStructureTiles");
            collectionAdd = parentCollectionClass.getMethod("add", littleElementClass, littleBoxClass);
            collectionExclude = parentCollectionClass.getMethod("exclude", littleGridClass, List.class);
            convertTo = beTilesClass.getMethod("convertTo", littleGridClass);
            getStateByAttribute = blockTileClass.getMethod("getStateByAttribute", Level.class, BlockPos.class, int.class);

            available = true;
            LOGGER.info("LittleTiles API resolved.");
        } catch (Throwable t) {
            available = false;
            lastFailure = t.getClass().getSimpleName() + ": " + t.getMessage();
            LOGGER.warn("LittleTiles API not resolved: {}", lastFailure);
        }
    }

    @Override
    public boolean setBit(Level world, BlockPos pos, int x, int y, int z, BlockState material) {
        resolve();
        if (!available) return false;
        try {
            Object box = boxCtor.newInstance(x, y, z, x + 1, y + 1, z + 1);
            Object element = elementCtor.newInstance(material, WHITE);
            if (batchWorld != null && batchPos != null && batchPos.equals(pos)) {
                pendingAdds.add(new Object[]{element, box});
                return true;
            }
            Object be = ensureBE(world, pos);
            if (be == null) return false;
            updateTiles.invoke(be, (Consumer<Object>) interactor -> {
                try {
                    Object collection = noneStructureTiles.invoke(interactor);
                    collectionAdd.invoke(collection, element, box);
                } catch (Exception e) {
                    lastFailure = e.getClass().getSimpleName() + ": " + e.getMessage();
                }
            });
            return lastFailure.isEmpty();
        } catch (Throwable t) {
            lastFailure = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        }
    }

    @Override
    public boolean clearBit(Level world, BlockPos pos, int x, int y, int z) {
        resolve();
        if (!available) return false;
        try {
            Object cutter = boxCtor.newInstance(x, y, z, x + 1, y + 1, z + 1);
            if (batchWorld != null && batchPos != null && batchPos.equals(pos)) {
                pendingCuts.add(cutter);
                return true;
            }
            Object be = world.getBlockEntity(pos);
            if (be == null || !beTilesClass.isInstance(be)) return false;
            List<Object> cutters = new ArrayList<>();
            cutters.add(cutter);
            updateTiles.invoke(be, (Consumer<Object>) interactor -> {
                try {
                    Object collection = noneStructureTiles.invoke(interactor);
                    collectionExclude.invoke(collection, grid16, cutters);
                } catch (Exception e) {
                    lastFailure = e.getClass().getSimpleName() + ": " + e.getMessage();
                }
            });
            return lastFailure.isEmpty();
        } catch (Throwable t) {
            lastFailure = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        }
    }

    @Override
    public void beginBatch(Level world, BlockPos pos) {
        resolve();
        if (!available) return;
        try {
            batchWorld = world;
            batchPos = pos;
            batchBE = ensureBE(world, pos);
            pendingAdds.clear();
            pendingCuts.clear();
            lastFailure = "";
        } catch (Throwable t) {
            lastFailure = t.getClass().getSimpleName() + ": " + t.getMessage();
            batchWorld = null;
            batchPos = null;
            batchBE = null;
        }
    }

    @Override
    public void endBatch() {
        if (batchBE == null) {
            batchWorld = null;
            batchPos = null;
            return;
        }
        try {
            Object be = batchBE;
            List<Object> adds = new ArrayList<>(pendingAdds);
            List<Object> cuts = new ArrayList<>(pendingCuts);
            updateTiles.invoke(be, (Consumer<Object>) interactor -> {
                try {
                    Object collection = noneStructureTiles.invoke(interactor);
                    for (Object pair : adds) {
                        Object[] p = (Object[]) pair;
                        collectionAdd.invoke(collection, p[0], p[1]);
                    }
                    if (!cuts.isEmpty()) {
                        collectionExclude.invoke(collection, grid16, cuts);
                    }
                } catch (Exception e) {
                    lastFailure = e.getClass().getSimpleName() + ": " + e.getMessage();
                }
            });
        } catch (Throwable t) {
            lastFailure = t.getClass().getSimpleName() + ": " + t.getMessage();
        } finally {
            batchWorld = null;
            batchPos = null;
            batchBE = null;
            pendingAdds.clear();
            pendingCuts.clear();
        }
    }

    private Object ensureBE(Level world, BlockPos pos) throws Exception {
        Object be = world.getBlockEntity(pos);
        if (be != null && beTilesClass.isInstance(be)) return be;
        BlockState tileState = (BlockState) getStateByAttribute.invoke(null, world, pos, 0);
        world.setBlock(pos, tileState, 3);
        be = world.getBlockEntity(pos);
        if (be != null && beTilesClass.isInstance(be)) {
            convertTo.invoke(be, grid16);
        }
        return be;
    }
}
