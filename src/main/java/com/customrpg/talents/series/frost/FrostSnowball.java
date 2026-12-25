package com.customrpg.talents.series.frost;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.talents.series.frost.Ice.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The children's game: a ball of snow that rolls where its owner looks, grows with every block, and takes along whoever is small enough. */
final class FrostSnowball {
    static final double SMALL = .4, LARGE = 1.25, SPLASH = 1.4;
    /** Blocks it rolls until it is full grown, and what somebody or a crystal rolled up in it is worth in blocks. */
    private static final double WAY = 18, BODY = 2, GLASS_WORTH = 4;
    private static final double SLOW = .3, FAST = .42, STEP = 1.1, LOST = 2.5, SIGHT = 32;
    /** Nobody bigger than this is rolled up. */
    private static final double WIDEST = 1.05, TALLEST = 2.3;
    static final int MOST_GLASS = 5;
    /** Somebody rolled up: where he sticks, as seen by the ball. */
    private static final class Guest { final LivingEntity body; final V stuck; int behind; Guest(LivingEntity body, V stuck) { this.body = body; this.stuck = stuck; } }

    final Cast cast; final View view; final Map<UUID, Guest> guests = new LinkedHashMap<>();
    private final FrostSeries series; private final Targeting targeting; private final Controls controls;
    private final Set<UUID> bumped = new HashSet<>(), fallen = new HashSet<>(); private final int ticks;
    private Location at; private Vector heading; private double rolled; private int age; private LivingEntity struck;

    FrostSnowball(FrostSeries series, TalentRuntimes hub, Cast cast, Location at, Vector heading, int ticks) {
        this.series = series; targeting = hub.targeting(); controls = hub.controls();
        this.cast = cast; this.at = at; this.heading = heading; this.ticks = ticks;
        view = new View(new Anchor(new V(at.getX(), at.getY(), at.getZ())), ticks);
    }
    double size() { return Math.min(1, rolled / WAY); }
    private double radius() { return radius(size()); }
    static double radius(double size) { return SMALL + (LARGE - SMALL) * size; }
    Location middle() { return at.clone().add(0, radius(), 0); }
    Location at() { return at.clone(); }
    int glass() { return view.glass; }
    /** Whom it ran into, when somebody too big stopped it. */
    LivingEntity struck() { return struck; }

    /** One tick. False when something has stopped it. */
    boolean roll() {
        if (++age > ticks) return false;
        Player source = cast.source; double pace = SLOW + (FAST - SLOW) * size();
        heading = FrostSeries.bend(heading, wish(source), .2 - .1 * size());
        Location next = floor(at.clone().add(heading.clone().multiply(pace)));
        if (next == null || floor(at.clone().add(heading.clone().multiply(pace + radius() * .7))) == null) return false;
        at = next; rolled += pace;
        double radius = radius();
        view.move(new V(at.getX(), at.getY(), at.getZ()), radius, new V(heading.getX(), 0, heading.getZ()), pace);
        for (var item : series.within(source, middle(), radius + .9)) if (view.glass < MOST_GLASS) { series.swallow(item); view.glass++; rolled += GLASS_WORTH; }
        for (LivingEntity target : targeting.around(source, at, radius, 2.5)) {
            if (guests.containsKey(target.getUniqueId())) continue;
            if (controls.boss(target) || target.getWidth() > WIDEST || target.getHeight() > TALLEST) { struck = target; return false; }
            if (guests.size() < cast.count("carry") && !fallen.contains(target.getUniqueId()) && series.stick(this, target, ticks - age + 1)) take(target);
            else if (bumped.add(target.getUniqueId())) { series.chill(cast, target, 1); controls.push(target, aside(target).multiply(.4).setY(.2)); }
        }
        guests.values().removeIf(guest -> !carry(guest));
        return true;
    }
    /** The ground the ball can roll onto from here, or null. */
    private Location floor(Location wanted) {
        Location floor = targeting.ground(wanted, 1, 3);
        if (floor == null || floor.getY() - at.getY() > STEP || targeting.protectedAt(floor) || floor.getBlock().isLiquid()) return null;
        return targeting.clear(at.clone().add(0, 1.15, 0), floor.clone().add(0, 1.15, 0)) ? floor : null;
    }
    /** Toward the enemy or the place the player looks at, but never back over the player. */
    private Vector wish(Player source) {
        Location eye = source.getEyeLocation(); Vector look = eye.getDirection();
        double reach = targeting.reach(eye, look, SIGHT);
        LivingEntity prey = targeting.first(source, eye, look, reach, .35, guests.keySet());
        Vector goal = prey != null ? prey.getLocation().toVector() : eye.toVector().add(look.clone().multiply(reach));
        if (prey == null && goal.clone().subtract(eye.toVector()).setY(0).length() < 4) goal = eye.toVector().add(Targeting.flat(source).multiply(4));
        Vector away = at.toVector().subtract(source.getLocation().toVector()).setY(0), wish = goal.subtract(at.toVector()).setY(0);
        if (away.length() < radius() + 1.8 && away.lengthSquared() > .01 && wish.dot(away) < 0) return away;
        return wish.length() < 1 ? heading : wish;
    }
    private Vector aside(LivingEntity target) {
        Vector out = target.getLocation().toVector().subtract(at.toVector()).setY(0);
        return out.lengthSquared() < .01 ? heading.clone() : out.normalize();
    }
    private void take(LivingEntity target) {
        Vector out = aside(target);
        guests.put(target.getUniqueId(), new Guest(target, view.turned(new V(out.getX(), .15, out.getZ()).unit())));
        rolled += BODY; view.taken = true;
    }
    /** Moves a guest toward his place on the ball. False when he has fallen off. */
    private boolean carry(Guest guest) {
        LivingEntity body = guest.body;
        if (body.isDead() || !body.isValid()) return false;
        V out = view.roll.rotate(guest.stuck).mul(radius() * .75);
        Vector place = middle().toVector().add(new Vector(out.x(), out.y() - body.getHeight() * .5, out.z()));
        place.setY(Math.max(at.getY() + .02, place.getY()));
        Vector way = place.subtract(body.getLocation().toVector());
        guest.behind = way.length() > LOST ? guest.behind + 1 : 0;
        if (guest.behind > 3 || !controls.stunned(body)) { fallen.add(body.getUniqueId()); series.loose(cast.source, body); return false; }
        if (way.length() > 1.1) way.normalize().multiply(1.1);
        body.setVelocity(way); body.setFallDistance(0);
        return true;
    }
    /** Lets everybody go. */
    void release() { for (Guest guest : guests.values()) series.loose(cast.source, guest.body); guests.clear(); view.anchor().end(); }
    List<LivingEntity> passengers() { return guests.values().stream().map(guest -> guest.body).filter(body -> !body.isDead() && body.isValid()).toList(); }

    // ---- how it looks

    /** The rolling ball with everything that sticks to it, and the track it leaves. Places are local, with the axes of the stage. */
    static final class View extends TrackedEffect {
        private static final int TRACK = 6;
        private static final Look[] STUCK = {Look.block("moss_block"), Look.block("coarse_dirt"), Look.block("packed_ice"), Look.block("spruce_wood"), Look.block("moss_block"), Look.block("coarse_dirt")};
        private final Deque<double[]> track = new ArrayDeque<>();
        /** How it has turned since it began to roll. */
        Quat roll = Quat.IDENTITY; int glass; boolean taken; private int shown;
        /** Legs that stick out, for a demonstration without anybody to roll up. */
        int legs;
        private double radius = SMALL, far; private int laid;
        View(Anchor anchor, int ticks) { super(anchor, ticks + 6, 1); }
        Anchor anchor() { return anchor; }
        void move(V to, double radius, V heading, double pace) {
            this.radius = radius;
            // The top of a rolling ball runs ahead of its middle.
            roll = Quat.axis(V.UP.cross(heading), pace / radius).mul(roll);
            far += pace; anchor.move(to);
            if (track.isEmpty() || far - track.getLast()[4] >= radius * .9) { V back = anchor.offset().sub(heading.unit().mul(radius * .5)); track.add(new double[]{back.x(), back.y(), back.z(), Math.atan2(heading.x(), heading.z()), far, radius, laid++}); if (track.size() > TRACK) track.removeFirst(); }
        }
        /** A direction of the stage as the ball sees it. */
        V turned(V way) { return new Quat(-roll.x(), -roll.y(), -roll.z(), roll.w()).rotate(way); }
        @Override public V direction() { return null; }
        @Override public double extent() { return 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            double r = radius * pop(span(age, 0, 5)); V middle = new V(0, r, 0);
            // A cube with a cap on each side is as round as blocks can be.
            c.model(0, SNOW, middle, r * 1.32, roll);
            for (int i = 0; i < 3; i++) c.model(1 + i, i == 1 ? SNOW : Look.block("powder_snow"), middle, new V(i == 0 ? 1.86 : 1, i == 1 ? 1.86 : 1, i == 2 ? 1.86 : 1).mul(r), roll);
            // What it has picked up on its way shows how it turns.
            for (int i = 0; i < STUCK.length; i++) {
                if (far < i * 1.6) continue;
                V out = scatter(c.seed(), i * 5 + 2);
                c.model(4 + i, STUCK[i], middle.add(roll.rotate(out.mul(r * .86))), new V(.34 * r, .16 * r, .44 * r), roll.mul(Quat.stand(out)).mul(Quat.axis(V.UP, i)));
            }
            for (int i = 0; i < glass; i++) { V out = scatter(77, i * 3 + 1), way = roll.rotate(out); blade(c, 12 + i * 2, i % 2 == 0 ? BLUE : PACKED, GLASS, middle.add(way.mul(r * .6)), way, r * .6 + .5, .34, .18, i); }
            for (int i = 0; i < legs; i++) {
                V out = roll.rotate(scatter(31, i * 4 + 3)), side = out.cross(new V(.3, .8, .2)).unit();
                for (int k = 0; k < 2; k++) {
                    V kick = out.add(side.mul((k == 0 ? .35 : -.35) + .3 * Math.sin(age * .9 + k * 2 + i))).unit(), hip = middle.add(out.mul(r * .75)).add(side.mul(k == 0 ? .14 : -.14));
                    column(c, 24 + i * 4 + k * 2, Look.block("blue_terracotta"), hip, kick, .62, .2, 0); column(c, 25 + i * 4 + k * 2, Look.block("gray_concrete"), hip.add(kick.mul(.56)), kick.add(new V(0, .5, 0)), .24, .22, 0);
                }
            }
            for (double[] piece : track) {
                double left = Math.clamp(1 - (far - piece[4]) / (radius * .9 * TRACK), 0, 1);
                c.model(40 + (int) piece[6] % TRACK, SNOW, new V(piece[0], piece[1] + .012, piece[2]).sub(anchor.offset()), new V(piece[5] * 1.3 * left, .03, piece[5]), Quat.axis(V.UP, piece[3]));
            }
            if (taken) { taken = false; c.soundAt(Layer.IMPACT, middle, "block.powder_snow.fall", 1f, .8f); c.soundAt(Layer.BODY, middle, "entity.player.big_fall", .5f, 1.4f); burst(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, middle, 12, .16); }
            if (glass > shown) { shown = glass; c.soundAt(Layer.IMPACT, middle, "block.amethyst_block.chime", 1f, .8f + .15f * glass); burst(c, Layer.IMPACT, ParticleKind.ICE_BLOCK, middle, 8, .14); }
            if (age % 2 == 0) for (int k = 0; k < 3; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.SNOWFLAKE, new V(jitter(c.seed() + age, k), .6, jitter(c.seed() + age, k + 5)), .08), new V(jitter(c.seed() + age, k + 9) * r, .1, 0));
            if (age == 0) { c.sound(Layer.IMPACT, "block.powder_snow.place", 1f, .7f); c.sound(Layer.IMPACT, "entity.snowball.throw", .6f, .5f); }
            if (age % 6 == 3) c.sound(Layer.BODY, "block.powder_snow.step", (float) (.45 + .4 * radius / LARGE), (float) (1.5 - .75 * radius / LARGE));
        }
    }
    /** It bursts: lumps fly, and a wall of snow runs outward as far as it hurts. */
    static final class Splash implements Effect {
        private final double radius, reach;
        /** The size of the ball, and how far the burst reaches from its middle. */
        Splash(double radius, double reach) { this.radius = radius; this.reach = reach; }
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas c) {
            V middle = new V(0, radius, 0);
            debris(c, 0, SNOW, 8, middle, .2 + .1 * radius, .34, age, .75 * radius * (1 - in(span(age, 16, 29))) + .02);
            debris(c, 8, PACKED, 5, middle, .28, .4, age, .45 * radius * (1 - in(span(age, 16, 29))) + .02);
            // Heaps shoot out along the ground, every second one as far as the burst reaches, and sink into it.
            double run = out(span(age, 0, 5)), left = 1 - in(span(age, 12, 28));
            for (int i = 0; i < 11 && left > .05; i++) {
                double a = i * Math.PI * 2 / 11 + .25 * jitter(c.seed(), i), far = reach * (i % 2 == 0 ? 1 : .62 + .2 * noise(c.seed(), i + 20)) * run, wide = (.5 + .35 * noise(c.seed(), i + 40)) * radius;
                double high = (.3 + .4 * noise(c.seed(), i + 60)) * radius * (1 - .6 * span(age, 3, 12)) * left; V way = VfxMath.polar(1, a, 0);
                c.model(16 + i * 2, SNOW, way.mul(far * .42).add(new V(0, high * .4, 0)), new V(wide * 1.25, high, far * .84), Quat.axis(V.UP, a));
                c.model(17 + i * 2, i % 3 == 1 ? PACKED : SNOW, way.mul(far * .86).add(new V(0, high * .42, 0)), new V(wide * .8, high * 1.1, wide * .8).mul(.4 + .6 * left), Quat.axis(V.UP, a + Math.PI / 4));
            }
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, middle, 30, .3); burst(c, Layer.IMPACT, ParticleKind.POOF, middle, 10, .12); wave(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, new V(0, .2, 0), 24, .3);
                c.sound(Layer.IMPACT, "block.powder_snow.break", 1f, .5f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .6f, .8f); c.sound(Layer.IMPACT, "block.glass.break", .7f, .6f); c.sound(Layer.BODY, "entity.player.big_fall", .7f, .6f);
            }
        }
    }
}
