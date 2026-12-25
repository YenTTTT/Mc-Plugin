package com.customrpg.mobs.combat;

import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.*;

/** Something a monster threw. It lives in the combat clock, its looks follow the anchor, and walls stop it. */
public final class Missile {
    private final MonsterCombat combat;
    private Location at;
    private Vector velocity;
    private double gravity, thickness = .55, turning;
    private Player goal;
    private int life = 80;
    private BiPredicate<Missile, Player> hit = (missile, player) -> true;
    private Consumer<Location> wall = at -> {}, end = at -> {};
    private Consumer<Missile> step = missile -> {};
    private final Set<UUID> met = new HashSet<>();
    private boolean done;
    public final Anchor anchor;

    Missile(MonsterCombat combat, Location from, Vector velocity) {
        this.combat = combat;
        at = from.clone();
        this.velocity = velocity.clone();
        anchor = new Anchor(VisualStage.v(at)).turn(VisualStage.v(velocity));
    }
    /** Downward pull in blocks per tick squared. */
    public Missile gravity(double pull) { gravity = pull; return this; }
    public Missile thickness(double blocks) { thickness = blocks; return this; }
    public Missile life(int ticks) { life = ticks; return this; }
    /** Bends toward a player. Keep it at .08 or less, so that a sidestep still works. */
    public Missile homing(Player target, double turning) { goal = target; this.turning = Math.clamp(turning, 0, 1); return this; }
    /** Return true to stop at this player, false to fly on through. Each player is met once. */
    public Missile onHit(BiPredicate<Missile, Player> action) { hit = action; return this; }
    /** Struck a wall or the floor. */
    public Missile onWall(Consumer<Location> action) { wall = action; return this; }
    /** Ran out of time in the air. */
    public Missile onEnd(Consumer<Location> action) { end = action; return this; }
    public Missile onStep(Consumer<Missile> action) { step = action; return this; }
    public Location at() { return at.clone(); }
    public Vector velocity() { return velocity.clone(); }
    public void velocity(Vector change) { velocity = change.clone(); }
    public void finish() { done = true; anchor.end(); }
    public boolean finished() { return done; }

    void tick() {
        if (done) return;
        if (life-- <= 0) { finish(); end.accept(at()); return; }
        steer();
        double speed = velocity.length();
        if (speed < 1e-6) { step.accept(this); return; }
        double reach = combat.reach(at, velocity, speed);
        Vector way = velocity.clone().normalize();
        for (Player player : combat.players(at, reach + 3)) {
            if (met.contains(player.getUniqueId())) continue;
            // Closest point of this tick's path to the middle of the body.
            double half = player.getHeight() / 2;
            Vector body = player.getLocation().add(0, half, 0).toVector().subtract(at.toVector());
            double along = Math.clamp(body.dot(way), 0, reach);
            Vector miss = body.subtract(way.clone().multiply(along));
            if (Math.hypot(miss.getX(), miss.getZ()) > thickness || Math.abs(miss.getY()) > half + thickness / 2) continue;
            met.add(player.getUniqueId());
            if (hit.test(this, player)) { at.add(way.multiply(along)); anchor.move(VisualStage.v(at)); finish(); return; }
            if (done) return;
        }
        at.add(way.multiply(reach));
        anchor.move(VisualStage.v(at)).turn(VisualStage.v(velocity));
        if (reach < speed - 1e-4) { finish(); wall.accept(at()); return; }
        if (combat.sheltered(at)) { finish(); return; }
        step.accept(this);
    }
    private void steer() {
        if (goal != null && !combat.fair(goal)) goal = null;
        double speed = velocity.length();
        if (goal != null && speed > 1e-6) {
            Vector wish = goal.getLocation().add(0, 1, 0).toVector().subtract(at.toVector());
            if (wish.lengthSquared() > 1e-6) velocity = velocity.clone().normalize().multiply(1 - turning).add(wish.normalize().multiply(turning));
            if (velocity.lengthSquared() > 1e-9) velocity.normalize().multiply(speed);
        }
        if (gravity != 0) velocity.setY(velocity.getY() - gravity);
    }
}
