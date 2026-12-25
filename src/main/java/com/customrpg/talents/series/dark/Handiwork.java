package com.customrpg.talents.series.dark;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/** What the tailor does with one needle, one thread or one wooden cross: nailed shadows, sewn wounds, puppets and borrowed shadows. */
abstract class Handiwork extends SeriesRuntime {
    /** Effects with many anchors are drawn along the axes of the world. */
    static final Vector WORLD = new Vector(0, 0, 1);

    /** Who performs a skill and from where: the caster, or the echo that repeats it more weakly. */
    record Act(Cast cast, Location feet, Location eye, Vector facing, LivingEntity goal, Location mark, double share, boolean echo) {
        double power() { return cast.power() * share; }
    }

    private final Placed<Nail> nails = placed();
    private final List<Seam> seams = new ArrayList<>();
    private final List<Loan> loans = new ArrayList<>();
    private final Map<UUID, Held> puppets = new HashMap<>();

    Handiwork(TalentRuntimes hub) {
        super(hub, TalentBranch.DARK);
        nails.onTick(this::hold);
    }

    /** The thread of a player, or null. */
    abstract Web web(Player owner);
    abstract Web.Knot sew(Player source, LivingEntity target);
    abstract void strikeAndSew(Cast cast, LivingEntity target, double k);

    // ---- a nail in the shadow

    /** What the needle itself takes of the power. A tug faster than this is a throw, which walking never is. */
    private static final double PRICK = .3, THROWN = .35;
    /** Ticks between two tugs, and how far beyond the leash the needle gives up. */
    private static final int BREATH = 10, LOST = 9;
    private static final class Nail {
        final Act act; final LivingEntity target; final V side; final boolean heavy; final int fly;
        Location hole; int tugs; long last = -100; boolean slack = true; double before, worst;
        Nail(Act act, V side, boolean heavy, int fly) { this.act = act; target = act.goal; this.side = side; this.heavy = heavy; this.fly = fly; tugs = act.cast.count("tugs"); }
    }

    final boolean pin(Act act) {
        Cast cast = act.cast; LivingEntity goal = act.goal;
        if (goal == null) return !act.echo && noTarget(cast.source);
        Web web = web(cast.source); Web.Knot knot = web == null ? null : web.of(goal);
        // Into the shadow where it already lies; otherwise where it will lie: half toward the tailor.
        V back = v(act.feet).sub(v(goal.getLocation())), side = knot != null ? knot.side : VfxMath.rotate(new V(back.x(), 0, back.z()).unit(), V.UP, (goal.getUniqueId().getLeastSignificantBits() & 1) == 0 ? 1.1 : -1.1);
        int fly = Needlework.Nail.flight(act.eye.distance(Targeting.chest(goal))), ticks = cast.ticks("duration");
        Nail nail = new Nail(act, side, controls.boss(goal), fly);
        Placed.Item<Nail> item = nails.add(cast, shadow(nail), nail, 2, fly + ticks);
        item.anchor.value = goal.getHeight();
        V right = new V(-act.facing.getZ(), 0, act.facing.getX());
        show(cast, item.at, WORLD, new Needlework.Nail(item.anchor, follow(cast, goal, 0), v(act.eye).add(v(act.facing).mul(.9)).add(right.mul(.55)).sub(new V(0, .3, 0)), fly, ticks, cast.value("leash"), nail.tugs));
        return true;
    }
    private static Vector bukkit(V at) { return new Vector(at.x(), at.y(), at.z()); }
    /** The ground under the heart of a target's shadow. */
    private Location shadow(Nail nail) {
        Location at = nail.target.getLocation().add(bukkit(nail.side.mul(Math.min(1.1, .12 + nail.target.getHeight() * .56)))), floor = targeting.ground(at, 1, 6);
        return floor == null ? at : floor;
    }
    private void hold(Placed.Item<Nail> item) {
        Nail nail = item.data; Cast cast = item.cast; LivingEntity target = nail.target;
        if (!targeting.enemy(cast.source, target)) { nails.remove(item); return; }
        if (now() - item.born < nail.fly) { item.anchor.move(v(shadow(nail))); return; }
        if (nail.hole == null) {
            nail.hole = shadow(nail);
            item.anchor.move(v(nail.hole)); item.anchor.phase = 1;
            nail.before = far(nail);
            strikeAndSew(cast, target, nail.act.power() * PRICK);
            return;
        }
        Web web = web(cast.source);
        Web.Knot knot = web == null ? null : web.of(target);
        // The picture of the needle has this shadow now, stretched as far as it goes.
        if (knot != null) knot.low = knot.lent = now() + 2; else if (now() % 10 == 0) sew(cast.source, target);
        double leash = cast.value("leash"), far = far(nail), speed = far - nail.before;
        nail.before = far;
        if (far > leash + LOST) { nails.remove(item); return; }
        // Only a real pull counts: somebody who has been inside again, or who was torn farther out than last time.
        if (far < leash - .5 || far > nail.worst + .6) nail.slack = true;
        if (far <= leash) return;
        boolean tug = nail.slack && now() - nail.last >= BREATH;
        if (tug) {
            nail.slack = false; nail.last = now(); nail.worst = far;
            int worth = Math.min(nail.tugs, nail.heavy && nail.tugs < cast.count("tugs") ? nail.tugs : speed > THROWN ? 2 : 1);
            nail.tugs -= worth;
            item.anchor.phase += worth;
            strikeAndSew(cast, target, nail.act.power() * (1 - PRICK) * worth / cast.count("tugs"));
        }
        Vector back = nail.hole.toVector().subtract(target.getLocation().toVector()).setY(0).normalize();
        double lift = tug ? .2 : Math.min(0, target.getVelocity().getY());
        if (tug || !nail.heavy) controls.push(target, back.multiply(tug ? Math.min(1.1, .5 + .2 * (far - leash)) : .2).setY(lift));
        if (nail.tugs <= 0) nails.remove(item);
    }
    /** From the needle to the near side of its prisoner. */
    private static double far(Nail nail) {
        Location at = nail.target.getLocation();
        return Math.hypot(at.getX() - nail.hole.getX(), at.getZ() - nail.hole.getZ()) - nail.target.getWidth() / 2 + .3;
    }

    // ---- a sewn wound

    private static final int COUNTED = 5;
    private record Seam(Cast cast, Player patient, Anchor anchor, double cut, long ready, long until) {}

    final boolean mend(Act act, Player patient) {
        Cast cast = act.cast;
        Web web = web(cast.source); Location at = patient.getLocation();
        List<V> shadows = web == null ? List.of() : web.held().stream().map(knot -> knot.at).filter(spot -> spot.sub(v(at)).length() <= cast.value("reach")).limit(COUNTED).toList();
        double heal = (cast.value("heal") + shadows.size() * cast.value("more")) * act.share;
        int hold = cast.ticks("hold");
        Anchor anchor = follow(cast, patient, 0).turn(v(Targeting.flat(patient)));
        show(cast, at, Targeting.flat(patient), new Needlework.Mend(anchor, shadows, hold));
        every(cast, Needlework.Mend.FIRST, Needlework.Mend.GAP, Needlework.Mend.LOOPS, i -> { if (targeting.ally(cast.source, patient)) heal(cast, patient, heal / Needlework.Mend.LOOPS); });
        seams.add(new Seam(cast, patient, anchor, cast.value("cut") * act.share, now() + Needlework.Mend.TIGHT, now() + Needlework.Mend.TIGHT + hold));
        return true;
    }
    /** The strongest seam takes a blow and is gone; a second one waits for the next. */
    private void split(EntityDamageEvent event, Player victim) {
        Seam seam = seams.stream().filter(s -> s.patient.equals(victim) && s.ready <= now() && !s.anchor.ended()).max(Comparator.comparingDouble(Seam::cut)).orElse(null);
        if (seam == null || event.isCancelled() || event.getDamage() <= 0) return;
        TalentMitigation.reduce(event, seam.cut);
        seam.anchor.phase = 1; seam.anchor.end(); seams.remove(seam);
    }

    // ---- a puppet

    /** What its own blows take of the power; the rest is the throw. How far it reaches, and how long whom it hits is angry with it. */
    private static final double BLOWS = 2 / 3.0, ARM = 2.8;
    private static final int ANGRY = 60, SIGHT = 24;
    private static final class Held {
        final Cast cast; final LivingEntity body, before; final boolean heavy; final Anchor anchor, aim, goal; final int ticks, blows; final long born;
        LivingEntity prey; Location to, last; int left; boolean thrown;
        Held(Cast cast, LivingEntity body, boolean heavy, Anchor anchor, V at, int ticks, int blows, long born) {
            this.cast = cast; this.body = body; this.heavy = heavy; this.anchor = anchor; aim = new Anchor(at); goal = new Anchor(at); this.ticks = ticks; this.blows = left = blows; this.born = born;
            before = body instanceof Mob monster ? monster.getTarget() : null;
        }
    }

    final boolean puppet(Cast cast) {
        Player source = cast.source; LivingEntity body = targeting.aim(source, cast.value("range"));
        if (body == null) return noTarget(source);
        if (puppets.values().stream().anyMatch(other -> other.body.equals(body) && !other.cast.source.equals(source))) return refuse(source, "他已經吊在別人的線上了。");
        Held old = puppets.get(source.getUniqueId());
        if (old != null) release(old);
        // What somebody else has called up listens to him alone.
        boolean heavy = controls.boss(body) || !(body instanceof Mob) || Summons.is(body);
        int ticks = cast.ticks(heavy ? "heavy" : "duration");
        V at = v(body.getLocation());
        Anchor anchor = new Anchor(at).turn(v(source.getLocation()).sub(at));
        anchor.value = body.getHeight();
        Held held = new Held(cast, body, heavy, anchor, at, ticks, heavy ? 2 : Strings.blows(ticks), now());
        puppets.put(source.getUniqueId(), held);
        show(cast, body.getLocation(), WORLD, new Strings(anchor, held.aim, held.goal, ticks, body.getWidth(), heavy));
        sew(source, body);
        later(cast, Strings.BIND, () -> { if (!held.thrown && !anchor.ended()) again(cast, ticks, () -> fling(held)); });
        return true;
    }
    private void lead(Held held) {
        Player source = held.cast.source; LivingEntity body = held.body;
        int age = (int) (now() - held.born);
        if (!alive(held.cast) || !targeting.enemy(source, body) || !held.thrown && age >= Strings.BIND + held.ticks) { release(held); return; }
        held.anchor.move(v(body.getLocation()));
        Web web = web(source); Web.Knot knot = web == null ? null : web.of(body);
        if (knot != null) knot.low = now() + 2;
        if (held.heavy) { if (age % 10 == 0) controls.weaken(source, body, held.cast.value("weaken"), 12); }
        else if (((Mob) body).getTarget() != null) ((Mob) body).setTarget(null);
        if (held.thrown || age < Strings.BIND) return;
        if (!held.heavy && age % 4 == 0) walk(held);
        int blow = Strings.blow(age + Strings.SWING, held.blows, held.heavy);
        if (blow > 0) {
            held.prey = held.heavy ? body : choose(held);
            if (body instanceof Mob monster && held.prey != body) monster.lookAt(held.prey);
            held.anchor.phase = blow;
        }
        if (held.prey != null) {
            held.aim.move(v(Targeting.chest(held.prey))); held.aim.phase = held.prey == body ? 0 : 1;
            if (held.prey != body) turn(held, held.prey.getLocation(), .5);
        }
        if (Strings.blow(age, held.blows, held.heavy) == 0) return;
        LivingEntity prey = held.prey; held.left--;
        if (!held.heavy) body.swingMainHand();
        if (prey == null || !targeting.enemy(source, prey) || prey.getLocation().distance(body.getLocation()) > ARM + 2) return;
        strikeAndSew(held.cast, prey, held.cast.power() * BLOWS / held.blows);
        if (prey != body) hub.taunts().draw(prey, body, ANGRY);
    }
    /** Whom it can reach and the crosshair is nearest to, or itself. */
    private LivingEntity choose(Held held) {
        Location eye = held.cast.source.getEyeLocation(); Vector look = eye.getDirection();
        return targeting.around(held.cast.source, held.body.getLocation(), ARM, 3).stream().filter(t -> !t.equals(held.body))
                .min(Comparator.comparingDouble(t -> look.angle(Targeting.chest(t).toVector().subtract(eye.toVector())))).orElse(held.body);
    }
    private void walk(Held held) {
        Mob body = (Mob) held.body; Location at = body.getLocation(), to = targeting.aimGround(held.cast.source, SIGHT);
        if (to != null) held.to = to;
        if (held.to == null) return;
        held.goal.move(v(held.to)); held.goal.phase = 1;
        double far = Math.hypot(held.to.getX() - at.getX(), held.to.getZ() - at.getZ());
        if (far < 1.3) { body.getPathfinder().stopPathfinding(); held.last = null; return; }
        if (held.prey == null || held.prey == body) turn(held, held.to, .4);
        body.getPathfinder().moveTo(held.to, 1.3);
        // Whoever cannot walk there by itself is carried by the threads, a hop at a time.
        if (held.last != null && held.last.distance(at) < .12) controls.push(body, held.to.toVector().subtract(at.toVector()).setY(0).normalize().multiply(.38).setY(.3));
        held.last = at;
    }
    private static void turn(Held held, Location to, double share) {
        V way = v(to).sub(held.anchor.at()); way = new V(way.x(), 0, way.z());
        if (way.length() > .3) held.anchor.turn(held.anchor.direction().lerp(way.unit(), share));
    }
    /** The cross is jerked: the puppet flies, or a heavy one goes down on its knees. */
    private void fling(Held held) {
        Cast cast = held.cast; LivingEntity body = held.body; Player source = cast.source;
        held.thrown = true; held.goal.phase = 0;
        double k = cast.power() * (1 - BLOWS + BLOWS * .5 * held.left / held.blows);
        Location at = body.getLocation(), eye = source.getEyeLocation(), mark = targeting.aimGround(source, SIGHT);
        // Who looks at the puppet itself throws it away from them.
        Vector way = mark == null ? null : mark.toVector().subtract(at.toVector()).setY(0);
        double far = way == null || way.length() < 1.2 ? cast.value("fling") : Math.min(cast.value("fling"), way.length());
        Vector ahead = way == null || way.length() < 1.2 ? at.toVector().subtract(eye.toVector()).setY(0) : way;
        Vector go = ahead.lengthSquared() < 1e-3 ? Targeting.flat(source) : ahead.normalize();
        held.anchor.turn(v(go)); held.anchor.phase = Strings.THROW;
        Set<LivingEntity> met = new HashSet<>(); met.add(body);
        if (!held.heavy) every(cast, Strings.PULL, 1, Strings.FLY, i -> {
            if (!targeting.enemy(source, body)) return;
            controls.push(body, go.clone().multiply(far / Strings.FLY).setY(.34 - .085 * i));
            for (LivingEntity other : targeting.around(source, body.getLocation(), 1.1, 2.2)) if (met.add(other)) {
                strikeAndSew(cast, other, k * SECONDARY);
                controls.push(other, go.clone().multiply(.45).setY(.28));
            }
        });
        later(cast, Strings.PULL + Strings.FLY, () -> {
            // It drops where it is, or it would slide on.
            if (!held.heavy) controls.push(body, new Vector());
            held.anchor.move(v(body.getLocation())); held.anchor.phase = Strings.LAND;
            strikeAndSew(cast, body, k);
            release(held);
        });
    }
    /** Cuts the threads and gives the monster its own mind back. */
    private void release(Held held) {
        if (!puppets.remove(held.cast.source.getUniqueId(), held)) return;
        close(held.cast); held.anchor.end();
        if (held.heavy || !(held.body instanceof Mob monster) || monster.isDead() || !monster.isValid()) return;
        monster.getPathfinder().stopPathfinding();
        LivingEntity before = held.before;
        if (before != null && !before.isDead() && before.isValid() && before.getWorld().equals(monster.getWorld()) && hub.taunts().bait(monster) == null) monster.setTarget(before);
    }
    private boolean led(LivingEntity monster) { return puppets.values().stream().anyMatch(held -> !held.heavy && held.body.equals(monster)); }

    // ---- the shadow of a friend

    /** Ticks between two of its blows. */
    private static final int REST = 8;
    private static final class Loan {
        final Cast cast; final Player friend; final Anchor anchor, aim; final double k; final long until; int left; long next;
        Loan(Cast cast, Player friend, Anchor anchor, double k, int left, long until) { this.cast = cast; this.friend = friend; this.anchor = anchor; aim = new Anchor(anchor.at()); this.k = k; this.left = left; this.until = until; }
    }
    /** The friend in the crosshair, if no enemy stands before them. */
    final Player friend(Cast cast, double range) {
        Player friend = targeting.aimAlly(cast.source, range); LivingEntity enemy = targeting.aim(cast.source, range); Location eye = cast.source.getEyeLocation();
        return friend.equals(cast.source) || enemy != null && enemy.getLocation().distance(eye) < friend.getLocation().distance(eye) ? null : friend;
    }
    final boolean borrow(Act act, Player friend) {
        Cast cast = act.cast; Player source = cast.source;
        int strikes = (int) passive(source, "dark_servant_friend", "strikes", 6), ticks = (int) (passive(source, "dark_servant_friend", "duration", 10) * 20);
        Anchor anchor = follow(cast, friend, 0).turn(v(Targeting.flat(friend)));
        anchor.value = 1;
        Loan loan = new Loan(cast, friend, anchor, act.power() / strikes, strikes, now() + ticks);
        loan.next = now() + Shadows.Lent.RISE;
        loans.add(loan);
        show(cast, friend.getLocation(), Targeting.flat(friend), new Shadows.Lent(anchor, loan.aim, ticks, act.echo));
        return true;
    }
    private void copy(Player friend, LivingEntity target) {
        for (Loan loan : List.copyOf(loans)) {
            if (!loan.friend.equals(friend) || loan.left <= 0 || now() < loan.next || !targeting.enemy(loan.cast.source, target)) continue;
            loan.next = now() + REST; loan.left--;
            loan.aim.move(v(Targeting.chest(target)));
            loan.anchor.phase++; loan.anchor.value = loan.left / (double) (loan.left + loan.anchor.phase);
            later(loan.cast, Shadows.Lent.REACH, () -> strikeAndSew(loan.cast, target, loan.k));
            if (loan.left == 0) later(loan.cast, Shadows.Lent.REACH + 6, loan.anchor::end);
        }
    }

    // ---- hooks. The series calls them from its own.

    @Override public void basicHit(Player source, LivingEntity target, double damage) { copy(source, target); }
    @Override public boolean overlooked(LivingEntity monster, Player prey) { return led(monster); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        if (attacker == null) return;
        if (led(attacker)) avert(event); else if (!lingering(event, attacker)) split(event, victim);
    }
    @Override protected void onTick(long now) {
        for (Held held : List.copyOf(puppets.values())) lead(held);
        seams.removeIf(seam -> {
            boolean over = seam.until <= now || !alive(seam.cast) || seam.anchor.ended();
            if (over) seam.anchor.end(); else seam.anchor.turn(v(Targeting.flat(seam.patient)));
            return over;
        });
        loans.removeIf(loan -> {
            boolean over = loan.until <= now || !alive(loan.cast) || loan.anchor.ended() || !targeting.ally(loan.cast.source, loan.friend);
            if (over) loan.anchor.end(); else loan.anchor.turn(v(Targeting.flat(loan.friend)));
            return over;
        });
    }
    @Override protected void onForget(LivingEntity target) { for (Held held : List.copyOf(puppets.values())) if (held.body.equals(target)) release(held); }
    @Override protected void onCancel(Player player) {
        Held held = puppets.get(player.getUniqueId());
        if (held != null) release(held);
        seams.removeIf(seam -> { if (!seam.cast.source.equals(player)) return false; seam.anchor.end(); return true; });
        loans.removeIf(loan -> { if (!loan.cast.source.equals(player)) return false; loan.anchor.end(); return true; });
    }
    @Override protected void onClear() {
        for (Held held : List.copyOf(puppets.values())) release(held);
        seams.forEach(seam -> seam.anchor.end()); loans.forEach(loan -> loan.anchor.end());
        seams.clear(); loans.clear();
    }
}
