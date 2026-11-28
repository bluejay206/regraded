package me.bluejay.regraded.bits;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;

/**
 * Soft-dependency applicator for Chisels & Bits (Mojang mappings / 26.1.2).
 * Implements BitApplicator so it can be installed at launch.
 * Uses reflection against the mutator API so the project builds without a hard C&B dependency.
 *
 * Reflection is resolved lazily on first use. Do not resolve during onInitialize, and do not
 * load the API through a different classloader: on 26.1.2 everything is on Knot, and a second
 * Class.forName(name, true, otherLoader) or getEntrypointContainers call disturbs C&B's static
 * Holder/config.
 *
 * Batching: beginBatch opens one mutator and calls batch(); setBit/clearBit reuse it;
 * endBatch recalculates mutableStatistics, zeroes light_block, then calls close().
 */
public final class ChiselsAndBitsApplicator implements BitApplicator {
    private static final String MOD_ID = "chiselsandbits";
    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded(MOD_ID);
    private static final int BITS = 16;

    private static Method getInstance;
    private static Method getMutatorFactory;
    private static Method in;
    private static Method overrideInAreaTarget;
    private static Method clearInAreaTarget;
    private static Method batchMethod;
    private static Method batchClose;
    private static Method recalculate;
    private static Field mutableStatisticsField;
    private static Field storageField;
    private static Field lightBlockField;
    private static Class<?> blockInformationClass;
    private static volatile boolean resolved = false;
    private static volatile boolean available = false;
    private static String lastFailure = null;

    private static Object currentMutator;
    private static Object currentBatch;
    private static Level currentWorld;
    private static BlockPos currentPos;

    private static synchronized boolean ensureResolved() {
        if (resolved && available) return true;
        if (!LOADED) {
            resolved = true;
            available = false;
            lastFailure = "C&B mod not loaded";
            return false;
        }
        try {
            Class<?> apiClass = Class.forName("mod.chiselsandbits.api.IChiselsAndBitsAPI");
            getInstance = apiClass.getMethod("getInstance");
            Object api = getInstance.invoke(null);
            if (api == null) {
                lastFailure = "IChiselsAndBitsAPI.getInstance() returned null (API not yet installed)";
                return false;
            }
            getMutatorFactory = apiClass.getMethod("getMutatorFactory");
            Object factory = getMutatorFactory.invoke(api);
            if (factory == null) {
                lastFailure = "getMutatorFactory() returned null";
                return false;
            }
            Class<?> factoryClass = factory.getClass();
            in = factoryClass.getMethod("in", LevelAccessor.class, BlockPos.class);

            Class<?> mutatorClass = Class.forName("mod.chiselsandbits.api.multistate.mutator.world.IWorldAreaMutator");
            blockInformationClass = Class.forName("mod.chiselsandbits.api.blockinformation.BlockInformation");
            overrideInAreaTarget = mutatorClass.getMethod("overrideInAreaTarget", blockInformationClass, Vec3.class);
            clearInAreaTarget = mutatorClass.getMethod("clearInAreaTarget", Vec3.class);
            batchMethod = mutatorClass.getMethod("batch");

            Class<?> batchInterface = Class.forName("mod.chiselsandbits.api.util.IBatchMutation");
            batchClose = batchInterface.getMethod("close");

            Class<?> entityClass = Class.forName("mod.chiselsandbits.block.entities.ChiseledBlockEntity");
            mutableStatisticsField = entityClass.getDeclaredField("mutableStatistics");
            mutableStatisticsField.setAccessible(true);
            storageField = entityClass.getDeclaredField("storage");
            storageField.setAccessible(true);
            Class<?> statsClass = Class.forName("mod.chiselsandbits.block.entities.ChiseledBlockEntity$MutableStatistics");
            Class<?> storageClass = Class.forName("mod.chiselsandbits.api.block.storage.StateEntryStorage");
            recalculate = statsClass.getDeclaredMethod("recalculate", LevelAccessor.class, storageClass, BlockPos.class);
            recalculate.setAccessible(true);
            lightBlockField = statsClass.getDeclaredField("totalLightBlockLevel");
            lightBlockField.setAccessible(true);

            resolved = true;
            available = true;
            lastFailure = null;
            return true;
        } catch (Exception e) {
            lastFailure = "C&B API reflection failed: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            System.err.println("[ReGraded] " + lastFailure);
            return false;
        }
    }

    public static boolean isAvailableStatic() {
        return ensureResolved();
    }

    @Override
    public boolean isAvailable() {
        return isAvailableStatic();
    }

    public static BlockState defaultMaterial() {
        return Blocks.DIRT.defaultBlockState();
    }

    public static String lastFailure() {
        return lastFailure == null ? "" : lastFailure;
    }

    private static Object mutatorFor(Level world, BlockPos blockPos) throws Exception {
        Object api = getInstance.invoke(null);
        Object factory = getMutatorFactory.invoke(api);
        if (factory == null) return null;
        return in.invoke(factory, world, blockPos);
    }

    @Override
    public void beginBatch(Level world, BlockPos blockPos) {
        endBatch();
        if (!ensureResolved()) return;
        try {
            currentMutator = mutatorFor(world, blockPos);
            if (currentMutator == null) {
                lastFailure = "IMutatorFactory.in() returned null";
                return;
            }
            currentBatch = batchMethod.invoke(currentMutator);
            currentWorld = world;
            currentPos = blockPos;
            lastFailure = null;
        } catch (Exception e) {
            lastFailure = describe(e);
            currentMutator = null;
            currentBatch = null;
            currentWorld = null;
            currentPos = null;
        }
    }

    @Override
    public void endBatch() {
        if (currentBatch != null && batchClose != null) {
            recalculateStatistics();
            try {
                batchClose.invoke(currentBatch);
            } catch (Exception e) {
                lastFailure = describe(e);
            }
        }
        currentBatch = null;
        currentMutator = null;
        currentWorld = null;
        currentPos = null;
    }

    /**
     * Recalculate statistics, then zero totalLightBlockLevel so the block
     * reports light_block=0. C&B otherwise derives it from air exposure
     * (totalLightBlockLevel / bits / 15), which shades occluded columns darker.
     */
    private static void recalculateStatistics() {
        if (currentWorld == null || currentPos == null || recalculate == null) return;
        try {
            BlockEntity be = currentWorld.getBlockEntity(currentPos);
            if (be == null) return;
            Object stats = mutableStatisticsField.get(be);
            Object storage = storageField.get(be);
            if (stats == null || storage == null) return;
            recalculate.invoke(stats, currentWorld, storage, currentPos);
            if (lightBlockField != null) {
                lightBlockField.setInt(stats, 0);
            }
        } catch (Exception e) {
            lastFailure = "statistics recalculate failed: " + describe(e);
        }
    }

    private Object mutator(Level world, BlockPos blockPos) throws Exception {
        if (currentMutator != null) return currentMutator;
        return mutatorFor(world, blockPos);
    }

    @Override
    public boolean setBit(Level world, BlockPos blockPos, int x, int y, int z, BlockState material) {
        if (!ensureResolved()) return false;
        Vec3 local = new Vec3((x + 0.5) / BITS, (y + 0.5) / BITS, (z + 0.5) / BITS);
        try {
            Object mutator = mutator(world, blockPos);
            if (mutator == null) {
                lastFailure = "IMutatorFactory.in() returned null";
                return false;
            }
            Object info = blockInformationClass.getConstructor(BlockState.class, Optional.class)
                    .newInstance(material, Optional.empty());
            overrideInAreaTarget.invoke(mutator, info, local);
            lastFailure = null;
            return true;
        } catch (Exception e) {
            lastFailure = describe(e);
            return false;
        }
    }

    @Override
    public boolean clearBit(Level world, BlockPos blockPos, int x, int y, int z) {
        if (!ensureResolved()) return false;
        Vec3 local = new Vec3((x + 0.5) / BITS, (y + 0.5) / BITS, (z + 0.5) / BITS);
        try {
            Object mutator = mutator(world, blockPos);
            if (mutator == null) {
                lastFailure = "IMutatorFactory.in() returned null";
                return false;
            }
            clearInAreaTarget.invoke(mutator, local);
            lastFailure = null;
            return true;
        } catch (Exception e) {
            lastFailure = describe(e);
            return false;
        }
    }

    private static String describe(Exception e) {
        Throwable t = e;
        if (e instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null) {
            t = ite.getCause();
        }
        String msg = t.getMessage();
        return t.getClass().getSimpleName() + (msg == null || msg.isBlank() ? "" : ": " + msg);
    }
}
