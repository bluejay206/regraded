package me.bluejay.regraded.client;

import com.mojang.blaze3d.platform.InputConstants;
import me.bluejay.regraded.ReGraded;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = ReGraded.MOD_ID, value = Dist.CLIENT)
public final class ReGradedKeybinds {
    public static final String CATEGORY = "key.categories.regraded";
    public static final KeyMapping TOGGLE_MARKERS = new KeyMapping(
            "key.regraded.markers",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Z,
            CATEGORY
    );

    private static boolean rawZWasDown;

    private ReGradedKeybinds() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_MARKERS);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        // Plain Z is reserved for LevelHeaded; ReGraded uses Ctrl-Z (or Cmd-Z on macOS).
        long handle = client.getWindow().getWindow();
        boolean rawZ = InputConstants.isKeyDown(handle, GLFW.GLFW_KEY_Z);
        boolean ctrl = InputConstants.isKeyDown(handle, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputConstants.isKeyDown(handle, GLFW.GLFW_KEY_RIGHT_CONTROL)
                || InputConstants.isKeyDown(handle, GLFW.GLFW_KEY_LEFT_SUPER)
                || InputConstants.isKeyDown(handle, GLFW.GLFW_KEY_RIGHT_SUPER);
        if (rawZ && ctrl && !rawZWasDown) {
            PointMarkers.toggle();
        }
        rawZWasDown = rawZ;
        PointMarkers.tick(client);
    }
}
