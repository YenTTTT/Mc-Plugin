package com.customrpg.balance;

import com.customrpg.CustomRPG;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.*;
import java.util.*;

/** Whenever the bag may have changed, what it adds up to and what its items say is brought up to date. */
public final class BalanceItemRefresh implements Listener {
    /** Things reach the hand and leave it on many ways: thrown away, given by a quest, taken by a command. Twice a second is soon enough for those. */
    private static final int LOOK=10;
    private static final NamespacedKey SPEED=new NamespacedKey("customrpg","balanced_attack_speed");
    private final CustomRPG plugin;
    /** The tick in which somebody's bag changed last. */
    private final Map<UUID,Integer> soon=new HashMap<>(), settled=new HashMap<>();
    public BalanceItemRefresh(CustomRPG plugin) { this.plugin=plugin; }
    public void start() {
        plugin.getServer().getScheduler().runTaskTimer(plugin,()->{ for (Player player:plugin.getServer().getOnlinePlayers()) look(player); },LOOK,LOOK);
    }
    private void look(Player player) {
        if (player.isOnline() && !player.isDead() && plugin.getPlayerStatsManager().isDataAvailable(player)) plugin.getEquipmentManager().lookAtHand(player);
    }

    public void updateSpeed(Player player) {
        var attribute=player.getAttribute(Attribute.ATTACK_SPEED);
        if (attribute==null) return;
        removeSpeed(player);
        var item=player.getInventory().getItemInMainHand();
        var data=plugin.getWeaponManager().weapon(item);
        var category=data==null?com.customrpg.managers.WeaponManager.WeaponCategory.detectFromMaterial(item.getType(),false):data.getCategory();
        if (category==com.customrpg.managers.WeaponManager.WeaponCategory.UNKNOWN) return;
        double target=BalanceItemRules.weapon(category).attacksPerSecond*(plugin.getTalentRuntimes()==null?1:plugin.getTalentRuntimes().haste(player));
        double scalar=0, multiply=1;
        for (var modifier:attribute.getModifiers()) {
            if (modifier.getOperation()==AttributeModifier.Operation.ADD_SCALAR) scalar+=modifier.getAmount();
            if (modifier.getOperation()==AttributeModifier.Operation.MULTIPLY_SCALAR_1) multiply*=1+modifier.getAmount();
        }
        double factor=Math.max(.01,(1+scalar)*multiply);
        attribute.addTransientModifier(new AttributeModifier(SPEED,(target-attribute.getValue())/factor,AttributeModifier.Operation.ADD_NUMBER));
    }
    public void removeSpeed(Player player) {
        var attribute=player.getAttribute(Attribute.ATTACK_SPEED);
        if (attribute!=null) for (var modifier:new ArrayList<>(attribute.getModifiers())) if (SPEED.equals(modifier.getKey())) attribute.removeModifier(modifier);
    }
    private void later(Player player) { once(soon,player,1); }
    /** For what the server itself only counts in the next tick of the player, which comes after the tasks of that tick. */
    private void afterServer(Player player) { once(settled,player,2); }
    /** A chest that breaks is many pickups in one tick, but its items are looked at once. */
    private void once(Map<UUID,Integer> seen, Player player, int ticks) {
        UUID id=player.getUniqueId();
        int now=plugin.getServer().getCurrentTick();
        Integer before=seen.put(id,now);
        if (before!=null && before==now) return;
        plugin.getServer().getScheduler().runTaskLater(plugin,()->{ seen.remove(id,now); refresh(player); },ticks);
    }
    private void refresh(Player player) {
        if (!player.isOnline()) return;
        int level=plugin.getPlayerStatsManager().getStats(player).getLevel();
        plugin.getEquipmentManager().changed(player);
        plugin.getWeaponManager().refreshRequiredLevelLore(player,level);
        updateSpeed(player);
    }
    /** Only the hand changed: the pace of swings depends on it, and what the weapon gives to its holder. */
    private void hand(Player player) { plugin.getServer().getScheduler().runTask(plugin,()->{ if (player.isOnline()) { updateSpeed(player); look(player); } }); }
    @EventHandler(priority=EventPriority.MONITOR) public void join(PlayerJoinEvent event) { afterServer(event.getPlayer()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent event) { hand(event.getPlayer()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void swap(PlayerSwapHandItemsEvent event) { hand(event.getPlayer()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void pickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) afterServer(player);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void click(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) later(player);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void drag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) later(player);
    }
    @EventHandler(priority=EventPriority.MONITOR) public void close(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) later(player);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void open(InventoryOpenEvent event) {
        // Crafting/merchant UI outputs have transaction-sensitive identity: refresh on receipt/use instead.
        if (event.getInventory().getType()==org.bukkit.event.inventory.InventoryType.MERCHANT
                ||event.getInventory().getType()==org.bukkit.event.inventory.InventoryType.WORKBENCH) return;
        if (event.getPlayer() instanceof Player player) later(player);
    }
    @EventHandler public void quit(PlayerQuitEvent event) { removeSpeed(event.getPlayer()); }
}
