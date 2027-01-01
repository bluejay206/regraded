package me.bluejay.regraded;

import me.bluejay.regraded.bits.BitApplicator;
import me.bluejay.regraded.bits.ChiselsAndBitsApplicator;
import me.bluejay.regraded.bits.LittleTilesApplicator;
import me.bluejay.regraded.bits.StandaloneApplicator;
import me.bluejay.regraded.command.RgCommands;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(ReGraded.MOD_ID)
public final class ReGraded {
    public static final String MOD_ID = "regraded";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public ReGraded(IEventBus modBus) {
        if (ModList.get().isLoaded("littletiles")) {
            BitApplicator.set(new LittleTilesApplicator());
            LOGGER.info("LittleTiles detected. Bit applicator installed (API resolved on first use).");
        } else if (ModList.get().isLoaded("chiselsandbits")) {
            BitApplicator.set(new ChiselsAndBitsApplicator());
            LOGGER.info("Chisels & Bits detected. Bit applicator installed (API resolved on first use).");
        } else {
            BitApplicator.set(new StandaloneApplicator());
            LOGGER.info("Standalone applicator installed.");
        }
        ModItems.ITEMS.register(modBus);
        ModTabs.TABS.register(modBus);
        ItemHandlers.register();
        RgCommands.register();
        LOGGER.info("ReGraded (1.21.1, NeoForge) loaded.");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
