package com.magmaguy.resurrectionchest.events;

import com.magmaguy.resurrectionchest.MetadataHandler;
import com.magmaguy.resurrectionchest.LocationParser;
import com.magmaguy.resurrectionchest.PersistentObjectHandler;
import com.magmaguy.resurrectionchest.ResurrectionChest;
import com.magmaguy.resurrectionchest.ResurrectionChestObject;
import com.magmaguy.resurrectionchest.configs.DefaultConfig;
import com.magmaguy.resurrectionchest.configs.PlayerDataConfig;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Chest;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class DeathStorageTest {
    @TempDir Path directory;
    private ServerMock server;
    private PlayerMock player;
    private Chest chest;

    @BeforeEach
    void registerProductionHandler() {
        server = MockBukkit.mock();
        Plugin plugin = MockBukkit.createMockPlugin("ResurrectionChest");
        ResurrectionChest.plugin = MetadataHandler.PLUGIN = plugin;
        new PlayerDataConfig(directory.resolve("playerData.yml").toFile());
        DefaultConfig.blacklistedWorlds = List.of();
        DefaultConfig.enableHighCompatibility = false;
        DefaultConfig.enableDurabilityLossOnDeath = false;
        DefaultConfig.storeXP = true;
        DefaultConfig.xpPercentage = 0.75;
        DefaultConfig.deathMessage = "Stored.";
        DefaultConfig.chestMissingMessage = "Missing.";
        DefaultConfig.chestDestructionMessage = "Removed.";
        DefaultConfig.deathChestRemovedMessage = "Removed.";
        DefaultConfig.resurrectionChestSignName = "[DeathChest]";
        DefaultConfig.chestCreationMessage = "Created.";
        DefaultConfig.chestProtectedRegionMessage = "Protected.";
        DefaultConfig.chestNotAllowedMessage = "Not allowed.";
        DefaultConfig.notYourChestMessage = "Not yours.";
        DefaultConfig.chestAlreadyRegisteredMessage = "Already registered.";
        DefaultConfig.deathChestFullMessage = "Full.";
        player = server.addPlayer();
        player.addAttachment(plugin, "resurrectionchest.use", true);
        Location location = new Location(server.addSimpleWorld("death-storage"), 8, 64, 8);
        location.getChunk().load();
        location.getBlock().setType(Material.CHEST);
        player.teleport(location.clone().add(0, 1, 0));
        server.getPluginManager().registerEvents(new DeathChestConstructor(), plugin);
        server.getPluginManager().registerEvents(new DeathChestRemover(), plugin);
        assertFalse(placeSign(location, 0).isCancelled());
        ResurrectionChestObject registration = ResurrectionChestObject.getResurrectionChest(player);
        assertNotNull(registration);
        assertTrue(registration.hasUsableTrackedChest());
        assertTrue(registration.isTrackedSign(location.getBlock().getRelative(BlockFace.NORTH)));
        assertPersistedAt(location);
        chest = (Chest) location.getBlock().getState();
        server.getPluginManager().registerEvents(new DeathEvent(), plugin);
    }

    @AfterEach
    void closeServer() {
        ResurrectionChestObject.shutdown();
        ResurrectionChestObject.getResurrectionChests().clear();
        PersistentObjectHandler.shutdown();
        MockBukkit.unmock();
        ResurrectionChest.plugin = MetadataHandler.PLUGIN = null;
    }

    @Test
    void secondLineRegistrationReplacesTheOwnedChestAndRejectsOtherPlayers() {
        Location replacement = chest.getLocation().clone().add(3, 0, 0);
        replacement.getBlock().setType(Material.CHEST);
        assertFalse(placeSign(replacement, 1).isCancelled());
        ResurrectionChestObject created = ResurrectionChestObject.getResurrectionChest(player);
        assertEquals(replacement.getBlock(), created.getLocation().getBlock());
        assertTrue(created.hasUsableTrackedChest());
        assertTrue(created.isTrackedSign(replacement.getBlock().getRelative(BlockFace.NORTH)));
        assertPersistedAt(replacement);
        assertEquals(1, ResurrectionChestObject.getResurrectionChests().size());
        assertEquals(Material.AIR, chest.getBlock().getRelative(BlockFace.NORTH).getType());
        PlayerMock owner = player;
        player = server.addPlayer();
        player.addAttachment(ResurrectionChest.plugin, "resurrectionchest.use", true);
        assertTrue(placeSign(replacement, 0).isCancelled());
        assertNull(ResurrectionChestObject.getResurrectionChest(player));
        assertSame(created, ResurrectionChestObject.getResurrectionChest(owner));
        assertTrue(created.hasUsableTrackedChest());
    }

    @Test
    void deathStoresItemsAndOnlyTheOwnedChestReturnsExperienceOnce() {
        player.giveExp(100);
        ItemStack diamonds = new ItemStack(Material.DIAMOND, 3);
        ItemStack shield = new ItemStack(Material.SHIELD);
        ItemStack armor = new ItemStack(Material.IRON_CHESTPLATE);
        player.getInventory().setChestplate(armor.clone());
        DefaultConfig.enableDurabilityLossOnDeath = true;
        DefaultConfig.durabilityToLower = 100;
        PlayerDeathEvent death = death(diamonds, shield, armor);
        server.getPluginManager().callEvent(death);
        assertTrue(death.getDrops().isEmpty());
        assertEquals(0, death.getDroppedExp());
        assertEquals(diamonds, chest.getInventory().getItem(0));
        assertEquals(shield, chest.getInventory().getItem(1));
        assertEquals(Material.IRON_CHESTPLATE, chest.getInventory().getItem(2).getType());
        assertEquals(100, ((Damageable) chest.getInventory().getItem(2).getItemMeta()).getDamage());
        assertEquals(5, Arrays.stream(chest.getInventory().getContents()).filter(Objects::nonNull).mapToInt(ItemStack::getAmount).sum());
        player.setTotalExperience(0);
        player.setLevel(0);
        player.setExp(0);
        player.openInventory(server.createInventory(null, 27));
        assertEquals(0, player.getTotalExperience());
        player.openInventory(chest.getInventory());
        assertEquals(75, player.getTotalExperience());
        player.closeInventory();
        player.openInventory(chest.getInventory());
        assertEquals(75, player.getTotalExperience());
    }

    @ParameterizedTest(name = "level {0} holds {1} points")
    @CsvSource({"0, 0", "1, 7", "15, 315", "16, 352", "30, 1395", "31, 1507", "100, 30970"})
    void storedExperienceIsWhatThePlayerHoldsAndSurvivesTheRoundTrip(int level, int points) {
        DefaultConfig.xpPercentage = 1;
        if (level > 0) {
            player.setLevel(level - 1);
            int cost = player.getExpToLevel();
            assertStoredAndReturned(level - 1, (cost - 1F) / cost, points - 1);
        }
        assertStoredAndReturned(level, 0, points);
        player.setLevel(level);
        assertStoredAndReturned(level, 1F / player.getExpToLevel(), points + 1);
    }

    private void assertStoredAndReturned(int level, float progress, int points) {
        player.setLevel(level);
        player.setExp(progress);
        // Points earned and spent earlier in this life still count here.
        player.setTotalExperience(points + 5000);
        server.getPluginManager().callEvent(death());
        assertEquals(points, PlayerDataConfig.getPendingExperience(player.getUniqueId()));
        holdNoExperience();
        player.openInventory(chest.getInventory());
        // giveExp adds up fractions of a level, so a full level can come back as 0.9999 of it.
        assertEquals(level + progress, player.getLevel() + player.getExp(), 0.001F);
        assertEquals(points, player.getTotalExperience());
        player.closeInventory();
    }

    @Test
    void levelsSpentOnEnchantingAreNotPaidBack() {
        player.giveExp(1395);
        assertEquals(30, player.getLevel());
        // Enchanting and anvils take levels and leave the total untouched.
        player.setLevel(0);
        player.setExp(0);
        player.setTotalExperience(1395);
        server.getPluginManager().callEvent(death());
        assertEquals(0, PlayerDataConfig.getPendingExperience(player.getUniqueId()));
    }

    @Test
    void levelsGrantedWithoutPointsAreStored() {
        player.setLevel(30);
        player.setTotalExperience(0);
        server.getPluginManager().callEvent(death());
        assertEquals(1046, PlayerDataConfig.getPendingExperience(player.getUniqueId()));
    }

    @Test
    void absurdLevelsDoNotOverflowTheStoredExperience() {
        player.setLevel(Integer.MAX_VALUE);
        server.getPluginManager().callEvent(death());
        assertEquals(Integer.MAX_VALUE, PlayerDataConfig.getPendingExperience(player.getUniqueId()));
    }

    @Test
    void aChestItsOwnerGaveUpCanBeClaimedBySomeoneElse() {
        PlayerMock formerOwner = player;
        ResurrectionChestObject.getResurrectionChest(formerOwner).remove();
        player = server.addPlayer();
        player.addAttachment(ResurrectionChest.plugin, "resurrectionchest.use", true);
        assertFalse(placeSign(chest.getLocation(), 0).isCancelled());
        ResurrectionChestObject claimed = ResurrectionChestObject.getResurrectionChest(player);
        assertNotNull(claimed);
        assertTrue(claimed.hasUsableTrackedChest());
        assertNull(ResurrectionChestObject.getResurrectionChest(formerOwner));
    }

    @Test
    void aChestItsOwnerReplacedElsewhereCanBeClaimedBySomeoneElse() {
        Location replacement = chest.getLocation().clone().add(3, 0, 0);
        replacement.getBlock().setType(Material.CHEST);
        assertFalse(placeSign(replacement, 0).isCancelled());
        ResurrectionChestObject kept = ResurrectionChestObject.getResurrectionChest(player);
        player = server.addPlayer();
        player.addAttachment(ResurrectionChest.plugin, "resurrectionchest.use", true);
        assertFalse(placeSign(chest.getLocation(), 0).isCancelled());
        ResurrectionChestObject claimed = ResurrectionChestObject.getResurrectionChest(player);
        assertNotNull(claimed);
        assertTrue(claimed.hasUsableTrackedChest());
        assertTrue(kept.hasUsableTrackedChest());
    }

    /** The model would open it for its new owner, past the lock of the player it belongs to. */
    @Test
    void aChestThePlayerMayNotOpenCannotBecomeTheirDeathChest() {
        Location locked = chest.getLocation().clone().add(3, 0, 0);
        locked.getBlock().setType(Material.CHEST);
        ResurrectionChestObject before = ResurrectionChestObject.getResurrectionChest(player);
        Listener lock = new Listener() {
            @EventHandler public void click(PlayerInteractEvent event) {
                if (locked.getBlock().equals(event.getClickedBlock())) event.setCancelled(true);
            }
        };
        server.getPluginManager().registerEvents(lock, MockBukkit.createMockPlugin("Locks"));
        while (player.nextMessage() != null) ;

        placeSign(locked, 0);
        assertSame(before, ResurrectionChestObject.getResurrectionChest(player));
        assertEquals("Not allowed.", player.nextMessage());

        HandlerList.unregisterAll(lock);
        placeSign(locked, 0);
        assertEquals(locked.getBlock(), ResurrectionChestObject.getResurrectionChest(player).getLocation().getBlock());
    }

    /** BlockLocker hangs a lock sign on the clicked side for a player with signs in their hand, and cancels the click. */
    @Test
    void spareSignsInTheHandDoNotKeepAPlayerFromTheirOwnChest() {
        Location free = chest.getLocation().clone().add(3, 0, 0);
        free.getBlock().setType(Material.CHEST);
        player.getInventory().setItemInMainHand(new ItemStack(Material.OAK_SIGN, 8));
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler public void click(PlayerInteractEvent event) {
                if (event.getPlayer().getInventory().getItemInMainHand().getType() == Material.OAK_SIGN
                        && event.getBlockFace() != BlockFace.DOWN
                        && event.getClickedBlock().getRelative(event.getBlockFace()).getType().isAir()) event.setCancelled(true);
            }
        }, MockBukkit.createMockPlugin("BlockLocker"));

        placeSign(free, 0);

        assertEquals(free.getBlock(), ResurrectionChestObject.getResurrectionChest(player).getLocation().getBlock());
    }

    /** BlockLocker's lock is a sign on the chest. Without it everybody can open the chest, and nobody tells its owner. */
    @ParameterizedTest(name = "{displayName} {0}")
    @ValueSource(strings = {"another chest", "given up", "setup sign broken", "chest gone", "mark gone", "clear command"})
    void theLockSignOutlivesTheRegistration(String end) {
        Block lock = hangLockSign();
        Block setupSign = chest.getBlock().getRelative(BlockFace.NORTH);
        assertTrue(ResurrectionChestObject.getResurrectionChest(player).isTrackedSign(setupSign));

        switch (end) {
            case "another chest" -> {
                Location next = chest.getLocation().clone().add(4, 0, 0);
                next.getBlock().setType(Material.CHEST);
                placeSign(next, 0);
                assertEquals(next.getBlock(), ResurrectionChestObject.getResurrectionChest(player).getLocation().getBlock());
            }
            case "given up" -> ResurrectionChestObject.getResurrectionChest(player).remove();
            case "setup sign broken" -> breakBlock(setupSign);
            case "chest gone" -> {
                chest.getBlock().setType(Material.AIR);
                server.getPluginManager().callEvent(death(new ItemStack(Material.DIAMOND)));
            }
            case "mark gone" -> {
                chest.getBlock().setType(Material.AIR);
                chest.getBlock().setType(Material.CHEST);
                ResurrectionChestObject.getResurrectionChest(player).refreshCustomModel();
            }
            default -> ResurrectionChestObject.clearAllTrackedBlocks();
        }

        assertEquals(Material.AIR, setupSign.getType());
        assertEquals(Material.OAK_WALL_SIGN, lock.getType());
        if (!end.equals("another chest")) assertNull(ResurrectionChestObject.getResurrectionChest(player));
    }

    @Test
    void theLockSignStaysItsOwnersToEditAndBreak() {
        Block lock = hangLockSign();
        ResurrectionChestObject registration = ResurrectionChestObject.getResurrectionChest(player);

        SignChangeEvent edit = new SignChangeEvent(lock, player,
                List.of(Component.text("[Private]"), Component.text("Owner"), Component.text("Friend"), Component.empty()), Side.FRONT);
        server.getPluginManager().callEvent(edit);
        assertFalse(edit.isCancelled());

        breakBlock(lock);
        assertSame(registration, ResurrectionChestObject.getResurrectionChest(player));
        assertTrue(registration.hasUsableTrackedChest());
    }

    @Test
    void aSetupSignWithAFormerNameIsStillRemoved() {
        DefaultConfig.resurrectionChestSignName = "[Grave]";

        ResurrectionChestObject.getResurrectionChest(player).remove();

        assertEquals(Material.AIR, chest.getBlock().getRelative(BlockFace.NORTH).getType());
    }

    /** Versions 2.0.0 to 2.2.4 cancelled the event that wrote their setup sign, so it never got any text. */
    @ParameterizedTest(name = "{displayName} {0}")
    @ValueSource(strings = {"another chest", "given up", "setup sign broken"})
    void theBlankSetupSignOfAnOldVersionStillCounts(String end) {
        Block lock = hangLockSign();
        Block setupSign = chest.getBlock().getRelative(BlockFace.NORTH);
        Sign blank = (Sign) setupSign.getState();
        for (int line = 0; line < 4; line++) blank.getSide(Side.FRONT).line(line, Component.empty());
        blank.update();
        assertTrue(ResurrectionChestObject.getResurrectionChest(player).isTrackedSign(setupSign));

        switch (end) {
            case "another chest" -> {
                Location next = chest.getLocation().clone().add(4, 0, 0);
                next.getBlock().setType(Material.CHEST);
                placeSign(next, 0);
                assertEquals(next.getBlock(), ResurrectionChestObject.getResurrectionChest(player).getLocation().getBlock());
            }
            case "given up" -> ResurrectionChestObject.getResurrectionChest(player).remove();
            default -> breakBlock(setupSign);
        }

        assertEquals(Material.AIR, setupSign.getType());
        assertEquals(Material.OAK_WALL_SIGN, lock.getType());
        if (!end.equals("another chest")) assertNull(ResurrectionChestObject.getResurrectionChest(player));
    }

    /** Hangs a lock beside the setup sign, with the owner's mark on it as every version up to 2.3.16 left it. */
    private Block hangLockSign() {
        Block lock = chest.getBlock().getRelative(BlockFace.EAST);
        lock.setType(Material.OAK_WALL_SIGN);
        Sign sign = (Sign) lock.getState();
        // In the state, because MockBukkit writes the state's own block data back with every update.
        WallSign data = (WallSign) sign.getBlockData();
        data.setFacing(BlockFace.EAST);
        sign.setBlockData(data);
        sign.getSide(Side.FRONT).line(0, Component.text("[Private]"));
        sign.getSide(Side.FRONT).line(1, Component.text("Owner"));
        sign.getPersistentDataContainer().set(new NamespacedKey(ResurrectionChest.plugin, "resurrectionchest_owner"),
                PersistentDataType.STRING, player.getUniqueId().toString());
        sign.getPersistentDataContainer().set(new NamespacedKey(ResurrectionChest.plugin, "resurrectionchest_block_type"),
                PersistentDataType.STRING, "sign");
        sign.update();
        ResurrectionChestObject.getResurrectionChest(player).markChestChanged();
        assertTrue(ResurrectionChestObject.getResurrectionChest(player).getAllSigns().contains(lock.getLocation()));
        return lock;
    }

    private void breakBlock(Block block) {
        BlockBreakEvent event = new BlockBreakEvent(block, player);
        server.getPluginManager().callEvent(event);
        assertFalse(event.isCancelled());
        block.setType(Material.AIR);
        server.getScheduler().performOneTick();
    }

    /** The owner can move on while the world of the old chest is unloaded, which leaves the sign standing. */
    @Test
    void anOldSignOnAnAbandonedChestDoesNotCostTheNextOwnerTheirChest() {
        ResurrectionChestObject.getResurrectionChests().clear();
        PlayerDataConfig.removePlayerData(player.getUniqueId());
        assertEquals(Material.OAK_WALL_SIGN, chest.getBlock().getRelative(BlockFace.NORTH).getType());
        player = server.addPlayer();
        player.addAttachment(ResurrectionChest.plugin, "resurrectionchest.use", true);
        assertFalse(placeSign(chest.getLocation(), 0).isCancelled());
        ResurrectionChestObject claimed = ResurrectionChestObject.getResurrectionChest(player);
        assertNotNull(claimed);
        assertTrue(claimed.hasUsableTrackedChest());
        assertTrue(claimed.isTrackedSign(chest.getBlock().getRelative(BlockFace.NORTH)));
    }

    /** EliteMobs has already worn its items down at this death and stops at the last point, so they never break. */
    @Test
    void eliteArmorIsNotWornDownASecondTime() {
        DefaultConfig.enableDurabilityLossOnDeath = true;
        DefaultConfig.durabilityToLower = 100;
        ItemStack elite = worn(Material.IRON_HELMET, 164, 0);
        elite.editMeta(meta -> meta.getPersistentDataContainer()
                .set(NamespacedKey.fromString("elitemobs:elitemobsitem"), PersistentDataType.STRING, ""));

        assertEquals(elite, dieWearing(elite));
    }

    /** Kits, crates and RPG plugins hand it out. The second death used to destroy it. */
    @Test
    void unbreakableArmorIsNotWornDown() {
        DefaultConfig.enableDurabilityLossOnDeath = true;
        DefaultConfig.durabilityToLower = 100;
        ItemStack unbreakable = worn(Material.IRON_HELMET, 100, 0);
        unbreakable.editMeta(meta -> meta.setUnbreakable(true));

        assertEquals(unbreakable, dieWearing(unbreakable));
    }

    @ParameterizedTest(name = "{displayName} {0} with {1} of {2} used")
    @CsvSource({"IRON_HELMET, 0, 0, 100", "IRON_HELMET, 64, 0, 164", "IRON_HELMET, 65, 0, gone", "NETHERITE_CHESTPLATE, 491, 0, 591",
            "NETHERITE_CHESTPLATE, 492, 0, gone", "IRON_HELMET, 0, 90, gone"})
    void ordinaryArmorLosesDurabilityUntilItIsWornOut(Material type, int used, int ownMaximum, String usedAfterwards) {
        DefaultConfig.enableDurabilityLossOnDeath = true;
        DefaultConfig.durabilityToLower = 100;

        ItemStack stored = dieWearing(worn(type, used, ownMaximum));

        assertEquals(usedAfterwards, stored == null ? "gone" : "" + ((Damageable) stored.getItemMeta()).getDamage());
    }

    /** 100 of 1000 used. MockBukkit caps the damage it keeps at an iron helmet's usual 165, so only the survival counts. */
    @Test
    void armorWithMoreDurabilityOfItsOwnIsNotDestroyedEarly() {
        DefaultConfig.enableDurabilityLossOnDeath = true;
        DefaultConfig.durabilityToLower = 100;

        assertNotNull(dieWearing(worn(Material.IRON_HELMET, 100, 1000)));
    }

    /** Dies in this helmet or chestplate alone and returns what the chest holds of it. */
    private ItemStack dieWearing(ItemStack armor) {
        if (armor.getType().name().endsWith("HELMET")) player.getInventory().setHelmet(armor.clone());
        else player.getInventory().setChestplate(armor.clone());
        PlayerDeathEvent death = death(armor.clone());
        server.getPluginManager().callEvent(death);
        assertTrue(death.getDrops().isEmpty());
        return chest.getInventory().getItem(0);
    }

    /** @param ownMaximum what a data pack or another plugin gave this one item, or 0 for the usual durability */
    private static ItemStack worn(Material type, int used, int ownMaximum) {
        ItemStack armor = new ItemStack(type);
        Damageable meta = (Damageable) armor.getItemMeta();
        if (ownMaximum > 0) meta.setMaxDamage(ownMaximum);
        meta.setDamage(used);
        armor.setItemMeta(meta);
        return armor;
    }

    @Test
    void aDeathAnotherPluginCancelsStoresNothing() {
        player.giveExp(100);
        ItemStack diamonds = new ItemStack(Material.DIAMOND, 2);
        PlayerDeathEvent death = death(diamonds);
        death.setCancelled(true);
        server.getPluginManager().callEvent(death);
        assertEquals(List.of(diamonds), death.getDrops());
        assertTrue(((Chest) chest.getBlock().getState()).getInventory().isEmpty());
        assertNull(PlayerDataConfig.getPendingExperience(player.getUniqueId()));
    }

    @Test
    void deathsBeforeTheChestIsOpenedAddUp() {
        for (int points : new int[]{100, 1395, 20}) {
            holdNoExperience();
            player.giveExp(points);
            server.getPluginManager().callEvent(death());
        }
        // 75% of 100, 1395 and 20, each rounded on its own.
        assertEquals(75 + 1046 + 15, PlayerDataConfig.getPendingExperience(player.getUniqueId()));
    }

    @Test
    void overflowLeavesOnlyTheUnstoredRemainderInDeathDrops() {
        for (int slot = 0; slot < 26; slot++) chest.getInventory().setItem(slot, new ItemStack(Material.COBBLESTONE, 64));
        chest.getInventory().setItem(26, new ItemStack(Material.DIAMOND, 63));
        ItemStack shield = new ItemStack(Material.SHIELD);
        PlayerDeathEvent death = death(new ItemStack(Material.DIAMOND, 3), shield);
        server.getPluginManager().callEvent(death);
        assertEquals(List.of(new ItemStack(Material.DIAMOND, 2), shield), death.getDrops());
        assertEquals(new ItemStack(Material.DIAMOND, 64), chest.getInventory().getItem(26));
        for (int slot = 0; slot < 26; slot++) assertEquals(new ItemStack(Material.COBBLESTONE, 64), chest.getInventory().getItem(slot));
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @ValueSource(strings = {"permission", "blacklisted-world", "keep-inventory", "replaced-chest"})
    void ineligibleDeathsPreserveDropsAndExperience(String reason) {
        ItemStack diamonds = new ItemStack(Material.DIAMOND, 2);
        player.giveExp(100);
        PlayerDeathEvent death = death(diamonds);
        switch (reason) {
            case "permission" -> player.addAttachment(ResurrectionChest.plugin, "resurrectionchest.use", false);
            case "blacklisted-world" -> DefaultConfig.blacklistedWorlds = List.of(player.getWorld().getName());
            case "keep-inventory" -> death.setKeepInventory(true);
            case "replaced-chest" -> {
                chest.getBlock().setType(Material.STONE);
                chest.getBlock().setType(Material.CHEST);
            }
            default -> throw new IllegalArgumentException(reason);
        }
        server.getPluginManager().callEvent(death);
        assertEquals(List.of(diamonds), death.getDrops());
        assertEquals(50, death.getDroppedExp());
        assertTrue(((Chest) chest.getBlock().getState()).getInventory().isEmpty());
        if (reason.equals("replaced-chest")) assertNull(ResurrectionChestObject.getResurrectionChest(player));
    }

    private void holdNoExperience() {
        player.setTotalExperience(0);
        player.setLevel(0);
        player.setExp(0);
    }

    private PlayerDeathEvent death(ItemStack... drops) {
        return new PlayerDeathEvent(player, DamageSource.builder(DamageType.GENERIC).build(),
                new ArrayList<>(List.of(drops)), 50, Component.text("died"), true);
    }

    private SignChangeEvent placeSign(Location chestLocation, int markerLine) {
        var sign = chestLocation.getBlock().getRelative(BlockFace.NORTH);
        if (sign.getType() != Material.OAK_WALL_SIGN) sign.setType(Material.OAK_WALL_SIGN);
        WallSign data = (WallSign) sign.getBlockData();
        data.setFacing(BlockFace.NORTH);
        sign.setBlockData(data);
        List<Component> lines = new ArrayList<>(List.of(Component.empty(), Component.empty(), Component.empty(), Component.empty()));
        lines.set(markerLine, Component.text("[DeathChest]"));
        SignChangeEvent event = new SignChangeEvent(sign, player, lines, Side.FRONT);
        server.getPluginManager().callEvent(event);
        // MockBukkit dispatches the event but does not apply the accepted text as Paper does.
        if (!event.isCancelled()) {
            Sign state = (Sign) sign.getState();
            for (int line = 0; line < 4; line++) state.getSide(Side.FRONT).line(line, event.line(line));
            state.update();
        }
        server.getScheduler().performOneTick();
        assertEquals(BlockFace.NORTH, ((WallSign) sign.getBlockData()).getFacing(), "sign facing after event completion");
        return event;
    }

    private void assertPersistedAt(Location location) {
        new PlayerDataConfig(directory.resolve("playerData.yml").toFile());
        PlayerDataConfig.RawPlayerData stored = PlayerDataConfig.getRawPlayerData(player.getUniqueId());
        assertEquals(location.getBlock(), LocationParser.parseLocation(stored.locationString()).getBlock());
        assertEquals("none", stored.chestModel());
        assertEquals(1, stored.trackedBlockSchemaVersion());
    }
}
