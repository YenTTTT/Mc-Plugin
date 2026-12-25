package com.customrpg.talents.runtime;

import com.customrpg.CustomRPG;
import com.customrpg.talents.runtime.TalentControlEvent.Kind;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * The only place where talents impair anybody. Every branch shares it, so effects of different players never
 * overwrite each other: the strongest of a kind counts, and repeated hard control wears off.
 */
public final class Controls {
    private static final NamespacedKey SPEED = new NamespacedKey("customrpg", "talent_control_speed"), STUNNED = new NamespacedKey("customrpg", "talent_stunned");
    /** Hard control inside this window lasts half as long each time. */
    private static final int RESIST_WINDOW = 200, LIMIT = 2048;
    private record Effect(Kind kind, double strength, long until, UUID by) {}
    private static final class State {
        final LivingEntity target; final List<Effect> effects = new ArrayList<>(); final Deque<Long> hard = new ArrayDeque<>(); double applied; boolean frozen;
        State(LivingEntity target) { this.target = target; }
    }
    private final CustomRPG plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private long now;
    Controls(CustomRPG plugin) { this.plugin = plugin; }

    public boolean slow(Player source, LivingEntity target, double percent, int ticks) { return apply(source, target, Kind.SLOW, Math.clamp(percent, 0, .8), ticks); }
    /** Holds a target in place. Bosses are slowed by 30% instead. */
    public boolean root(Player source, LivingEntity target, int ticks) { return hard(source, target, Kind.ROOT, ticks); }
    /** A root that also stops attacks. Bosses are slowed by 30% instead. */
    public boolean stun(Player source, LivingEntity target, int ticks) { return hard(source, target, Kind.STUN, ticks); }
    /** Time stops for the target: a stun that never wears off with repetition, for skills that can afford it once in minutes. Bosses are slowed by 30%. */
    public boolean freeze(Player source, LivingEntity target, int ticks) {
        if (boss(target)) return slow(source, target, .3, ticks);
        if (!apply(source, target, Kind.STUN, 1, ticks)) return false;
        states.get(target.getUniqueId()).hard.add(now);
        return true;
    }
    /** Lets go of somebody this player froze, before the time is over. What others do to the target stays, and so does what it got used to. */
    public void thaw(Player source, LivingEntity target) {
        State state = states.get(target.getUniqueId());
        if (state != null && state.effects.removeIf(e -> e.kind == Kind.STUN && source.getUniqueId().equals(e.by))) move(state);
    }
    /** The target deals less damage, 30% at most. */
    public boolean weaken(Player source, LivingEntity target, double percent, int ticks) { return apply(source, target, Kind.WEAKEN, Math.clamp(percent, 0, .3), ticks); }
    /** The target takes more talent damage, 20% at most. */
    public boolean expose(Player source, LivingEntity target, double percent, int ticks) { return apply(source, target, Kind.EXPOSE, Math.clamp(percent, 0, .2), ticks); }
    /** The target is healed for less, 50% at most. */
    public boolean antiheal(Player source, LivingEntity target, double percent, int ticks) { return apply(source, target, Kind.ANTIHEAL, Math.clamp(percent, 0, .5), ticks); }

    private boolean hard(Player source, LivingEntity target, Kind kind, int ticks) {
        if (boss(target)) return slow(source, target, .3, ticks);
        State state = states.get(target.getUniqueId());
        int recent = 0;
        if (state != null) { while (!state.hard.isEmpty() && state.hard.peek() <= now - RESIST_WINDOW) state.hard.poll(); recent = state.hard.size(); }
        int lasting = ticks >> Math.min(recent, 6);
        if (lasting < 4) return false;
        if (!apply(source, target, kind, 1, lasting)) return false;
        states.get(target.getUniqueId()).hard.add(now);
        return true;
    }
    private boolean apply(Player source, LivingEntity target, Kind kind, double strength, int ticks) {
        if (ticks <= 0 || strength <= 0 || target.isDead() || !target.isValid()) return false;
        if (states.size() >= LIMIT && !states.containsKey(target.getUniqueId())) return false;
        var event = new TalentControlEvent(source, target, kind, strength, ticks);
        plugin.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;
        State state = states.computeIfAbsent(target.getUniqueId(), id -> new State(target));
        // A weaker or shorter repeat of the same effect adds nothing.
        state.effects.removeIf(e -> e.kind == kind && e.strength <= strength && e.until <= now + ticks);
        if (state.effects.stream().noneMatch(e -> e.kind == kind && e.strength >= strength && e.until >= now + ticks))
            state.effects.add(new Effect(kind, strength, now + ticks, source == null ? null : source.getUniqueId()));
        move(state);
        return true;
    }
    public boolean boss(LivingEntity target) {
        if (target instanceof Wither || target instanceof EnderDragon || target instanceof Warden) return true;
        var mobs = plugin.getMobManager();
        var kind = mobs == null ? null : mobs.getMobData(mobs.getCustomMobKey(target));
        return kind != null && kind.tier() == com.customrpg.mobs.MobKind.Tier.BOSS;
    }
    private double strongest(LivingEntity target, Kind kind) {
        State state = target == null ? null : states.get(target.getUniqueId());
        if (state == null) return 0;
        double best = 0;
        for (Effect effect : state.effects) if (effect.kind == kind && effect.until > now) best = Math.max(best, effect.strength);
        return best;
    }
    public double slowed(LivingEntity target) { return strongest(target, Kind.SLOW); }
    public boolean held(LivingEntity target) { return strongest(target, Kind.ROOT) > 0 || stunned(target); }
    public boolean stunned(LivingEntity target) { return strongest(target, Kind.STUN) > 0; }
    /** Multiplier for the damage this attacker deals. */
    public double outgoing(LivingEntity attacker) { return stunned(attacker) ? 0 : 1 - strongest(attacker, Kind.WEAKEN); }
    /** Multiplier for the talent damage this target takes. */
    public double incoming(LivingEntity target) { return 1 + strongest(target, Kind.EXPOSE); }
    public double healing(LivingEntity target) { return 1 - strongest(target, Kind.ANTIHEAL); }
    /** Removes every impairment; returns whether there was one. */
    public boolean cleanse(LivingEntity target) {
        State state = states.remove(target.getUniqueId());
        if (state == null) return false;
        boolean any = !state.effects.isEmpty();
        state.effects.clear(); move(state);
        return any;
    }
    /** Throws a target. Bosses barely move; a later hit in the same tick does not cancel the throw. */
    public void push(LivingEntity target, Vector velocity) {
        if (target.isDead() || !Double.isFinite(velocity.lengthSquared())) return;
        Vector v = velocity.clone();
        if (v.length() > 2.5) v.normalize().multiply(2.5);
        target.setVelocity(v.multiply(boss(target) ? .2 : target instanceof Player player ? 1 - steady(player) : 1));
    }
    /** Throws a target so that it comes to rest about so many blocks away, if nothing is in its way. Bosses barely move. */
    public void hurl(LivingEntity target, Vector way, double blocks, double lift) {
        Vector flat = way.clone().setY(0);
        if (flat.lengthSquared() < 1e-6 || blocks <= 0) { push(target, new Vector(0, lift, 0)); return; }
        double weight = !target.hasGravity() || target instanceof Flying ? 0 : .08;
        push(target, flat.normalize().multiply(blocks / glide(lift, ((Entity) target).isOnGround(), weight, target.hasPotionEffect(PotionEffectType.SLOW_FALLING) ? Math.min(.01, weight) : weight)).setY(lift));
    }
    /** How far a body gets in all for each block per tick it is thrown with. Whoever stood on the ground loses nearly half of the speed with the first step, the air takes 9% a tick, and the ground stops the slide. Slow falling makes a body lighter on its way down only. */
    static double glide(double lift, boolean stood, double weight, double falling) {
        double way = 0, speed = 1, high = 0, rise = lift; boolean ground = stood;
        for (int tick = 0; tick < 80 && speed > .003; tick++) {
            way += speed; high += rise;
            speed *= ground ? .546 : .91;
            rise = (rise - (rise > 0 ? weight : falling)) * .98;
            ground = high <= 0;
            if (ground) { high = 0; rise = Math.max(0, rise); }
        }
        return way;
    }
    /** The share of a throw that a player does not feel. */
    private static double steady(Player player) {
        AttributeInstance resistance = player.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        return resistance == null ? 0 : Math.clamp(resistance.getValue(), 0, 1);
    }
    private void move(State state) {
        double percent = 0;
        for (Effect effect : state.effects) if (effect.until > now) percent = Math.max(percent,
                effect.kind == Kind.ROOT || effect.kind == Kind.STUN ? 1 : effect.kind == Kind.SLOW ? effect.strength : 0);
        freeze(state, state.effects.stream().anyMatch(e -> e.kind == Kind.STUN && e.until > now));
        if (percent == state.applied) return;
        state.applied = percent;
        for (Attribute attribute : List.of(Attribute.MOVEMENT_SPEED, Attribute.FLYING_SPEED)) {
            AttributeInstance speed = state.target.getAttribute(attribute);
            if (speed == null) continue;
            speed.removeModifier(SPEED);
            if (percent > 0) speed.addTransientModifier(new AttributeModifier(SPEED, -percent, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }
    /** A stunned mob does not think. The tag lets a mob recover if the server stopped in the middle of it. */
    private void freeze(State state, boolean stunned) {
        if (stunned == state.frozen || !(state.target instanceof Mob mob)) return;
        if (stunned && !mob.isAware()) return;
        state.frozen = stunned;
        mob.setAware(!stunned);
        if (stunned) mob.getPersistentDataContainer().set(STUNNED, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        else mob.getPersistentDataContainer().remove(STUNNED);
    }
    static void repair(Entity entity) {
        if (!(entity instanceof Mob mob) || !mob.getPersistentDataContainer().has(STUNNED)) return;
        mob.setAware(true); mob.getPersistentDataContainer().remove(STUNNED);
    }
    void tick(long tick) {
        now = tick;
        for (var iterator = states.values().iterator(); iterator.hasNext(); ) {
            State state = iterator.next();
            boolean gone = state.target.isDead() || !state.target.isValid();
            state.effects.removeIf(e -> gone || e.until <= now);
            move(state);
            if (gone || state.effects.isEmpty() && (state.hard.isEmpty() || state.hard.peekLast() <= now - RESIST_WINDOW)) iterator.remove();
        }
    }
    void forget(LivingEntity target) { State state = states.remove(target.getUniqueId()); if (state != null) { state.effects.clear(); move(state); } }
    void clear() { for (State state : states.values()) { state.effects.clear(); move(state); } states.clear(); }
}
