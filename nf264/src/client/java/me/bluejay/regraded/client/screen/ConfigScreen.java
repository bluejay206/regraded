package me.bluejay.regraded.client.screen;

import me.bluejay.regraded.RgSettings;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Configuration screen. */
public final class ConfigScreen extends Screen {

    private final Screen parent;

    public ConfigScreen(Screen parent) {
        super(Component.literal("ReGraded Configuration"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (this.width - 200) / 2;
        int y = this.height / 2 - 50;

        this.addRenderableWidget(Button.builder(shotNodeLabel(), b -> {
                    RgSettings.toggleAddNodeOnShot();
                    b.setMessage(shotNodeLabel());
                })
                .bounds(x, y, 200, 20)
                .build());

        this.addRenderableWidget(Button.builder(snapLabel(), b -> {
                    RgSettings.toggleSnapToBlock();
                    b.setMessage(snapLabel());
                })
                .bounds(x, y + 25, 200, 20)
                .build());


        this.addRenderableWidget(Button.builder(bakeLabel(), b -> {
                    RgSettings.cycleBakeMethod();
                    b.setMessage(bakeLabel());
                })
                .bounds(x, y + 50, 200, 20)
                .build());


        this.addRenderableWidget(Button.builder(resolutionLabel(), b -> {
                    RgSettings.cycleBitResolution();
                    b.setMessage(resolutionLabel());
                })
                .bounds(x, y + 75, 200, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal("Back"), b -> this.minecraft.gui.setScreen(parent))
                .bounds(x, y + 105, 200, 20)
                .build());
    }

    private static Component shotNodeLabel() {
        return Component.literal("Add node on shot (V): " + (RgSettings.addNodeOnShot() ? "ON" : "OFF"));
    }


    private static Component bakeLabel() {
        String sel = RgSettings.bakeMethod().name();
        String eff = "AUTO".equals(sel) ? " (CUDA if present)" : "";
        return Component.literal("Bake method: " + sel + eff);
    }


    private static Component resolutionLabel() {
        return Component.literal("Bit resolution: " + RgSettings.bits() + "³");
    }

    private static Component snapLabel() {
        return Component.literal("Snap node to block: " + (RgSettings.snapToBlock() ? "ON" : "OFF"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
