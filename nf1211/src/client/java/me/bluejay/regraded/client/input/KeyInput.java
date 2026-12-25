package me.bluejay.regraded.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Modifier checks. 1.21.1 isKeyDown takes the window handle. */
public final class KeyInput {
    private KeyInput() {}

    public static boolean isCtrlOrCmdDown() {
        long handle = Minecraft.getInstance().getWindow().getWindow();
        return InputConstants.isKeyDown(handle, InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(handle, InputConstants.KEY_RCONTROL)
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_SUPER) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_SUPER) == GLFW.GLFW_PRESS;
    }
}
