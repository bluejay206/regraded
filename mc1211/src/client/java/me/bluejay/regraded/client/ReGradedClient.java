package me.bluejay.regraded.client;

import me.bluejay.regraded.JobStore;
import me.bluejay.regraded.ModItems;
import me.bluejay.regraded.RgSettings;
import me.bluejay.regraded.client.screen.HubScreen;

import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReGradedClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("regraded");
    private static final double RAY_RANGE = 100.0;

    @Override
    public void onInitializeClient() {
        LOGGER.info("ReGraded client initialized (1.21.1)");
        PointMarkers.registerRender();
        KeyCommands.register();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            String id = worldId(client);
            JobStore.enter(id);
            LOGGER.info("ReGraded loaded {} points for world {}", Points.size(), id);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> JobStore.leave());

        // Client-only tools: hub menu, add node, delete node.
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClient()) return TypedActionResult.pass(player.getStackInHand(hand));
            var stack = player.getStackInHand(hand);
            MinecraftClient mc = MinecraftClient.getInstance();

            if (stack.isOf(ModItems.HUB)) {
                mc.setScreen(new HubScreen());
                return TypedActionResult.success(player.getStackInHand(hand));
            }
            if (stack.isOf(ModItems.ADD_NODE)) {
                return addNode(mc);
            }
            if (stack.isOf(ModItems.ADD_NODE_PLAYER)) {
                KeyCommands.addNodeAtPlayer(mc);
                return TypedActionResult.success(player.getStackInHand(hand));
            }
            if (stack.isOf(ModItems.DELETE_NODE)) {
                return deleteNode(mc);
            }
            return TypedActionResult.pass(player.getStackInHand(hand));
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            updateDeleteHighlight(client);
        });
    }

    /** While the delete tool is held, highlight the marker stake under the crosshair. */
    private static void updateDeleteHighlight(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) {
            PointMarkers.setHighlight(-1);
            return;
        }
        if (!mc.player.getMainHandStack().isOf(ModItems.DELETE_NODE)
                && !mc.player.getOffHandStack().isOf(ModItems.DELETE_NODE)) {
            PointMarkers.setHighlight(-1);
            return;
        }
        Vec3d origin = mc.player.getEyePos();
        Vec3d direction = mc.player.getRotationVector();
        int idx = PointMarkers.raycast(origin, direction, RAY_RANGE);
        PointMarkers.setHighlight(idx);
    }

    private static TypedActionResult addNode(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return TypedActionResult.pass(mc.player.getMainHandStack());
        HitResult hit = mc.player.raycast(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            mc.player.sendMessage(Text.literal("No block in look direction."), false);
            return TypedActionResult.success(mc.player.getMainHandStack());
        }
        Vec3d loc = ((BlockHitResult) hit).getPos();
        double easting = loc.x;
        double northing = -loc.z;
        double elevation = loc.y;
        if (RgSettings.snapToBlock()) {
            var block = ((BlockHitResult) hit).getBlockPos();
            easting = block.getX() + 0.5;
            northing = -(block.getZ() + 0.5);
            elevation = block.getY();
        }
        String id = "N" + (Points.size() + 1);
        Points.list().add(new SurveyPoint(id, easting, northing, elevation, "node"));
        JobStore.save();
        mc.player.sendMessage(Text.literal(
                String.format("Added node %s at %.4f, %.4f, %.4f", id, easting, northing, elevation)), false);
        return TypedActionResult.success(mc.player.getMainHandStack());
    }

    private static TypedActionResult deleteNode(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return TypedActionResult.pass(mc.player.getMainHandStack());
        Vec3d origin = mc.player.getEyePos();
        Vec3d direction = mc.player.getRotationVector();
        int idx = PointMarkers.raycast(origin, direction, RAY_RANGE);
        if (idx < 0) {
            mc.player.sendMessage(Text.literal("No marker under crosshair."), false);
            return TypedActionResult.success(mc.player.getMainHandStack());
        }
        Points.list().removeAt(idx);
        JobStore.save();
        mc.player.sendMessage(Text.literal("Removed marker."), false);
        return TypedActionResult.success(mc.player.getMainHandStack());
    }

    private static String worldId(MinecraftClient client) {
        try {
            if (client.getServer() != null) {
                return client.getServer().getSaveProperties().getLevelName();
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "default";
    }
}
