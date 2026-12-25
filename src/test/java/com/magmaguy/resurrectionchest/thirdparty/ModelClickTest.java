package com.magmaguy.resurrectionchest.thirdparty;

import com.magmaguy.resurrectionchest.MetadataHandler;
import com.magmaguy.resurrectionchest.PersistentObjectHandler;
import com.magmaguy.resurrectionchest.ResurrectionChest;
import com.magmaguy.resurrectionchest.ResurrectionChestObject;
import com.magmaguy.resurrectionchest.configs.DefaultConfig;
import com.magmaguy.resurrectionchest.configs.PlayerDataConfig;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A click on a chest model reaches the model's entity, so claims and chest locks have to be asked about the chest itself. */
class ModelClickTest {
    @TempDir Path directory;
    private ServerMock server;
    private Block chest;
    private PlayerMock owner;
    private PlayerMock stranger;
    private ResurrectionChestObject deathChest;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        ResurrectionChest.plugin = MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("ResurrectionChest");
        new PlayerDataConfig(directory.resolve("playerData.yml").toFile());
        DefaultConfig.enableHighCompatibility = true;
        DefaultConfig.chestMissingMessage = "Missing.";
        Location location = new Location(server.addSimpleWorld("claimed"), 8, 64, 8);
        location.getChunk().load();
        chest = location.getBlock();
        chest.setType(Material.CHEST);
        owner = server.addPlayer("Owner");
        stranger = server.addPlayer("Stranger");
        owner.teleport(location);
        stranger.teleport(location);
        deathChest = new ResurrectionChestObject(owner, location);
    }

    @AfterEach
    void tearDown() {
        ResurrectionChestObject.shutdown();
        ResurrectionChestObject.getResurrectionChests().clear();
        PersistentObjectHandler.shutdown();
        MockBukkit.unmock();
        ResurrectionChest.plugin = MetadataHandler.PLUGIN = null;
    }

    @Test
    void aClaimOrLockThatRefusesTheChestKeepsItShut() {
        Plugin protection = MockBukkit.createMockPlugin("Protection");
        for (Consumer<PlayerInteractEvent> refusal : List.<Consumer<PlayerInteractEvent>>of(
                event -> event.setUseInteractedBlock(Event.Result.DENY),
                event -> event.setCancelled(true))) {
            Listener lock = new Clicks(event -> {
                if (chest.equals(event.getClickedBlock())) refusal.accept(event);
            });
            server.getPluginManager().registerEvents(lock, protection);

            ModelClick.open(stranger, deathChest);

            assertNotSame(InventoryType.CHEST, stranger.getOpenInventory().getType());
            org.bukkit.event.HandlerList.unregisterAll(lock);
        }
    }

    @Test
    void anUnprotectedChestOpensAsAPlainOneDoes() {
        List<PlayerInteractEvent> clicks = new ArrayList<>();
        server.getPluginManager().registerEvents(new Clicks(clicks::add), MockBukkit.createMockPlugin("Protection"));
        stranger.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND));

        ModelClick.open(stranger, deathChest);

        assertEquals(InventoryType.CHEST, stranger.getOpenInventory().getType());
        assertEquals(1, clicks.size());
        assertEquals(Action.RIGHT_CLICK_BLOCK, clicks.get(0).getAction());
        assertEquals(chest, clicks.get(0).getClickedBlock());
        assertNull(clicks.get(0).getItem(), "the item in the hand is not being used");
    }

    /** As before the check: a claim someone made around the chest later must not cost its owner their items. */
    @Test
    void theOwnerAlwaysGetsTheirChest() {
        server.getPluginManager().registerEvents(new Clicks(event -> event.setCancelled(true)), MockBukkit.createMockPlugin("Protection"));

        ModelClick.open(owner, deathChest);

        assertEquals(InventoryType.CHEST, owner.getOpenInventory().getType());
    }

    /** FreeMinecraftModels would open the model again a tick later, EliteMobs would cast a power. */
    @Test
    void ourOwnPluginsDoNotTakeItForASecondClick() {
        List<PlayerInteractEvent> clicks = new ArrayList<>();
        server.getPluginManager().registerEvents(new Clicks(clicks::add), MockBukkit.loadSimple(MagmaGuyPlugin.class));

        ModelClick.open(stranger, deathChest);

        assertTrue(clicks.isEmpty());
        assertEquals(InventoryType.CHEST, stranger.getOpenInventory().getType());
    }

    @Test
    void aBrokenPluginDoesNotKeepTheChestShut() {
        server.getPluginManager().registerEvents(new Clicks(event -> {
            throw new IllegalStateException("Fixture failure");
        }), MockBukkit.createMockPlugin("Broken"));

        ModelClick.open(stranger, deathChest);

        assertEquals(InventoryType.CHEST, stranger.getOpenInventory().getType());
    }

    public static class MagmaGuyPlugin extends JavaPlugin {
    }

    private record Clicks(Consumer<PlayerInteractEvent> answer) implements Listener {
        @EventHandler public void click(PlayerInteractEvent event) { answer.accept(event); }
    }
}
