package com.customrpg.crown.keep;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownPart;
import com.customrpg.gui.ActionBar;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.*;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Keeps the hand-built map whole, because nothing grows back in this world. Only builders change blocks here: they have
 * the permission and are in creative mode. Whoever arrives in survival mode walks around in adventure mode until they leave.
 */
public final class Keeper implements CrownPart, Listener {
    public static final String BUILD = "customrpg.build";
    /** On people whose game mode was changed, to change it back. */
    private static final NamespacedKey GUEST = new NamespacedKey("customrpg", "crown_guest");
    /** Blocks that a click uses up, empties, retunes or blows up. Doors, chests and workbenches are not among them. */
    private static final Set<Material> DELICATE = Arrays.stream(Material.values()).filter(type -> type.name().matches("(?:.*_)?(?:CANDLE|CANDLE_CAKE|CAULDRON|CAMPFIRE|SHELF)"
            + "|POTTED_.*|FLOWER_POT|CAKE|JUKEBOX|NOTE_BLOCK|COMPOSTER|CHISELED_BOOKSHELF|DECORATED_POT|RESPAWN_ANCHOR|BEEHIVE|BEE_NEST|SWEET_BERRY_BUSH|CAVE_VINES|CAVE_VINES_PLANT"
            + "|DAYLIGHT_DETECTOR|REPEATER|COMPARATOR|REDSTONE_WIRE|DRAGON_EGG|END_PORTAL_FRAME|TNT|PUMPKIN")).collect(Collectors.toCollection(() -> EnumSet.noneOf(Material.class)));
    private final CustomRPG plugin;
    private final CrownModule crown;

    public Keeper(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    @Override public void start() {
        if (!crown.world().enabled("protect-map")) return;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (Player player : crown.world().world().getPlayers()) settle(player);
    }
    @Override public void shutdown() { HandlerList.unregisterAll(this); }
    @Override public void reload() { shutdown(); start(); }

    public static boolean builder(Player player) { return player.getGameMode() == GameMode.CREATIVE && player.hasPermission(BUILD); }

    // ---- game mode

    @EventHandler(priority = EventPriority.MONITOR) public void onJoin(PlayerJoinEvent event) { settle(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void onTravel(PlayerChangedWorldEvent event) { settle(event.getPlayer()); }
    /** Programs that look after several worlds hand out the game mode of a world a moment after everybody has arrived. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onMode(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        if (event.getNewGameMode() == GameMode.SURVIVAL && crown.world().is(player.getWorld()) && !player.hasPermission(BUILD))
            plugin.getServer().getScheduler().runTask(plugin, () -> { if (player.isOnline()) settle(player); });
    }
    private void settle(Player player) {
        var data = player.getPersistentDataContainer();
        if (crown.world().is(player.getWorld())) {
            if (player.getGameMode() != GameMode.SURVIVAL) return;
            data.set(GUEST, PersistentDataType.BYTE, (byte) 1);
            player.setGameMode(GameMode.ADVENTURE);
        } else if (data.has(GUEST, PersistentDataType.BYTE)) {
            data.remove(GUEST);
            if (player.getGameMode() == GameMode.ADVENTURE) player.setGameMode(GameMode.SURVIVAL);
        }
    }

    // ---- blocks

    /** @param who null when nobody stands behind it */
    private void refuse(Cancellable event, World where, Entity who) {
        if (crown.world().is(where) && !(who instanceof Player player && builder(player))) event.setCancelled(true);
    }
    private void refuse(Cancellable event, Player player) { refuse(event, player.getWorld(), player); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onBreak(BlockBreakEvent event) { refuse(event, event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onPlace(BlockPlaceEvent event) { refuse(event, event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onWrite(SignChangeEvent event) { refuse(event, event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onFill(PlayerBucketFillEvent event) { refuse(event, event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onPour(PlayerBucketEmptyEvent event) { refuse(event, event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onBook(PlayerTakeLecternBookEvent event) { refuse(event, event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onIgnite(BlockIgniteEvent event) { refuse(event, event.getBlock().getWorld(), event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onBurn(BlockBurnEvent event) { refuse(event, event.getBlock().getWorld(), null); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onGrow(BlockFertilizeEvent event) { refuse(event, event.getBlock().getWorld(), event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onFreeze(EntityBlockFormEvent event) { refuse(event, event.getBlock().getWorld(), event.getEntity()); }
    /** Axes on logs, shovels on grass, hoes on earth, and whatever animals and monsters do. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onChange(EntityChangeBlockEvent event) { refuse(event, event.getBlock().getWorld(), event.getEntity()); }
    /** An explosion still hurts, but leaves the blocks alone. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onExplode(EntityExplodeEvent event) { if (crown.world().is(event.getLocation().getWorld())) event.blockList().clear(); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onExplode(BlockExplodeEvent event) { if (crown.world().is(event.getBlock().getWorld())) event.blockList().clear(); }
    @EventHandler(priority = EventPriority.LOW) public void onTouch(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null || !crown.world().is(block.getWorld()) || builder(event.getPlayer())) return;
        if (event.getAction() == Action.PHYSICAL) { if (block.getType() == Material.FARMLAND || block.getType() == Material.TURTLE_EGG) event.setCancelled(true); }
        else if (DELICATE.contains(block.getType())) event.setUseInteractedBlock(Event.Result.DENY);
    }
    /** Nights belong to the story, and beds are no respawn points here. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onSleep(PlayerBedEnterEvent event) {
        if (!crown.world().is(event.getPlayer().getWorld())) return;
        event.setCancelled(true);
        ActionBar.say(event.getPlayer(), net.kyori.adventure.text.Component.text("床是別人的。而且還是溫的。", net.kyori.adventure.text.format.NamedTextColor.GRAY));
    }

    // ---- pictures, frames and armour stands

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onHang(HangingPlaceEvent event) { refuse(event, event.getEntity().getWorld(), event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onTakeDown(HangingBreakEvent event) {
        refuse(event, event.getEntity().getWorld(), event instanceof HangingBreakByEntityEvent by ? by.getRemover() : null);
    }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onStand(PlayerArmorStandManipulateEvent event) { refuse(event, event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onFrame(PlayerInteractEntityEvent event) { if (event.getRightClicked() instanceof ItemFrame) refuse(event, event.getPlayer()); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onHit(EntityDamageEvent event) {
        if (event.getEntity() instanceof Hanging || event.getEntity() instanceof ArmorStand)
            refuse(event, event.getEntity().getWorld(), event instanceof EntityDamageByEntityEvent by ? by.getDamager() : null);
    }
    /** Boats are how one gets to the islands. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onSetDown(EntityPlaceEvent event) { if (!(event.getEntity() instanceof Boat)) refuse(event, event.getBlock().getWorld(), event.getPlayer()); }
}
