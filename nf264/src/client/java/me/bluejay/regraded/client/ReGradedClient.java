package me.bluejay.regraded.client;

import me.bluejay.regraded.JobStore;
import me.bluejay.regraded.ModItems;
import me.bluejay.regraded.ReGradedMod;
import me.bluejay.regraded.RgSettings;
import me.bluejay.regraded.client.screen.HubScreen;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entry for NeoForge 26.1.2.
 */
@EventBusSubscriber(modid = ReGradedMod.MOD_ID, value = Dist.CLIENT)
public final class ReGradedClient {
    public static final Logger LOGGER = LoggerFactory.getLogger("regraded");
    private static final double RAY_RANGE = 100.0;

    private ReGradedClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        LOGGER.info("ReGraded client initialized (26.1.2, NeoForge)");
    }

    @SubscribeEvent
    public static void onKeyMappings(RegisterKeyMappingsEvent event) {
        KeyCommands.register(event);
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft client = Minecraft.getInstance();
        String id = worldId(client);
        JobStore.enter(id);
        LOGGER.info("ReGraded loaded {} points for world {}", Points.size(), id);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        JobStore.leave();
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide()) return;
        var stack = event.getItemStack();
        Minecraft mc = Minecraft.getInstance();

        InteractionResult result = InteractionResult.PASS;
        if (stack.is(ModItems.HUB.get())) {
            mc.execute(() -> mc.gui.setScreen(new HubScreen()));
            result = InteractionResult.SUCCESS;
        } else if (stack.is(ModItems.ADD_NODE.get())) {
            result = addNode(mc);
        } else if (stack.is(ModItems.ADD_NODE_PLAYER.get())) {
            KeyCommands.addNodeAtPlayer(mc);
            result = InteractionResult.SUCCESS;
        } else if (stack.is(ModItems.DELETE_NODE.get())) {
            result = deleteNode(mc);
        }

        if (result != InteractionResult.PASS) {
            event.setCancellationResult(result);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        updateDeleteHighlight(Minecraft.getInstance());
    }

    /** While the delete tool is held, highlight the marker stake under the crosshair. */
    private static void updateDeleteHighlight(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            PointMarkers.setHighlight(-1);
            return;
        }
        if (!mc.player.getMainHandItem().is(ModItems.DELETE_NODE.get())
                && !mc.player.getOffhandItem().is(ModItems.DELETE_NODE.get())) {
            PointMarkers.setHighlight(-1);
            return;
        }
        Vec3 origin = mc.player.getEyePosition(1.0f);
        Vec3 direction = mc.player.getLookAngle();
        int idx = PointMarkers.raycast(origin, direction, RAY_RANGE);
        PointMarkers.setHighlight(idx);
    }

    private static InteractionResult addNode(Minecraft mc) {
        if (mc.player == null || mc.level == null) return InteractionResult.PASS;
        HitResult hit = mc.player.pick(RAY_RANGE, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            mc.player.sendSystemMessage(Component.literal("No block in look direction."));
            return InteractionResult.SUCCESS;
        }
        Vec3 loc = ((BlockHitResult) hit).getLocation();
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
        mc.player.sendSystemMessage(Component.literal(
                String.format("Added node %s at %.4f, %.4f, %.4f", id, easting, northing, elevation)));
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult deleteNode(Minecraft mc) {
        if (mc.player == null || mc.level == null) return InteractionResult.PASS;
        Vec3 origin = mc.player.getEyePosition(1.0f);
        Vec3 direction = mc.player.getLookAngle();
        int idx = PointMarkers.raycast(origin, direction, RAY_RANGE);
        if (idx < 0) {
            mc.player.sendSystemMessage(Component.literal("No marker under crosshair."));
            return InteractionResult.SUCCESS;
        }
        Points.list().removeAt(idx);
        JobStore.save();
        mc.player.sendSystemMessage(Component.literal("Removed marker."));
        return InteractionResult.SUCCESS;
    }

    private static String worldId(Minecraft client) {
        try {
            if (client.getSingleplayerServer() != null) {
                return client.getSingleplayerServer().getWorldData().getLevelName();
            }
            if (client.getCurrentServer() != null) {
                return client.getCurrentServer().ip;
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "default";
    }
}
