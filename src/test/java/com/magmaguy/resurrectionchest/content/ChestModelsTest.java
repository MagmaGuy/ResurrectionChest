package com.magmaguy.resurrectionchest.content;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class ChestModelsTest {
    private static Predicate<String> loaded(String... names) {
        Set<String> set = Set.of(names);
        return set::contains;
    }

    /** Out of season: Christmas models are loaded but not usable. */
    private static Predicate<String> outOfSeason(Predicate<String> loaded) {
        return name -> loaded.test(name) && !name.endsWith("_christmas");
    }

    private static final Predicate<String> ALL = loaded(
            "resurrectionchest_free_single", "resurrectionchest_free_double",
            "resurrectionchest_free_single_christmas", "resurrectionchest_free_double_christmas",
            "resurrectionchest_angelic_single", "resurrectionchest_angelic_double",
            "resurrectionchest_angelic_double_christmas");

    @Test
    void christmasModelWinsInSeason() {
        assertEquals("resurrectionchest_free_single_christmas", ChestModels.resolve("resurrectionchest_free", false, ALL));
        assertEquals("resurrectionchest_free_double_christmas", ChestModels.resolve("resurrectionchest_free", true, ALL));
        assertEquals("resurrectionchest_angelic_double_christmas", ChestModels.resolve("resurrectionchest_angelic", true, ALL));
    }

    @Test
    void regularModelOutOfSeason() {
        assertEquals("resurrectionchest_free_single", ChestModels.resolve("resurrectionchest_free", false, outOfSeason(ALL)));
        assertEquals("resurrectionchest_angelic_double", ChestModels.resolve("resurrectionchest_angelic", true, outOfSeason(ALL)));
    }

    @Test
    void angelicSingleWithoutChristmasSingleKeepsThePlainAngelic() {
        assertEquals("resurrectionchest_angelic_single", ChestModels.resolve("resurrectionchest_angelic", false, ALL));
    }

    @Test
    void christmasAngelicSingleWinsOnceItIsInstalled() {
        Predicate<String> withSingle = name -> ALL.test(name) || name.equals("resurrectionchest_angelic_single_christmas");
        assertEquals("resurrectionchest_angelic_single_christmas", ChestModels.resolve("resurrectionchest_angelic", false, withSingle));
        assertEquals("resurrectionchest_angelic_single", ChestModels.resolve("resurrectionchest_angelic", false, outOfSeason(withSingle)));
    }

    @Test
    void angelicChestFallsBackToTheWoodenLook() {
        Predicate<String> onlyChristmasPacks = loaded("resurrectionchest_free_single_christmas",
                "resurrectionchest_free_double_christmas", "resurrectionchest_angelic_double_christmas");
        assertEquals("resurrectionchest_free_single_christmas", ChestModels.resolve("resurrectionchest_angelic", false, onlyChristmasPacks));
        assertNull(ChestModels.resolve("resurrectionchest_angelic", false, outOfSeason(onlyChristmasPacks)));
        assertEquals("resurrectionchest_free_single",
                ChestModels.resolve("resurrectionchest_angelic", false, outOfSeason(loaded("resurrectionchest_free_single"))));
    }

    @Test
    void noneAndUnknownBases() {
        assertNull(ChestModels.resolve("none", false, ALL));
        assertEquals("custom_single", ChestModels.resolve("custom", false, loaded("custom_single")));
    }

    @Test
    void premiumDetectedFromAnyAngelicModel() {
        String configured = "resurrectionchest_angelic_single";
        assertTrue(ChestModels.premiumModelAvailable(configured, loaded("resurrectionchest_angelic_single")));
        assertTrue(ChestModels.premiumModelAvailable(configured, loaded("resurrectionchest_angelic_double_christmas")));
        assertTrue(ChestModels.premiumModelAvailable(configured, loaded("resurrectionchest_angelic_single_christmas")));
        assertTrue(ChestModels.premiumModelAvailable("my_premium", loaded("my_premium")));
        assertFalse(ChestModels.premiumModelAvailable(configured, loaded("resurrectionchest_free_single_christmas")));
    }
}
