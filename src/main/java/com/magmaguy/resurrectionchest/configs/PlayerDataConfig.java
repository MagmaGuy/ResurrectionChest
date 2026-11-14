package com.magmaguy.resurrectionchest.configs;

import com.magmaguy.magmacore.config.ConfigurationEngine;
import com.magmaguy.magmacore.config.ConfigurationFile;
import com.magmaguy.resurrectionchest.LocationParser;
import com.magmaguy.resurrectionchest.ResurrectionChestObject;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.Map;
import java.util.UUID;

public class PlayerDataConfig extends ConfigurationFile {

    public static final int TRACKED_BLOCK_SCHEMA_VERSION = 1;

    @Getter
    private static PlayerDataConfig instance;

    public record RawPlayerData(String locationString, String chestModel, int trackedBlockSchemaVersion) {
    }

    public PlayerDataConfig() {
        super("playerData.yml");
        instance = this;
    }

    public PlayerDataConfig(File file) {
        super(file);
        instance = this;
    }

    public static void removePlayerData(UUID uuid) {
        removePlayerData(java.util.List.of(uuid));
    }

    public static void removePlayerData(java.util.Collection<UUID> players) {
        for (UUID uuid : players) instance.fileConfiguration.set(uuid.toString(), null);
        ConfigurationEngine.fileSaverCustomValues(instance.fileConfiguration, instance.file);
    }

    public static void addPlayerdata(UUID uuid, Location location, String chestModel) {
        String playerPath = uuid.toString();
        instance.fileConfiguration.set(playerPath + ".location", LocationParser.serializeLocation(location));
        instance.fileConfiguration.set(playerPath + ".chestModel", chestModel);
        instance.fileConfiguration.set(playerPath + ".trackedBlockSchemaVersion", TRACKED_BLOCK_SCHEMA_VERSION);
        ConfigurationEngine.fileSaverCustomValues(instance.fileConfiguration, instance.file);
    }

    public static void markTrackedBlockSchemaCurrent(UUID uuid) {
        instance.fileConfiguration.set(uuid + ".trackedBlockSchemaVersion", TRACKED_BLOCK_SCHEMA_VERSION);
        ConfigurationEngine.fileSaverCustomValues(instance.fileConfiguration, instance.file);
    }

    /**
     * Owed XP lives in this top-level section, keyed by player UUID, outside the
     * per-player registration section that removePlayerData clears. Replacing,
     * breaking or clearing a chest therefore keeps the XP, and the player's next
     * chest pays it out.
     */
    public static final String PENDING_EXPERIENCE_SECTION = "pendingExperience";

    private static String pendingExperiencePath(UUID uuid) {
        return PENDING_EXPERIENCE_SECTION + "." + uuid;
    }

    /**
     * @return the XP stored for this player until they open their chest, or null
     * when none is owed
     */
    public static Integer getPendingExperience(UUID uuid) {
        Object rawExperience = instance.fileConfiguration.get(pendingExperiencePath(uuid));
        if (!(rawExperience instanceof Number number)) return null;
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, number.longValue()));
    }

    public static void setPendingExperience(UUID uuid, int experience) {
        instance.fileConfiguration.set(pendingExperiencePath(uuid), experience);
        ConfigurationEngine.fileSaverCustomValues(instance.fileConfiguration, instance.file);
    }

    public static void clearPendingExperience(UUID uuid) {
        instance.fileConfiguration.set(pendingExperiencePath(uuid), null);
        ConfigurationSection pendingSection =
                instance.fileConfiguration.getConfigurationSection(PENDING_EXPERIENCE_SECTION);
        if (pendingSection != null && pendingSection.getKeys(false).isEmpty())
            instance.fileConfiguration.set(PENDING_EXPERIENCE_SECTION, null);
        ConfigurationEngine.fileSaverCustomValues(instance.fileConfiguration, instance.file);
    }

    public static RawPlayerData getRawPlayerData(UUID uuid) {
        Map<String, Object> data = instance.fileConfiguration.getConfigurationSection(uuid.toString()).getValues(false);
        String locationString = (String) data.get("location");
        String chestModel = (String) data.get("chestModel");
        Object rawSchemaVersion = data.get("trackedBlockSchemaVersion");
        int trackedBlockSchemaVersion = rawSchemaVersion instanceof Number number
                ? number.intValue()
                : 0;
        return new RawPlayerData(locationString, chestModel, trackedBlockSchemaVersion);
    }

    public static void unregisterDeathChestEntry(ResurrectionChestObject resurrectionChestObject) {
        PlayerDataConfig.removePlayerData(resurrectionChestObject.getUuid());

        Player player = Bukkit.getPlayer(resurrectionChestObject.getUuid());
        if (player != null && player.isOnline())
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', DefaultConfig.chestDestructionMessage));
    }

    @Override
    public void initializeValues() {
    }
}
