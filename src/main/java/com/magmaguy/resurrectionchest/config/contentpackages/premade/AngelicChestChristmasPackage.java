package com.magmaguy.resurrectionchest.config.contentpackages.premade;

import com.magmaguy.resurrectionchest.config.contentpackages.ContentPackageConfigFields;

import java.util.List;

public class AngelicChestChristmasPackage extends ContentPackageConfigFields {
    public AngelicChestChristmasPackage() {
        super("angelic_chest_christmas",
                true,
                "&6Christmas Angelic Chest",
                List.of("&fA festive angelic death chest for players with the premium model permission."),
                "https://nightbreak.io/plugin/resurrectionchest/",
                "resurrectionchest");
        setNightbreakSlug("angelic-chest-christmas");
        // First published as version 2 (the archive ships content_packages/angelic_chest_christmas.yml with it).
        setVersion(2);
        setContentFilePrefixes(List.of(
                "resurrectionchest_angelic_single_christmas",
                "resurrectionchest_angelic_double_christmas"));
        setCategory(Category.PREMIUM);
    }
}
