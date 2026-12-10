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

    private static final Predicate<String> ALL = loaded(
            "resurrectionchest_free_single", "resurrectionchest_free_double",
            "resurrectionchest_free_single_christmas", "resurrectionchest_free_double_christmas",
            "resurrectionchest_angelic_single", "resurrectionchest_angelic_double",
            "resurrectionchest_angelic_double_christmas");

    @Test
    void christmasModelWinsInSeason() {
        assertEquals("resurrectionchest_free_single_christmas", ChestModels.resolve("resurrectionchest_free", false, true, ALL));
        assertEquals("resurrectionchest_free_double_christmas", ChestModels.resolve("resurrectionchest_free", true, true, ALL));
        assertEquals("resurrectionchest_angelic_double_christmas", ChestModels.resolve("resurrectionchest_angelic", true, true, ALL));
    }

    @Test
    void regularModelOutOfSeason() {
        assertEquals("resurrectionchest_free_single", ChestModels.resolve("resurrectionchest_free", false, false, ALL));
        assertEquals("resurrectionchest_angelic_double", ChestModels.resolve("resurrectionchest_angelic", true, false, ALL));
    }

    @Test
    void angelicSingleWithoutChristmasSingleKeepsThePlainAngelic() {
        assertEquals("resurrectionchest_angelic_single", ChestModels.resolve("resurrectionchest_angelic", false, true, ALL));
    }

    @Test
    void angelicChestFallsBackToTheWoodenLook() {
        Predicate<String> onlyChristmasPacks = loaded("resurrectionchest_free_single_christmas",
                "resurrectionchest_free_double_christmas", "resurrectionchest_angelic_double_christmas");
        assertEquals("resurrectionchest_free_single_christmas", ChestModels.resolve("resurrectionchest_angelic", false, true, onlyChristmasPacks));
        assertNull(ChestModels.resolve("resurrectionchest_angelic", false, false, onlyChristmasPacks));
        assertEquals("resurrectionchest_free_single",
                ChestModels.resolve("resurrectionchest_angelic", false, false, loaded("resurrectionchest_free_single")));
    }

    @Test
    void noneAndUnknownBases() {
        assertNull(ChestModels.resolve("none", false, true, ALL));
        assertEquals("custom_single", ChestModels.resolve("custom", false, true, loaded("custom_single")));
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
