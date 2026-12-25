package com.customrpg.mobs.ability;

import com.customrpg.CustomRPG;
import com.customrpg.managers.MobManager;
import com.customrpg.mobs.MobKind;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.*;

/** A monster as its abilities know it: its colours, its strength, and whatever outlives a single use. */
public final class Actor {
    private record Change(Attribute attribute, NamespacedKey key) {}
    /** The same mark as MobManager.setSummoned: such a creature is worth nothing. */
    private static final NamespacedKey SUMMONED = new NamespacedKey("customrpg", "mob_summoned");

    public final CustomRPG plugin;
    public final Mob body;
    public final MobKind kind;
    final MonsterCombat combat;
    final Pack pack;
    final Palette palette;
    /** Lasting things by the ability that made them, each with what ends it. */
    private final Map<String, Runnable> lasting = new LinkedHashMap<>();
    private final Set<Change> changes = new HashSet<>();
    private final List<Mob> helpers = new ArrayList<>();
    /** Emeralds in its pouch by their owners. */
    final Map<UUID, Integer> loot = new LinkedHashMap<>();
    private double fury, spurred;
    private long spurredUntil;
    private Shield shield;

    public Actor(CustomRPG plugin, Pack pack, Mob body, MobKind kind) {
        this.plugin = plugin;
        this.pack = pack;
        this.body = body;
        this.kind = kind;
        combat = plugin.getMonsterCombat();
        palette = Palette.of(kind.theme());
    }
    public boolean alive() { return body.isValid() && !body.isDead(); }
    /** Beaten, not merely unloaded or removed. */
    public boolean beaten() { return body.getHealth() <= 0; }
    /** 1 for a body as big as a human. */
    double size() { return Math.clamp(body.getHeight() / 1.9, .6, 2.2); }
    /** Health that is left, 0 to 1. */
    public double health() {
        return MobManager.hasVirtualHP(body) ? MobManager.getVirtualCurrentHP(body) / MobManager.getVirtualMaxHP(body) : body.getHealth() / Math.max(.01, body.getMaxHealth());
    }
    void heal(double share) {
        share *= plugin.getTalentRuntimes().controls().healing(body);
        if (!alive() || share <= 0) return;
        if (MobManager.hasVirtualHP(body)) MobManager.healVirtualHP(body, MobManager.getVirtualMaxHP(body) * share);
        else body.setHealth(Math.min(body.getMaxHealth(), body.getHealth() + body.getMaxHealth() * share));
    }
    public boolean held() { return plugin.getTalentRuntimes().controls().held(body); }
    public double slowed() { return plugin.getTalentRuntimes().controls().slowed(body); }

    // ---- helpers

    /** Brings another monster into the fight. It is worth nothing and is not saved. Null when there is no room for it. */
    Mob summon(String kind, Location at) {
        MobManager mobs = plugin.getMobManager();
        return mobs.spawnReservedMob(kind, at, mobs.getMobLevel(body), raw -> {
            raw.setPersistent(false);
            raw.getPersistentDataContainer().set(SUMMONED, PersistentDataType.BYTE, (byte) 1);
        }) instanceof Mob made ? made : null;
    }
    boolean summoned() { return body.getPersistentDataContainer().has(SUMMONED, PersistentDataType.BYTE); }
    /** From now on it lives only as long as this fight. */
    void follow(Mob helper) { helpers.add(helper); }
    int helpers() {
        helpers.removeIf(helper -> helper.isDead() || !helper.isValid());
        return helpers.size();
    }
    /** They fall apart one after the other. Not within this tick: the world may just be taking away something else. */
    private void dismiss() {
        int count = helpers();
        for (int i = 0; i < count; i++) {
            Mob helper = helpers.get(i);
            combat.scene(() -> helper.isValid() && !helper.isDead()).later(6 + i * 5, () -> {
                combat.stage().show(UUID.randomUUID(), "crumble", helper.getLocation(), new Vector(0, 0, 1), new Fizzle(palette, size()), 0, VisualStage.SKILL);
                helper.remove();
            });
        }
        helpers.clear();
    }
    /** The server stops. */
    public void abandon() {
        helpers.forEach(Entity::remove);
        helpers.clear();
    }

    // ---- strength

    /** Factor on the damage of its abilities. */
    double strength() { return kind.stats().damage() * (1 + fury + (combat.now() < spurredUntil ? spurred : 0)); }
    /** It has lost its temper, for the rest of the fight. */
    void rage(double power, double speed) {
        fury = power;
        change(Attribute.MOVEMENT_SPEED, "rage", speed);
        change(Attribute.ATTACK_DAMAGE, "rage", power);
    }
    boolean raging() { return fury > 0; }
    /** A banner nearby. It has to be said again before the time is up. */
    void spur(double power, int ticks) {
        spurred = power;
        spurredUntil = combat.now() + ticks;
        change(Attribute.MOVEMENT_SPEED, "spur", power);
        change(Attribute.ATTACK_DAMAGE, "spur", power);
    }
    /** Takes back what has run out. Called by the clock of the brains. */
    public void refresh() {
        if (spurred == 0 || combat.now() < spurredUntil) return;
        spurred = 0;
        change(Attribute.MOVEMENT_SPEED, "spur", 0);
        change(Attribute.ATTACK_DAMAGE, "spur", 0);
    }
    /** Adds a share to an attribute; 0 takes it back. Lost on a restart, so nothing can stay behind. */
    void change(Attribute attribute, String why, double share) {
        AttributeInstance instance = body.getAttribute(attribute);
        if (instance == null) return;
        Change change = new Change(attribute, new NamespacedKey("customrpg", "mob_" + why));
        if (changes.remove(change)) instance.removeModifier(change.key);
        if (share == 0) return;
        instance.addTransientModifier(new AttributeModifier(change.key, share, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        changes.add(change);
    }

    // ---- what stays

    void shield(Shield raised) { shield = raised; }
    /** The share of damage that gets through from where the attacker stands. */
    public double guarded(Location attacker) { return shield == null ? 1 : shield.lets(VisualStage.v(attacker).sub(VisualStage.v(body.getLocation()))); }
    /** Remembers something until the fight is over, and how to end it. A new one takes the place of the last. */
    void keep(String ability, Runnable end) {
        drop(ability);
        lasting.put(ability, end);
    }
    /** A point on the body that turns with it, for what it wears until the fight is over. */
    Anchor wear(String ability) {
        Anchor on = new Anchor(VisualStage.v(body.getLocation()));
        Act walk = combat.act(body).steadfast().every(1, 1, Integer.MAX_VALUE, i -> {
            double yaw = Math.toRadians(body.getBodyYaw());
            on.move(VisualStage.v(body.getLocation())).turn(new V(-Math.sin(yaw), 0, Math.cos(yaw)));
        });
        walk.onEnd(finished -> on.end());
        keep(ability, walk::stop);
        return on;
    }
    boolean keeps(String ability) { return lasting.containsKey(ability); }
    void drop(String ability) {
        Runnable end = lasting.remove(ability);
        if (end != null) end.run();
    }
    /** The fight is over, or the monster is gone. */
    public void calm() {
        for (String ability : List.copyOf(lasting.keySet())) drop(ability);
        fury = spurred = 0;
        shield = null;
        for (Change change : changes) {
            AttributeInstance instance = body.getAttribute(change.attribute);
            if (instance != null) instance.removeModifier(change.key);
        }
        changes.clear();
        dismiss();
    }
}
