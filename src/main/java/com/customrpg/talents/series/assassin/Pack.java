package com.customrpg.talents.series.assassin;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Doubles let off the leash: each runs over the ground to the back of an enemy and stabs until the time is over. */
final class Pack {
    /** Blocks a double runs in a tick, and how long it looks for the back of somebody who keeps turning before it stabs anyway. */
    static final double SPEED = .62;
    private static final int PATIENCE = 12;
    private static final double[] PLACES = {0, .7, -.7, 1.1, -1.1}, DETOURS = {0, .7, -.7, 1.4, -1.4};

    interface Stab { void at(Placed.Item<Shade> hunter, LivingEntity target, int hunters); }
    private static final class Hunter {
        final Placed.Item<Shade> item; LivingEntity target; int next, waited, stabs, stuck; double place;
        Hunter(Placed.Item<Shade> item) { this.item = item; }
    }
    private final Player source; private final Targeting targeting; private final double range; private final int pause, most; private final Stab stab;
    private final List<Hunter> hunters = new ArrayList<>();
    Pack(Player source, Targeting targeting, double range, int pause, int ticks, Stab stab) { this.source = source; this.targeting = targeting; this.range = range; this.pause = pause; most = ticks / pause; this.stab = stab; }

    /** Sends every double to an enemy, the nearest one to each. With fewer enemies than doubles they share. */
    void send(List<Placed.Item<Shade>> doubles, List<LivingEntity> enemies) {
        List<Placed.Item<Shade>> free = new ArrayList<>(doubles);
        for (int i = 0; !free.isEmpty(); i++) {
            V to = VisualStage.v(enemies.get(i % enemies.size()).getLocation());
            Placed.Item<Shade> nearest = Collections.min(free, Comparator.comparingDouble(item -> item.data.at.sub(to).length()));
            free.remove(nearest); nearest.data.hunting = true;
            Hunter hunter = new Hunter(nearest);
            hunters.add(hunter); take(hunter, enemies.get(i % enemies.size()));
        }
    }
    /** Where each double starts and whom it is after, for the picture. */
    List<V[]> ways() { return hunters.stream().map(hunter -> new V[]{hunter.item.data.at, VisualStage.v(hunter.target.getLocation())}).toList(); }
    private long on(LivingEntity target) { return hunters.stream().filter(hunter -> !hunter.item.gone() && target.equals(hunter.target)).count(); }
    private void take(Hunter hunter, LivingEntity target) {
        hunter.target = null; hunter.stuck = 0;
        if (target == null) return;
        for (double place : PLACES) if (hunters.stream().noneMatch(other -> other != hunter && target.equals(other.target) && other.place == place)) { hunter.place = place; break; }
        hunter.target = target;
    }
    /** Enemies its owner can see from where they stand, nearest first. */
    static List<LivingEntity> seen(Player source, Targeting targeting, double range) { return targeting.around(source, source.getEyeLocation().subtract(0, .6, 0), range, 8); }
    /** The nearest enemy with the fewest doubles at its back. */
    private LivingEntity other(Hunter hunter, LivingEntity not) {
        return seen(source, targeting, range).stream().filter(one -> !one.equals(not)).min(Comparator.comparingLong(this::on)
                .thenComparingDouble(one -> VisualStage.v(one.getLocation()).sub(hunter.item.data.at).length())).orElse(null);
    }

    void tick(int age) {
        for (Hunter hunter : hunters) {
            if (hunter.item.gone()) continue;
            if (hunter.target == null || !targeting.enemy(source, hunter.target)) take(hunter, age % 4 == 0 ? other(hunter, hunter.target) : null);
            if (hunter.target != null) hunt(hunter, age);
        }
    }
    void end() { for (Hunter hunter : hunters) hunter.item.data.hunting = false; }

    private void hunt(Hunter hunter, int age) {
        Shade shade = hunter.item.data;
        LivingEntity target = hunter.target;
        Location feet = target.getLocation();
        V foe = VisualStage.v(feet), from = flat(shade.at.sub(foe)), back = VfxMath.rotate(new V(Math.sin(Math.toRadians(feet.getYaw())), 0, -Math.cos(Math.toRadians(feet.getYaw()))), V.UP, hunter.place);
        double near = target.getWidth() / 2 + 1, far = from.length();
        V goal = flat(foe.add(back.mul(near)).sub(shade.at));
        boolean there = goal.length() < .35;
        if (!there) {
            V way = goal;
            // Around the body, never through it.
            if (far > .1 && far < near + 1.6 && from.unit().dot(back) < .8) {
                V round = V.UP.cross(from.unit());
                way = round.mul(round.dot(back) < 0 ? -1 : 1).add(from.unit().mul((near + .15 - far) * .9));
            }
            if (run(shade, way.unit(), Math.min(SPEED, goal.length()))) hunter.stuck = 0;
            else if (++hunter.stuck > PATIENCE) { hunter.stuck = 0; LivingEntity next = other(hunter, target); if (next != null) { take(hunter, next); return; } }
        }
        if (flat(foe.sub(shade.at)).length() > .1 && (there || far < near + 1)) shade.facing = flat(foe.sub(shade.at)).unit();
        if (age < hunter.next || hunter.stabs >= most || far > near + .5 || Math.abs(foe.y() - shade.at.y()) > 2.4) return;
        // A double that is busy with another order, or still on its way round, waits a little.
        boolean behind = AssassinSeries.behind(target, new Location(feet.getWorld(), shade.at.x(), shade.at.y(), shade.at.z()));
        if ((!behind || shade.busy()) && ++hunter.waited < PATIENCE) return;
        hunter.waited = 0;
        if (!targeting.clear(new Location(feet.getWorld(), shade.at.x(), shade.at.y() + 1.2, shade.at.z()), Targeting.chest(target))) return;
        hunter.next = age + pause; hunter.stabs++;
        stab.at(hunter.item, target, (int) on(target));
    }
    private static V flat(V way) { return new V(way.x(), 0, way.z()); }
    private boolean run(Shade shade, V way, double length) {
        Location at = new Location(source.getWorld(), shade.at.x(), shade.at.y(), shade.at.z()), chest = at.clone().add(0, 1.2, 0);
        for (double turn : DETOURS) {
            V step = VfxMath.rotate(way, V.UP, turn).mul(length);
            Location next = targeting.ground(at.clone().add(step.x(), .1, step.z()), 1, 3);
            if (next == null || !targeting.clear(chest, next.clone().add(0, 1.2, 0))) continue;
            shade.at = VisualStage.v(next); shade.facing = step.unit();
            return true;
        }
        return false;
    }

    /** The order itself: a flat sliver of shadow darts from every double to its prey and closes around its feet. */
    static final class Loose implements Effect {
        static final int REACH = 7;
        private final List<V[]> ways;
        /** Pairs of places, measured from where the effect is shown. */
        Loose(List<V[]> ways) { this.ways = ways.subList(0, Math.min(5, ways.size())); }
        @Override public int duration() { return REACH + 16; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < ways.size(); i++) {
                V from = ways.get(i)[0].add(new V(0, .05 + i * .006, 0)), to = ways.get(i)[1].add(new V(0, .05 + i * .006, 0)), way = to.sub(from);
                double t = age - i, head = smooth(span(t, 0, REACH)), tail = in(span(t, 2, REACH + 1));
                if (way.length() > .5 && head - tail > .02) {
                    V a = from.lerp(to, tail), b = from.lerp(to, head), side = V.UP.cross(way).unit().mul(.09);
                    c.model(i * 10, Figure.SKIN, a.lerp(b, .5), new V(.30, .02, b.sub(a).length()), VfxMath.Quat.look(way, V.UP));
                    c.beam(i * 10 + 1, Figure.EYES, a.lerp(b, .6).add(side), b.add(side), .035);
                }
                double close = out(span(t, REACH, REACH + 6)), gone = in(span(t, REACH + 7, REACH + 14));
                if (close <= 0 || gone >= 1) continue;
                V start = way.length() < .1 ? V.FORWARD : way.unit().mul(-1);
                for (int half = 0; half < 2; half++)
                    crescent(c, i * 10 + 2 + half * 4, half == 0 ? Figure.SKIN : Figure.PLATE, to, V.UP, VfxMath.rotate(start, V.UP, half * Math.PI + 1.6 * close), 1.6 - .7 * close, 60 + 110 * close, 4, .26 * (1 - gone));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.illusioner.prepare_mirror", .6f, 1.7f); c.sound(Layer.BODY, "entity.phantom.flap", .6f, .8f); }
        }
    }
}
