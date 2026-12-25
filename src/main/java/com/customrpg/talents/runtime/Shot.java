package com.customrpg.talents.runtime;

import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.*;

/**
 * A projectile that exists only in the combat clock; its looks follow the anchor. It never tunnels through
 * walls or bodies, however fast it is.
 */
public final class Shot {
    private final TalentRuntimes hub;
    final Cast cast;
    private Location at;
    private Vector velocity;
    private double gravity, thickness = .35, turning;
    private LivingEntity goal;
    private int life = 60;
    private BiPredicate<Shot, LivingEntity> hit = (shot, target) -> true;
    private Consumer<Location> wall = at -> {}, end = at -> {};
    private Consumer<Shot> step = shot -> {};
    private final Set<UUID> seen = new HashSet<>();
    private boolean done;
    public final Anchor anchor;

    Shot(TalentRuntimes hub, Cast cast, Location from, Vector velocity) {
        this.hub = hub; this.cast = cast; at = from.clone(); this.velocity = velocity.clone();
        anchor = new Anchor(VisualStage.v(at)).turn(VisualStage.v(velocity));
    }
    /** Downward pull in blocks per tick squared. */
    public Shot gravity(double pull) { gravity = pull; return this; }
    public Shot thickness(double blocks) { thickness = blocks; return this; }
    public Shot life(int ticks) { life = ticks; return this; }
    /** Bends toward a target. Turning is the share of the remaining angle corrected each tick, from 0 to 1. */
    public Shot homing(LivingEntity target, double turning) { goal = target; this.turning = Math.clamp(turning, 0, 1); return this; }
    /** Return true to stop at this target, false to fly on through it. Each target is met once. */
    public Shot onHit(BiPredicate<Shot, LivingEntity> action) { hit = action; return this; }
    public Shot onWall(Consumer<Location> action) { wall = action; return this; }
    /** Ran out of time without hitting a wall or being stopped. */
    public Shot onEnd(Consumer<Location> action) { end = action; return this; }
    public Shot onStep(Consumer<Shot> action) { step = action; return this; }

    public Location at() { return at.clone(); }
    public Vector velocity() { return velocity.clone(); }
    public void velocity(Vector change) { velocity = change.clone(); }
    /** The same target may be met again, for shots that return or ricochet. */
    public void forgetHits() { seen.clear(); }
    public void ignore(LivingEntity target) { seen.add(target.getUniqueId()); }
    public void finish() { done = true; anchor.end(); }
    public boolean finished() { return done; }

    void tick() {
        if (done) return;
        if (life-- <= 0) { finish(); end.accept(at()); return; }
        if (goal != null && (goal.isDead() || !goal.isValid())) goal = null;
        double speed = velocity.length();
        if (goal != null && speed > 1e-6) {
            Vector wish = Targeting.chest(goal).toVector().subtract(at.toVector());
            if (wish.lengthSquared() > 1e-6) velocity = velocity.clone().normalize().multiply(1 - turning).add(wish.normalize().multiply(turning));
            if (velocity.lengthSquared() > 1e-9) velocity.normalize().multiply(speed);
        }
        if (gravity != 0) velocity.setY(velocity.getY() - gravity);
        speed = velocity.length();
        if (speed < 1e-6) { step.accept(this); return; }
        double reach = hub.targeting().reach(at, velocity, speed);
        for (LivingEntity target : hub.targeting().along(cast.source, at, velocity, reach, thickness)) {
            if (!seen.add(target.getUniqueId())) continue;
            // While the hit is handled the shot is where it struck, so impacts start on the body and not a step before it.
            Location flying = at;
            at = Targeting.chest(target);
            if (hit.test(this, target)) { anchor.move(VisualStage.v(at)); finish(); return; }
            at = flying;
            if (done) return;
        }
        at.add(velocity.clone().normalize().multiply(reach));
        anchor.move(VisualStage.v(at)).turn(VisualStage.v(velocity));
        if (reach < speed - 1e-4) { finish(); wall.accept(at()); return; }
        if (hub.targeting().protectedAt(at)) { finish(); end.accept(at()); return; }
        step.accept(this);
    }
}
