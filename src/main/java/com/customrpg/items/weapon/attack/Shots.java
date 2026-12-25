package com.customrpg.items.weapon.attack;

import com.customrpg.balance.*;
import com.customrpg.items.weapon.*;
import com.customrpg.items.weapon.effect.WeaponEffects;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.talents.runtime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.*;

/** The ordinary attacks that fly: bolts of staffs and bullets of guns. Both meet enemies only and pass everybody else. */
public final class Shots extends SeriesRuntime {
    private static final double STAFF_RANGE = 25, BOLT_SPEED = 1.5, GUN_RANGE = 28;
    private final WeaponEffects effects;
    /** When each player may attack again, in ticks with fractions, so that a held button keeps the exact rate of the weapon. */
    private final Map<UUID, Double> next = new HashMap<>();

    public Shots(TalentRuntimes hub, WeaponEffects effects) { super(hub, "weapon_shot"); this.effects = effects; }

    /** @param weapon null for a plain stick or blaze rod */
    public void bolt(Player player, ItemStack item, WeaponData weapon) {
        if (!hub.usable(player) || controls.stunned(player) || !ready(player, WeaponCategory.STAFF)) return;
        var attack = plugin.getCombatBalance().calculate(player, item, 1, 1);
        WeaponTheme theme = weapon == null ? WeaponTheme.PLAIN : weapon.theme();
        Cast cast = proc(player, null);
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection().normalize();
        // From the hand, but toward the point the eye looks at.
        Location from = eye.clone().add(way.clone().multiply(.5)).add(new Vector(-way.getZ(), 0, way.getX()).multiply(.25)).subtract(0, .25, 0);
        Vector velocity = eye.clone().add(way.multiply(STAFF_RANGE)).toVector().subtract(from.toVector()).normalize().multiply(BOLT_SPEED);
        Shot shot = shoot(cast, from, velocity).thickness(.45).life((int) (STAFF_RANGE / BOLT_SPEED))
                .onHit((flying, target) -> { strike(player, weapon, target, attack); show(cast, flying.at(), flying.velocity(), AttackVfx.splash(theme)); return true; })
                .onWall(at -> show(cast, at, velocity, AttackVfx.splash(theme)));
        launch(shot, AttackVfx.bolt(shot.anchor, theme));
    }
    public void bullet(Player player, ItemStack item, WeaponData weapon) {
        if (controls.stunned(player) || !ready(player, WeaponCategory.FIREARM)) return;
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection().normalize();
        double length = targeting.reach(eye, way, GUN_RANGE);
        LivingEntity target = hub.usable(player) ? targeting.first(player, eye, way, length, .12, Set.of()) : null;
        if (target != null) {
            length = Math.min(length, Targeting.chest(target).toVector().subtract(eye.toVector()).dot(way));
            strike(player, weapon, target, plugin.getCombatBalance().calculate(player, item, 1, 1, target));
        }
        boolean silent = weapon.effect() != null && weapon.effect().has("silent");
        show(proc(player, null), eye, way, AttackVfx.gunshot(weapon.theme(), length, target != null, silent));
    }
    private void strike(Player player, WeaponData weapon, LivingEntity target, CombatBalance.Attack attack) {
        if (!targeting.enemy(player, target)) return;
        double before = target.getHealth() + target.getAbsorptionAmount();
        // Two shots of different players in one tick are two hits.
        int frames = target.getNoDamageTicks();
        target.setNoDamageTicks(0);
        try { plugin.getCombatBalance().basicDamage(target, player, attack); }
        finally { target.setNoDamageTicks(Math.max(frames, target.getNoDamageTicks())); }
        if (weapon != null && target.getHealth() + target.getAbsorptionAmount() < before) effects.landed(player, weapon, target);
    }
    private boolean ready(Player player, WeaponCategory category) {
        double at = next.getOrDefault(player.getUniqueId(), 0.0);
        if (at > hub.now()) return false;
        next.put(player.getUniqueId(), (hub.now() - at < 5 ? at : hub.now()) + 20 / (BalanceItemRules.weapon(category).attacksPerSecond * hub.haste(player)));
        return true;
    }
    @Override protected void onTick(long now) { if (now % 1200 == 0) next.values().removeIf(at -> at + 100 < now); }
}
