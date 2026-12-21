package me.bluejay.regraded.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.regrade.Regrade;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * /rg command tree (Mojang / NeoForge 1.21.1).
 */
public final class RgCommands {
    private static final double RAY_RANGE = 100.0;

    private RgCommands() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                event.getDispatcher().register(Commands.literal("rg")
                        .then(Commands.literal("import")
                                .then(Commands.argument("path", StringArgumentType.greedyString())
                                        .executes(ctx -> importCsv(ctx.getSource(), StringArgumentType.getString(ctx, "path")))))
                        .then(Commands.literal("regrade")
                                .then(Commands.literal("block")
                                        .executes(ctx -> regradeBlock(ctx.getSource()))
                                        .then(Commands.literal("raycast")
                                                .executes(ctx -> regradeBlockRaycast(ctx.getSource()))))
                                .then(Commands.literal("chunk")
                                        .executes(ctx -> regradeChunk(ctx.getSource()))
                                        .then(Commands.literal("raycast")
                                                .executes(ctx -> regradeChunkRaycast(ctx.getSource())))))
                        .then(Commands.literal("clear")
                                .executes(ctx -> {
                                    Points.clear();
                                    ctx.getSource().sendSuccess(() -> Component.literal("Point list cleared."), false);
                                    return 1;
                                }))
                        .then(Commands.literal("count")
                                .executes(ctx -> {
                                    ctx.getSource().sendSuccess(() -> Component.literal("Points: " + Points.size()), false);
                                    return 1;
                                }))
                ));
    }

    private static int importCsv(CommandSourceStack source, String pathStr) {
        try {
            Path path = Path.of(pathStr);
            if (!Files.exists(path)) {
                source.sendFailure(Component.literal("File not found: " + pathStr));
                return 0;
            }
            String csv = Files.readString(path);
            int added = Points.list().importCsv(csv);
            source.sendSuccess(() -> Component.literal("Imported " + added + " points (total " + Points.size() + ") from " + path.getFileName()), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("Import failed: " + e.getMessage()));
            return 0;
        }
    }

    private static String status(int written) {
        if (written > 0) return "";
        String fail = Regrade.failure();
        return fail.isEmpty() ? " (C&B write failed)" : " (" + fail + ")";
    }

    private static int regradeBlock(CommandSourceStack source) {
        if (Points.size() == 0) {
            source.sendFailure(Component.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerLevel world = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition());
        int written = Regrade.block(world, pos);
        String s = status(written);
        source.sendSuccess(() -> Component.literal("Regraded block at " + pos.getX() + "," + pos.getY() + "," + pos.getZ() + " (" + written + " bits)" + s + "."), false);
        return 1;
    }

    private static int regradeBlockRaycast(CommandSourceStack source) {
        if (Points.size() == 0) {
            source.sendFailure(Component.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Raycast requires a player."));
            return 0;
        }
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendFailure(Component.literal("No block in look direction."));
            return 0;
        }
        ServerLevel world = source.getLevel();
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        int written = Regrade.block(world, pos);
        String s = status(written);
        source.sendSuccess(() -> Component.literal("Regraded block under raycast at " + pos.getX() + "," + pos.getY() + "," + pos.getZ() + " (" + written + " bits)" + s + "."), false);
        return 1;
    }

    private static int regradeChunk(CommandSourceStack source) {
        if (Points.size() == 0) {
            source.sendFailure(Component.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerLevel world = source.getLevel();
        ChunkPos chunk = new ChunkPos(BlockPos.containing(source.getPosition()));
        int written = Regrade.chunk(world, chunk, 0);
        String s = status(written);
        source.sendSuccess(() -> Component.literal("Regraded chunk " + chunk.x + "," + chunk.z + " (" + written + " bits)" + s + "."), false);
        return 1;
    }

    private static int regradeChunkRaycast(CommandSourceStack source) {
        if (Points.size() == 0) {
            source.sendFailure(Component.literal("No points loaded. Use /rg import <csv> first."));
            return 0;
        }
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Raycast requires a player."));
            return 0;
        }
        HitResult hit = player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendFailure(Component.literal("No block in look direction."));
            return 0;
        }
        ServerLevel world = source.getLevel();
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        ChunkPos chunk = new ChunkPos(pos);
        int written = Regrade.chunk(world, chunk, pos.getY());
        String s = status(written);
        source.sendSuccess(() -> Component.literal("Regraded chunk under raycast " + chunk.x + "," + chunk.z + " (" + written + " bits)" + s + "."), false);
        return 1;
    }
}
