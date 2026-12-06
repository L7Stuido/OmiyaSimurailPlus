package com.crystaelix.simurail.addon.compat;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import net.neoforged.fml.ModList;
import org.slf4j.LoggerFactory;

/** The API-dependent implementation is loaded only when the optional mod is present. */
public final class PhotomancyCompat {
    private PhotomancyCompat() {}
    public static void tryRegister() {
        if (!ModList.get().isLoaded("sable_schematic_api")) return;
        try {
            SimurailBlueprintCompat.register();
        } catch (LinkageError | RuntimeException e) {
            LoggerFactory.getLogger(SimurailBrakeWeakener.MOD_ID).error("Could not register Photomancy blueprint compatibility", e);
        }
    }
}
