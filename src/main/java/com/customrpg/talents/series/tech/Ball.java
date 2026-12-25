package com.customrpg.talents.series.tech;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;

import java.util.*;

/** One steel ball in play. The combat clock writes it, its effect reads it. */
final class Ball {
    /** Blocks a tick, ticks it stops at whatever it strikes, and how long it dances before its player. */
    static final double SPEED = 1.7, DRIVEN = 2.3;
    static final int STOP = 2, DANCE = 7;
    /** How far it looks for the next goal, and how near it must be to be batted. */
    static final double SIGHT = 11, BAT = 3;
    static final int BATS = 3;
    /** A swing this many ticks too early still counts. */
    static final int EARLY = 6;
    /** With no luck at all it needs so many hits for the whole power, and one enemy never takes more than so many times of it. */
    static final double SHARE = 7, LIMIT = 1.5, STRONGEST = 1.5;

    enum What { ENEMY, BUMPER, WALL, BAT }
    /** Something it struck. */
    record Bump(V at, What what, int points) {}

    final Cast cast; final Anchor anchor;
    Location at; double speed = SPEED;
    /** Where it is heading: one of these, or straight on to a place. */
    LivingEntity enemy; Placed.Item<Rig> machine; Location spot;
    /** What it struck last. */
    What last = What.BAT;
    final Set<Object> visited = new HashSet<>();
    final Map<UUID, Double> taken = new HashMap<>();
    double strength = 1; int hits, most, bats, score, wait;
    long until, swung = -99;
    /** It is on its way to its player, or dances there. Where that is, and where the player looks. */
    boolean homeward; V home = V.ZERO, facing = V.FORWARD;
    final List<Bump> bumps = new ArrayList<>();

    Ball(Cast cast, Location at, Anchor anchor, int most, long until) { this.cast = cast; this.at = at; this.anchor = anchor; this.most = most; this.until = until; }
    void head(LivingEntity enemy, Placed.Item<Rig> machine, Location spot) { this.enemy = enemy; this.machine = machine; this.spot = spot; homeward = false; }
    void strike(V place, What what, int points) { score += points; bumps.add(new Bump(place, what, points)); }
    boolean over() { return anchor.ended(); }
}
