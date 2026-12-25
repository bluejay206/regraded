package me.bluejay.regraded.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

/** Modifier checks through InputConstants. 26.1.2 isKeyDown takes the Window. */
public final class KeyInput {
    private KeyInput() {}

    public static boolean isCtrlOrCmdDown() {
        Window w = Minecraft.getInstance().getWindow();
        return InputConstants.isKeyDown(w, InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(w, InputConstants.KEY_RCONTROL)
                || InputConstants.isKeyDown(w, InputConstants.KEY_LSUPER)
                || InputConstants.isKeyDown(w, InputConstants.KEY_RSUPER);
    }
}
