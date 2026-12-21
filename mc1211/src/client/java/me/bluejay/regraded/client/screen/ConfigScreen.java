package me.bluejay.regraded.client.screen;

import me.bluejay.regraded.RgSettings;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Configuration screen. */
public final class ConfigScreen extends Screen {

    private final Screen parent;

    public ConfigScreen(Screen parent) {
        super(Text.literal("ReGraded Configuration"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (this.width - 200) / 2;
        int y = this.height / 2 - 50;

        this.addRenderableWidget(ButtonWidget.builder(shotNodeLabel(), b -> {
                    RgSettings.toggleAddNodeOnShot();
                    b.setMessage(shotNodeLabel());
                })
                .bounds(x, y, 200, 20)
                .build());

        this.addRenderableWidget(ButtonWidget.builder(snapLabel(), b -> {
                    RgSettings.toggleSnapToBlock();
                    b.setMessage(snapLabel());
                })
                .bounds(x, y + 25, 200, 20)
                .build());

        this.addRenderableWidget(ButtonWidget.builder(Text.literal("Back"), b -> this.minecraft.setScreen(parent))
                .bounds(x, y + 55, 200, 20)
                .build());
    }

    private static Text shotNodeLabel() {
        return Text.literal("Add node on shot (V): " + (RgSettings.addNodeOnShot() ? "ON" : "OFF"));
    }

    private static Text snapLabel() {
        return Text.literal("Snap node to block: " + (RgSettings.snapToBlock() ? "ON" : "OFF"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
