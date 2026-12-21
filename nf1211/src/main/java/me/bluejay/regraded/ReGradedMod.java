package me.bluejay.regraded;

import me.bluejay.regraded.bits.BitApplicator;
import me.bluejay.regraded.bits.LittleTilesApplicator;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(ReGradedMod.MOD_ID)
public class ReGradedMod {
    public static final String MOD_ID = "regraded";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public ReGradedMod() {
        LOGGER.info("ReGraded (NeoForge 1.21.1) loaded.");
        if (FMLLoader.getLoadingModList().getModFileById("littletiles") != null) {
            BitApplicator.set(new LittleTilesApplicator());
            LOGGER.info("LittleTiles detected. Applicator installed (API resolved on first use).");
        } else {
            LOGGER.info("LittleTiles not present. Bit applicator disabled.");
        }
    }
}
