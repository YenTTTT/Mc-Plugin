package com.customrpg.equipment.effect;

import com.customrpg.balance.DamagePool;
import com.customrpg.equipment.*;
import com.customrpg.equipment.effect.Worn.State;
import com.customrpg.managers.MobManager;
import com.customrpg.mobs.MobKind;
import com.customrpg.mobs.combat.MonsterCombat;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.SkillDamageGuard;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.Look;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/**
 * What sets and accessories do, one branch per {@link GearKind}. One clock and one listener serve everybody.
 * Extra damage spends the allowance of basic attacks, less damage taken is told to {@link TalentMitigation}, and
 * healing goes through the balance, so no combination of pieces runs away from it.
 */
public final class GearEffects extends SeriesRuntime implements Listener {
    private static final NamespacedKey SPEED = new NamespacedKey("customrpg", "gear_speed"), STEADY = new NamespacedKey("customrpg", "gear_steady");
    /** A blow below this share of a second is a nervous click and rings no bell. */
    private static final double REAL_BLOW = .2;
    private static final int RINGS = 13, EYES = 420, NIMBLE = 10, SIGN = 12;
    private final DoubleSupplier random;
    private final Map<UUID, Worn> worn = new LinkedHashMap<>();
    private boolean easing;

    public GearEffects(TalentRuntimes hub) { this(hub, Math::random); }
    GearEffects(TalentRuntimes hub, DoubleSupplier random) { super(hub, "gear"); this.random = random; }

    /** From now on exactly this works for the player. */
    public void wear(Player player, Map<String, GearEffect> effects) {
        Worn w = worn.get(player.getUniqueId());
        if (w == null && effects.isEmpty()) return;
        if (w == null || w.player != player) worn.put(player.getUniqueId(), w = new Worn(player, now()));
        for (var old : w.effects.entrySet()) if (!old.getValue().equals(effects.get(old.getKey()))) takeOff(w, old.getKey(), old.getValue());
        w.effects = new LinkedHashMap<>(effects);
    }
    private void takeOff(Worn w, String origin, GearEffect effect) {
        State state = w.state(origin);
        state.end();
        switch (effect.kind()) {
            case NIGHT_EYES -> { if (state.flag) w.player.removePotionEffect(PotionEffectType.NIGHT_VISION); state.flag = false; }
            case MIST -> { if (state.flag) hub.stealth().reveal(w.player); }
            case DEFER -> pay(w.player, state, state.sum);
            default -> { }
        }
    }
    private Worn of(Entity entity) { return entity instanceof Player player ? worn.get(player.getUniqueId()) : null; }
    private static boolean night(World world) { return world.getTime() >= 13000 && world.getTime() < 23000; }
    /** How much more this player learns from a kill. */
    public double lesson(Player player) {
        Worn w = of(player);
        if (w == null) return 1;
        int level = plugin.getPlayerStatsManager().getStats(player).getLevel();
        double more = 0;
        for (GearEffect effect : w.effects.values()) if (effect.kind() == GearKind.LESSON && level <= effect.count("until")) more += effect.value("more");
        return 1 + more;
    }

    // ---- an ordinary blow that landed

    @Override public void basicHit(Player p, LivingEntity t, double damage) {
        double blow = plain(t, damage) / Math.max(.01, dps(p)), extra = blow * ranks(p);
        Worn w = of(p);
        if (w != null) {
            for (var entry : List.copyOf(w.effects.entrySet())) extra += answer(w, entry.getKey(), entry.getValue(), w.state(entry.getKey()), t, damage, blow);
            w.target = w.struck = t; w.fight = w.acted = now();
        }
        if (extra > 0) hit(proc(p, null), t, extra);
    }
    /** The blow before the target's armour, which takes its part from the extra once more. */
    private double plain(LivingEntity target, double damage) {
        var rules = plugin.getBalanceCombatListener();
        return rules == null ? damage : damage / Math.max(.1, 1 - rules.role(target).reduction);
    }
    /** What an effect adds to this blow, in seconds of the wearer's own fighting. */
    private double answer(Worn w, String origin, GearEffect e, State s, LivingEntity t, double damage, double blow) {
        Player p = w.player;
        double power = e.value("power");
        switch (e.kind()) {
            case TOLL -> {
                if (blow < REAL_BLOW - 1e-9 || ++s.count < e.count("every")) return 0;
                s.count = 0;
                Cast cast = named(p, origin);
                for (LivingEntity other : near(p, t, e.value("radius"))) { hit(cast, other, power); if (e.has("stagger")) controls.stun(p, other, e.ticks("stagger")); }
                show(cast, t.getLocation(), Targeting.flat(p), GearVfx.toll(e.value("radius"), e.has("stagger")));
            }
            case HUNT -> { if (hunted(t)) { sign(w, t, "red_concrete", "item.armor.equip_iron", 1.4f); return power * blow; } }
            case CROWD -> {
                int crowd = crowd(p, e);
                if (crowd > 1) sign(w, t, "yellow_concrete", "block.wooden_button.click_on", .8f + .1f * crowd);
                return crowd * power * blow;
            }
            case EMBERS -> { dot(named(p, origin), t, power, e.ticks("seconds")); sign(w, t, GearVfx.ember(3)); }
            case LEECH -> { if (plugin.getCombatBalance().heal(p, damage * e.value("share")) > 0) sign(w, t, GearVfx.fly(Look.block("sea_lantern"), between(t, p), .12, "block.amethyst_block.chime", .8f)); }
            case PIVOT -> {
                if (w.target == null || w.target.equals(t)) return 0;
                s.until = now() + e.ticks("seconds");
                show(named(p, origin), GearVfx.ripple("red_wool", 1.1, "entity.player.attack.nodamage", 1.6f));
            }
            case UNIFORM -> { if (s.flag && s.count == 0) { sign(w, t, "red_wool", "item.armor.equip_leather", 1.5f); return power * blow; } }
            case FORGOTTEN -> {
                if (!s.flag || !hub.stealth().hidden(p)) return 0;
                s.flag = false;
                on(named(p, origin), t, GearVfx.chips("white_stained_glass", "entity.player.attack.crit", .7f));
                return power * blow;
            }
            case MEDAL -> { if (w.health() > .5) { sign(w, t, "gold_block", "block.chain.place", 1.6f); return power * blow; } }
            case RUNNER -> {
                if (!s.flag) return 0;
                s.flag = false; s.since = 0;
                Cast cast = named(p, origin);
                dot(cast, t, e.value("fire"), 40);
                on(cast, t, GearVfx.ember(6));
                return power;
            }
            case STOKER -> { if (burning(w, t)) { sign(w, t, "magma_block", "block.fire.extinguish", 1.8f); return power * blow; } }
            case WELCOME -> {
                double most = MobManager.hasVirtualHP(t) ? MobManager.getVirtualMaxHP(t) : t.getMaxHealth();
                if (MobManager.getVirtualCurrentHP(t) + damage < most * .999) return 0;
                on(named(p, origin), t, GearVfx.chips("white_concrete", "entity.villager.yes", 1.5f));
                return power * blow;
            }
            case NIMBLE -> { if (now() < s.until) { sign(w, t, "orange_concrete", "entity.player.attack.strong", 1.4f); return power * blow; } }
            case NIGHTBLOOM -> {
                if (!night(p.getWorld())) return 0;
                plugin.getCombatBalance().heal(p, damage * e.value("share"));
                sign(w, t, "pearlescent_froglight", "block.amethyst_block.hit", 1.3f);
                return power * blow;
            }
            case STAR -> {
                if (now() < s.next) return 0;
                s.next = now() + e.ticks("rest");
                Cast cast = named(p, origin);
                fall(cast, t, 10, GearVfx.falling("pearlescent_froglight", "amethyst_block", .3, 5, 10, .8), target -> hit(cast, target, power));
            }
            case STORIES -> { int won = stories(p); if (won > 0) sign(w, t, "bookshelf", "item.book.page_turn", 1.4f); return won * power * blow; }
            default -> { }
        }
        return 0;
    }
    /** The best help in reach: the player's own, or that of somebody who fights beside them. */
    private double ranks(Player p) {
        double best = 0;
        for (Worn w : worn.values()) for (GearEffect e : w.effects.values()) {
            if (e.kind() != GearKind.RANKS || !w.player.getWorld().equals(p.getWorld())) continue;
            double range = e.value("range");
            if (w.player == p) best = Math.max(best, targeting.allies(p, p.getLocation(), range).stream().anyMatch(ally -> ally != p) ? e.value("power") : e.value("alone"));
            else if (targeting.friends(w.player, p) && w.player.getLocation().distanceSquared(p.getLocation()) <= range * range) best = Math.max(best, e.value("power"));
        }
        return best;
    }
    private int crowd(Player p, GearEffect e) { return Math.min(e.count("most"), targeting.around(p, p.getLocation(), e.value("range"), 4).size()); }
    private boolean hunted(LivingEntity target) {
        var mobs = plugin.getMobManager();
        MobKind kind = mobs == null ? null : mobs.getMobData(mobs.getCustomMobKey(target));
        return kind != null && kind.tier() != MobKind.Tier.NORMAL || controls.boss(target);
    }
    private boolean burning(Worn w, LivingEntity target) {
        if (target.getFireTicks() > 0) return true;
        for (var entry : w.effects.entrySet()) switch (entry.getValue().kind()) {
            case EMBERS, WILDFIRE, RUNNER, CINDER -> { if (suffers(w.player, target, entry.getKey())) return true; }
            default -> { }
        }
        return false;
    }
    private int stories(Player p) {
        var crown = plugin.getCrownModule();
        if (crown == null) return 0;
        var log = crown.progress().of(p);
        return (int) crown.data().bosses().keySet().stream().filter(boss -> log.number("boss." + boss + ".won") > 0).count();
    }
    /** Something comes down on the target and strikes when it arrives. */
    private void fall(Cast cast, LivingEntity t, int ticks, VfxRuntime.Effect effect, Consumer<LivingEntity> strike) {
        on(cast, t, effect);
        later(cast, ticks, () -> strike.accept(t));
    }

    // ---- a blow that arrives

    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Worn w = of(victim);
        if (w == null || w.effects.isEmpty()) return;
        MonsterCombat combat = plugin.getMonsterCombat();
        String wound = combat == null ? null : combat.wounding();
        DamageCause cause = event.getCause();
        boolean fire = "burn".equals(wound) || cause == DamageCause.FIRE || cause == DamageCause.FIRE_TICK || cause == DamageCause.LAVA || cause == DamageCause.HOT_FLOOR;
        boolean lingering = wound != null || SkillDamageGuard.isPeriodic(attacker) || cause == DamageCause.FIRE_TICK || cause == DamageCause.POISON || cause == DamageCause.WITHER;
        boolean direct = attacker != null && !lingering;
        boolean thrown = combat != null && combat.thrown() || event instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Projectile;
        if (direct && phased(w, event)) return;
        double through = 1;
        boolean guarded = false;
        for (var entry : w.effects.entrySet()) {
            GearEffect e = entry.getValue();
            State s = w.state(entry.getKey());
            double less = e.value("less");
            through *= switch (e.kind()) {
                case ROOTED -> lingering ? 1 - less : 1;
                case BOTTLE -> "poison".equals(wound) ? 1 - e.value("sooner") : 1;
                case CINDER -> { if (direct) singe(w, entry.getKey(), e, attacker); yield fire ? 1 - less : 1; }
                case TOUGH, STURDY -> attacker == null ? 1 : 1 - less;
                case STILL -> attacker != null && now() - w.moved >= e.ticks("wait") ? 1 - less : 1;
                case MEDAL -> attacker != null && w.health() <= .5 ? 1 - less : 1;
                case CROWD -> attacker == null ? 1 : 1 - less * crowd(victim, e);
                case UNIFORM -> attacker != null && s.flag && s.count == 1 ? 1 - less : 1;
                case COVER -> thrown && direct ? 1 - less : 1;
                case STONE -> attacker == null ? 1 : stone(w, entry.getKey(), e, s, attacker, direct);
                case KEY -> {
                    if (guarded || !direct || !hunted(attacker) || !s.met.add(attacker.getUniqueId())) yield 1;
                    guarded = true;
                    show(named(victim, entry.getKey()), GearVfx.plate(0x50D8B46A, "copper_block", "block.iron_door.close", 1.3f));
                    yield 1 - less;
                }
                case KING, WARD -> {
                    if (guarded || !direct || now() < s.next) yield 1;
                    guarded = true;
                    s.next = now() + e.ticks("rest");
                    guard(entry.getKey(), e, victim, attacker);
                    yield 1 - less;
                }
                default -> 1;
            };
        }
        if (through < 1) TalentMitigation.reduce(event, 1 - through);
        if (attacker != null) for (var entry : w.effects.entrySet()) if (entry.getValue().kind() == GearKind.DEFER) {
            State s = w.state(entry.getKey());
            s.sum += event.getFinalDamage() * entry.getValue().value("share");
            s.until = now() + entry.getValue().ticks("seconds");
            TalentMitigation.reduce(event, entry.getValue().value("share"));
        }
    }
    /** The blow goes through where nobody is. */
    private boolean phased(Worn w, EntityDamageEvent event) {
        for (var entry : w.effects.entrySet()) if (entry.getValue().kind() == GearKind.PHASE && random.getAsDouble() < entry.getValue().value("chance")) {
            event.setCancelled(true);
            w.fight = now();
            show(named(w.player, entry.getKey()), GearVfx.hollow());
            return true;
        }
        return false;
    }
    private void guard(String origin, GearEffect e, Player victim, LivingEntity attacker) {
        Cast cast = named(victim, origin);
        if (e.kind() == GearKind.WARD) { show(cast, GearVfx.plate(0x50B9C7D8, "iron_block", "block.chain.place", 1.2f)); return; }
        show(cast, victim.getLocation(), toward(victim, attacker), GearVfx.king());
        later(cast, 9, () -> hit(cast, attacker, e.value("power")));
    }
    private void singe(Worn w, String origin, GearEffect e, LivingEntity attacker) {
        if (attacker.getLocation().distanceSquared(w.player.getLocation()) > 12) return;
        Cast cast = named(w.player, origin);
        dot(cast, attacker, e.value("power"), e.ticks("seconds"));
        on(cast, attacker, GearVfx.ember(3));
    }
    private double stone(Worn w, String origin, GearEffect e, State s, LivingEntity attacker, boolean direct) {
        if (now() < s.until) {
            if (direct) { Cast cast = named(w.player, origin); later(cast, 1, () -> hit(cast, attacker, e.value("thorns"))); }
            return 1 - e.value("less");
        }
        if (!direct || now() < s.next) return 1;
        s.times.add(now());
        while (s.times.peek() <= now() - e.ticks("window")) s.times.poll();
        if (s.times.size() < e.count("hits")) return 1;
        s.times.clear();
        s.until = now() + e.ticks("seconds"); s.next = now() + e.ticks("rest");
        Cast cast = named(w.player, origin);
        s.end();
        s.anchor = follow(cast, w.player, 0);
        show(cast, GearVfx.stone(s.anchor, e.ticks("seconds")));
        return 1;
    }

    /** The blow has arrived and the health is what it is now. */
    @Override public void hurt(Player p, LivingEntity attacker, double damage) {
        Worn w = of(p);
        if (w == null) return;
        w.fight = now();
        double lost = damage / Math.max(.01, p.getMaxHealth());
        for (var entry : List.copyOf(w.effects.entrySet())) {
            GearEffect e = entry.getValue();
            State s = w.state(entry.getKey());
            switch (e.kind()) {
                case LAMP -> {
                    if (now() < s.next || w.health() >= e.value("below")) continue;
                    Cast cast = named(p, entry.getKey());
                    if (shield(cast, p, e.value("shield"), e.ticks("seconds")) <= 0) continue;
                    s.next = now() + e.ticks("rest");
                    s.anchor = follow(cast, p, 0);
                    show(cast, GearVfx.lamp(s.anchor, e.ticks("seconds")));
                }
                case RINGS -> rings(p, entry.getKey(), e, s, lost);
                case MOLTEN -> {
                    s.sum += lost;
                    if (s.sum < e.value("step") || now() < s.next) continue;
                    Cast cast = named(p, entry.getKey());
                    s.flag = shield(cast, p, e.value("shield"), e.ticks("seconds")) > 0;
                    if (!s.flag) continue;
                    s.sum = 0; s.next = now() + e.ticks("rest"); s.until = now() + Math.round(e.ticks("seconds") * lasting(p));
                    show(cast, GearVfx.plate(0x70F2B134, "gold_block", "item.bucket.fill_lava", 1.2f));
                }
                case SPROUT -> {
                    if (now() < s.next || w.health() >= e.value("below")) continue;
                    s.until = now() + e.ticks("seconds"); s.next = s.until + e.ticks("rest");
                    Cast cast = named(p, entry.getKey());
                    s.anchor = follow(cast, p, 0);
                    show(cast, GearVfx.sprout(s.anchor, e.ticks("seconds")));
                }
                default -> { }
            }
        }
    }
    private void rings(Player p, String origin, GearEffect e, State s, double lost) {
        s.sum += lost;
        int years = Math.min(RINGS, (int) (s.sum / e.value("step") + 1e-9));
        Cast cast = named(p, origin);
        if (years > 0 && (s.anchor == null || s.anchor.ended())) { s.anchor = follow(cast, p, 0); show(cast, GearVfx.years(s.anchor, RINGS)); }
        if (s.anchor != null) s.anchor.value = years;
        if (years < RINGS) return;
        plugin.getCombatBalance().heal(p, s.sum * e.value("back") * p.getMaxHealth());
        show(cast, GearVfx.closed());
        s.sum = 0; s.end();
    }

    // ---- skills, and foes that fall

    @Override public void casted(Player p, Talent talent) {
        Worn w = of(p);
        if (w == null) return;
        w.acted = now();
        for (var entry : List.copyOf(w.effects.entrySet())) {
            GearEffect e = entry.getValue();
            State s = w.state(entry.getKey());
            switch (e.kind()) {
                case VOW -> {
                    if (now() < s.next) continue;
                    s.next = now() + e.ticks("rest");
                    Player weakest = targeting.allies(p, p.getLocation(), e.value("range")).stream().filter(ally -> ally != p)
                            .min(Comparator.comparingDouble(ally -> ally.getHealth() / ally.getMaxHealth())).orElse(p);
                    Cast cast = named(p, entry.getKey());
                    if (shield(cast, weakest, e.value("shield"), e.ticks("seconds")) > 0) show(cast, weakest.getLocation(), Targeting.flat(weakest), GearVfx.vow(e.ticks("seconds")));
                }
                case METEOR -> {
                    LivingEntity foe = w.struck;
                    if (++s.count < e.count("every") || foe == null || foe.isDead() || !foe.getWorld().equals(p.getWorld()) || foe.getLocation().distanceSquared(p.getLocation()) > 900) continue;
                    s.count = 0;
                    Cast cast = named(p, entry.getKey());
                    fall(cast, foe, 14, GearVfx.falling("crying_obsidian", "purple_stained_glass", .7, 8, 14, e.value("radius")), t -> hitAll(cast, near(p, t, e.value("radius")), e.value("power")));
                }
                case CROWN -> {
                    if (!talent.ultimate()) continue;
                    // The cooldown only starts once the skill is done.
                    Cast cast = named(p, entry.getKey());
                    later(cast, 1, () -> hasten(p, talent.id(), talent.cooldown() * e.value("less")));
                    show(cast, GearVfx.rise(Look.block("gold_block"), 5, 20, .14, "block.amethyst_block.resonate", .7f));
                }
                default -> { }
            }
        }
    }
    @Override public void killed(Player p, LivingEntity victim) {
        Worn w = of(p);
        if (w == null) return;
        for (var entry : List.copyOf(w.effects.entrySet())) {
            GearEffect e = entry.getValue();
            State s = w.state(entry.getKey());
            Cast cast = named(p, entry.getKey());
            switch (e.kind()) {
                case WILDFIRE -> {
                    if (!burning(w, victim)) continue;
                    int left = e.count("targets");
                    for (LivingEntity other : near(p, victim, e.value("range"))) if (other != victim && left-- > 0) {
                        dot(cast, other, e.value("power"), e.ticks("seconds"));
                        on(cast, victim, GearVfx.fly(Look.block("shroomlight"), between(victim, other), .3, "item.firecharge.use", 1.4f));
                    }
                }
                case FORGOTTEN -> {
                    if (now() < s.next) continue;
                    s.next = now() + e.ticks("rest");
                    hub.stealth().hide(p, e.ticks("seconds"), () -> s.flag = false);
                    s.flag = true;
                    show(cast, GearVfx.forgotten());
                }
                case PURSE -> {
                    if (plugin.getMobManager() == null || plugin.getMobManager().getCustomMobKey(victim) == null || random.getAsDouble() >= e.value("chance")) continue;
                    victim.getWorld().dropItemNaturally(victim.getLocation(), new ItemStack(Material.EMERALD));
                    on(cast, victim, GearVfx.fly(Look.item("emerald"), new V(0, 1.2, 0), .4, "entity.experience_orb.pickup", .8f));
                }
                case WHISTLE -> { s.until = now() + e.ticks("seconds"); show(cast, GearVfx.whistle()); }
                case SOULS -> {
                    plugin.getCombatBalance().heal(p, e.value("heal") * p.getMaxHealth());
                    on(cast, victim, GearVfx.fly(Look.block("soul_fire"), between(victim, p), .35, "particle.soul_escape", 1.4f));
                }
                default -> { }
            }
        }
    }
    /** How much more this player gets out of a potion. Healing is handled where it arrives, see {@link #onHeal}. */
    public double draught(Player player) { Worn w = of(player); return w == null ? 1 : 1 + w.sum(GearKind.BOTTLE, "more"); }
    @Override public double helping(Player source) { Worn w = of(source); return w == null ? 1 : 1 + w.sum(GearKind.BLESSING, "more"); }
    @Override public double shielding(Player target) { Worn w = of(target); return w == null ? 1 : 1 + w.sum(GearKind.SHIELDWORK, "more"); }
    @Override public double lasting(Player target) { Worn w = of(target); return w == null ? 1 : 1 + w.sum(GearKind.SHIELDWORK, "longer"); }
    @Override public double haste(Player player) { Worn w = of(player); return w == null ? 1 : w.haste; }

    // ---- time

    @Override protected void onTick(long now) {
        for (Worn w : List.copyOf(worn.values())) {
            if (!w.player.isOnline() || w.player.isDead()) continue;
            w.look(now);
            boolean usable = hub.usable(w.player);
            for (var entry : w.effects.entrySet()) tick(w, entry.getKey(), entry.getValue(), w.state(entry.getKey()), now, usable);
            body(w, now);
        }
    }
    private void tick(Worn w, String origin, GearEffect e, State s, long now, boolean usable) {
        Player p = w.player;
        switch (e.kind()) {
            case RINGS -> { if (!w.fighting(now) && s.sum > 0) { s.sum = 0; s.end(); } }
            case KEY -> { if (!w.fighting(now)) s.met.clear(); }
            case MOLTEN -> {
                if (!s.flag || hub.shieldLeft(p, p, origin) > 0) return;
                s.flag = false;
                if (now >= s.until || !usable) return;
                Cast cast = named(p, origin);
                for (LivingEntity other : targeting.around(p, p.getLocation(), e.value("radius"), 3)) hit(cast, other, e.value("power"));
                show(cast, GearVfx.molten(e.value("radius")));
            }
            case UNIFORM -> uniform(w, origin, e, s, now, usable);
            case MIST -> {
                if (s.flag) { if (w.moved == now) hub.stealth().reveal(p); return; }
                if (!usable || w.fighting(now) || now - w.moved < e.ticks("wait") || hub.stealth().hidden(p)) return;
                hub.stealth().hide(p, 12000, () -> s.flag = false);
                s.flag = true;
                show(named(p, origin), GearVfx.veil());
            }
            case RUNNER -> {
                if (!p.isSprinting() || now - w.moved > 5) { s.since = 0; if (s.flag && now > s.until) s.flag = false; return; }
                if (s.since == 0) s.since = now;
                if (now - s.since < e.ticks("seconds")) return;
                s.until = now + 60;
                if (s.flag || !usable) return;
                s.flag = true;
                show(named(p, origin), GearVfx.ripple("magma_block", 1, "entity.blaze.shoot", 1.7f));
            }
            case SPROUT -> { if (now <= s.until && s.until - now < e.ticks("seconds") && (s.until - now) % 20 == 0) plugin.getCombatBalance().heal(p, e.value("heal") * p.getMaxHealth() / Math.max(1, e.count("seconds"))); }
            case TRUCE -> {
                if (!usable || now % 20 != 0 || now - w.acted < e.ticks("wait") || p.getHealth() >= p.getMaxHealth()) return;
                if (plugin.getCombatBalance().heal(p, e.value("heal") * p.getMaxHealth()) > 0 && now % 60 == 0) show(named(p, origin), GearVfx.rise(Look.block("white_wool"), 3, 18, .1, "block.wool.place", 1.6f));
            }
            case DEFER -> { if (s.sum > 0 && now % 20 == 0) pay(p, s, now >= s.until - 20 ? s.sum : s.sum * 20 / (s.until - now)); }
            case NIMBLE -> nimble(p, origin, e, s, now);
            case NIGHT_EYES -> {
                if (now % 40 != 0) return;
                boolean dark = night(p.getWorld()) || p.getLocation().getBlock().getLightFromSky() < 4;
                if (dark) p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, EYES, 0, true, false, false));
                else if (s.flag) p.removePotionEffect(PotionEffectType.NIGHT_VISION);
                s.flag = dark;
            }
            case PLUME -> {
                if (now % 5 != 0) return;
                // The server counts no height for those who fall slowly, so whoever glides goes on gliding until the ground.
                s.flag = p.isSneaking() && !p.isOnGround() && !p.isInWater() && (s.flag || p.getFallDistance() >= 1.5);
                if (!s.flag) return;
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 12, 0, true, false, false));
                if (now % 10 == 0) show(named(p, origin), GearVfx.rise(Look.block("yellow_wool"), 2, 10, .12, "entity.parrot.fly", 1.5f));
            }
            default -> { }
        }
    }
    private void uniform(Worn w, String origin, GearEffect e, State s, long now, boolean usable) {
        if (!usable || !w.fighting(now)) { s.flag = false; s.count = 2; s.next = now; s.end(); return; }
        if (now < s.next) return;
        // Whoever puts it on in the middle of a fight begins with the red one as well.
        s.count = s.flag ? (s.count + 1) % 3 : 0;
        s.flag = true;
        s.next = now + e.ticks("seconds");
        s.end();
        Cast cast = named(w.player, origin);
        s.anchor = follow(cast, w.player, 0);
        show(cast, GearVfx.coat(s.anchor, s.count, e.ticks("seconds")));
    }
    /** Remembers who stood in a warning during its last half second, and looks who is out of it when it strikes. */
    private void nimble(Player p, String origin, GearEffect e, State s, long now) {
        MonsterCombat combat = plugin.getMonsterCombat();
        if (combat == null) return;
        for (MonsterCombat.Warned warning : List.copyOf(combat.warnings())) {
            long left = warning.at() - combat.now();
            if (left > 0) { if (left <= NIMBLE && warning.covers(p)) s.met.add(warning); continue; }
            if (!s.met.remove(warning) || warning.covers(p)) continue;
            s.until = now + e.ticks("seconds");
            show(named(p, origin), GearVfx.ripple("orange_concrete", 1.2, "entity.player.attack.sweep", 1.7f));
        }
        if (combat.warnings().isEmpty()) s.met.clear();
    }
    /** Pays part of what a blow still costs. It hurts, but it never kills. */
    private static void pay(Player p, State s, double amount) {
        if (amount <= 0) return;
        s.sum = Math.max(0, s.sum - amount);
        if (!p.isDead() && p.getHealth() > 1) p.setHealth(Math.max(1, p.getHealth() - amount));
    }
    /** Pace, footing and the speed of swings. Touched only when something changed. */
    private void body(Worn w, long now) {
        double speed = 0, push = 0, haste = 1;
        for (var entry : w.effects.entrySet()) {
            GearEffect e = entry.getValue();
            State s = w.state(entry.getKey());
            switch (e.kind()) {
                case STROLL -> { if (!w.fighting(now)) speed += e.value("speed"); }
                case PIVOT, WHISTLE -> { if (now < s.until) speed += e.value("speed"); }
                case UNIFORM -> { if (s.flag && s.count == 2) speed += e.value("speed"); }
                case STURDY, STILL -> push += e.value("push");
                case FRENZY -> { if (w.health() < e.value("below") || night(w.player.getWorld())) haste += e.value("speed"); }
                default -> { }
            }
        }
        if (speed != w.speed) modify(w.player, Attribute.MOVEMENT_SPEED, SPEED, w.speed = speed, AttributeModifier.Operation.ADD_SCALAR);
        if (push != w.push) modify(w.player, Attribute.KNOCKBACK_RESISTANCE, STEADY, Math.min(1, w.push = push), AttributeModifier.Operation.ADD_NUMBER);
        if (haste == w.haste) return;
        w.haste = haste;
        if (plugin.getBalanceItemRefresh() != null) plugin.getBalanceItemRefresh().updateSpeed(w.player);
        if (haste > 1) show(proc(w.player, null), GearVfx.ripple("pearlescent_froglight", .9, "entity.wolf.growl", 1.5f));
    }
    private static void modify(Player player, Attribute what, NamespacedKey key, double value, AttributeModifier.Operation operation) {
        var attribute = player.getAttribute(what);
        if (attribute == null) return;
        attribute.removeModifier(key);
        if (value > 0) attribute.addTransientModifier(new AttributeModifier(key, value, operation));
    }

    // ---- events

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSkill(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player source) || !SkillDamageGuard.isSkillDamage(source)) return;
        DamagePool pool = SkillDamageGuard.pool(source);
        Worn w = pool == DamagePool.TALENT || pool == DamagePool.ULTIMATE ? of(source) : null;
        if (w == null || !(event.getEntity() instanceof LivingEntity target)) return;
        // Whoever fights with skills alone fights as well.
        w.struck = target; w.fight = now();
        double more = w.sum(GearKind.SPELL, "more");
        if (more <= 0) return;
        event.setDamage(event.getDamage() * (1 + more));
        sign(w, target, "amethyst_block", "block.amethyst_block.hit", 1.6f);
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        Worn w = event.getCause() == DamageCause.FALL ? of(event.getEntity()) : null;
        if (w == null) return;
        for (var entry : w.effects.entrySet()) {
            GearEffect e = entry.getValue();
            if (e.kind() == GearKind.PLUME) { event.setCancelled(true); return; }
            if (e.kind() != GearKind.BOUNCE) continue;
            event.setDamage(event.getDamage() * (1 - e.value("less")));
            Cast cast = named(w.player, entry.getKey());
            show(cast, GearVfx.ripple("slime_block", e.value("radius"), "entity.slime.squish", .9f));
            if (hub.usable(w.player)) for (LivingEntity other : targeting.around(w.player, w.player.getLocation(), e.value("radius"), 2)) shove(cast, other, w.player.getLocation(), .8, .35);
        }
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        Worn w = of(event.getEntity());
        if (w == null) return;
        double more = w.sum(GearKind.BLESSING, "more") + (plugin.getCombatBalance().isPotionHeal(event) ? w.sum(GearKind.BOTTLE, "more") : 0);
        if (more > 0) event.setAmount(event.getAmount() * (1 + more));
    }
    /** What is bound to pass is told to pass sooner: the effect is refused and a shorter one takes its place. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        PotionEffect effect = event.getNewEffect();
        Worn w = easing || effect == null || !effect.getType().equals(PotionEffectType.POISON) && !effect.getType().equals(PotionEffectType.SLOWNESS) ? null : of(event.getEntity());
        double left = w == null ? 1 : w.left(GearKind.BOTTLE, "sooner");
        if (left >= 1 || effect.getDuration() < 0) return;
        event.setCancelled(true);
        ease(() -> w.player.addPotionEffect(effect.withDuration(Math.max(1, (int) (effect.getDuration() * left)))));
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onControl(TalentControlEvent event) {
        Worn w = easing || event.getKind() != TalentControlEvent.Kind.SLOW ? null : of(event.getTarget());
        double left = w == null ? 1 : w.left(GearKind.BOTTLE, "sooner");
        if (left >= 1) return;
        event.setCancelled(true);
        ease(() -> controls.slow(event.getSource(), w.player, event.getStrength(), Math.max(1, (int) (event.getTicks() * left))));
    }
    private void ease(Runnable action) {
        easing = true;
        try { action.run(); } finally { easing = false; }
    }
    /** Enemies look past the wearer until they are near. Whoever was struck still knows. */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        boolean noticed = event.getReason() == EntityTargetEvent.TargetReason.CLOSEST_PLAYER || event.getReason() == EntityTargetEvent.TargetReason.CLOSEST_ENTITY;
        if (noticed && event.getEntity() instanceof LivingEntity monster && event.getTarget() instanceof Player prey && overlooked(monster, prey)) event.setCancelled(true);
    }
    @Override public boolean overlooked(LivingEntity monster, Player prey) {
        Worn w = of(prey);
        if (w == null || !monster.getWorld().equals(prey.getWorld())) return false;
        double away = monster.getLocation().distance(prey.getLocation());
        return w.effects.values().stream().anyMatch(e -> e.kind() == GearKind.UNSEEN && away > e.value("range"));
    }
    @EventHandler(ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Worn w = of(event.getEntity());
        double toll = w == null ? 0 : w.sum(GearKind.PURSE, "toll");
        if (toll <= 0) return;
        List<ItemStack> carried = event.getKeepInventory() ? Arrays.asList(w.player.getInventory().getStorageContents()) : event.getDrops();
        List<ItemStack> money = carried.stream().filter(item -> item != null && item.getType() == Material.EMERALD && !item.hasItemMeta()).toList();
        int total = (int) Math.ceil(money.stream().mapToInt(ItemStack::getAmount).sum() * toll), due = total;
        for (ItemStack stack : money) {
            int part = Math.min(due, stack.getAmount());
            stack.setAmount(stack.getAmount() - part);
            due -= part;
        }
        if (total > 0) w.player.sendMessage(net.kyori.adventure.text.Component.text("有人收走了 " + total + " 顆綠寶石當稅。收據在你身上。", net.kyori.adventure.text.format.NamedTextColor.GRAY));
    }

    // ---- helpers and leaving

    private void sign(Worn w, LivingEntity target, String block, String sound, float pitch) { sign(w, target, GearVfx.chips(block, sound, pitch)); }
    /** At most one such sign at a time; a fight is loud enough. */
    private void sign(Worn w, LivingEntity target, VfxRuntime.Effect effect) {
        if (now() < w.sign) return;
        w.sign = now() + SIGN;
        on(proc(w.player, null), target, effect);
    }
    private void on(Cast cast, LivingEntity target, VfxRuntime.Effect effect) { show(cast, Targeting.chest(target), Targeting.flat(cast.source), effect); }
    private static V between(LivingEntity from, LivingEntity to) { return v(Targeting.chest(to)).sub(v(Targeting.chest(from))); }
    private static Vector toward(Player from, LivingEntity to) {
        Vector way = to.getLocation().toVector().subtract(from.getLocation().toVector()).setY(0);
        return way.lengthSquared() < 1e-4 ? Targeting.flat(from) : way.normalize();
    }
    /** The target itself first, then others it stands with. */
    private List<LivingEntity> near(Player source, LivingEntity target, double radius) { return targeting.around(source, target.getLocation(), radius, Math.max(3, radius)); }

    /** Teleport, another game mode: what is under way stops, what is worn stays. */
    @Override protected void onCancel(Player player) {
        Worn w = of(player);
        if (w == null) return;
        w.target = w.struck = null;
        for (var entry : w.effects.entrySet()) {
            State state = w.state(entry.getKey());
            state.end(); state.times.clear();
            if (entry.getValue().kind() != GearKind.DEFER) state.until = 0;
            if (entry.getValue().kind() == GearKind.MOLTEN) state.flag = false;
        }
    }
    @Override protected void onForget(LivingEntity gone) {
        if (gone instanceof Player player) { Worn w = worn.remove(player.getUniqueId()); if (w != null) leave(w); }
        else for (Worn w : worn.values()) { if (gone.equals(w.target)) w.target = null; if (gone.equals(w.struck)) w.struck = null; }
    }
    private void leave(Worn w) {
        w.states().forEach(State::end);
        modify(w.player, Attribute.MOVEMENT_SPEED, SPEED, 0, AttributeModifier.Operation.ADD_SCALAR);
        modify(w.player, Attribute.KNOCKBACK_RESISTANCE, STEADY, 0, AttributeModifier.Operation.ADD_NUMBER);
        for (var entry : w.effects.entrySet()) if (entry.getValue().kind() == GearKind.NIGHT_EYES) takeOff(w, entry.getKey(), entry.getValue());
    }
    @Override protected void onClear() { worn.values().forEach(this::leave); worn.clear(); }
}
