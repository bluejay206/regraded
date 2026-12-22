package me.bluejay.regraded.client;

import com.mojang.blaze3d.platform.InputConstants;
import me.bluejay.regraded.JobStore;
import me.bluejay.regraded.ReGradedMod;
import me.bluejay.regraded.RgSettings;
import me.bluejay.regraded.client.input.KeyInput;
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
 * <p>
 * Each action is one {@code KeyMapping}. The tick reads only {@code consumeClick()}
 * and {@code KeyInput.isCtrlOrCmdDown()} — no raw key codes — so rebinding and
 * the controls-screen conflict check work. Ctrl-Z (Cmd-Z on macOS) is the
 * convention for markers so plain Z stays LevelHeaded's; the key itself is
 * rebindable. V adds a node at the player only when {@code RgSettings.addNodeOnShot}
 * is on (off by default).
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
            GLFW.GLFW_KEY_Z,
            CATEGORY
    );

    public static final KeyMapping ADD_NODE_PLAYER = new KeyMapping(
            "key.regraded.add_node_player",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            CATEGORY
    );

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

        while (TOGGLE_MARKERS.consumeClick()) {
            // Ctrl-Z / Cmd-Z only, so plain Z stays LevelHeaded's.
            // The key itself is rebindable; the Ctrl guard is the convention.
            if (KeyInput.isCtrlOrCmdDown()) {
                PointMarkers.toggle();
            }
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
