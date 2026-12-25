package com.customrpg.items.weapon.attack;

import com.customrpg.CustomRPG;
import com.customrpg.gui.ActionBar;
import com.customrpg.items.weapon.effect.WeaponEffects;
import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.utils.SkillDamageGuard;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Decides what a blow in melee is worth, and tells the weapon effects about every blow and arrow that landed. It has
 * to be registered before the races and the balance: they change and limit the hit that is decided here.
 */
public final class WeaponHits implements Listener {
    private static final NamespacedKey SHOT_BY = new NamespacedKey("customrpg", "weapon_shot_by");
    /** A hastier tap counts for no weapon effect, or the fastest clicker would own every third, fifth and thirteenth blow. */
    private static final float FULL_SWING = .8f;
    private final CustomRPG plugin;
    private final WeaponManager weapons;
    private final WeaponEffects effects;
    public WeaponHits(CustomRPG plugin, WeaponManager weapons, WeaponEffects effects) { this.plugin = plugin; this.weapons = weapons; this.effects = effects; }

    /** Says why a weapon does not obey, or returns true. */
    static boolean strongEnough(CustomRPG plugin, Player player, WeaponData weapon) {
        if (weapon == null || plugin.getPlayerStatsManager().getStats(player).getLevel() >= weapon.getMinLevel()) return true;
        ActionBar.say(player, Component.text("「" + weapon.getDisplayName() + "」要到 " + weapon.getMinLevel() + " 級才揮得動。", NamedTextColor.RED));
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, .7f, 1);
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlow(EntityDamageByEntityEvent event) {
        // Skills, bolts and bullets have already decided their own damage.
        if (!(event.getDamager() instanceof Player player) || SkillDamageGuard.isSkillDamage(player)) return;
        var item = player.getInventory().getItemInMainHand();
        WeaponData weapon = weapons.weapon(item);
        LivingEntity target = event.getEntity() instanceof LivingEntity living ? living : null;
        float swing = player.getAttackCooldown();
        var attack = plugin.getCombatBalance().calculate(player, item, swing, 1, target);
        if (!strongEnough(plugin, player, weapon) || plugin.getPlayerStatsManager().getStats(player).getLevel() < attack.requiredLevel()) { event.setCancelled(true); return; }
        event.setDamage(attack.damage());
        plugin.getCombatBalance().record(event, player, attack);
        if (weapon != null && target != null && swing > FULL_SWING) plugin.getCombatBalance().afterAccepted(event, () -> effects.landed(player, weapon, target));
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        WeaponData weapon = event.getEntity() instanceof Player && event.getForce() > FULL_SWING ? weapons.weapon(event.getBow()) : null;
        if (weapon != null) event.getProjectile().getPersistentDataContainer().set(SHOT_BY, PersistentDataType.STRING, weapon.getKey());
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArrow(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Projectile shot) || !(shot.getShooter() instanceof Player player) || !(event.getEntity() instanceof LivingEntity target)) return;
        String id = shot.getPersistentDataContainer().get(SHOT_BY, PersistentDataType.STRING);
        WeaponData weapon = id == null ? null : weapons.getWeaponData(id);
        if (weapon != null) plugin.getCombatBalance().afterAccepted(event, () -> effects.landed(player, weapon, target));
    }
    /** These weapons never wear out. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWear(PlayerItemDamageEvent event) { if (weapons.getWeaponKey(event.getItem()) != null) event.setCancelled(true); }
}
