package com.magmaguy.resurrectionchest.thirdparty;

import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.resurrectionchest.ResurrectionChestObject;
import com.magmaguy.resurrectionchest.configs.DefaultConfig;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;

/** Opens a death chest for a player who clicked its model. */
public final class ModelClick {
    private ModelClick() {
    }

    static boolean open(Player player, ResurrectionChestObject deathChest) {
        // Require the current registration's owner/type tags, not
        // merely a replacement chest at the old coordinates.
        if (!deathChest.hasUsableTrackedChest()) {
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', DefaultConfig.chestMissingMessage));
            return false;
        }
        Block block = deathChest.getLocation().getBlock();
        // Owners always reach their items. A claim made around the chest later would otherwise keep them for good.
        if (!deathChest.getUuid().equals(player.getUniqueId()) && !mayUse(player, block)) return false;

        Chest chest = (Chest) block.getState();
        player.playSound(chest.getLocation(), Sound.BLOCK_CHEST_OPEN, 1.0f, 1.0f);
        player.openInventory(chest.getInventory());
        return true;
    }

    /**
     * Asks the server's claim and chest-lock plugins about a right click on the chest itself. What they saw was a click on
     * the model's entity, for Bedrock an attack, or a sign beside the chest, so they never decided about the chest.
     */
    public static boolean mayUse(Player player, Block chest) {
        // Without the item in the hand, because this click does not use it. From below, because BlockLocker looks into the
        // hand itself: with a sign there it locks the chest instead of answering, on every side but that one.
        PlayerInteractEvent click = new PlayerInteractEvent(
                player, Action.RIGHT_CLICK_BLOCK, null, chest, BlockFace.DOWN, EquipmentSlot.HAND);
        for (RegisteredListener listener : PlayerInteractEvent.getHandlerList().getRegisteredListeners()) {
            Plugin plugin = listener.getPlugin();
            // Our own plugins protect no chests and would take it for a second click: FreeMinecraftModels opens the
            // model again, EliteMobs casts a power.
            if (!plugin.isEnabled() || plugin.getDescription().getMain().startsWith("com.magmaguy.")) continue;
            try {
                listener.callEvent(click);
            } catch (Exception failure) {
                Logger.warn("[ResurrectionChest] " + plugin.getName() + " failed to answer whether " + player.getName()
                        + " may open a death chest: " + failure);
            }
        }
        return click.useInteractedBlock() != Event.Result.DENY;
    }
}
