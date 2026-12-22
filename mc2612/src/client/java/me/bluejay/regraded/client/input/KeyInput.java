package me.bluejay.regraded.client.input;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/** Modifier checks through InputUtil, never raw key codes in the tick path. */
public final class KeyInput {
    private KeyInput() {}

    public static boolean isCtrlOrCmdDown() {
        long handle = MinecraftClient.getInstance().getWindow().getHandle();
        return InputUtil.isKeyPressed(handle, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputUtil.isKeyPressed(handle, GLFW.GLFW_KEY_RIGHT_CONTROL)
                || InputUtil.isKeyPressed(handle, GLFW.GLFW_KEY_LEFT_SUPER)
                || InputUtil.isKeyPressed(handle, GLFW.GLFW_KEY_RIGHT_SUPER);
    }
}
