package me.bluejay.regraded.client;

import me.bluejay.regraded.ReGraded;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/**
 * Client entry for NeoForge 1.21.1.
 */
@EventBusSubscriber(modid = ReGraded.MOD_ID, value = Dist.CLIENT)
public final class ReGradedClient {

    private ReGradedClient() {}

    @SubscribeEvent
    public static void onKeyMappings(RegisterKeyMappingsEvent event) {
        ReGradedKeybinds.register(event);
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft client = Minecraft.getInstance();
        String id;
        if (client.getSingleplayerServer() != null) {
            id = client.getSingleplayerServer().getWorldData().getLevelName();
        } else if (client.getCurrentServer() != null) {
            id = client.getCurrentServer().ip;
        } else {
            id = "unknown";
        }
        JobStore.enter(id);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        JobStore.leave();
    }
}
