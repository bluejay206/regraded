package me.bluejay.regraded.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import me.bluejay.regraded.RgSettings;
import me.bluejay.regraded.JobStore;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.regrade.Regrade;
import me.bluejay.regraded.regrade.RegradeQueue;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.command.CommandManager;
import net.minecraft.text.Text;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * /rg command tree (Mojang mappings / 26.1.2).
 */
public final class RgCommands {
    private static final double RAY_RANGE = 100.0;

    private RgCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("rg")
                        .then(CommandManager.literal("import")
                                .then(CommandManager.argument("path", StringArgumentType.greedyString())
                                        .executes(ctx -> importCsv(ctx.getSource(), StringArgumentType.getString(ctx, "path")))))
                        .then(CommandManager.literal("regrade")
                                .then(CommandManager.literal("block")
                                        .executes(ctx -> regradeBlock(ctx.getSource()))
                                        .then(CommandManager.literal("raycast")
                                                .executes(ctx -> regradeBlockRaycast(ctx.getSource()))))
                                .then(CommandManager.literal("chunk")
                                        .executes(ctx -> regradeChunk(ctx.getSource()))
                                        .then(CommandManager.literal("raycast")
                                                .executes(ctx -> regradeChunkRaycast(ctx.getSource()))))
                                .then(CommandManager.literal("surface")
                                        .executes(ctx -> regradeSurface(ctx.getSource()))
                                        .then(CommandManager.literal("raycast")
                                                .executes(ctx -> regradeSurfaceRaycast(ctx.getSource()))))
                                .then(CommandManager.literal("chunksurfaces")
                                        .executes(ctx -> regradeChunkSurfaces(ctx.getSource()))
                                        .then(CommandManager.literal("raycast")
                                                .executes(ctx -> regradeChunkSurfacesRaycast(ctx.getSource())))))
                        .then(CommandManager.literal("remove")
                                .then(CommandManager.literal("chunk")
                                        .executes(ctx -> removeChunk(ctx.getSource()))
                                        .then(CommandManager.literal("raycast")
                                                .executes(ctx -> removeChunkRaycast(ctx.getSource())))))
                        .then(CommandManager.literal("clear")
                                .executes(ctx -> {
                                    Points.clear();
                                    ensureWorld(ctx.getSource());
                                    JobStore.save();
                                    ctx.getSource().sendFeedback(() -> Text.literal("Point list cleared."), false);
                                    return 1;
                                }))
                        .then(CommandManager.literal("status")
                                .executes(ctx -> {
                                    ctx.getSource().sendFeedback(() -> Text.literal(
                                            "Queue: " + RegradeQueue.size() + " columns"), false);
                                    return 1;
                                }))
                        .then(CommandManager.literal("cancel")
                                .executes(ctx -> {
                                    int n = RegradeQueue.size();
                                    RegradeQueue.clear();
                                    ctx.getSource().sendFeedback(() -> Text.literal(
                                            "Cancelled " + n + " queued columns."), false);
                                    return 1;
                                }))
                        .then(CommandManager.literal("count")
                                .executes(ctx -> {
                                    ctx.getSource().sendFeedback(() -> Text.literal("Points: " + Points.size()), false);
                                    return 1;
                                }))));
    }

    private static int importCsv(ServerCommandSource source, String pathStr) {
        Path path = Path.of(pathStr);
        if (!Files.isRegularFile(path)) {
            source.sendError(Text.literal("File not found: " + path));
            return 0;
        }
        try {
            String csv = Files.readString(path);
            int added = Points.list().importCsv(csv);
            ensureWorld(source);
            JobStore.save();
            source.sendFeedback(() -> Text.literal("Imported " + added + " points (total " + Points.size() + ") from " + path.getFileName()), false);
            return added;
        } catch (Exception e) {
            source.sendError(Text.literal("Import failed: " + e.getMessage()));
            return 0;
        }
    }

    private static int regradeBlock(ServerCommandSource source) {
        if (Points.size() == 0) {
            source.sendError(Text.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerWorld world = source.getWorld();
        BlockPos pos = BlockPos.ofFloored(source.getPosition());
        Regrade.clearColumn(world, pos.getX(), pos.getZ());
        Regrade.clearColumn(world, pos.getX(), pos.getZ());
        RegradeQueue.enqueueColumn(world, pos.getX(), pos.getZ(), source.getPlayer());
        if (RgSettings.verbose()) source.sendFeedback(() -> Text.literal("Queued column at " + pos.getX() + "," + pos.getZ() + " (" + RegradeQueue.size() + " in queue)."), false);
        return 1;
    }

    private static int regradeBlockRaycast(ServerCommandSource source) {
        if (Points.size() == 0) {
            source.sendError(Text.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) {
            source.sendError(Text.literal("Raycast requires a player."));
            return 0;
        }
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendError(Text.literal("No block in look direction."));
            return 0;
        }
        ServerWorld world = source.getWorld();
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        RegradeQueue.enqueueColumn(world, pos.getX(), pos.getZ(), player);
        if (RgSettings.verbose()) source.sendFeedback(() -> Text.literal("Queued column under raycast at " + pos.getX() + "," + pos.getZ() + " (" + RegradeQueue.size() + " in queue)."), false);
        return 1;
    }

    private static int regradeSurface(ServerCommandSource source) {
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) {
            source.sendError(Text.literal("Surface regrade requires a player."));
            return 0;
        }
        return regradeSurfaceAt(source, player, source.getPosition().x, -source.getPosition().z);
    }

    private static int regradeSurfaceRaycast(ServerCommandSource source) {
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) {
            source.sendError(Text.literal("Raycast requires a player."));
            return 0;
        }
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendError(Text.literal("No block in look direction."));
            return 0;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        return regradeSurfaceAt(source, player, pos.getX() + 0.5, -(pos.getZ() + 0.5));
    }

    private static int regradeSurfaceAt(ServerCommandSource source, ServerPlayerEntity player, double easting, double northing) {
        if (Points.size() == 0) {
            source.sendError(Text.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerWorld world = source.getWorld();
        int queued = RegradeQueue.enqueueTriangle(world, easting, northing, player);
        if (queued < 0) {
            source.sendError(Text.literal("No TIN triangle under the target."));
            return 0;
        }
        if (RgSettings.verbose()) source.sendFeedback(() -> Text.literal(
                "Queued triangle surface (" + queued + " columns, " + RegradeQueue.size() + " in queue)."), false);
        return queued;
    }

    private static int regradeChunkSurfaces(ServerCommandSource source) {
        if (Points.size() == 0) {
            source.sendError(Text.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerWorld world = source.getWorld();
        BlockPos playerPos = BlockPos.ofFloored(source.getPosition());
        ChunkPos chunk = new ChunkPos(playerPos.getX() >> 4, playerPos.getZ() >> 4);
        int queued = RegradeQueue.enqueueChunkSurfaces(world, chunk, source.getPlayer());
        if (RgSettings.verbose()) source.sendFeedback(() -> Text.literal(
                "Queued chunk surfaces " + chunk.x + "," + chunk.z
                        + " (" + queued + " columns inside TIN)."), false);
        return queued;
    }

    private static int regradeChunkSurfacesRaycast(ServerCommandSource source) {
        if (Points.size() == 0) {
            source.sendError(Text.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) {
            source.sendError(Text.literal("Raycast requires a player."));
            return 0;
        }
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendError(Text.literal("No block in look direction."));
            return 0;
        }
        ServerWorld world = source.getWorld();
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        ChunkPos chunk = new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
        int queued = RegradeQueue.enqueueChunkSurfaces(world, chunk, player);
        if (RgSettings.verbose()) source.sendFeedback(() -> Text.literal(
                "Queued chunk surfaces under raycast " + chunk.x + "," + chunk.z
                        + " (" + queued + " columns inside TIN)."), false);
        return queued;
    }

    private static int regradeChunk(ServerCommandSource source) {
        if (Points.size() == 0) {
            source.sendError(Text.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerWorld world = source.getWorld();
        BlockPos playerPos = BlockPos.ofFloored(source.getPosition());
        ChunkPos chunk = new ChunkPos(playerPos.getX() >> 4, playerPos.getZ() >> 4);
        int removed = Regrade.removeChunk(world, chunk);
        RegradeQueue.enqueueChunk(world, chunk, source.getPlayer());
        source.sendFeedback(() -> Text.literal(
                "Removed " + removed + " chiseled blocks, queued chunk " + chunk.x + "," + chunk.z
                        + " (" + RegradeQueue.size() + " columns)."), false);
        return 1;
    }

    private static int regradeChunkRaycast(ServerCommandSource source) {
        if (Points.size() == 0) {
            source.sendError(Text.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) {
            source.sendError(Text.literal("Raycast requires a player."));
            return 0;
        }
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendError(Text.literal("No block in look direction."));
            return 0;
        }
        ServerWorld world = source.getWorld();
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        ChunkPos chunk = new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
        int removed = Regrade.removeChunk(world, chunk);
        RegradeQueue.enqueueChunk(world, chunk, player);
        source.sendFeedback(() -> Text.literal(
                "Removed " + removed + " chiseled blocks, queued chunk under raycast " + chunk.x + "," + chunk.z
                        + " (" + RegradeQueue.size() + " columns)."), false);
        return 1;
    }

    private static int removeChunk(ServerCommandSource source) {
        ServerWorld world = source.getWorld();
        BlockPos playerPos = BlockPos.ofFloored(source.getPosition());
        ChunkPos chunk = new ChunkPos(playerPos.getX() >> 4, playerPos.getZ() >> 4);
        int removed = Regrade.removeChunk(world, chunk);
        source.sendFeedback(() -> Text.literal(
                "Removed " + removed + " chiseled blocks from chunk " + chunk.x + "," + chunk.z + "."), false);
        return removed;
    }

    private static int removeChunkRaycast(ServerCommandSource source) {
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) {
            source.sendError(Text.literal("Raycast requires a player."));
            return 0;
        }
        HitResult hit = player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendError(Text.literal("No block in look direction."));
            return 0;
        }
        ServerWorld world = source.getWorld();
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        ChunkPos chunk = new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
        int removed = Regrade.removeChunk(world, chunk);
        source.sendFeedback(() -> Text.literal(
                "Removed " + removed + " chiseled blocks from chunk under raycast " + chunk.x + "," + chunk.z + "."), false);
        return removed;
    }

    private static void ensureWorld(ServerCommandSource source) {
        if ("none".equals(JobStore.worldId())) {
            try {
                String name = source.getServer().getSaveProperties().getLevelName();
                JobStore.setWorld(name);
            } catch (Exception ignored) {
                // keep none; save will no-op
            }
        }
    }

    private static String status(int written) {
        String range = Regrade.elevationRange();
        if (written == 0) {
            String f = Regrade.failure();
            return (f.isEmpty() ? "" : " [" + f + "]") + range;
        }
        return range;
    }
}
