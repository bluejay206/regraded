package me.bluejay.regraded.client;

import com.mojang.blaze3d.platform.InputConstants;
import me.bluejay.regraded.JobStore;
import me.bluejay.regraded.ReGradedMod;
import me.bluejay.regraded.RgSettings;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Rebindable keys for ReGraded, matching LevelHeaded's key-per-action pattern.
 * Ctrl-Z (or Cmd-Z on macOS) stays the marker toggle so plain Z remains LevelHeaded's.
 * V adds a node at the player only when RgSettings.addNodeOnShot is on
 * (off by default, so LevelHeaded shot saves do not also add nodes).
 */
@EventBusSubscriber(modid = ReGradedMod.MOD_ID, value = Dist.CLIENT)
public final class KeyCommands {

    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(
            ReGradedMod.id("regraded")
    );

    public static final KeyMapping TOGGLE_MARKERS = new KeyMapping(
            "key.regraded.markers",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UNKNOWN,
            CATEGORY
    );

    public static final KeyMapping ADD_NODE_PLAYER = new KeyMapping(
            "key.regraded.add_node_player",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            CATEGORY
    );

    private static boolean ctrlZWasDown;

    private KeyCommands() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(TOGGLE_MARKERS);
        event.register(ADD_NODE_PLAYER);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getWindow() == null) return;

        long handle = client.getWindow().handle();
        boolean ctrl = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_SUPER) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_SUPER) == GLFW.GLFW_PRESS;
        boolean z = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_Z) == GLFW.GLFW_PRESS;
        boolean down = ctrl && z;
        if (down && !ctrlZWasDown) {
            PointMarkers.toggle();
        }
        ctrlZWasDown = down;

        while (TOGGLE_MARKERS.consumeClick()) {
            PointMarkers.toggle();
        }
        if (RgSettings.addNodeOnShot()) {
            while (ADD_NODE_PLAYER.consumeClick()) {
                addNodeAtPlayer(client);
            }
        }
        PointMarkers.tick(client);
    }

    /** Add a node at the player's feet, matching LevelHeaded's rod capture. */
    public static void addNodeAtPlayer(Minecraft mc) {
        if (mc.player == null) return;
        var pos = mc.player.position();
        double easting = pos.x;
        double northing = -pos.z;
        double elevation = pos.y;
        String id = "N" + (Points.size() + 1);
        Points.list().add(new SurveyPoint(id, easting, northing, elevation, "rod"));
        JobStore.save();
        mc.player.sendSystemMessage(Component.literal(
                String.format("Added node %s at player %.1f, %.1f, %.1f", id, easting, northing, elevation)));
    }
}
