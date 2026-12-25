package com.magmaguy.resurrectionchest.events;

import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.resurrectionchest.LocationParser;
import com.magmaguy.resurrectionchest.configs.DefaultConfig;
import com.magmaguy.resurrectionchest.configs.PlayerDataConfig;
import com.magmaguy.resurrectionchest.ResurrectionChestObject;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DeathEvent implements Listener {
    /** EliteMobs marks its items with this. It wears them down at a death itself and stops at their last point. */
    private static final NamespacedKey ELITE_ITEM = NamespacedKey.fromString("elitemobs:elitemobsitem");

    // On Paper another plugin can cancel a death. The player keeps everything then, so nothing may be stored.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {

        if (DefaultConfig.blacklistedWorlds.contains(event.getEntity().getWorld().getName())) return;
        if (!event.getEntity().hasPermission("resurrectionchest.use")) return;
        if (event.getKeepInventory()) return;

        Player player = event.getEntity();

        ResurrectionChestObject resurrectionChestObject = ResurrectionChestObject.getResurrectionChest(player);
        if (resurrectionChestObject == null || resurrectionChestObject.getLocation() == null || resurrectionChestObject.getLocation().getWorld() == null)
            return;

        Location chestLocation = resurrectionChestObject.getLocation();

        // Ensure the chunk containing the death chest is loaded before accessing the block.
        // If the player dies far from their chest the chunk may be unloaded, which can cause
        // the block type check to fail and incorrectly unregister the chest.
        if (!chestLocation.getWorld().isChunkLoaded(chestLocation.getBlockX() >> 4, chestLocation.getBlockZ() >> 4)) {
            chestLocation.getWorld().getChunkAt(chestLocation);
        }
        // A double chest across a chunk border only pairs while both of its chunks are
        // loaded. Load the other half before the ownership check and the item transfer.
        boolean allChestHalvesUsable = resurrectionChestObject.loadOtherHalfAcrossChunkBorder();

        Block deathChestBlock = chestLocation.getBlock();

        if (!resurrectionChestObject.hasUsableTrackedChest()) {
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', DefaultConfig.chestMissingMessage));
            resurrectionChestObject.remove();
            return;
        }

        if (!allChestHalvesUsable)
            Logger.warn("The ResurrectionChest of " + player.getName() + " at " +
                    LocationParser.serializeLocation(chestLocation) +
                    " is half of a double chest that did not pair with its other half. Only this half can store the items.");

        Chest deathChest = (Chest) deathChestBlock.getState();

        if (DefaultConfig.enableDurabilityLossOnDeath)
            applyArmorDurabilityPenalty(
                    event.getDrops(),
                    player.getInventory().getArmorContents(),
                    DefaultConfig.durabilityToLower);

        List<ItemStack> overflowList = new ArrayList<>();

        for (ItemStack itemStack : event.getDrops()) {
            if (itemStack == null || itemStack.getType().isAir()) continue;
            Map<Integer, ItemStack> remainders =
                    deathChest.getInventory().addItem(itemStack.clone());
            for (ItemStack remainder : remainders.values()) {
                if (remainder != null && !remainder.getType().isAir())
                    overflowList.add(remainder.clone());
            }
        }

        event.getDrops().clear();
        if (!overflowList.isEmpty()) {
            event.getDrops().addAll(overflowList);
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', DefaultConfig.deathChestFullMessage));
        }

        if (DefaultConfig.storeXP) {
            if (!event.getKeepLevel()) {
                UUID playerUuid = player.getUniqueId();
                long playerExperience = heldExperience(player);
                double retainedRatio = DefaultConfig.xpPercentage;
                int retainedExperience =
                        clampExperience(Math.round(playerExperience * retainedRatio));
                Integer alreadyPending = PlayerDataConfig.getPendingExperience(playerUuid);
                int pendingExperience = alreadyPending == null
                        ? retainedExperience
                        : addExperience(alreadyPending, retainedExperience);
                event.setDroppedExp(0);
                // Persisted outside the chest registration so it survives reloads,
                // restarts and chest replacement until the owner opens their chest.
                PlayerDataConfig.setPendingExperience(playerUuid, pendingExperience);
            }
        }
        player.sendMessage(ChatColor.translateAlternateColorCodes('&', DefaultConfig.deathMessage));

    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChestOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        UUID playerUuid = player.getUniqueId();
        if (!DefaultConfig.storeXP) return;
        Integer experience = PlayerDataConfig.getPendingExperience(playerUuid);
        if (experience == null) return;
        ResurrectionChestObject resurrectionChest = ResurrectionChestObject.getResurrectionChest(player);
        if (resurrectionChest == null || resurrectionChest.getLocation() == null) return;
        if (!resurrectionChest.hasUsableTrackedChest()) return;
        if (!isResurrectionChestInventory(event.getInventory(), resurrectionChest.getLocation())) return;

        // Clear the stored amount before paying it, so a crash between the two
        // can lose this payout but never pay it twice.
        PlayerDataConfig.clearPendingExperience(playerUuid);
        player.giveExp(experience);
    }

    private boolean isResurrectionChestInventory(Inventory openedInventory, Location resurrectionChestLocation) {
        if (openedInventory == null || resurrectionChestLocation == null ||
                resurrectionChestLocation.getWorld() == null)
            return false;
        InventoryHolder holder = openedInventory.getHolder();
        if (holder instanceof Chest openedChest)
            return sameBlock(
                    openedChest.getLocation(),
                    resurrectionChestLocation);
        if (!(holder instanceof DoubleChest doubleChest))
            return false;
        return holderMatchesLocation(
                doubleChest.getLeftSide(),
                resurrectionChestLocation) ||
                holderMatchesLocation(
                        doubleChest.getRightSide(),
                        resurrectionChestLocation);
    }

    private boolean holderMatchesLocation(
            InventoryHolder holder,
            Location resurrectionChestLocation) {
        return holder instanceof Chest chest &&
                sameBlock(chest.getLocation(), resurrectionChestLocation);
    }

    private boolean sameBlock(Location first, Location second) {
        return first != null && second != null &&
                first.getWorld() != null && second.getWorld() != null &&
                first.getWorld().getUID().equals(second.getWorld().getUID()) &&
                first.getBlockX() == second.getBlockX() &&
                first.getBlockY() == second.getBlockY() &&
                first.getBlockZ() == second.getBlockZ();
    }

    /**
     * The points that the player's level and progress are worth. The server's total experience
     * can't be used here: it doesn't go down when levels are spent on enchanting or anvils.
     */
    private static long heldExperience(Player player) {
        double level = Math.max(0, player.getLevel());
        double levelStart;
        double toNextLevel;
        if (level < 16) {
            levelStart = level * level + 6 * level;
            toNextLevel = 2 * level + 7;
        } else if (level < 31) {
            levelStart = 2.5 * level * level - 40.5 * level + 360;
            toNextLevel = 5 * level - 38;
        } else {
            levelStart = 4.5 * level * level - 162.5 * level + 2220;
            toNextLevel = 9 * level - 158;
        }
        return Math.round(levelStart + toNextLevel * player.getExp());
    }

    private static int addExperience(int first, int second) {
        return clampExperience((long) first + second);
    }

    private static int clampExperience(long experience) {
        if (experience <= 0) return 0;
        return (int) Math.min(Integer.MAX_VALUE, experience);
    }

    private static void applyArmorDurabilityPenalty(List<ItemStack> drops,
                                                    ItemStack[] wornArmor,
                                                    int durabilityPenalty) {
        if (durabilityPenalty <= 0 || drops.isEmpty() || wornArmor.length == 0)
            return;

        for (ItemStack wornItem : wornArmor) {
            if (wornItem == null || wornItem.getType().isAir()) continue;

            int dropIndex = findWornDropIndex(drops, wornItem);
            if (dropIndex < 0) continue;

            ItemStack droppedItem = drops.get(dropIndex);
            if (!(droppedItem.getItemMeta() instanceof Damageable damageable))
                continue;
            if (damageable.getPersistentDataContainer().has(ELITE_ITEM)) continue;
            if (damageable.isUnbreakable()) continue;

            long damaged = (long) damageable.getDamage() +
                    durabilityPenalty;
            // A data pack or another plugin can give an item a durability of its own.
            int maximumDurability = damageable.hasMaxDamage() ? damageable.getMaxDamage()
                    : droppedItem.getType().getMaxDurability();
            if (maximumDurability <= 0) continue;
            if (damaged >= maximumDurability) {
                drops.remove(dropIndex);
            } else {
                damageable.setDamage((int) damaged);
                droppedItem.setItemMeta(damageable);
            }
        }
    }

    private static int findWornDropIndex(List<ItemStack> drops,
                                         ItemStack wornItem) {
        for (int index = 0; index < drops.size(); index++) {
            ItemStack droppedItem = drops.get(index);
            if (droppedItem != null && droppedItem.isSimilar(wornItem))
                return index;
        }

        return -1;
    }

}
