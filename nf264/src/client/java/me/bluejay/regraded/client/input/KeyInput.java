package me.bluejay.regraded.client.input;

import com.mojang.blaze3d.platform.InputConstants;

/** Modifier checks. 26.4 isKeyDown takes only the scancode. */
public final class KeyInput {
    private KeyInput() {}

    public static boolean isCtrlOrCmdDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_LGUI)
                || InputConstants.isKeyDown(InputConstants.KEY_RGUI);
    }
}
