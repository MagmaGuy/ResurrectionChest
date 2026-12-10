package com.magmaguy.resurrectionchest.content;

import com.magmaguy.magmacore.nightbreak.AbstractNightbreakContentPackage;
import com.magmaguy.magmacore.nightbreak.NightbreakFileUtils;
import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.resurrectionchest.MetadataHandler;
import com.magmaguy.resurrectionchest.commands.ReloadCommand;
import com.magmaguy.resurrectionchest.config.contentpackages.ContentPackageConfigFields;
import com.magmaguy.resurrectionchest.thirdparty.FreeMinecraftModelsSync;
import lombok.Getter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class RCPackage extends AbstractNightbreakContentPackage {
    @Getter
    private static final Map<String, RCPackage> rcPackages = new HashMap<>();
    @Getter
    private final ContentPackageConfigFields contentPackageConfigFields;
    /**
     * The installed-folder entries read once for one getContentState call on this
     * thread, which asks both isDownloaded and isInstalled. Empty otherwise.
     */
    private final ThreadLocal<List<File>> contentStateInstalledEntries = new ThreadLocal<>();

    public RCPackage(ContentPackageConfigFields contentPackageConfigFields) {
        this.contentPackageConfigFields = contentPackageConfigFields;
        rcPackages.put(contentPackageConfigFields.getFilename(), this);
    }

    public static void shutdown() {
        rcPackages.clear();
    }

    @Override
    protected void doInstall(Player player) {
        player.closeInventory();
        List<File> disabledEntries = collectManagedEntries(getDisabledModelsFolder());
        if (disabledEntries.isEmpty()) {
            Logger.sendMessage(player, "&cCould not find the disabled ResurrectionChest model files for " + getDisplayName());
            return;
        }

        NightbreakFileUtils.moveEntriesPreservingRelativePaths(disabledEntries, getDisabledModelsFolder(), getInstalledModelsFolder());
        handleStateSave(player,
                contentPackageConfigFields.setEnabledAndSave(true),
                () -> {
                    if (player.isOnline()) {
                        Logger.sendSimpleMessage(player, "&aReloading FreeMinecraftModels so ResurrectionChest can use " + getDisplayName() + "&a...");
                    }
                    FreeMinecraftModelsSync.reloadAndRefreshModels(player);
                },
                "&cFailed to update ResurrectionChest package state. Check the console.");
    }

    @Override
    protected void doUninstall(Player player) {
        player.closeInventory();
        List<File> installedEntries = collectManagedEntries(getInstalledModelsFolder());
        if (installedEntries.isEmpty()) {
            Logger.sendMessage(player, "&cCould not find the installed ResurrectionChest model files for " + getDisplayName());
            return;
        }

        NightbreakFileUtils.moveEntriesPreservingRelativePaths(installedEntries, getInstalledModelsFolder(), getDisabledModelsFolder());
        handleStateSave(player,
                contentPackageConfigFields.setEnabledAndSave(false),
                () -> {
                    if (player.isOnline()) {
                        Logger.sendSimpleMessage(player, "&aReloading FreeMinecraftModels so ResurrectionChest stops using " + getDisplayName() + "&a...");
                    }
                    FreeMinecraftModelsSync.reloadAndRefreshModels(player);
                },
                "&cFailed to update ResurrectionChest package state. Check the console.");
    }

    private File getInstalledModelsFolder() {
        File fmmFolder = getFreeMinecraftModelsFolder();
        File lowercaseFolder = new File(fmmFolder, "models");
        File uppercaseFolder = new File(fmmFolder, "Models");
        if (lowercaseFolder.exists() || !uppercaseFolder.exists()) {
            return lowercaseFolder;
        }
        return uppercaseFolder;
    }

    private File getDisabledModelsFolder() {
        File fmmFolder = getFreeMinecraftModelsFolder();
        File lowercaseFolder = new File(fmmFolder, "models_disabled");
        File uppercaseFolder = new File(fmmFolder, "Models_disabled");
        if (lowercaseFolder.exists() || !uppercaseFolder.exists()) {
            return lowercaseFolder;
        }
        return uppercaseFolder;
    }

    private File getFreeMinecraftModelsFolder() {
        return new File(MetadataHandler.PLUGIN.getDataFolder().getParentFile(), "FreeMinecraftModels");
    }

    private List<File> collectManagedEntries(File rootFolder) {
        List<String> ownPrefixes = contentPackageConfigFields.getContentFilePrefixes();
        List<File> matches = NightbreakFileUtils.collectRecursiveFiles(rootFolder, ownPrefixes);
        if (matches.isEmpty()) return matches;
        // A broader prefix (resurrectionchest_free_) also matches a Christmas pack's files; leave those to the
        // package whose prefix is longer.
        List<List<String>> otherPrefixes = new ArrayList<>();
        for (RCPackage other : rcPackages.values()) {
            if (other == this) continue;
            List<String> prefixes = other.getContentPackageConfigFields().getContentFilePrefixes();
            if (prefixes != null) otherPrefixes.add(prefixes);
        }
        List<File> owned = new ArrayList<>(matches.size());
        for (File file : matches) {
            if (PackageFileOwnership.owns(file.getName(), ownPrefixes, otherPrefixes)) owned.add(file);
        }
        return owned;
    }

    @Override
    protected JavaPlugin getOwnerPlugin() {
        return (JavaPlugin) MetadataHandler.PLUGIN;
    }

    @Override
    protected String getPluginDisplayName() {
        return "ResurrectionChest";
    }

    @Override
    protected String getContentPageUrl() {
        return "https://nightbreak.io/plugin/resurrectionchest/";
    }

    @Override
    protected List<String> getPackageDescription() {
        return contentPackageConfigFields.getDescription();
    }

    @Override
    protected String getManualImportsFolderName() {
        return "ResurrectionChest imports";
    }

    @Override
    protected String getManualReloadCommand() {
        return "/resurrectionchest reload";
    }

    @Override
    protected void onDownloadStateSaved(Player player) {
        Logger.sendSimpleMessage(player, "&aReloading ResurrectionChest so the new content is imported...");
        ReloadCommand.reload(player);
    }

    @Override
    public String getSeasonId() {
        return contentPackageConfigFields.getSeason();
    }

    @Override
    public String getSeasonalKey() {
        String filename = contentPackageConfigFields.getFilename();
        return filename.endsWith(".yml") ? filename.substring(0, filename.length() - 4) : filename;
    }

    /**
     * The registered package whose prefixes claim {@code modelName} with the longest match, or null. Model files are
     * named after their model, so this is the package a model came from.
     */
    public static RCPackage ownerOfModel(String modelName) {
        RCPackage owner = null;
        int longest = -1;
        for (RCPackage rcPackage : rcPackages.values()) {
            int length = PackageFileOwnership.longestMatchingPrefix(modelName,
                    rcPackage.getContentPackageConfigFields().getContentFilePrefixes());
            if (length > longest) {
                longest = length;
                owner = rcPackage;
            }
        }
        return owner;
    }

    @Override
    public String getNightbreakSlug() {
        return contentPackageConfigFields.getNightbreakSlug();
    }

    @Override
    public String getDisplayName() {
        return contentPackageConfigFields.getName();
    }

    @Override
    public String getDownloadLink() {
        return contentPackageConfigFields.getDownloadLink();
    }

    @Override
    public int getLocalVersion() {
        return contentPackageConfigFields.getVersion();
    }

    @Override
    public CompletableFuture<Void> enableAfterDownload() {
        return contentPackageConfigFields.setEnabledAndSave(true);
    }

    @Override
    protected ContentState getContentState() {
        // isDownloaded always reads the installed folder first, so read it once
        // here and let isInstalled reuse it instead of walking the tree again.
        contentStateInstalledEntries.set(collectManagedEntries(getInstalledModelsFolder()));
        try {
            return super.getContentState();
        } finally {
            contentStateInstalledEntries.remove();
        }
    }

    private List<File> installedEntries() {
        List<File> entries = contentStateInstalledEntries.get();
        return entries != null ? entries : collectManagedEntries(getInstalledModelsFolder());
    }

    @Override
    public boolean isInstalled() {
        return contentPackageConfigFields.isEnabled() && !installedEntries().isEmpty();
    }

    @Override
    public boolean isDownloaded() {
        return !installedEntries().isEmpty()
                || !collectManagedEntries(getDisabledModelsFolder()).isEmpty();
    }
}
