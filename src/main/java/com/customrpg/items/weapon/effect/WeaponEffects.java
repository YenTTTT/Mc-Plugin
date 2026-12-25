package com.customrpg.items.weapon.effect;

import com.customrpg.items.weapon.*;
import com.customrpg.managers.MobManager;
import com.customrpg.managers.WeaponManager.WeaponData;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * What weapons do by themselves. Whoever lands an ordinary hit reports it with {@link #landed}, whether it was a
 * blade, an arrow, a bolt or a bullet; one branch per {@link EffectKind} answers one tick later. All damage here
 * spends the allowances for extra and periodic damage, so no weapon can run away from the balance.
 */
public final class WeaponEffects extends SeriesRuntime {
    private static final NamespacedKey SPEED = new NamespacedKey("customrpg", "weapon_momentum");
    private static final int MAX_WAITING = 1024, FORGET = 100;
    private record Landed(Player source, WeaponData weapon, LivingEntity target) {}
    /** What a player has built up with the weapon in hand. Another weapon begins anew. */
    private static final class Tally {
        final String weapon;
        int hits, stacks;
        UUID target;
        long last;
        boolean blue;
        Anchor crown;
        Tally(String weapon) { this.weapon = weapon; }
    }
    private final List<Landed> waiting = new ArrayList<>();
    private final Map<UUID, Tally> tallies = new HashMap<>();
    private final Map<UUID, Long> struck = new HashMap<>();
    private final Map<UUID, Player> fast = new HashMap<>();
    private final Marks venom = marks(EffectVfx::venom);
    public final Wards wards;

    public WeaponEffects(TalentRuntimes hub) { super(hub, "weapon_effect"); wards = new Wards(hub); }
    @Override protected boolean rides() { return true; }

    /** An ordinary hit with this weapon took effect. */
    public void landed(Player source, WeaponData weapon, LivingEntity target) {
        if (waiting.size() < MAX_WAITING) waiting.add(new Landed(source, weapon, target));
    }

    @Override protected void onTick(long now) {
        wards.tick();
        tallies.values().removeIf(tally -> tally.crown == null && tally.last + 1200 < now);
        for (Player player : List.copyOf(fast.values())) {
            Tally tally = tallies.get(player.getUniqueId());
            if (tally == null || tally.last + FORGET < now) slowDown(player);
        }
        if (waiting.isEmpty()) return;
        List<Landed> due = List.copyOf(waiting);
        waiting.clear();
        for (Landed hit : due) if (hub.usable(hit.source)) act(hit);
    }
    private void act(Landed hit) {
        Cast cast = proc(hit.source, null);
        double rally = wards.rally(hit.source);
        if (rally > 0) hit(cast, hit.target, rally);
        WeaponEffect effect = hit.weapon.effect();
        if (effect == null) return;
        Player p = hit.source;
        LivingEntity t = hit.target;
        Tally tally = tally(p, hit.weapon.getKey());
        tally.hits++;
        boolean same = t.getUniqueId().equals(tally.target) && tally.last + FORGET >= now();
        tally.target = t.getUniqueId(); tally.last = now();
        WeaponTheme theme = hit.weapon.theme();
        boolean nth = effect.has("every") && tally.hits % effect.count("every") == 0;
        double power = effect.value("power");
        switch (effect.kind()) {
            case BURN -> {
                dot(cast, t, power, effect.ticks("seconds"));
                on(cast, t, EffectVfx.burn());
                if (!effect.has("burst") || tally.hits % effect.count("burst") != 0) return;
                for (LivingEntity other : near(p, t, effect.value("burst-radius"))) hit(cast, other, effect.value("burst-power"));
                on(cast, t, EffectVfx.firework(theme));
            }
            case FROST -> {
                if (!nth) return;
                controls.stun(p, t, effect.ticks("seconds")); hit(cast, t, power);
                on(cast, t, EffectVfx.frost(t.getHeight(), effect.ticks("seconds")));
            }
            case SHOCK -> {
                if (!nth) return;
                LivingEntity other = near(p, t, effect.value("range")).stream().filter(e -> e != t).findFirst().orElse(t);
                hit(cast, other, power);
                on(cast, other, EffectVfx.shock(theme, other == t ? new V(.3, 2, 0) : between(other, t)));
            }
            case BLEED -> {
                dot(cast, t, power, effect.ticks("seconds")); controls.antiheal(p, t, effect.value("wither"), effect.ticks("seconds"));
                on(cast, t, EffectVfx.bite(theme));
            }
            case VENOM -> {
                poison(cast, effect, t);
                if (effect.has("spread")) near(p, t, effect.value("spread")).stream().filter(e -> e != t).findFirst().ifPresent(other -> {
                    poison(cast, effect, other);
                    on(cast, t, EffectVfx.motes(0x8FBF3A, between(t, other)));
                });
            }
            case LEECH -> {
                boolean night = effect.has("night") && p.getWorld().getTime() >= 13000;
                heal(cast, p, effect.value(night ? "night" : "heal"));
                on(cast, t, EffectVfx.motes(theme.accent(), between(t, p)));
            }
            case PIERCE -> { if (nth) { hit(cast, t, power); on(cast, t, EffectVfx.pierce(theme)); } }
            case CLEAVE -> {
                int left = effect.count("targets");
                for (LivingEntity other : near(p, t, effect.value("radius"))) if (other != t && left-- > 0) { hit(cast, other, power); on(cast, other, EffectVfx.cut(theme, left * .9 - .5)); }
            }
            case BACKSTAB -> { if (unseen(p, t)) { hit(cast, t, power); on(cast, t, EffectVfx.cross(theme, effect.has("silent"))); } }
            case EXECUTE -> { if (share(t) < effect.value("below")) { hit(cast, t, power); on(cast, t, EffectVfx.verdict(theme)); } }
            case MOMENTUM -> momentum(cast, effect, theme, tally, t, same);
            case STAGGER -> {
                if (!nth) return;
                hit(cast, t, power); shove(cast, t, p.getLocation(), effect.value("push"), .12);
                on(cast, t, EffectVfx.knock(theme, effect.has("clang")));
            }
            case ECHO -> { if (nth) later(cast, 5, () -> { hit(cast, t, power); on(cast, t, EffectVfx.echo(theme)); }); }
            case MANA -> { if (nth) { mana(p, effect.value("mana")); on(cast, t, EffectVfx.motes(0x6FB4F0, between(t, p))); } }
            case TOLL -> {
                if (!nth) return;
                for (LivingEntity other : near(p, t, effect.value("radius"))) hit(cast, other, power);
                show(cast, t.getLocation(), Targeting.flat(p), EffectVfx.toll(theme, effect.value("radius")));
            }
            case HUNTER -> {
                String id = plugin.getMobManager() == null ? null : plugin.getMobManager().getCustomMobKey(t);
                if (effect.prey().matches(id, t.getType())) { hit(cast, t, power); on(cast, t, EffectVfx.cut(theme, .4)); }
            }
            case LIGHT -> { if (nth) light(cast, effect, theme, t); }
            case STICKY -> { controls.slow(p, t, effect.value("slow"), effect.ticks("seconds")); on(cast, t, EffectVfx.sticky(theme, t.getHeight())); }
            case FACES -> {
                if (!tally.blue) { hit(cast, t, power); on(cast, t, EffectVfx.cut(theme, .6)); }
                if (nth) { tally.blue = !tally.blue; show(cast, EffectVfx.face(tally.blue ? 0x2B4C9B : 0x6B4E9B)); }
            }
            case CROWD -> {
                int crowd = Math.min(effect.count("most"), targeting.around(p, p.getLocation(), effect.value("range"), 4).size());
                hit(cast, t, crowd * power); show(cast, EffectVfx.cheer(theme, crowd));
            }
            case SHARDS -> shards(cast, effect, theme, tally, t, nth);
            case FURY -> {
                double missing = 1 - p.getHealth() / p.getMaxHealth();
                hit(cast, t, power * missing);
                if (missing > .3) on(cast, t, EffectVfx.cut(theme, 1.1));
            }
            case PACT -> { if (nth && bleed(p, effect.value("cost"))) { hit(cast, t, power); on(cast, t, EffectVfx.pact(theme)); } }
            case TRIO -> {
                int string = tally.hits % 3;
                if (string == 1) controls.slow(p, t, effect.value("slow"), effect.ticks("seconds"));
                else if (string == 2) hit(cast, t, power);
                else dot(cast, t, effect.value("fire"), effect.ticks("seconds"));
                on(cast, t, EffectVfx.string(string));
            }
            case CHICK -> {
                if (!nth) return;
                int seconds = effect.count("seconds");
                hub.summons().call(cast, Chicken.class, t.getLocation(), new Summons.Nature("weapon_chick", .3, power / seconds, 20, 1.6, 1.5, seconds * 20), Chicken::setBaby);
                on(cast, t, EffectVfx.hatch());
            }
            // These answer to being hit and to killing, not to hitting.
            case GUARD, TAX -> { }
        }
    }

    // ---- the longer ones

    private void momentum(Cast cast, WeaponEffect effect, WeaponTheme theme, Tally tally, LivingEntity target, boolean same) {
        int most = effect.count("stacks");
        tally.stacks = same ? Math.min(most, tally.stacks + 1) : 0;
        hit(cast, target, tally.stacks * effect.value("power"));
        if (tally.stacks == 0) slowDown(cast.source);
        if (tally.stacks < most) return;
        speedUp(cast.source, effect.value("speed"));
        if (effect.has("fire")) { dot(cast, target, effect.value("fire"), 40); on(cast, target, EffectVfx.burn()); }
        else on(cast, target, EffectVfx.cut(theme, tally.hits % 2 == 0 ? .7 : -.7));
    }
    private void poison(Cast cast, WeaponEffect effect, LivingEntity target) {
        int stacks = venom.add(cast.source, target, 1, effect.count("stacks"), effect.ticks("seconds") + 10);
        dot(cast, target, effect.value("power") * Math.max(1, stacks), effect.ticks("seconds"));
    }
    private void light(Cast cast, WeaponEffect effect, WeaponTheme theme, LivingEntity target) {
        Player p = cast.source, weakest = p;
        if (effect.has("range")) for (Player friend : targeting.allies(p, p.getLocation(), effect.value("range")))
            if (friend != p && friend.getHealth() < friend.getMaxHealth() && (weakest == p || share(friend) < share(weakest))) weakest = friend;
        heal(cast, weakest, effect.value("heal"));
        on(cast, target, EffectVfx.lantern(theme, between(target, weakest)));
    }
    private void shards(Cast cast, WeaponEffect effect, WeaponTheme theme, Tally tally, LivingEntity target, boolean nth) {
        Player p = cast.source;
        hit(cast, target, tally.stacks * effect.value("power"));
        if (!nth) return;
        tally.stacks++;
        if (tally.crown == null || tally.crown.ended()) {
            tally.crown = follow(cast, p, 0);
            show(cast, p.getLocation(), new Vector(0, 0, 1), EffectVfx.crown(tally.crown, theme));
        }
        tally.crown.value = tally.stacks;
        if (tally.stacks < EffectKind.CROWN) return;
        for (LivingEntity other : near(p, target, effect.value("radius"))) hit(cast, other, effect.value("strike"));
        show(cast, target.getLocation(), Targeting.flat(p), EffectVfx.crownfall(theme, effect.value("radius")));
        tally.crown.end(); tally.crown = null; tally.stacks = 0;
    }

    // ---- helpers

    private Tally tally(Player player, String weapon) {
        Tally old = tallies.get(player.getUniqueId());
        if (old != null && old.weapon.equals(weapon)) return old;
        if (old != null && old.crown != null) old.crown.end();
        slowDown(player);
        Tally made = new Tally(weapon);
        tallies.put(player.getUniqueId(), made);
        return made;
    }
    private void on(Cast cast, LivingEntity target, VfxRuntime.Effect effect) { show(cast, Targeting.chest(target), Targeting.flat(cast.source), effect); }
    private static V between(LivingEntity from, LivingEntity to) { return v(Targeting.chest(to)).sub(v(Targeting.chest(from))); }
    /** The target itself first, then others it stands with. */
    private List<LivingEntity> near(Player source, LivingEntity target, double radius) { return targeting.around(source, target.getLocation(), radius, Math.max(3, radius)); }
    private static double share(LivingEntity target) {
        double most = MobManager.hasVirtualHP(target) ? MobManager.getVirtualMaxHP(target) : target.getMaxHealth();
        return MobManager.getVirtualCurrentHP(target) / Math.max(.01, most);
    }
    /** From behind, or while it is busy with somebody else. */
    private static boolean unseen(Player source, LivingEntity target) {
        if (target instanceof Mob mob && mob.getTarget() != null && !mob.getTarget().equals(source)) return true;
        Vector facing = target.getLocation().getDirection().setY(0), away = target.getLocation().toVector().subtract(source.getLocation().toVector()).setY(0);
        return facing.lengthSquared() > 1e-6 && away.lengthSquared() > 1e-6 && facing.normalize().dot(away.normalize()) > .35;
    }
    private void speedUp(Player player, double share) {
        var attribute = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attribute == null || fast.putIfAbsent(player.getUniqueId(), player) != null) return;
        attribute.removeModifier(SPEED);
        attribute.addTransientModifier(new AttributeModifier(SPEED, share, AttributeModifier.Operation.ADD_SCALAR));
    }
    private void slowDown(Player player) {
        var attribute = fast.remove(player.getUniqueId()) == null ? null : player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attribute != null) attribute.removeModifier(SPEED);
    }
    private WeaponData held(Player player) { return plugin.getWeaponManager() == null ? null : plugin.getWeaponManager().held(player); }
    private static boolean does(WeaponData weapon, EffectKind kind) { return weapon != null && weapon.effect() != null && weapon.effect().kind() == kind; }

    // ---- what happens to the holder, and to whom the holder kills

    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        double through = 1 - wards.less(victim);
        WeaponData weapon = held(victim);
        // Falling, hunger and fire are no blows: they neither use the guard up nor keep it from coming back.
        if (attacker != null) {
            long before = struck.getOrDefault(victim.getUniqueId(), Long.MIN_VALUE / 2);
            struck.put(victim.getUniqueId(), now());
            if (does(weapon, EffectKind.GUARD) && now() - before >= weapon.effect().ticks("rest")) {
                through *= 1 - weapon.effect().value("less");
                show(proc(victim, null), victim.getLocation(), Targeting.flat(victim), EffectVfx.guard(weapon.theme()));
            }
        }
        Tally tally = tallies.get(victim.getUniqueId());
        if (tally != null && tally.blue && does(weapon, EffectKind.FACES)) through *= 1 - weapon.effect().value("less");
        if (through < 1) TalentMitigation.reduce(event, 1 - through);
    }
    @Override public void killed(Player source, LivingEntity target) {
        WeaponData weapon = held(source);
        // Cows pay no taxes.
        boolean foe = target instanceof Enemy || plugin.getMobManager() != null && plugin.getMobManager().getCustomMobKey(target) != null;
        if (!does(weapon, EffectKind.TAX) || !foe || Math.random() >= weapon.effect().value("chance")) return;
        target.getWorld().dropItemNaturally(target.getLocation(), new ItemStack(Material.EMERALD));
        show(proc(source, null), target.getLocation(), Targeting.flat(source), EffectVfx.coin());
    }
    /** Arrows of a special bow draw a line in its colours. */
    @Override public void shot(Player source, Projectile projectile) {
        WeaponData weapon = held(source);
        if (weapon == null || weapon.effect() == null) return;
        Cast cast = proc(source, null);
        show(cast, projectile.getLocation(), projectile.getVelocity(), EffectVfx.arrow(follow(cast, projectile, 0), weapon.theme()));
    }

    @Override protected void onCancel(Player player) {
        Tally tally = tallies.remove(player.getUniqueId());
        if (tally != null && tally.crown != null) tally.crown.end();
        struck.remove(player.getUniqueId()); slowDown(player); wards.cancel(player);
        waiting.removeIf(hit -> hit.source.equals(player));
    }
    @Override protected void onClear() {
        for (Tally tally : tallies.values()) if (tally.crown != null) tally.crown.end();
        List.copyOf(fast.values()).forEach(this::slowDown);
        tallies.clear(); struck.clear(); waiting.clear(); wards.clear();
    }
}
