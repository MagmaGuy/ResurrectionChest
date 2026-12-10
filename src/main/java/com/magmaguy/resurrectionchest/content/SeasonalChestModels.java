package com.magmaguy.resurrectionchest.content;

import com.magmaguy.magmacore.seasonal.SeasonalContent;
import com.magmaguy.resurrectionchest.MetadataHandler;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Seasonal packages (Christmas Wooden Chest, Christmas Angelic Chest) are used only while their season is on
 * (plugins/ResurrectionChest/seasonal.yml). Outside it their models are skipped and chests show the regular look.
 */
public final class SeasonalChestModels {
    private SeasonalChestModels() {
    }

    /** False when the model belongs to a seasonal package that is off right now. */
    public static boolean allowed(String modelName) {
        RCPackage owner = RCPackage.ownerOfModel(modelName);
        if (owner == null || owner.getSeasonId() == null) return true;
        return SeasonalContent.of((JavaPlugin) MetadataHandler.PLUGIN).isPackageActive(owner);
    }

    /** Registers the seasonal packages; call after the content packages are loaded. */
    public static void registerPackages() {
        SeasonalContent.of((JavaPlugin) MetadataHandler.PLUGIN).registerPackages(RCPackage.getRcPackages().values());
    }

    /** Starts the season checks; existing chests swap models when a Christmas package turns on or off. */
    public static void start() {
        SeasonalContent seasonal = SeasonalContent.of((JavaPlugin) MetadataHandler.PLUGIN);
        seasonal.addChangeListener(com.magmaguy.resurrectionchest.ResurrectionChestObject::refreshAllModels);
        seasonal.start();
    }
}
