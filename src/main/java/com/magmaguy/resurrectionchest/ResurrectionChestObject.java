package com.magmaguy.resurrectionchest;

import com.magmaguy.freeminecraftmodels.dataconverter.FileModelConverter;
import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.resurrectionchest.configs.DefaultConfig;
import com.magmaguy.resurrectionchest.content.ChestModels;
import com.magmaguy.resurrectionchest.content.SeasonalChestModels;
import com.magmaguy.resurrectionchest.configs.PlayerDataConfig;
import com.magmaguy.resurrectionchest.thirdparty.CustomModel;
import lombok.Getter;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Sign;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public class ResurrectionChestObject implements PersistentObject {
    private static final BlockFace[] CARDINAL_FACES = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
    @Getter
    private static final HashMap<UUID, ResurrectionChestObject> resurrectionChests = new HashMap<>();
    private static BukkitTask gameClock = null;
    @Getter
    private final UUID uuid;
    @Getter
    private final Location location;
    private final String worldName;
    private final PersistentObjectHandler persistentObjectHandler;
    private Location centerLocation;
    private CustomModel customModel = null;
    @Getter
    private boolean doubleChest = false;
    private List<Location> allChests = null;
    private List<Location> knownChestLocations = new ArrayList<>();
    private List<Location> allBlocks = null;
    private List<Location> allSigns = null;
    private boolean initialTrackingPending = false;
    private boolean legacyTrackingMigrationPending = false;
    private String modelName = "none";
    public ResurrectionChestObject(Player player, Location location) {
        this.uuid = player.getUniqueId();
        this.location = location;
        this.initialTrackingPending = true;
        if (CustomModel.FMMIsEnabled()) this.modelName = determineModelName(player);
        resurrectionChests.put(uuid, this);
        loadChestShape();
        spawnCustomModel();
        // Block marking is deferred to the tick after the SignChangeEvent (see
        // DeathChestConstructor): force-updating the sign's tile state mid-event
        // would discard the text the event is about to apply, and the missing tag
        // is how DeathChestRemover tells the creation event apart from later edits.
        PlayerDataConfig.addPlayerdata(uuid, location, modelName);
        worldName = location.getWorld().getName();
        persistentObjectHandler = new PersistentObjectHandler(this);
        isLoaded = true;
    }

    public ResurrectionChestObject(UUID uuid,
                                   String locationString,
                                   String modelName,
                                   int trackedBlockSchemaVersion) {
        this.uuid = uuid;
        if (modelName != null) this.modelName = modelName;
        this.legacyTrackingMigrationPending =
                trackedBlockSchemaVersion < PlayerDataConfig.TRACKED_BLOCK_SCHEMA_VERSION;

        Location parsedLocation = LocationParser.parseLocation(locationString);
        this.location = parsedLocation;
        worldName = parsedLocation.getWorld() != null ? parsedLocation.getWorld().getName() : LocationParser.getWorldString(locationString);
        resurrectionChests.put(uuid, this);
        boolean validLoadedRegistration = true;
        if (locationWorldAndChunkAreLoaded()) {
            loadChestState();
            validLoadedRegistration = authorizeLoadedTrackedChest();
            if (validLoadedRegistration) {
                spawnCustomModel();
                isLoaded = true;
            }
        } else {
            isLoaded = false;
        }
        persistentObjectHandler = new PersistentObjectHandler(this);
        if (!validLoadedRegistration) invalidateRegistration("stored chest ownership tags are missing or conflicting");
    }

    public static void startClock() {
        if (gameClock != null) {
            gameClock.cancel();
            gameClock = null;
        }
        if (!DefaultConfig.enableParticleEffects) return;
        gameClock = new BukkitRunnable() {
            @Override
            public void run() {
                for (ResurrectionChestObject resurrectionChestObject : resurrectionChests.values())
                    resurrectionChestObject.tick();
            }
        }.runTaskTimer(ResurrectionChest.plugin, 0, 1);
    }

    public static void shutdown() {
        if (gameClock != null) {
            gameClock.cancel();
            gameClock = null;
        }
    }

    public static void refreshAllModels() {
        for (ResurrectionChestObject resurrectionChestObject : new ArrayList<>(resurrectionChests.values())) {
            resurrectionChestObject.refreshCustomModel();
        }
    }

    public static ResurrectionChestObject getResurrectionChest(Player player) {
        if (!resurrectionChests.containsKey(player.getUniqueId()))
            return null;
        return resurrectionChests.get(player.getUniqueId());
    }

    public boolean isCurrentRegistration() {
        return resurrectionChests.get(uuid) == this;
    }

    public boolean isTrackingClaimPending() {
        return initialTrackingPending && isCurrentRegistration();
    }

    public static ResurrectionChestObject getResurrectionChest(Location location) {
        if (location == null || location.getWorld() == null) return null;
        for (ResurrectionChestObject resurrectionChestObject : resurrectionChests.values()) {
            if (!resurrectionChestObject.isLoaded) continue;
            for (Location blockLocation : resurrectionChestObject.getAllBlocks()) {
                if (sameBlock(location, blockLocation))
                    return resurrectionChestObject;
            }
        }
        return null;
    }

    private static boolean sameBlock(Location first, Location second) {
        if (first == null || second == null ||
                first.getWorld() == null || second.getWorld() == null)
            return false;
        return first.getWorld().getUID().equals(second.getWorld().getUID()) &&
                first.getBlockX() == second.getBlockX() &&
                first.getBlockY() == second.getBlockY() &&
                first.getBlockZ() == second.getBlockZ();
    }

    public static void initializeConfigDeathchests() {
        for (String uuidString : new ArrayList<>(
                PlayerDataConfig.getInstance().getFileConfiguration().getKeys(false))) {
            if (uuidString.equals(PlayerDataConfig.PENDING_EXPERIENCE_SECTION)) continue;
            try {
                UUID uuid = UUID.fromString(uuidString);
                PlayerDataConfig.RawPlayerData rawData = PlayerDataConfig.getRawPlayerData(uuid);
                new ResurrectionChestObject(
                        uuid,
                        rawData.locationString(),
                        rawData.chestModel(),
                        rawData.trackedBlockSchemaVersion());
            } catch (Exception e) {
                Logger.warn("Failed to load resurrection chest for player " + uuidString + ": " + e.getMessage());
            }
        }
    }

    private String determineModelName(Player player) {
        if (player.hasPermission("resurrectionchest.model.premium")
                && ChestModels.premiumModelAvailable(DefaultConfig.premiumSingleDeathChestModelName, FileModelConverter::containsModel)) {
            return ChestModels.PREMIUM_BASE;
        } else if (player.hasPermission("resurrectionchest.model.free")) {
            return ChestModels.FREE_BASE;
        }
        return ChestModels.NONE;
    }

    /**
     * Reads whether the chest is double and where its center is from one block
     * snapshot, taken after the other half across a chunk border is loaded.
     */
    private void loadChestShape() {
        doubleChest = false;
        loadOtherHalfAcrossChunkBorder();
        BlockState chestState = location.getBlock().getState();
        if (chestState instanceof Chest && ((Chest) chestState).getInventory() instanceof DoubleChestInventory)
            doubleChest = true;
        calculateCenterLocation(chestState);
    }

    private void calculateCenterLocation(BlockState chestState) {
        if (chestState instanceof Chest chest) {
            if (chest.getInventory() instanceof DoubleChestInventory doubleChestInventory) {
                // Get the locations of both chest halves
                Location leftLocation = doubleChestInventory.getLeftSide().getLocation();
                Location rightLocation = doubleChestInventory.getRightSide().getLocation();

                // For double chests, calculate the true midpoint
                double midX = (leftLocation.getX() + rightLocation.getX()) / 2.0;
                double midY = (leftLocation.getY() + rightLocation.getY()) / 2.0;
                double midZ = (leftLocation.getZ() + rightLocation.getZ()) / 2.0;

                centerLocation = new Location(leftLocation.getWorld(), midX, midY, midZ);
                // Only add 0.5 to Y for vertical centering - X and Z are already centered between blocks
                centerLocation.add(0.5, 0, 0.5);
                centerLocation.setYaw(location.getYaw());
            } else {
                // Single chest - center it within the block
                centerLocation = location.clone().add(0.5, 0, 0.5);
            }
        } else {
            // Not a chest - just center the block
            centerLocation = location.clone().add(0.5, 0, 0.5);
        }
    }

    private boolean locationWorldAndChunkAreLoaded() {
        if (location == null || location.getWorld() == null) return false;
        return location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    /**
     * Paper only pairs two chest halves while both of their chunks are loaded,
     * so a double chest that sits across a chunk border reads as a single
     * 27-slot chest when only this half's chunk is loaded. That is the usual
     * state when the owner dies far away. For a chest on a chunk edge that does
     * not currently pair, this loads the chunk holding the other half named by
     * the block data, once and without a plugin chunk ticket or force-loading,
     * so the next getState() returns the whole double chest. Every other chest
     * is left as it is.
     *
     * @return false only when the block data says this is half of a double
     * chest but the halves still do not pair, so only this half can hold items
     */
    public boolean loadOtherHalfAcrossChunkBorder() {
        if (!locationWorldAndChunkAreLoaded() || !isOnChunkEdge(location)) return true;

        Block primaryBlock = location.getBlock();
        if (!(primaryBlock.getState() instanceof Chest chest) ||
                chest.getInventory() instanceof DoubleChestInventory)
            return true;
        if (!(primaryBlock.getBlockData() instanceof org.bukkit.block.data.type.Chest chestData) ||
                chestData.getType() == org.bukkit.block.data.type.Chest.Type.SINGLE)
            return true;

        BlockFace otherHalfFace = otherChestHalfFace(chestData);
        if (otherHalfFace == null) return false;
        World world = location.getWorld();
        int otherChunkX = (location.getBlockX() + otherHalfFace.getModX()) >> 4;
        int otherChunkZ = (location.getBlockZ() + otherHalfFace.getModZ()) >> 4;
        if (world.isChunkLoaded(otherChunkX, otherChunkZ)) return false;

        world.getChunkAt(otherChunkX, otherChunkZ);
        if (!(primaryBlock.getState() instanceof Chest pairedChest) ||
                !(pairedChest.getInventory() instanceof DoubleChestInventory))
            return false;
        // Locations cached while the chest read as single only cover this half.
        clearCachedBlocks();
        return true;
    }

    /**
     * Mirrors vanilla ChestBlock.getConnectedDirection: the other half of a
     * LEFT chest is clockwise from its facing, the other half of a RIGHT chest
     * counter-clockwise.
     */
    private static BlockFace otherChestHalfFace(org.bukkit.block.data.type.Chest chestData) {
        boolean clockwise = chestData.getType() == org.bukkit.block.data.type.Chest.Type.LEFT;
        return switch (chestData.getFacing()) {
            case NORTH -> clockwise ? BlockFace.EAST : BlockFace.WEST;
            case EAST -> clockwise ? BlockFace.SOUTH : BlockFace.NORTH;
            case SOUTH -> clockwise ? BlockFace.WEST : BlockFace.EAST;
            case WEST -> clockwise ? BlockFace.NORTH : BlockFace.SOUTH;
            default -> null;
        };
    }

    private static boolean isOnChunkEdge(Location location) {
        int x = location.getBlockX() & 15;
        int z = location.getBlockZ() & 15;
        return x == 0 || x == 15 || z == 0 || z == 15;
    }

    private void loadChestState() {
        clearCachedBlocks();
        loadChestShape();
    }

    public boolean markTrackedBlocks() {
        if (!isCurrentRegistration() || !locationWorldAndChunkAreLoaded()) return false;

        List<Block> chestBlocks = getAllChests().stream()
                .map(Location::getBlock)
                .toList();
        List<Block> signBlocks = getSetupSigns();
        if (chestBlocks.isEmpty() || chestBlocks.stream().anyMatch(block ->
                block.getType() != Material.CHEST ||
                        trackingState(block, "chest") == TrackingState.CONFLICT))
            return false;
        if (signBlocks.stream().anyMatch(block ->
                trackingState(block, "sign") == TrackingState.CONFLICT))
            return false;

        for (Block block : chestBlocks) {
            if (!markTrackedBlock(block, "chest")) return false;
        }
        for (Block block : signBlocks) {
            if (!markTrackedBlock(block, "sign")) return false;
        }
        initialTrackingPending = false;
        legacyTrackingMigrationPending = false;
        PlayerDataConfig.markTrackedBlockSchemaCurrent(uuid);
        return true;
    }

    private boolean markTrackedBlock(Block block, String type) {
        if (!(block.getState() instanceof TileState tileState)) return false;
        tileState.getPersistentDataContainer().set(ownerKey(), org.bukkit.persistence.PersistentDataType.STRING, uuid.toString());
        tileState.getPersistentDataContainer().set(blockTypeKey(), org.bukkit.persistence.PersistentDataType.STRING, type);
        return tileState.update(true, false);
    }

    public boolean isTrackedSign(Block block) {
        if (initialTrackingPending) return false;
        return isSetupSign(block) && mayTrustTrackedLocation(block, "sign");
    }

    /**
     * Tells the sign that registered a chest from every other sign on it, such as BlockLocker's lock. The mark
     * alone does not: up to 2.3.16 it went onto all of them. DeathChestConstructor leaves the first line empty and
     * writes the name in dark purple below it, which still shows after an admin has changed that name. Versions
     * 2.0.0 to 2.2.4 cancelled their own event, so their setup signs are blank. A lock always has text.
     */
    public static boolean isSetupSign(Block block) {
        if (block == null || !(block.getState() instanceof Sign sign)) return false;
        String setupName = plainText(DefaultConfig.resurrectionChestSignName);
        boolean blank = true;
        for (Side side : Side.values()) {
            String name = sign.getSide(side).getLine(1);
            if (sign.getSide(side).getLine(0).isEmpty() &&
                    (name.startsWith(ChatColor.DARK_PURPLE.toString()) || plainText(name).equalsIgnoreCase(setupName)))
                return true;
            blank &= String.join("", sign.getSide(side).getLines()).isEmpty();
        }
        return blank;
    }

    private static String plainText(String text) {
        return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', text));
    }

    /**
     * Returns whether this block is still a chest owned by this registration.
     * Strict mode requires the owner/type PDC written when the chest was
     * registered. The existing high-compatibility mode deliberately falls back
     * to location/material trust for servers whose block metadata is stripped.
     */
    public boolean isTrackedChest(Block block) {
        return block != null && block.getType() == Material.CHEST &&
                mayTrustTrackedLocation(block, "chest");
    }

    /**
     * Validates every half of the inventory that would receive a player's
     * items. This prevents a chest destroyed or replaced outside Bukkit's
     * normal break event from inheriting the old registration.
     */
    public boolean hasUsableTrackedChest() {
        if (resurrectionChests.get(uuid) != this ||
                !locationWorldAndChunkAreLoaded())
            return false;

        loadOtherHalfAcrossChunkBorder();
        BlockState primaryState = location.getBlock().getState();
        if (primaryState.getType() != Material.CHEST ||
                !mayTrustTrackedLocation(primaryState, "chest") ||
                !(primaryState instanceof Chest chest))
            return false;

        if (!(chest.getInventory() instanceof DoubleChestInventory doubleChestInventory))
            return true;

        return isTrackedChest(doubleChestInventory.getLeftSide().getLocation().getBlock()) &&
                isTrackedChest(doubleChestInventory.getRightSide().getLocation().getBlock());
    }

    private boolean mayTrustTrackedLocation(Block block, String type) {
        return mayTrustTrackedLocation(block == null ? null : block.getState(), type);
    }

    private boolean mayTrustTrackedLocation(BlockState blockState, String type) {
        TrackingState state = trackingState(blockState, type);
        if (state == TrackingState.MATCH) return true;
        if (state == TrackingState.CONFLICT) return false;
        return DefaultConfig.enableHighCompatibility;
    }

    private TrackingState trackingState(Block block, String type) {
        return trackingState(block == null ? null : block.getState(), type);
    }

    private TrackingState trackingState(BlockState blockState, String type) {
        TrackedTag tag = TrackedTag.read(blockState);
        if (tag == null) return TrackingState.ABSENT;
        if (uuid.toString().equals(tag.owner()) && type.equals(tag.blockType())) return TrackingState.MATCH;
        return TrackingState.CONFLICT;
    }

    public static boolean hasTrackedChestConflict(Block block, UUID prospectiveOwner) {
        TrackedTag tag = TrackedTag.read(block == null ? null : block.getState());
        if (tag == null) return false;
        return !prospectiveOwner.toString().equals(tag.owner()) || !"chest".equals(tag.blockType());
    }

    /**
     * Removing a registration leaves the owner tag on the chest block. This drops that tag once
     * its owner has no chest registered here anymore, so another player can claim the chest.
     */
    public static void releaseAbandonedChest(Block block) {
        releaseAbandonedBlock(block, block);
    }

    /**
     * The former owner's sign can still be on the chest, and its tag would refuse the new claim. Not done
     * during the SignChangeEvent, because that sign can be the one the player is writing on.
     */
    public void releaseAbandonedSigns() {
        for (Location sign : getAllSigns()) releaseAbandonedBlock(sign.getBlock(), location.getBlock());
    }

    private static void releaseAbandonedBlock(Block block, Block chest) {
        if (!(block.getState() instanceof TileState tileState)) return;
        TrackedTag tag = TrackedTag.read(tileState);
        if (tag == null) return;
        for (ResurrectionChestObject registration : resurrectionChests.values()) {
            if (registration.uuid.toString().equals(tag.owner()) && registration.usesChest(chest)) return;
        }
        tileState.getPersistentDataContainer().remove(ownerKey());
        tileState.getPersistentDataContainer().remove(blockTypeKey());
        tileState.update(true, false);
    }

    private boolean usesChest(Block block) {
        // The halves of a double chest touch, so a registration further away is not worth loading its chunk for.
        if (!block.getWorld().equals(location.getWorld()) ||
                block.getLocation().distanceSquared(location) > 1)
            return false;
        return getAllChests().stream().anyMatch(chestLocation -> sameBlock(chestLocation, block.getLocation()));
    }

    /**
     * The owner and block type stored on a tracked chest or sign.
     */
    private record TrackedTag(String owner, String blockType) {
        /**
         * @return the stored tag, or null when the block is not a tile entity or
         * carries neither value
         */
        private static TrackedTag read(BlockState blockState) {
            if (!(blockState instanceof TileState tileState)) return null;
            String owner = tileState.getPersistentDataContainer().get(
                    ownerKey(), org.bukkit.persistence.PersistentDataType.STRING);
            String blockType = tileState.getPersistentDataContainer().get(
                    blockTypeKey(), org.bukkit.persistence.PersistentDataType.STRING);
            if (owner == null && blockType == null) return null;
            return new TrackedTag(owner, blockType);
        }
    }

    private boolean authorizeLoadedTrackedChest() {
        if (initialTrackingPending) return true;
        if (legacyTrackingMigrationPending) return markTrackedBlocks();
        return hasUsableTrackedChest();
    }

    private void invalidateRegistration(String reason) {
        isLoaded = false;
        Logger.warn("Discarding ResurrectionChest registration for " + uuid + " at " +
                LocationParser.serializeLocation(location) + ": " + reason + ".");
        remove();
    }

    private enum TrackingState {
        MATCH,
        ABSENT,
        CONFLICT
    }

    // Created on first use: MetadataHandler.PLUGIN is null when the class loads.
    // The namespace is the plugin name, so the keys stay valid across reloads.
    private static NamespacedKey cachedOwnerKey;
    private static NamespacedKey cachedBlockTypeKey;

    private static NamespacedKey ownerKey() {
        if (cachedOwnerKey == null) cachedOwnerKey = new NamespacedKey(MetadataHandler.PLUGIN, "resurrectionchest_owner");
        return cachedOwnerKey;
    }

    private static NamespacedKey blockTypeKey() {
        if (cachedBlockTypeKey == null) cachedBlockTypeKey = new NamespacedKey(MetadataHandler.PLUGIN, "resurrectionchest_block_type");
        return cachedBlockTypeKey;
    }

    private void clearCachedBlocks() {
        allChests = null;
        allBlocks = null;
        allSigns = null;
    }

    public void markChestChanged() {
        if (!isCurrentRegistration()) return;
        clearCachedBlocks();
        // Re-tag after clearing so a newly joined double-chest half (and its signs)
        // gets the tracking tag; without this, strict mode skips the untagged half
        // in clearTrackedBlocks/removeAttachedSigns. Idempotent and chunk-guarded.
        if (!markTrackedBlocks()) {
            invalidateRegistration("a joined chest or sign has conflicting ownership tags");
            return;
        }
        refreshCustomModel();
    }

    public List<Location> getAllSigns() {
        if (allSigns != null) return allSigns;
        List<Location> signs = new ArrayList<>();
        for (Location chestLocation : getAllChests()) {
            Block chestBlock = chestLocation.getBlock();
            for (BlockFace face : CARDINAL_FACES) {
                Block block = chestBlock.getRelative(face);
                if (block.getType().toString().endsWith("WALL_SIGN")) {
                    BlockData blockData = block.getBlockData();
                    if (blockData instanceof WallSign wallSign) {
                        BlockFace attachedFace = wallSign.getFacing();
                        if (attachedFace == face) {
                            signs.add(block.getLocation());
                        }
                    }
                }
            }
        }

        return allSigns = signs;
    }

    private List<Block> getSetupSigns() {
        return getAllSigns().stream().map(Location::getBlock).filter(ResurrectionChestObject::isSetupSign).toList();
    }

    public List<Location> getAllChests() {
        if (allChests != null) return allChests;
        loadOtherHalfAcrossChunkBorder();
        BlockState chestState = location.getBlock().getState();
        if (chestState instanceof Chest && ((Chest) chestState).getInventory() instanceof DoubleChestInventory doubleChestInventory) {
            return rememberChestLocations(List.of(
                    doubleChestInventory.getLeftSide().getLocation(),
                    doubleChestInventory.getRightSide().getLocation()));
        }
        if (chestState instanceof Chest)
            return rememberChestLocations(List.of(location));
        if (!knownChestLocations.isEmpty())
            return allChests = new ArrayList<>(knownChestLocations);
        return allChests = List.of(location);
    }

    private List<Location> rememberChestLocations(List<Location> chestLocations) {
        knownChestLocations = chestLocations.stream()
                .map(Location::clone)
                .toList();
        return allChests = chestLocations;
    }

    public List<Location> getAllBlocks() {
        if (allBlocks != null) return allBlocks;
        List<Location> locations = new ArrayList<>();
        locations.addAll(getAllSigns());
        locations.addAll(getAllChests());
        return allBlocks = locations;
    }

    /**
     * The model should not survive ResurrectionChest lifecycle changes. It is
     * recreated from playerData/chest state when the chunk loads again.
     */
    private void spawnCustomModel() {
        if (!CustomModel.FMMIsEnabled()) return;
        if (modelName.equals(ChestModels.NONE)) return;
        String finalModelName = ChestModels.resolve(modelName, isDoubleChest(),
                name -> FileModelConverter.containsModel(name) && SeasonalChestModels.allowed(name));
        if (finalModelName == null) return;
        customModel = CustomModel.CreateChestProp(centerLocation, this, finalModelName);
    }

    private void removeCustomModel() {
        if (customModel == null) return;
        customModel.remove();
        customModel = null;
    }

    public void refreshCustomModel() {
        if (!locationWorldAndChunkAreLoaded()) {
            removeCustomModel();
            isLoaded = false;
            return;
        }

        loadChestState();
        if (!authorizeLoadedTrackedChest()) {
            invalidateRegistration("model refresh found missing or conflicting chest ownership tags");
            return;
        }
        removeCustomModel();
        spawnCustomModel();
    }

    private void tick() {
        // Ticking never reactivates a registration, so an unloaded one needs no chunk lookup.
        if (!isLoaded) return;
        //prevent ticking if the chunk is not loaded
        if (!locationWorldAndChunkAreLoaded()) {
            isLoaded = false;
            return;
        }
        doParticleEffects();
    }

    private void doParticleEffects() {
        Location adjustedLocation = centerLocation.clone().add(0, 0.5, 0);
        location.getWorld().spawnParticle(DefaultConfig.resolvedParticleEffect, adjustedLocation, 1, 0.075, 0.075, 0.75, 0.8);
    }

    /**
     * Removes tracked setup signs from every known half of the chest. Cached
     * locations intentionally remain usable after a chest block disappears, so
     * the missing-chest cleanup path cannot leave orphaned signs behind.
     */
    private void removeAttachedSigns() {
        if (location == null || location.getWorld() == null) return;

        clearCachedBlocks();
        for (Block signBlock : getSetupSigns()) {
            if (mayTrustTrackedLocation(signBlock, "sign")) signBlock.setType(Material.AIR);
        }
    }

    public void remove() {
        PlayerDataConfig.unregisterDeathChestEntry(this);
        if (persistentObjectHandler != null) persistentObjectHandler.remove();

        // Remove any signs attached to the chest
        removeAttachedSigns();

        resurrectionChests.remove(uuid);
        removeCustomModel();
        Player player = Bukkit.getPlayer(uuid);
        if (player != null)
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', DefaultConfig.deathChestRemovedMessage));
    }

    public static int clearAllTrackedBlocks() {
        int removedBlocks = 0;
        List<UUID> removedRegistrations = new ArrayList<>();
        try {
            for (ResurrectionChestObject chest : new ArrayList<>(resurrectionChests.values())) {
                removedBlocks += chest.clearTrackedBlocks();
                removedRegistrations.add(chest.uuid);
            }
        } finally {
            // Persist completed removals once even if a later chest fails to clear.
            if (!removedRegistrations.isEmpty()) PlayerDataConfig.removePlayerData(removedRegistrations);
        }
        return removedBlocks;
    }

    private int clearTrackedBlocks() {
        if (location == null || location.getWorld() == null) {
            resurrectionChests.remove(uuid);
            if (persistentObjectHandler != null) persistentObjectHandler.remove();
            removeCustomModel();
            return 0;
        }

        location.getWorld().getChunkAt(location);
        // dropChestInventory below must see both halves of a chest across a chunk border.
        loadOtherHalfAcrossChunkBorder();

        int removedBlocks = 0;
        for (Block signBlock : getSetupSigns()) {
            if (mayTrustTrackedLocation(signBlock, "sign")) {
                signBlock.setType(Material.AIR);
                removedBlocks++;
            }
        }

        boolean inventoryDropped = false;
        for (Location chestLocation : new ArrayList<>(getAllChests())) {
            Block chestBlock = chestLocation.getBlock();
            if (chestBlock.getType() != Material.CHEST) continue;
            if (!mayTrustTrackedLocation(chestBlock, "chest")) continue;
            if (!inventoryDropped) {
                dropChestInventory(chestBlock);
                inventoryDropped = true;
            }
            chestBlock.setType(Material.AIR);
            removedBlocks++;
        }

        if (persistentObjectHandler != null) persistentObjectHandler.remove();
        removeCustomModel();
        resurrectionChests.remove(uuid);
        return removedBlocks;
    }

    private void dropChestInventory(Block chestBlock) {
        if (!(chestBlock.getState() instanceof Chest chest)) return;
        Inventory inventory = chest.getInventory();
        for (ItemStack itemStack : inventory.getContents()) {
            if (itemStack == null || itemStack.getType() == Material.AIR) continue;
            chestBlock.getWorld().dropItemNaturally(chestBlock.getLocation(), itemStack);
        }
        inventory.clear();
    }

    @Override
    public void chunkLoad() {
        if (!locationWorldAndChunkAreLoaded()) {
            isLoaded = false;
            return;
        }
        if (isLoaded && customModel != null) {
            if (!authorizeLoadedTrackedChest()) {
                invalidateRegistration("loaded chest ownership tags are missing or conflicting");
                return;
            }
            customModel.refreshPropBlocks();
            return;
        }
        loadChestState();
        if (!authorizeLoadedTrackedChest()) {
            invalidateRegistration("loaded chest ownership tags are missing or conflicting");
            return;
        }
        spawnCustomModel();
        if (customModel != null) customModel.refreshPropBlocks();
        isLoaded = true;
    }

    private boolean isLoaded = false;

    @Override
    public void chunkUnload() {
        isLoaded = false;
        removeCustomModel();
    }

    @Override
    public void worldLoad(World world) {
        location.setWorld(world);
        chunkLoad();
    }

    @Override
    public void worldUnload() {
        chunkUnload();
        location.setWorld(null);
    }

    @Override
    public Location getPersistentLocation() {
        return location;
    }

    @Override
    public String getWorldName() {
        return worldName;
    }
}
