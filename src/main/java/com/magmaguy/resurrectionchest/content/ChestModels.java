package com.magmaguy.resurrectionchest.content;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Picks the FreeMinecraftModels model a death chest shows. playerData keeps only the chest's base (free or angelic);
 * the model itself is chosen each time the prop spawns, so installing or uninstalling a pack, or the Christmas season
 * starting or ending, changes existing chests on their next refresh.
 * <p>
 * Order for a chest of size S (single or double):
 * <ol>
 *     <li>angelic base: {@code resurrectionchest_angelic_S_christmas} (Christmas only), {@code resurrectionchest_angelic_S},</li>
 *     <li>then, for both bases: {@code resurrectionchest_free_S_christmas} (Christmas only), {@code resurrectionchest_free_S}.</li>
 * </ol>
 * The first model FreeMinecraftModels has loaded wins. An angelic chest whose angelic model is missing (for example
 * the Christmas Angelic Chest ships no single yet, or Angelic Chest was uninstalled) shows the wooden look instead of
 * nothing.
 */
public final class ChestModels {
    public static final String FREE_BASE = "resurrectionchest_free";
    public static final String PREMIUM_BASE = "resurrectionchest_angelic";
    public static final String NONE = "none";
    public static final String CHRISTMAS_SUFFIX = "_christmas";

    private ChestModels() {
    }

    public static List<String> candidates(String base, boolean doubleChest, boolean christmas) {
        List<String> names = new ArrayList<>();
        if (base == null || base.equals(NONE)) return names;
        String size = doubleChest ? "_double" : "_single";
        if (base.equals(PREMIUM_BASE)) {
            addTier(names, PREMIUM_BASE + size, christmas);
            addTier(names, FREE_BASE + size, christmas);
        } else if (base.equals(FREE_BASE)) {
            addTier(names, FREE_BASE + size, christmas);
        } else {
            // A base this version does not know (hand-edited playerData): keep the old behaviour.
            names.add(base + size);
        }
        return names;
    }

    private static void addTier(List<String> names, String model, boolean christmas) {
        if (christmas) names.add(model + CHRISTMAS_SUFFIX);
        names.add(model);
    }

    /**
     * @return the first candidate {@code loaded} accepts, or null when none is loaded
     */
    public static String resolve(String base, boolean doubleChest, boolean christmas, Predicate<String> loaded) {
        for (String name : candidates(base, doubleChest, christmas)) {
            if (loaded.test(name)) return name;
        }
        return null;
    }

    /**
     * A player with the premium model permission gets the angelic base when any angelic model is loaded: the
     * configured premium single, the plain double, or either Christmas angelic model. The season does not matter
     * here: out of season an angelic chest without a plain angelic model falls back to the wooden look.
     */
    public static boolean premiumModelAvailable(String configuredPremiumSingle, Predicate<String> loaded) {
        if (configuredPremiumSingle != null && !configuredPremiumSingle.isEmpty() && loaded.test(configuredPremiumSingle))
            return true;
        for (String size : List.of("_single", "_double")) {
            if (loaded.test(PREMIUM_BASE + size) || loaded.test(PREMIUM_BASE + size + CHRISTMAS_SUFFIX)) return true;
        }
        return false;
    }
}
