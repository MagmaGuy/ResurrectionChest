package com.magmaguy.resurrectionchest.content;

/**
 * Whether death chests use the Christmas models right now. Until the shared seasonal-content facility is wired in,
 * an installed Christmas pack is always used.
 */
public final class SeasonalChestModels {
    private SeasonalChestModels() {
    }

    public static boolean christmasActive() {
        return true;
    }
}
