package com.magmaguy.resurrectionchest.config.contentpackages;

import com.magmaguy.resurrectionchest.config.contentpackages.premade.AngelicChestChristmasPackage;
import com.magmaguy.resurrectionchest.config.contentpackages.premade.AngelicChestPackage;
import com.magmaguy.resurrectionchest.config.contentpackages.premade.WoodenChestChristmasPackage;
import com.magmaguy.resurrectionchest.config.contentpackages.premade.WoodenChestPackage;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The Christmas chest packages are seasonal. Their archives ship a package file without a season key that replaces
 * the saved one, so the compiled season must survive it. (The shipped file's {@code category} key is left out here:
 * reading an enum asks the running server's version.)
 */
class SeasonalPackageTest {
    private static ContentPackageConfigFields load(ContentPackageConfigFields fields, String yaml) throws Exception {
        YamlConfiguration saved = new YamlConfiguration();
        saved.loadFromString(yaml);
        fields.setFileConfiguration(saved);
        fields.processConfigFields();
        return fields;
    }

    @Test
    void christmasPackagesAreSeasonalWithTheShippedFile() throws Exception {
        String shipped = """
                name: '&2Christmas Wooden Chest'
                folderName: resurrectionchest
                nightbreakSlug: wooden-chest-christmas
                contentFilePrefixes:
                - resurrectionchest_free_single_christmas
                - resurrectionchest_free_double_christmas
                version: 2
                """;
        assertEquals("christmas", load(new WoodenChestChristmasPackage(), shipped).getSeason());
        assertEquals("christmas", load(new AngelicChestChristmasPackage(), "").getSeason());
    }

    @Test
    void regularPackagesAreNotSeasonal() throws Exception {
        assertNull(load(new WoodenChestPackage(), "").getSeason());
        assertNull(load(new AngelicChestPackage(), "").getSeason());
    }
}
