package me.bluejay.regraded;

import me.bluejay.regraded.bits.BitApplicator;
import me.bluejay.regraded.bits.ChiselsAndBitsApplicator;
import me.bluejay.regraded.bits.StandaloneApplicator;
import me.bluejay.regraded.command.RgCommands;
import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReGraded implements ModInitializer {
    public static final String MOD_ID = "regraded";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ChiselsAndBitsApplicator cab = new ChiselsAndBitsApplicator();
        if (cab.isAvailable()) {
            BitApplicator.set(cab);
            LOGGER.info("Chisels & Bits detected. Bit applicator enabled.");
        } else {
            BitApplicator.set(new StandaloneApplicator());
            LOGGER.info("Standalone applicator installed.");
        }
        ModItems.register();
        ModTabs.register();
        ItemHandlers.register();
        RgCommands.register();
        LOGGER.info("ReGraded (1.21.1) loaded.");
    }
}
