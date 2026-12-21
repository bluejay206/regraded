package me.bluejay.regraded.client;

import net.minecraft.client.util.InputUtil;
import me.bluejay.regraded.JobStore;
import me.bluejay.regraded.ModItems;
import me.bluejay.regraded.ReGraded;
import me.bluejay.regraded.RgSettings;
import me.bluejay.regraded.core.Points;
import me.bluejay.regraded.core.SurveyPoint;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Rebindable keys for ReGraded, matching LevelHeaded's key-per-action pattern.
 * Ctrl-Z stays the marker toggle so plain Z remains LevelHeaded's.
 * V adds a node at the player only when RgSettings.addNodeOnShot is on
 * (off by default, so LevelHeaded shot saves do not also add nodes).
 */
public final class KeyCommands {

    public static KeyBinding TOGGLE_MARKERS;
    public static KeyBinding ADD_NODE_PLAYER;

    private static boolean ctrlZWasDown;

    private KeyCommands() {}

    public static void register() {
        TOGGLE_MARKERS = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.regraded.markers",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
                "key.categories.regraded"
        ));
        ADD_NODE_PLAYER = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.regraded.add_node_player",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                "key.categories.regraded"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.getWindow() == null) return;

            long handle = client.getWindow().handle();
            boolean ctrl = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                    || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
            boolean z = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_Z) == GLFW.GLFW_PRESS;
            boolean down = ctrl && z;
            if (down && !ctrlZWasDown) {
                PointMarkers.toggle();
            }
            ctrlZWasDown = down;

            if (TOGGLE_MARKERS != null) {
                while (TOGGLE_MARKERS.consumeClick()) {
                    PointMarkers.toggle();
                }
            }
            if (ADD_NODE_PLAYER != null && RgSettings.addNodeOnShot()) {
                while (ADD_NODE_PLAYER.consumeClick()) {
                    addNodeAtPlayer(client);
                }
            }
            PointMarkers.tick(client);
        });
    }

    /** Add a node at the player's feet, matching LevelHeaded's rod capture. */
    public static void addNodeAtPlayer(MinecraftClient mc) {
        if (mc.player == null) return;
        var pos = mc.player.position();
        double easting = pos.x;
        double northing = -pos.z;
        double elevation = pos.y;
        String id = "N" + (Points.size() + 1);
        Points.list().add(new SurveyPoint(id, easting, northing, elevation, "rod"));
        JobStore.save();
        mc.player.sendMessage(Text.literal(
                String.format("Added node %s at player %.1f, %.1f, %.1f", id, easting, northing, elevation), false));
    }
}
