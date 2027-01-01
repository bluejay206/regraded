package me.bluejay.regraded;

import me.bluejay.regraded.bits.BitApplicator;
import me.bluejay.regraded.bits.ChiselsAndBitsApplicator;
import me.bluejay.regraded.bits.RegradeApplicator;
import me.bluejay.regraded.block.ModBlocks;
import me.bluejay.regraded.command.RgCommands;
import java.io.IOException;
import java.nio.file.Files;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReGradedMod implements ModInitializer {
    public static final String MOD_ID = "regraded";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        // Install the applicator if C&B is present, but do not touch its API here.
        // Resolving (or getEntrypointContainers) during onInitialize re-enters Scena/C&B
        // construction and triggers "Can not setup API twice!".
        if (FabricLoader.getInstance().isModLoaded("chiselsandbits")) {
            BitApplicator.set(new ChiselsAndBitsApplicator());
            LOGGER.info("Chisels & Bits detected. Bit applicator installed (API resolved on first use).");
        } else {
            BitApplicator.set(new RegradeApplicator());
            LOGGER.info("Standalone applicator installed. BitColumns is the store.");
        }
        ModBlocks.register();
        RgCommands.register();
        ModItems.register();
        ModTabs.register();
        ItemHandlers.register();
        LOGGER.info("ReGraded (26.4) loaded.");
        try {
            Files.createDirectories(FabricLoader.getInstance().getGameDir().resolve("regraded"));
        } catch (IOException e) {
            LOGGER.warn("Could not create regraded folder", e);
        }
    }
}
