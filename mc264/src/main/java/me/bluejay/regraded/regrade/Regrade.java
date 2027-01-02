package me.bluejay.regraded.regrade;

import me.bluejay.regraded.RgSettings;

import me.bluejay.regraded.bits.BitApplicator;
import me.bluejay.regraded.block.ModBlocks;
import me.bluejay.regraded.core.BitColumns;
import me.bluejay.regraded.core.BitGrid;
import me.bluejay.regraded.bits.ChiselsAndBitsApplicator;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import me.bluejay.regraded.core.TinSurface;
import me.bluejay.regraded.regrade.RegradeQueue.Clip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Applies a TIN surface to a block column or a chunk using the bit applicator.
 * Fill: bits of the block beneath, up to the interpolated elevation.
 * Cut: set blocks above the surface to air, convert the surface block, and
 * clear the bits above the surface elevation.
 * Ground litter is cleared. Tree parts and canopy are ignored (left in place).
 *
 * Continuity: if the TIN crosses into the block above (air), a solid material
 * block is placed there and processed immediately. If it crosses into the
 * block below, that block is processed immediately. Every bit column is
 * shaped: full if the surface is above, partial if it intersects, empty if
 * the surface is below. Shaping always happens before any whole-block cut,
 * and a block that was just shaped is never set to air in the same call.
 *
 * Material is locked per column: sampled once at the primary surface and
 * reused for every continuity block, so a slope does not pick up a vertical
 * color gradient from layered terrain. Adjacent columns may differ.
 *
 * When a Clip is supplied, bits outside the clip are cleared to air so no
 * partial-block artifacts remain past the TIN edge.
 *
 * Bit elevations are obtained by sampling the four corners of the block and
 * bilinearly interpolating, reducing elevation queries from 256 to 4 per column.
 *
 * Mojang mappings / 26.1.2.
 *
 * Coordinate convention matches LevelHeaded and the white markers:
 * world X = easting, world Z = -northing.
 */
public final class Regrade {
    // Resolution comes from RgSettings.bits() so 2/4/8/16 are selectable.
    private static final int CUT_ABOVE = 8;
    private static final Identifier CHISELED = Identifier.fromNamespaceAndPath("chiselsandbits", "chiseled");
    private static final String LITTLETILES_NS = "littletiles";

    private static double lastMin = Double.NaN;
    private static double lastMax = Double.NaN;
    private static int lastCutBlocks = 0;
    private static int lastClearedBits = 0;
    private static int lastRemoved = 0;
    private static BlockState materialOverride = null;

    private Regrade() {}

    public static int column(ServerLevel world, int x, int z) {
        return column(world, x, z, null);
    }

    public static int column(ServerLevel world, int x, int z, Clip clip) {
        Set<String> shaped = new HashSet<>();
        int written = shapeColumn(world, x, z, null, materialOverride, shaped, clip);
        written += cutAboveShaped(world, x, z, shaped);
        return written;
    }

    public static void setMaterialOverride(BlockState mat) { materialOverride = mat; }
    public static BlockState materialOverride() { return materialOverride; }

    /**
     * Shape one block of a column and any adjacent blocks the TIN crosses into.
     * Does not cut whole blocks; that happens after all shaping is done.
     * {@code mat} is the locked material for this column; null on the primary
     * pass so it is sampled once at the surface. {@code shaped} collects every
     * (x,z,y) that was chiseled so the cut pass can leave them alone.
     * {@code clip} clears bits outside the clip when non-null.
     */
    private static int shapeColumn(ServerLevel world, int x, int z, Integer targetY,
                                   BlockState mat, Set<String> shaped, Clip clip) {
        List<SurveyPoint> pts = Points.list().points();
        if (pts.isEmpty()) return 0;
        double elev = TinSurface.elevationAt(pts, x + 0.5, -(z + 0.5));
        if (Double.isNaN(elev)) return 0;
        if (Double.isNaN(lastMin) || elev < lastMin) lastMin = elev;
        if (Double.isNaN(lastMax) || elev > lastMax) lastMax = elev;

        int surfaceY = targetY != null ? targetY : (int) Math.floor(elev);
        String key = x + "," + z + "," + surfaceY;
        if (!shaped.add(key)) return 0;

        BlockPos surface = new BlockPos(x, surfaceY, z);
        clearBlockers(world, surface, shaped);
        if (mat == null) {
            mat = materialBeneath(world, surface);
        }
        BitApplicator app = BitApplicator.current();
        int written = 0;
        boolean needsAbove = false;
        boolean needsBelow = false;

        double e00 = TinSurface.elevationAt(pts, x, -z);
        double e10 = TinSurface.elevationAt(pts, x + 1, -z);
        double e01 = TinSurface.elevationAt(pts, x, -(z + 1));
        double e11 = TinSurface.elevationAt(pts, x + 1, -(z + 1));

        int[][] localYMap = new int[RgSettings.bits()][RgSettings.bits()];
        int[][] localBitMap = new int[RgSettings.bits()][RgSettings.bits()];
        boolean[][] valid = new boolean[RgSettings.bits()][RgSettings.bits()];
        boolean[][] outside = new boolean[RgSettings.bits()][RgSettings.bits()];
        for (int bx = 0; bx < RgSettings.bits(); bx++) {
            for (int bz = 0; bz < RgSettings.bits(); bz++) {
                double fx = (bx + 0.5) / RgSettings.bits();
                double fz = (bz + 0.5) / RgSettings.bits();
                double easting = x + fx;
                double northing = -(z + fz);
                if (clip != null && !clip.contains(easting, northing)) {
                    outside[bx][bz] = true;
                    continue;
                }
                double localElev = bilinear(e00, e10, e01, e11, fx, fz);
                if (Double.isNaN(localElev)) continue;
                int localY = (int) Math.floor(localElev);
                int localBit = (int) Math.floor((localElev - localY) * RgSettings.bits());
                if (localBit < 0) localBit = 0;
                if (localBit >= RgSettings.bits()) localBit = RgSettings.bits() - 1;
                localYMap[bx][bz] = localY;
                localBitMap[bx][bz] = localBit;
                valid[bx][bz] = true;
                if (localY > surfaceY) needsAbove = true;
                if (localY < surfaceY) needsBelow = true;
            }
        }

        if (world.getBlockState(surface).isAir()) {
            world.setBlock(surface, mat, 3);
        }

        app.beginBatch(world, surface);
        try {
            app.setBit(world, surface, 0, 0, 0, mat);

            for (int bx = 0; bx < RgSettings.bits(); bx++) {
                for (int bz = 0; bz < RgSettings.bits(); bz++) {
                    if (outside[bx][bz]) {
                        for (int by = 0; by < RgSettings.bits(); by++) {
                            if (app.clearBit(world, surface, bx, by, bz)) {
                                lastClearedBits++;
                                written++;
                            }
                        }
                        continue;
                    }
                    if (!valid[bx][bz]) continue;
                    int localY = localYMap[bx][bz];
                    int localBit = localBitMap[bx][bz];

                    int fillTo = localY > surfaceY ? RgSettings.bits() - 1
                            : localY == surfaceY ? localBit
                            : -1;
                    for (int by = 0; by <= fillTo; by++) {
                        if (app.setBit(world, surface, bx, by, bz, mat)) written++;
                    }
                    for (int by = fillTo + 1; by < RgSettings.bits(); by++) {
                        if (app.clearBit(world, surface, bx, by, bz)) {
                            lastClearedBits++;
                            written++;
                        }
                    }
                }
            }
        } finally {
            app.endBatch();
        }

        // Bit-level surface. Resolution from RgSettings (default 16).
        // Each bit column is filled to the interpolated elevation.
        world.setBlock(new net.minecraft.core.BlockPos(x, surfaceY, z), ModBlocks.BIT_BLOCK.defaultBlockState(), 3);
        BlockPos below = new BlockPos(x, surfaceY - 1, z);
        if (!world.getBlockState(below).isAir() && !BlockFilter.isIgnored(world.getBlockState(below))) {
            world.setBlock(below, ModBlocks.BIT_BLOCK.defaultBlockState(), 3);
        }
        me.bluejay.regraded.block.BitBlock.invalidate(x, surfaceY, z);
        int res = RgSettings.bits();
        BitGrid grid = BitColumns.getOrCreate(x, surfaceY, z, res);
        float base = surfaceY;
        int blockId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getId(mat.getBlock());
        for (int bz = 0; bz < res; bz++) {
            double wz = z + (bz + 0.5) / res;
            for (int bx = 0; bx < res; bx++) {
                double wx = x + (bx + 0.5) / res;
                // Prefer TIN for bit-level; grid is coarse at cell size 1.
                double e = TinSurface.elevationAtTin(pts, wx, -wz);
                if (Double.isNaN(e)) continue;
                int h = Math.max(0, Math.min(res, (int) Math.ceil((e - base) * res)));
                for (int by = 0; by < h; by++) grid.set(bx, by, bz, blockId);
            }
        }


        // Solid material below the surface, air above.
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int dy = 1; dy <= 4; dy++) {
            BlockPos above = new BlockPos(x, surfaceY + dy, z);
            if (!world.getBlockState(above).isAir() && !BlockFilter.isIgnored(world.getBlockState(above))) {
                world.setBlock(above, air, 3);
            }
        }
        for (int dy = 1; dy <= 2; dy++) {
            BlockPos under = new BlockPos(x, surfaceY - dy, z);
            BlockState underState = world.getBlockState(under);
            if (!underState.isAir() && !BlockFilter.isIgnored(underState) && underState.getBlock() != ModBlocks.BIT_BLOCK) {
                world.setBlock(under, mat, 3);
            }
        }

        if (needsAbove) {
            written += shapeColumn(world, x, z, surfaceY + 1, mat, shaped, clip);
        }
        if (needsBelow) {
            written += shapeColumn(world, x, z, surfaceY - 1, mat, shaped, clip);
        }

        return written;
    }

    private static int mapColor(net.minecraft.world.level.block.state.BlockState mat) {
        if (mat == null) return 0xFFCCCCCC;
        try {
            // 26.4 MapColor is on the block. Fall back to a hash if the lookup fails.
            var c = mat.getBlock().defaultMapColor();
            if (c != null) return 0xFF000000 | c.col;
        } catch (Throwable ignored) {}
        // Hash fallback so different blocks are distinguishable.
        int h = mat.getBlock().hashCode();
        return 0xFF000000 | (h & 0xFFFFFF);
    }

    private static double bilinear(double e00, double e10, double e01, double e11, double fx, double fz) {
        if (Double.isNaN(e00) || Double.isNaN(e10) || Double.isNaN(e01) || Double.isNaN(e11)) return Double.NaN;
        double e0 = e00 * (1 - fx) + e10 * fx;
        double e1 = e01 * (1 - fx) + e11 * fx;
        return e0 * (1 - fz) + e1 * fz;
    }

    /**
     * After all shaping, remove whole blocks above the highest shaped block.
     * Skips shaped blocks and ignored blocks (trees).
     */
    private static int cutAboveShaped(ServerLevel world, int x, int z, Set<String> shaped) {
        int maxY = Integer.MIN_VALUE;
        for (String key : shaped) {
            if (!key.startsWith(x + "," + z + ",")) continue;
            int y = Integer.parseInt(key.substring(key.lastIndexOf(',') + 1));
            if (y > maxY) maxY = y;
        }
        if (maxY == Integer.MIN_VALUE) return 0;

        int written = 0;
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int dy = 1; dy <= CUT_ABOVE; dy++) {
            int y = maxY + dy;
            String key = x + "," + z + "," + y;
            if (shaped.contains(key)) continue;
            BlockPos above = new BlockPos(x, y, z);
            BlockState state = world.getBlockState(above);
            if (state.isAir()) continue;
            if (BlockFilter.isIgnored(state)) continue;
            world.setBlock(above, air, 3);
            lastCutBlocks++;
            written++;
        }
        return written;
    }

    /**
     * Clear ground litter and other non-solid blockers from one below the
     * surface up. Litter is cleared even if it is solid render. Tree parts
     * and canopy are skipped. Skip any block already shaped in this call.
     */
    private static void clearBlockers(ServerLevel world, BlockPos surface, Set<String> shaped) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int dy = -1; dy <= CUT_ABOVE; dy++) {
            BlockPos pos = surface.above(dy);
            String key = pos.getX() + "," + pos.getZ() + "," + pos.getY();
            if (shaped.contains(key)) continue;
            BlockState state = world.getBlockState(pos);
            if (state.isAir()) continue;
            if (BlockFilter.isIgnored(state)) continue;
            if (BlockFilter.isLitter(state) || !isUsableMaterial(state)) {
                world.setBlock(pos, air, 3);
                lastCutBlocks++;
            }
        }
    }

    /** Block state to use for bits: the solid block at or just below the surface.
     *  Skips litter and ignored blocks. */
    private static BlockState materialBeneath(ServerLevel world, BlockPos surface) {
        BlockState here = world.getBlockState(surface);
        if (isUsableMaterial(here)) return here;
        for (int dy = 1; dy <= 4; dy++) {
            BlockState below = world.getBlockState(surface.below(dy));
            if (isUsableMaterial(below)) return below;
        }
        return ChiselsAndBitsApplicator.defaultMaterial();
    }

    private static boolean isUsableMaterial(BlockState state) {
        if (state.isAir() || !state.isSolidRender() || !state.getFluidState().isEmpty()) return false;
        if (BlockFilter.isLitter(state) || BlockFilter.isIgnored(state)) return false;
        return true;
    }

    /**
     * Remove every chiselsandbits:chiseled block in the chunk.
     * Returns the number of blocks cleared.
     */
    public static int removeChunk(ServerLevel world, ChunkPos chunk) {
        lastRemoved = 0;
        BlockState air = Blocks.AIR.defaultBlockState();
        int minY = world.getMinY();
        int maxY = world.getMaxY();
        int baseX = chunk.x() << 4;
        int baseZ = chunk.z() << 4;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = minY; y < maxY; y++) {
                    BlockPos pos = new BlockPos(baseX + x, y, baseZ + z);
                    BlockState state = world.getBlockState(pos);
                    if (isChiseled(state)) {
                        world.setBlock(pos, air, 3);
                        lastRemoved++;
                    }
                }
            }
        }
        return lastRemoved;
    }

    private static boolean isChiseled(BlockState state) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id == null) return false;
        return CHISELED.equals(id) || LITTLETILES_NS.equals(id.getNamespace());
    }


    /**
     * Clear every chiseled/LittleTiles block in the column at (x, z).
     * Returns the number of blocks cleared.
     */
    public static int clearColumn(ServerLevel world, int x, int z) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int minY = world.getMinY();
        int maxY = world.getMaxY();
        int cleared = 0;
        for (int y = minY; y < maxY; y++) {
            BlockPos pos = new BlockPos(x, y, z);
            if (isChiseled(world.getBlockState(pos))) {
                world.setBlock(pos, air, 3);
                cleared++;
            }
        }
        return cleared;
    }

    public static int block(ServerLevel world, BlockPos origin) {
        resetStats();
        return column(world, origin.getX(), origin.getZ());
    }

    public static int chunk(ServerLevel world, ChunkPos chunk, int unusedSurfaceY) {
        resetStats();
        int written = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                written += column(world, (chunk.x() << 4) + x, (chunk.z() << 4) + z);
            }
        }
        return written;
    }

    static void resetStats() {
        lastMin = Double.NaN;
        lastMax = Double.NaN;
        lastCutBlocks = 0;
        lastClearedBits = 0;
        lastRemoved = 0;
    }

    public static String elevationRange() {
        if (Double.isNaN(lastMin)) return "";
        return String.format(" elev %.2f..%.2f cut %d blocks, %d bits", lastMin, lastMax, lastCutBlocks, lastClearedBits);
    }

    public static int lastRemoved() { return lastRemoved; }

    public static String failure() {
        return ChiselsAndBitsApplicator.lastFailure();
    }
}
