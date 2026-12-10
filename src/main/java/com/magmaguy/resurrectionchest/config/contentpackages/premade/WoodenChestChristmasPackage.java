package com.magmaguy.resurrectionchest.config.contentpackages.premade;

import com.magmaguy.magmacore.seasonal.Seasons;
import com.magmaguy.resurrectionchest.config.contentpackages.ContentPackageConfigFields;

import java.util.List;

public class WoodenChestChristmasPackage extends ContentPackageConfigFields {
    public WoodenChestChristmasPackage() {
        super("wooden_chest_christmas",
                true,
                "&2Christmas Wooden Chest",
                List.of("&fA festive wooden death chest for players with the free model permission."),
                "https://nightbreak.io/plugin/resurrectionchest/",
                "resurrectionchest");
        setNightbreakSlug("wooden-chest-christmas");
        // First published as version 2 (the archive ships content_packages/wooden_chest_christmas.yml with it).
        setVersion(2);
        setContentFilePrefixes(List.of(
                "resurrectionchest_free_single_christmas",
                "resurrectionchest_free_double_christmas"));
        setCategory(Category.FREE);
        // Used only from December 1 to January 1 unless the server changes it in seasonal.yml.
        setSeason(Seasons.CHRISTMAS.id());
    }
}
