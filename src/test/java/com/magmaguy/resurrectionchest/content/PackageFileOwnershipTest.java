package com.magmaguy.resurrectionchest.content;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PackageFileOwnershipTest {
    private static final List<String> WOODEN = List.of("resurrectionchest_free_");
    private static final List<String> ANGELIC = List.of("resurrectionchest_angelic_");
    private static final List<String> WOODEN_XMAS = List.of("resurrectionchest_free_single_christmas", "resurrectionchest_free_double_christmas");
    private static final List<String> ANGELIC_XMAS = List.of("resurrectionchest_angelic_single_christmas", "resurrectionchest_angelic_double_christmas");

    @Test
    void broadPrefixLeavesChristmasFilesToTheChristmasPack() {
        assertFalse(PackageFileOwnership.owns("resurrectionchest_free_single_christmas.bbmodel", WOODEN, List.of(ANGELIC, WOODEN_XMAS, ANGELIC_XMAS)));
        assertTrue(PackageFileOwnership.owns("resurrectionchest_free_single_christmas.bbmodel", WOODEN_XMAS, List.of(WOODEN, ANGELIC, ANGELIC_XMAS)));
        assertFalse(PackageFileOwnership.owns("resurrectionchest_angelic_double_christmas.bbmodel", ANGELIC, List.of(WOODEN, WOODEN_XMAS, ANGELIC_XMAS)));
        assertTrue(PackageFileOwnership.owns("resurrectionchest_angelic_double_christmas.bbmodel", ANGELIC_XMAS, List.of(WOODEN, ANGELIC, WOODEN_XMAS)));
    }

    @Test
    void regularFilesStayWithTheRegularPack() {
        assertTrue(PackageFileOwnership.owns("resurrectionchest_free_single.bbmodel", WOODEN, List.of(ANGELIC, WOODEN_XMAS, ANGELIC_XMAS)));
        assertFalse(PackageFileOwnership.owns("resurrectionchest_free_single.bbmodel", WOODEN_XMAS, List.of(WOODEN)));
        assertTrue(PackageFileOwnership.owns("RESURRECTIONCHEST_ANGELIC_DOUBLE.bbmodel", ANGELIC, List.of(WOODEN, ANGELIC_XMAS)));
    }

    @Test
    void withoutOtherPackagesThePrefixDecides() {
        assertTrue(PackageFileOwnership.owns("resurrectionchest_free_single_christmas.bbmodel", WOODEN, List.of()));
        assertEquals(-1, PackageFileOwnership.longestMatchingPrefix("other.bbmodel", WOODEN));
    }
}
