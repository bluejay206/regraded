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
    private Method updateTilesSecretly;
    private Method updateTilesFull;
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
            updateTilesSecretly = beTilesClass.getMethod("updateTilesSecretly", Consumer.class);
            updateTilesFull = beTilesClass.getMethod("updateTiles");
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
            List<Object> adds = coalesce(pendingAdds);
            List<Object> cuts = coalesceBoxes(pendingCuts);
            // Silently apply all boxes, then one full update at the end.
            updateTilesSecretly.invoke(be, (Consumer<Object>) interactor -> {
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
            updateTilesFull.invoke(be);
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

    /**
     * Merge adjacent same-material 1x1x1 boxes into larger boxes.
     * Groups by element, then for each y-level merges consecutive x,z runs.
     */
    private List<Object> coalesce(List<Object> pairs) throws Exception {
        if (pairs.size() < 2) return pairs;
        // Group by element identity
        java.util.Map<Object, java.util.List<int[]>> byElement = new java.util.LinkedHashMap<>();
        for (Object pair : pairs) {
            Object[] p = (Object[]) pair;
            Object element = p[0];
            Object box = p[1];
            // Extract min from the box via reflection (minX,minY,minZ)
            int minX = (int) littleBoxClass.getField("minX").get(box);
            int minY = (int) littleBoxClass.getField("minY").get(box);
            int minZ = (int) littleBoxClass.getField("minZ").get(box);
            byElement.computeIfAbsent(element, k -> new java.util.ArrayList<>()).add(new int[]{minX, minY, minZ});
        }
        List<Object> result = new java.util.ArrayList<>();
        for (var entry : byElement.entrySet()) {
            Object element = entry.getKey();
            java.util.List<int[]> cells = entry.getValue();
            // Sort by y, x, z
            cells.sort((a, b) -> {
                int c = Integer.compare(a[1], b[1]);
                if (c != 0) return c;
                c = Integer.compare(a[0], b[0]);
                if (c != 0) return c;
                return Integer.compare(a[2], b[2]);
            });
            // Merge consecutive z for same y,x
            int i = 0;
            while (i < cells.size()) {
                int[] start = cells.get(i);
                int y = start[1], x = start[0], z0 = start[2];
                int z1 = z0 + 1;
                int j = i + 1;
                while (j < cells.size() && cells.get(j)[1] == y && cells.get(j)[0] == x && cells.get(j)[2] == z1) {
                    z1++;
                    j++;
                }
                Object box = boxCtor.newInstance(x, y, z0, x + 1, y + 1, z1);
                result.add(new Object[]{element, box});
                i = j;
            }
        }
        return result;
    }

    private List<Object> coalesceBoxes(List<Object> boxes) throws Exception {
        if (boxes.size() < 2) return boxes;
        java.util.List<int[]> cells = new java.util.ArrayList<>();
        for (Object box : boxes) {
            int minX = (int) littleBoxClass.getField("minX").get(box);
            int minY = (int) littleBoxClass.getField("minY").get(box);
            int minZ = (int) littleBoxClass.getField("minZ").get(box);
            cells.add(new int[]{minX, minY, minZ});
        }
        cells.sort((a, b) -> {
            int c = Integer.compare(a[1], b[1]);
            if (c != 0) return c;
            c = Integer.compare(a[0], b[0]);
            if (c != 0) return c;
            return Integer.compare(a[2], b[2]);
        });
        List<Object> result = new java.util.ArrayList<>();
        int i = 0;
        while (i < cells.size()) {
            int[] start = cells.get(i);
            int y = start[1], x = start[0], z0 = start[2];
            int z1 = z0 + 1;
            int j = i + 1;
            while (j < cells.size() && cells.get(j)[1] == y && cells.get(j)[0] == x && cells.get(j)[2] == z1) {
                z1++;
                j++;
            }
            result.add(boxCtor.newInstance(x, y, z0, x + 1, y + 1, z1));
            i = j;
        }
        return result;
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
