package me.bluejay.regraded;

import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.regrade.Regrade;
import me.bluejay.regraded.regrade.RegradeQueue;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.text.Text;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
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
                return ActionResult.PASS;
            }
            var stack = player.getStackInHand(hand);
            ServerWorld level = sp.getServerWorld();

            if (stack.isOf(ModItems.REGRADE_TOOL)) {
                return regradeBlock(sp, level);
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
            return ActionResult.PASS;
        });
    }

    private static ActionResult regradeBlock(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return ActionResult.SUCCESS;
        }
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendMessage(Text.literal("No block in look direction."), false);
            return ActionResult.SUCCESS;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        RegradeQueue.enqueueColumn(world, pos.getX(), pos.getZ(), player);
        player.sendMessage(Text.literal(
                "Queued column at " + pos.getX(), false + "," + pos.getZ() + " (" + RegradeQueue.size() + " in queue)."));
        return ActionResult.SUCCESS;
    }

    private static ActionResult regradeChunk(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return ActionResult.SUCCESS;
        }
        ChunkPos chunk = targetedChunk(player);
        int removed = Regrade.removeChunk(world, chunk);
        RegradeQueue.enqueueChunk(world, chunk, player);
        player.sendMessage(Text.literal(
                "Removed " + removed + " chiseled blocks, queued chunk " + chunk.x(), false + "," + chunk.z()
                        + " (" + RegradeQueue.size() + " columns)."));
        return ActionResult.SUCCESS;
    }

    /** Queue the targeted chunk and the eight chunks around it. */
    private static ActionResult regradeArea(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return ActionResult.SUCCESS;
        }
        ChunkPos center = targetedChunk(player);
        int removed = 0;
        int queued = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkPos chunk = new ChunkPos(center.x() + dx, center.z() + dz);
                removed += Regrade.removeChunk(world, chunk);
                RegradeQueue.enqueueChunk(world, chunk, player);
                queued++;
            }
        }
        player.sendMessage(Text.literal(
                "Removed " + removed + " chiseled blocks, queued " + queued + " chunks around "
                        + center.x(), false + "," + center.z() + " (" + RegradeQueue.size() + " columns)."));
        return ActionResult.SUCCESS;
    }

    /** Queue the TIN triangle under the raycast. Bits outside the edges are skipped. */
    private static ActionResult regradeSurface(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return ActionResult.SUCCESS;
        }
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendMessage(Text.literal("No block in look direction."), false);
            return ActionResult.SUCCESS;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        int queued = RegradeQueue.enqueueTriangle(world, pos.getX() + 0.5, -(pos.getZ() + 0.5), player);
        if (queued < 0) {
            player.sendMessage(Text.literal("No TIN triangle under the target."), false);
            return ActionResult.SUCCESS;
        }
        player.sendMessage(Text.literal(
                "Queued triangle surface (" + queued + " columns, " + RegradeQueue.size(), false + " in queue)."));
        return ActionResult.SUCCESS;
    }

    /** Queue only the columns in the targeted chunk that intersect the TIN. */
    private static ActionResult regradeChunkSurfaces(ServerPlayerEntity player, ServerWorld world) {
        if (Points.size() == 0) {
            player.sendMessage(Text.literal("No points loaded."), false);
            return ActionResult.SUCCESS;
        }
        ChunkPos chunk = targetedChunk(player);
        int queued = RegradeQueue.enqueueChunkSurfaces(world, chunk, player);
        player.sendMessage(Text.literal(
                "Queued chunk surfaces " + chunk.x(), false + "," + chunk.z()
                        + " (" + queued + " columns inside TIN, " + RegradeQueue.size() + " in queue)."));
        return ActionResult.SUCCESS;
    }

    private static ActionResult removeChiseled(ServerPlayerEntity player, ServerWorld world) {
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendMessage(Text.literal("No block in look direction."), false);
            return ActionResult.SUCCESS;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        int cleared = clearColumn(world, pos);
        player.sendMessage(Text.literal(
                "Cleared chiseled column at " + pos.getX(), false + "," + pos.getZ()
                        + " (" + cleared + " blocks)."));
        return ActionResult.SUCCESS;
    }

    private static ActionResult removeChunk(ServerPlayerEntity player, ServerWorld world) {
        ChunkPos chunk = targetedChunk(player);
        int removed = Regrade.removeChunk(world, chunk);
        player.sendMessage(Text.literal(
                "Removed " + removed + " chiseled blocks from chunk " + chunk.x(), false + "," + chunk.z() + "."));
        return ActionResult.SUCCESS;
    }

    private static ChunkPos targetedChunk(ServerPlayerEntity player) {
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        BlockPos pos = hit.getType() == HitResult.Type.BLOCK
                ? ((BlockHitResult) hit).getBlockPos()
                : player.blockPosition();
        return new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /**
     * Remove the chiseled (multi-state) property from the hit block and the
     * column above it. Setting the block to air drops the C&B block entity
     * that holds the chiseled state.
     */
    private static int clearColumn(ServerWorld world, BlockPos origin) {
        BlockState air = Blocks.AIR.defaultBlockState();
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
