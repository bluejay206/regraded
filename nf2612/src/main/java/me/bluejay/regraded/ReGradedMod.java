package me.bluejay.regraded;

import me.bluejay.regraded.bits.BitApplicator;
import me.bluejay.regraded.bits.ChiselsAndBitsApplicator;
import me.bluejay.regraded.bits.LittleTilesApplicator;
import me.bluejay.regraded.bits.StandaloneApplicator;
import me.bluejay.regraded.command.RgCommands;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(ReGradedMod.MOD_ID)
public final class ReGradedMod {
    public static final String MOD_ID = "regraded";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public ReGradedMod(IEventBus modBus) {
        // Install the applicator if C&B is present, but do not touch its API here.
        // Resolving during mod construction can re-enter C&B setup.
        if (ModList.get().isLoaded("littletiles")) {
            BitApplicator.set(new LittleTilesApplicator());
            LOGGER.info("LittleTiles detected. Bit applicator installed (API resolved on first use).");
        } else if (ModList.get().isLoaded("chiselsandbits")) {
            BitApplicator.set(new ChiselsAndBitsApplicator());
            LOGGER.info("Chisels & Bits detected. Bit applicator installed (API resolved on first use).");
        } else {
            BitApplicator.set(new StandaloneApplicator());
            LOGGER.info("No bit mod present. Regrade will queue only.");
        }
        ModItems.ITEMS.register(modBus);
        ModTabs.TABS.register(modBus);
        RgCommands.register();
        ItemHandlers.register();
        LOGGER.info("ReGraded (26.1.2, NeoForge) loaded.");
    }
}
