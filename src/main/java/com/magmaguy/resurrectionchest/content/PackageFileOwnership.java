package com.magmaguy.resurrectionchest.content;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Decides which content package a model file belongs to when several packages' prefixes match it. Wooden Chest's
 * {@code resurrectionchest_free_} also matches the Christmas Wooden Chest's {@code resurrectionchest_free_single_christmas},
 * so a plain prefix match would let one package install, uninstall and report the other's files. The package with
 * the longest matching prefix owns the file. Servers keep the broad prefixes saved in their package files, so this
 * has to hold for whatever prefixes are configured, not only the compiled defaults.
 */
public final class PackageFileOwnership {
    private PackageFileOwnership() {
    }

    /**
     * @return the length of the longest prefix in {@code prefixes} that {@code fileName} starts with (case-insensitive),
     * or -1 when none matches
     */
    public static int longestMatchingPrefix(String fileName, Collection<String> prefixes) {
        if (fileName == null || prefixes == null) return -1;
        String name = fileName.toLowerCase(Locale.ROOT);
        int longest = -1;
        for (String prefix : prefixes) {
            if (prefix == null || prefix.isEmpty()) continue;
            if (name.startsWith(prefix.toLowerCase(Locale.ROOT)) && prefix.length() > longest) longest = prefix.length();
        }
        return longest;
    }

    /**
     * @param ownPrefixes   the prefixes of the package asking
     * @param otherPackages the prefixes of every other registered package
     * @return true when the file matches one of {@code ownPrefixes} and no other package has a longer matching prefix
     */
    public static boolean owns(String fileName, List<String> ownPrefixes, Collection<? extends Collection<String>> otherPackages) {
        int own = longestMatchingPrefix(fileName, ownPrefixes);
        if (own < 0) return false;
        if (otherPackages == null) return true;
        for (Collection<String> other : otherPackages) {
            if (longestMatchingPrefix(fileName, other) > own) return false;
        }
        return true;
    }
}
