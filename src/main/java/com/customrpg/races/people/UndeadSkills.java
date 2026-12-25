package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.util.Vector;

import java.util.*;

/** Owes everybody something. */
final class UndeadSkills extends RaceRuntime {
    private static final int PULSES = 6;
    /** How fast the skull flies away and back, how far down it may drop, and how long nothing can hurt whoever climbs out of the grave. */
    private static final double THROWN = 1.2, RETURNS = 1.3; private static final int DROP = 16, RISING = 10;

    /** What is still owed, by the second in which it falls due. */
    private static final class Debt {
        final Cast cast; final Anchor wisps; final double[] due; long next;
        Debt(Cast cast, Anchor wisps, int seconds, long next) { this.cast = cast; this.wisps = wisps; due = new double[seconds]; this.next = next; }
        double total() { return Arrays.stream(due).sum(); }
    }
    /** The part of a blow that is put off. It counts once nothing else has stopped the blow. */
    private record Put(EntityDamageEvent event, double owed) {}
    private static final class Skull {
        final Cast cast; final Anchor anchor; Location at; LivingEntity main; final Set<UUID> bitten = new HashSet<>();
        Skull(Cast cast, Location at) { this.cast = cast; this.at = at; anchor = new Anchor(v(at)).turn(v(at.getDirection())); }
        void move(Location to) { at = to; anchor.move(v(to)); }
    }
    private static final class Grave {
        final Boon boon; final Location place; boolean used;
        Grave(Boon boon, Location place) { this.boon = boon; this.place = place; }
    }
    private final Map<UUID, Debt> debts = new HashMap<>();
    private final Map<UUID, Put> put = new HashMap<>();
    private final Map<UUID, Grave> graves = new HashMap<>();
    private final Map<UUID, Long> rising = new HashMap<>();

    UndeadSkills(TalentRuntimes hub) {
        super(hub, "undead");
        trait().value("share", 0, .5).value("seconds", 1, 10);
        active("undead_drain", this::drain).value("range", 4, 24).value("seconds", 1, 4).value("heal", 0, .25);
        active("undead_head", this::head).value("range", 6, 24).value("wait", 1, 3);
        active("undead_grave", this::grave).value("seconds", 5, 60).value("health", .05, .5).value("refund", 0, 1);
    }
    @Override protected Timeline scene(String skill) { return UndeadVfx.scene(skill); }

    private boolean drain(Cast cast) {
        if (peaceful(cast)) return false;
        Player caster = cast.source; double range = cast.value("range"); LivingEntity target = targeting.aim(caster, range);
        if (target == null) return noTarget(caster);
        int ticks = cast.ticks("seconds"), step = Math.max(1, ticks / PULSES);
        Anchor self = follow(cast, caster, 0), victim = follow(cast, target, 0);
        Vector plain = new Vector(0, 0, 1);
        show(cast, target.getLocation(), plain, new UndeadVfx.Hands(victim, target.getWidth(), target.getHeight(), ticks));
        show(cast, caster.getLocation(), plain, new UndeadVfx.Souls(self, victim, target.getHeight(), step, PULSES));
        controls.slow(caster, target, .4, UndeadVfx.Hands.GRIP + ticks);
        every(cast, UndeadVfx.Hands.GRIP, step, PULSES, i -> {
            if (target.isDead() || !target.isValid() || caster.getLocation().distance(target.getLocation()) > range * 1.5) { cast.stop(); return; }
            hit(cast, target, cast.power() / PULSES);
            heal(cast, caster, cast.value("heal") / PULSES);
        });
        later(cast, UndeadVfx.Hands.GRIP + step * PULSES + 20, cast::stop);
        return true;
    }

    // ---- the trait: a part of every blow is paid later

    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        if (rising.getOrDefault(victim.getUniqueId(), 0L) > now() && event.getCause() != DamageCause.VOID) { avert(event); return; }
        Talent trait = trait(victim);
        if (trait == null || attacker == null || event.isCancelled() || lingering(event, attacker)) return;
        double lost = event.getFinalDamage(), owed = lost * trait.value("share", 1);
        if (owed <= 0) return;
        TalentMitigation.reduce(event, owed / event.getDamage());
        put.put(victim.getUniqueId(), new Put(event, owed));
    }
    @Override public void share(EntityDamageEvent event, Player victim, LivingEntity attacker) {
        Put off = put.remove(victim.getUniqueId()); Talent trait = trait(victim);
        if (off == null || trait == null || off.event != event || event.isCancelled()) return;
        Debt debt = debts.computeIfAbsent(victim.getUniqueId(), id -> {
            Cast cast = trigger(victim, trait); Anchor wisps = follow(cast, victim, 0);
            show(cast, victim.getLocation(), new Vector(0, 0, 1), new UndeadVfx.Wisps(wisps));
            return new Debt(cast, wisps, (int) Math.round(trait.value("seconds", 1)), now() + 20);
        });
        for (int i = 0; i < debt.due.length; i++) debt.due[i] += off.owed / debt.due.length;
        debt.wisps.value = debt.total() / victim.getMaxHealth();
    }
    /** Taken straight from the health, so that nothing takes it for the blow of an enemy. Never the last half of a heart. */
    private void pay(Debt debt) {
        Player debtor = debt.cast.source; double least = debtor.getMaxHealth() / 20, health = debtor.getHealth(), due = debt.due[0];
        System.arraycopy(debt.due, 1, debt.due, 0, debt.due.length - 1); debt.due[debt.due.length - 1] = 0;
        debt.next += 20; debt.wisps.value = debt.total() / debtor.getMaxHealth();
        if (due > 0 && health > least) { debtor.setHealth(Math.max(least, health - due)); debt.wisps.phase++; }
        if (debt.wisps.value < 1e-6) settle(debtor);
    }
    private void settle(Player debtor) { Debt debt = debts.remove(debtor.getUniqueId()); if (debt != null) debt.wisps.end(); }
    private void forgive(Player debtor) { Debt debt = debts.get(debtor.getUniqueId()); if (debt != null) { debt.wisps.phase = UndeadVfx.Wisps.FORGIVEN; settle(debtor); } }
    @Override public void killed(Player source, LivingEntity victim) { if (trait(source) != null) forgive(source); }

    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Debt debt : List.copyOf(debts.values())) if (!alive(debt.cast)) settle(debt.cast.source); else if (debt.next <= now) pay(debt);
        if (now % 200 == 0) rising.values().removeIf(until -> until <= now);
    }
    @Override protected void onCancel(Player player) { super.onCancel(player); settle(player); put.remove(player.getUniqueId()); rising.remove(player.getUniqueId()); }
    @Override protected void onClear() { super.onClear(); debts.values().forEach(debt -> debt.wisps.end()); debts.clear(); put.clear(); rising.clear(); }

    // ---- the head goes first

    private boolean head(Cast cast) {
        Player thrower = cast.source; Location eye = thrower.getEyeLocation(); Vector look = eye.getDirection();
        Skull skull = new Skull(cast, eye); int flight = (int) Math.ceil(cast.value("range") / THROWN), wait = cast.ticks("wait");
        Shot shot = shoot(cast, eye, look.multiply(THROWN)).gravity(.012).thickness(.4).life(flight).onHit((flying, target) -> {
            // It goes on past the first one and drops behind him, so that its way home leads through him.
            if (skull.main == null) { flying.velocity(flying.velocity().multiply(.45).setY(.12)); flying.life(5); }
            bite(skull, target);
            return false;
        }).onStep(flying -> { skull.move(flying.at()); skull.anchor.turn(v(flying.velocity())); });
        shot.onWall(at -> lie(skull, at.subtract(shot.velocity().normalize().multiply(.4)), wait)).onEnd(at -> lie(skull, at, wait));
        if (!launch(shot)) return false;
        show(cast, eye, eye.getDirection(), new UndeadVfx.Head(skull.anchor, flight + wait + 60));
        show(cast, eye, new Vector(0, 0, 1), new UndeadVfx.Way(skull.anchor, follow(cast, thrower, 1.2), flight + wait + 60));
        offer(skull, flight + wait);
        return true;
    }
    private void bite(Skull skull, LivingEntity target) {
        if (!skull.bitten.add(target.getUniqueId())) return;
        if (skull.main == null) skull.main = target;
        show(skull.cast, Targeting.chest(target), flat(skull.anchor), new UndeadVfx.Bite(target.getWidth()));
        hit(skull.cast, target, skull.cast.power() / 2 * (target == skull.main ? 1 : SECONDARY));
    }
    private static Vector flat(Anchor anchor) { return new Vector(anchor.direction().x(), 0, anchor.direction().z()); }
    /** It drops to the ground, waits there for its body, and comes home when nobody follows. */
    private void lie(Skull skull, Location at, int wait) {
        Cast cast = skull.cast; Location floor = targeting.ground(at, 1, DROP); double low = floor == null ? at.getY() : floor.getY();
        skull.move(at); skull.anchor.phase = UndeadVfx.Head.LIES;
        every(cast, 1, 1, wait, i -> {
            Location next = skull.at.clone(); next.setY(Math.max(Math.min(low, next.getY()), next.getY() - .12 * (i + 1))); skull.move(next);
            skull.anchor.turn(v(cast.source.getLocation().toVector().subtract(next.toVector()).setY(0))); skull.anchor.value = (i + 1.0) / wait;
        });
        later(cast, wait + 1, () -> { close(cast); skull.bitten.clear(); skull.anchor.phase = UndeadVfx.Head.RETURNS; home(skull); });
    }
    private void home(Skull skull) {
        Cast cast = skull.cast;
        every(cast, 1, 1, 50, i -> {
            Vector way = cast.source.getLocation().add(0, 1.2, 0).toVector().subtract(skull.at.toVector()); double left = way.length(), step = Math.min(RETURNS, left);
            if (left > 1e-3) {
                skull.anchor.turn(v(way));
                for (LivingEntity target : targeting.along(cast.source, skull.at, way, step, .5)) bite(skull, target);
                skull.move(skull.at.clone().add(way.normalize().multiply(step)));
            }
            if (left <= RETURNS + .6 || i == 49) { skull.anchor.end(); cast.stop(); }
        });
    }
    private void offer(Skull skull, int ticks) {
        long until = now() + ticks;
        again(skull.cast, ticks, () -> {
            Player owner = skull.cast.source; Location floor = targeting.ground(skull.at, 1, DROP), to = floor == null ? null : targeting.landing(owner, floor), from = owner.getLocation();
            if (to == null) { refuse(owner, "頭那邊站不下身體。"); offer(skull, (int) (until - now())); return; }
            show(skull.cast, new UndeadVfx.Bones(false));
            blink(skull.cast, to);
            show(skull.cast, to, Targeting.flat(owner), new UndeadVfx.Bones(true));
            skull.anchor.end(); skull.cast.stop();
        });
    }

    // ---- a grave of one's own

    private boolean grave(Cast cast) {
        Player owner = cast.source;
        if (targeting.protectedAt(owner.getLocation())) return refuse(owner, "城鎮裡不能亂挖墳。");
        Location place = targeting.landing(owner, owner.getLocation());
        if (place == null) return refuse(owner, "這裡挖不了墳。");
        Boon boon = lend(cast); Grave grave = new Grave(boon, place); Anchor stone = new Anchor(v(place));
        graves.put(owner.getUniqueId(), grave);
        boon.end = () -> {
            graves.remove(owner.getUniqueId(), grave); stone.end();
            if (!grave.used && now() >= boon.until) refund(owner, cast.talent, cast.value("refund"));
        };
        show(cast, place, Targeting.flat(owner), new UndeadVfx.Grave(stone, owner.getName(), cast.ticks("seconds")));
        offer(grave);
        return true;
    }
    private void offer(Grave grave) {
        Cast cast = grave.boon.cast;
        again(cast, (int) (grave.boon.until - now()), () -> {
            Player owner = cast.source; Location to = way(owner, grave);
            if (to == null) { refuse(owner, "有東西壓在你的墳上。"); offer(grave); return; }
            grave.used = true; show(cast, new UndeadVfx.Bones(false));
            blink(cast, to);
            show(cast, to, Targeting.flat(owner), new UndeadVfx.Rise());
            end(grave.boon);
        });
    }
    /** Where one can stand at the grave now, or null. It was dug a moment ago, so its chunk is on the disk at worst. */
    private Location way(Player owner, Grave grave) {
        if (!targeting.loaded(grave.place)) grave.place.getChunk();
        return targeting.landing(owner, grave.place);
    }
    @Override public boolean lastStand(EntityDamageEvent event, Player victim) {
        Grave grave = graves.get(victim.getUniqueId());
        if (grave == null || !alive(grave.boon.cast) || event.getCause() == DamageCause.VOID || event.getCause() == DamageCause.KILL) return false;
        double health = grave.boon.cast.value("health"); Cast back = named(victim, "undead_grave");
        grave.used = true; end(grave.boon); forgive(victim); put.remove(victim.getUniqueId());
        rising.put(victim.getUniqueId(), now() + RISING);
        victim.setHealth(Math.max(1, victim.getMaxHealth() * health)); victim.setFireTicks(0); victim.setFallDistance(0);
        victim.sendMessage("§b死是死了，不過你早就挖好了墳。");
        show(back, new UndeadVfx.Bones(false));
        later(back, 1, () -> {
            Location to = way(victim, grave);
            if (to != null) blink(back, to);
            show(back, new UndeadVfx.Rise());
        });
        return true;
    }
}
