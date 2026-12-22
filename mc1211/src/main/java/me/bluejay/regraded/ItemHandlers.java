package me.bluejay.regraded;

import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.regrade.Regrade;
import me.bluejay.regraded.regrade.RegradeQueue;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.text.Text;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

/**
 * Server-side right-click handlers for tools that modify the world.
 * Client-only tools (hub, add/delete node) are handled in ReGradedClient.
 */
public final class ItemHandlers {
    private static final double RAY_RANGE = 100.0;

    private ItemHandlers() {}

    public static void register() {
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClient() || !(player instanceof ServerPlayerEntity sp)) {
                return TypedActionResult.pass(player.getMainHandStack());
            }
            var stack = player.getMainHandStack();
            ServerWorld level = sp.getServerWorld();

            if (stack.isOf(ModItems.REGRADE_TOOL)) {
                return regradeBlock(sp, level);
            }
            if (stack.isOf(ModItems.REGRADE_TOOL_3X3)) {
                return regradeBlock3x3(sp, level);
            }
            if (stack.isOf(ModItems.REGRADE_CHUNK)) {
                return regradeChunk(sp, level);
            }
            if (stack.isOf(ModItems.REGRADE_AREA)) {
                return regradeArea(sp, level);
            }
            if (stack.isOf(ModItems.REGRADE_SURFACE)) {
                return regradeSurface(sp, level);
            }
            if (stack.isOf(ModItems.REGRADE_CHUNK_SURFACES)) {
                return regradeChunkSurfaces(sp, level);
            }
            if (stack.isOf(ModItems.REMOVE_TOOL)) {
                return removeChiseled(sp, level);
            }
            if (stack.isOf(ModItems.REMOVE_CHUNK)) {
                return removeChunk(sp, level);
            }
            return TypedActionResult.pass(player.getMainHandStack());
        });
    }

    private static TypedActionResult regradeBlock(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendMessage(Text.literal("No block in look direction."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        Regrade.clearColumn(world, pos.getX(), pos.getZ());
        RegradeQueue.enqueueColumn(world, pos.getX(), pos.getZ(), player);
        if (RgSettings.verbose()) player.sendMessage(Text.literal("Queued column at " + pos.getX() + "," + pos.getZ() + " (" + RegradeQueue.size() + " in queue)."), false);
        return TypedActionResult.success(player.getMainHandStack());
    }


    private static TypedActionResult regradeBlock3x3(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendMessage(Text.literal("No block in look direction."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        int queued = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int x = pos.getX() + dx;
                int z = pos.getZ() + dz;
                Regrade.clearColumn(world, x, z);
                RegradeQueue.enqueueColumn(world, x, z, player);
                queued++;
            }
        }
        player.sendMessage(Text.literal(
                "Queued " + queued + " columns around " + pos.getX() + "," + pos.getZ()
                        + " (" + RegradeQueue.size() + " in queue)."), false);
        return TypedActionResult.success(player.getMainHandStack());
    }
    private static TypedActionResult regradeChunk(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        ChunkPos chunk = targetedChunk(player);
        int removed = Regrade.removeChunk(world, chunk);
        RegradeQueue.enqueueChunk(world, chunk, player);
        player.sendMessage(Text.literal(
                "Removed " + removed + " chiseled blocks, queued chunk " + chunk.x + "," + chunk.z
                        + " (" + RegradeQueue.size() + " columns)."), false);
        return TypedActionResult.success(player.getMainHandStack());
    }

    /** Queue the targeted chunk and the eight chunks around it. */
    private static TypedActionResult regradeArea(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        ChunkPos center = targetedChunk(player);
        int removed = 0;
        int queued = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkPos chunk = new ChunkPos(center.x + dx, center.z + dz);
                removed += Regrade.removeChunk(world, chunk);
                RegradeQueue.enqueueChunk(world, chunk, player);
                queued++;
            }
        }
        player.sendMessage(Text.literal(
                "Removed " + removed + " chiseled blocks, queued " + queued + " chunks around "
                        + center.x + "," + center.z + " (" + RegradeQueue.size() + " columns)."), false);
        return TypedActionResult.success(player.getMainHandStack());
    }

    /** Queue the TIN triangle under the raycast. Bits outside the edges are skipped. */
    private static TypedActionResult regradeSurface(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendMessage(Text.literal("No block in look direction."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        int queued = RegradeQueue.enqueueTriangle(world, pos.getX() + 0.5, -(pos.getZ() + 0.5), player);
        if (queued < 0) {
            player.sendMessage(Text.literal("No TIN triangle under the target."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        if (RgSettings.verbose()) player.sendMessage(Text.literal(
                "Queued triangle surface (" + queued + " columns, " + RegradeQueue.size() + " in queue)."), false);
        return TypedActionResult.success(player.getMainHandStack());
    }

    /** Queue only the columns in the targeted chunk that intersect the TIN. */
    private static TypedActionResult regradeChunkSurfaces(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        ChunkPos chunk = targetedChunk(player);
        int queued = RegradeQueue.enqueueChunkSurfaces(world, chunk, player);
        if (RgSettings.verbose()) player.sendMessage(Text.literal(
                "Queued chunk surfaces " + chunk.x + "," + chunk.z
                        + " (" + queued + " columns inside TIN, " + RegradeQueue.size() + " in queue)."), false);
        return TypedActionResult.success(player.getMainHandStack());
    }

    private static TypedActionResult removeChiseled(ServerPlayerEntity player, ServerWorld world) {
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendMessage(Text.literal("No block in look direction."), false);
            return TypedActionResult.success(player.getMainHandStack());
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        int cleared = clearColumn(world, pos);
        player.sendMessage(Text.literal(
                "Cleared chiseled column at " + pos.getX() + "," + pos.getZ()
                        + " (" + cleared + " blocks)."), false);
        return TypedActionResult.success(player.getMainHandStack());
    }

    private static TypedActionResult removeChunk(ServerPlayerEntity player, ServerWorld world) {
        ChunkPos chunk = targetedChunk(player);
        int removed = Regrade.removeChunk(world, chunk);
        player.sendMessage(Text.literal(
                "Removed " + removed + " chiseled blocks from chunk " + chunk.x + "," + chunk.z + "."), false);
        return TypedActionResult.success(player.getMainHandStack());
    }

    private static ChunkPos targetedChunk(ServerPlayerEntity player) {
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        BlockPos pos = hit.getType() == HitResult.Type.BLOCK
                ? ((BlockHitResult) hit).getBlockPos()
                : player.getBlockPos();
        return new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /**
     * Remove the chiseled (multi-state) property from the hit block and the
     * column above it. Setting the block to air drops the C&B block entity
     * that holds the chiseled state.
     */
    private static int clearColumn(ServerWorld world, BlockPos origin) {
        BlockState air = Blocks.AIR.getDefaultState();
        int cleared = 0;
        int x = origin.getX();
        int z = origin.getZ();
        for (int dy = 0; dy <= 8; dy++) {
            BlockPos pos = new BlockPos(x, origin.getY() + dy, z);
            BlockState state = world.getBlockState(pos);
            if (state.isAir()) continue;
            world.setBlockState(pos, air, 3);
            cleared++;
        }
        return cleared;
    }
}
