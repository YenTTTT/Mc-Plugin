package com.customrpg.items.weapon.attack;

import com.customrpg.CustomRPG;
import com.customrpg.items.weapon.ArtKey;
import com.customrpg.items.weapon.art.WeaponArts;
import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;

import java.util.*;

/**
 * Which click does what. Staffs shoot with the right one, guns with the left one; the skill of a weapon uses the click
 * that is left over, see {@link ArtKey}.
 */
public final class WeaponClicks implements Listener {
    private final CustomRPG plugin;
    private final WeaponManager weapons;
    private final Shots shots;
    private final WeaponArts arts;
    /** Until which tick a click means something else: a word with a character, or something thrown away. */
    private final Map<UUID, Integer> busy = new HashMap<>();
    public WeaponClicks(CustomRPG plugin, WeaponManager weapons, Shots shots, WeaponArts arts) { this.plugin = plugin; this.weapons = weapons; this.shots = shots; this.arts = arts; }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        Action action = event.getAction();
        if (item == null || action == Action.PHYSICAL) return;
        WeaponData weapon = weapons.weapon(item);
        WeaponCategory category = weapon != null ? weapon.getCategory() : WeaponCategory.detectFromMaterial(item.getType(), false);
        if (weapon == null && category != WeaponCategory.STAFF) return;
        boolean allowed = event.useItemInHand() != Event.Result.DENY;
        // A lantern is not put down, a scythe does not till, and a gun does not shoot its loaded rocket.
        if (action.isRightClick() && weapon != null && category != WeaponCategory.BOW) event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        if (!allowed || event.getHand() != EquipmentSlot.HAND || busy.getOrDefault(player.getUniqueId(), -1) >= plugin.getServer().getCurrentTick()) return;
        if (action.isLeftClick()) {
            if (category == WeaponCategory.FIREARM) { event.setCancelled(true); shoot(player, item, weapon); }
            // Looking at the ground counts as well, except for builders, who break blocks with that click.
            else if (category == WeaponCategory.BOW && (action == Action.LEFT_CLICK_AIR || player.getGameMode() == GameMode.ADVENTURE)) art(player, weapon);
            return;
        }
        if (opens(event)) return;
        if (category == WeaponCategory.STAFF && !(player.isSneaking() && weapon != null && weapon.art() != null)) {
            event.setUseItemInHand(Event.Result.DENY);
            if (WeaponHits.strongEnough(plugin, player, weapon)) shots.bolt(player, item, weapon);
        } else if (category != WeaponCategory.BOW && (player.isSneaking() || !needed(player.getInventory().getItemInOffHand()))) art(player, weapon);
    }
    private void art(Player player, WeaponData weapon) {
        if (weapon != null && weapon.art() != null && WeaponHits.strongEnough(plugin, player, weapon)) arts.use(player, weapon);
    }
    private void shoot(Player player, ItemStack item, WeaponData weapon) {
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR || !plugin.getPlayerStatsManager().isDataAvailable(player) || !WeaponHits.strongEnough(plugin, player, weapon)) return;
        shots.bullet(player, item, weapon);
    }
    /** Doors, chests and buttons come before skills, unless one sneaks. */
    private static boolean opens(PlayerInteractEvent event) {
        return event.getAction() == Action.RIGHT_CLICK_BLOCK && !event.getPlayer().isSneaking() && event.getClickedBlock() != null && event.getClickedBlock().getType().isInteractable();
    }
    /** Whether the other hand wants the right click for itself. */
    private static boolean needed(ItemStack other) {
        if (other == null || other.getType().isAir()) return false;
        return other.getType().isEdible() || other.getType() == Material.SHIELD || other.getType().name().endsWith("POTION");
    }

    /** A gun aimed at somebody close by is still a gun, and a bow is no club. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onButt(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || SkillDamageGuard.isSkillDamage(player)) return;
        ItemStack item = player.getInventory().getItemInMainHand();
        WeaponData weapon = weapons.weapon(item);
        if (weapon == null) return;
        if (weapon.getCategory() == WeaponCategory.FIREARM) { event.setCancelled(true); shoot(player, item, weapon); }
        else if (weapon.getCategory() == WeaponCategory.BOW && weapon.art() != null) { event.setCancelled(true); art(player, weapon); }
    }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onRocket(EntityShootBowEvent event) { if (gun(event.getBow())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDig(BlockDamageEvent event) { if (gun(event.getItemInHand())) event.setCancelled(true); }
    private boolean gun(ItemStack item) { WeaponData weapon = weapons.weapon(item); return weapon != null && weapon.getCategory() == WeaponCategory.FIREARM; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTalk(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof LivingEntity other) || !plugin.getTalentRuntimes().targeting().enemy(event.getPlayer(), other)) occupy(event.getPlayer());
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDrop(PlayerDropItemEvent event) { occupy(event.getPlayer()); }
    private void occupy(Player player) { busy.put(player.getUniqueId(), plugin.getServer().getCurrentTick() + 2); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { busy.remove(event.getPlayer().getUniqueId()); }
}
