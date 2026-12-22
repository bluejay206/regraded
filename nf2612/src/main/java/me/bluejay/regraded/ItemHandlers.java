package me.bluejay.regraded;

import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.regrade.Regrade;
import me.bluejay.regraded.regrade.RegradeQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Server-side right-click handlers for tools that modify the world.
 * Client-only tools (hub, add/delete node) are handled in ReGradedClient.
 */
public final class ItemHandlers {
    private static final double RAY_RANGE = 100.0;

    private ItemHandlers() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
            if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer sp)) {
                return;
            }
            var stack = event.getItemStack();
            ServerLevel level = sp.level();

            InteractionResult result = InteractionResult.PASS;
            if (stack.is(ModItems.REGRADE_TOOL.get())) {
                result = regradeBlock(sp, level);
            } else if (stack.is(ModItems.REGRADE_TOOL_3X3.get())) {
                result = regradeBlock3x3(sp, level);
            } else if (stack.is(ModItems.REGRADE_CHUNK.get())) {
                result = regradeChunk(sp, level);
            } else if (stack.is(ModItems.REGRADE_AREA.get())) {
                result = regradeArea(sp, level);
            } else if (stack.is(ModItems.REGRADE_SURFACE.get())) {
                result = regradeSurface(sp, level);
            } else if (stack.is(ModItems.REGRADE_CHUNK_SURFACES.get())) {
                result = regradeChunkSurfaces(sp, level);
            } else if (stack.is(ModItems.REMOVE_TOOL.get())) {
                result = removeChiseled(sp, level);
            } else if (stack.is(ModItems.REMOVE_CHUNK.get())) {
                result = removeChunk(sp, level);
            }

            if (result != InteractionResult.PASS) {
                event.setCancellationResult(result);
                event.setCanceled(true);
            }
        });
    }

    private static InteractionResult regradeBlock(ServerPlayer player, ServerLevel world) {
        if (Points.size() == 0) {
            player.sendSystemMessage(Component.literal("No points loaded."));
            return InteractionResult.SUCCESS;
        }
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendSystemMessage(Component.literal("No block in look direction."));
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        Regrade.clearColumn(world, pos.getX(), pos.getZ());
        RegradeQueue.enqueueColumn(world, pos.getX(), pos.getZ(), player);
        if (RgSettings.verbose()) player.sendSystemMessage(Component.literal(
                "Queued column at " + pos.getX() + "," + pos.getZ() + " (" + RegradeQueue.size() + " in queue)."));
        return InteractionResult.SUCCESS;
    }


    private static InteractionResult regradeBlock3x3(ServerPlayer player, ServerLevel world) {
        if (Points.size() == 0) {
            player.sendSystemMessage(Component.literal("No points loaded."));
            return InteractionResult.SUCCESS;
        }
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendSystemMessage(Component.literal("No block in look direction."));
            return InteractionResult.SUCCESS;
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
        if (RgSettings.verbose()) player.sendSystemMessage(Component.literal(
                "Queued " + queued + " columns around " + pos.getX() + "," + pos.getZ()
                        + " (" + RegradeQueue.size() + " in queue)."));
        return InteractionResult.SUCCESS;
    }
    private static InteractionResult regradeChunk(ServerPlayer player, ServerLevel world) {
        if (Points.size() == 0) {
            player.sendSystemMessage(Component.literal("No points loaded."));
            return InteractionResult.SUCCESS;
        }
        ChunkPos chunk = targetedChunk(player);
        int removed = Regrade.removeChunk(world, chunk);
        RegradeQueue.enqueueChunk(world, chunk, player);
        player.sendSystemMessage(Component.literal(
                "Removed " + removed + " chiseled blocks, queued chunk " + chunk.x() + "," + chunk.z()
                        + " (" + RegradeQueue.size() + " columns)."));
        return InteractionResult.SUCCESS;
    }

    /** Queue the targeted chunk and the eight chunks around it. */
    private static InteractionResult regradeArea(ServerPlayer player, ServerLevel world) {
        if (Points.size() == 0) {
            player.sendSystemMessage(Component.literal("No points loaded."));
            return InteractionResult.SUCCESS;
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
        player.sendSystemMessage(Component.literal(
                "Removed " + removed + " chiseled blocks, queued " + queued + " chunks around "
                        + center.x() + "," + center.z() + " (" + RegradeQueue.size() + " columns)."));
        return InteractionResult.SUCCESS;
    }

    /** Queue the TIN triangle under the raycast. Bits outside the edges are skipped. */
    private static InteractionResult regradeSurface(ServerPlayer player, ServerLevel world) {
        if (Points.size() == 0) {
            player.sendSystemMessage(Component.literal("No points loaded."));
            return InteractionResult.SUCCESS;
        }
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendSystemMessage(Component.literal("No block in look direction."));
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        int queued = RegradeQueue.enqueueTriangle(world, pos.getX() + 0.5, -(pos.getZ() + 0.5), player);
        if (queued < 0) {
            player.sendSystemMessage(Component.literal("No TIN triangle under the target."));
            return InteractionResult.SUCCESS;
        }
        if (RgSettings.verbose()) player.sendSystemMessage(Component.literal(
                "Queued triangle surface (" + queued + " columns, " + RegradeQueue.size() + " in queue)."));
        return InteractionResult.SUCCESS;
    }

    /** Queue only the columns in the targeted chunk that intersect the TIN. */
    private static InteractionResult regradeChunkSurfaces(ServerPlayer player, ServerLevel world) {
        if (Points.size() == 0) {
            player.sendSystemMessage(Component.literal("No points loaded."));
            return InteractionResult.SUCCESS;
        }
        ChunkPos chunk = targetedChunk(player);
        int queued = RegradeQueue.enqueueChunkSurfaces(world, chunk, player);
        if (RgSettings.verbose()) player.sendSystemMessage(Component.literal(
                "Queued chunk surfaces " + chunk.x() + "," + chunk.z()
                        + " (" + queued + " columns inside TIN, " + RegradeQueue.size() + " in queue)."));
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult removeChiseled(ServerPlayer player, ServerLevel world) {
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.sendSystemMessage(Component.literal("No block in look direction."));
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        int cleared = clearColumn(world, pos);
        player.sendSystemMessage(Component.literal(
                "Cleared chiseled column at " + pos.getX() + "," + pos.getZ()
                        + " (" + cleared + " blocks)."));
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult removeChunk(ServerPlayer player, ServerLevel world) {
        ChunkPos chunk = targetedChunk(player);
        int removed = Regrade.removeChunk(world, chunk);
        player.sendSystemMessage(Component.literal(
                "Removed " + removed + " chiseled blocks from chunk " + chunk.x() + "," + chunk.z() + "."));
        return InteractionResult.SUCCESS;
    }

    private static ChunkPos targetedChunk(ServerPlayer player) {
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
    private static int clearColumn(ServerLevel world, BlockPos origin) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int cleared = 0;
        int x = origin.getX();
        int z = origin.getZ();
        for (int dy = 0; dy <= 8; dy++) {
            BlockPos pos = new BlockPos(x, origin.getY() + dy, z);
            BlockState state = world.getBlockState(pos);
            if (state.isAir()) continue;
            world.setBlock(pos, air, 3);
            cleared++;
        }
        return cleared;
    }
}
