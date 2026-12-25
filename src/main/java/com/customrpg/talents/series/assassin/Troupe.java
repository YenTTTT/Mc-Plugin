package com.customrpg.talents.series.assassin;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Everything the standing doubles of one player do, in a single effect: the body that stood still is the very same
 * body that jumps. It also draws the short wounds where blows land, so a fast fight never runs out of effects.
 */
final class Troupe extends TrackedEffect {
    static final int PLAIN = 0, BACK = 1, AMBUSH = 2;
    /** Where a blow landed, in which direction, and how bad it was. */
    static final class Cut {
        final V at, way; final int kind; int began = -1, place;
        Cut(V at, V way, int kind) { this.at = at; this.way = way.length() < 1e-4 ? V.FORWARD : way.unit(); this.kind = kind; }
    }
    private static final int PLACES = 10, CUTS = 6, FOLD = 6, BODY = 12;
    private final List<Shade> shades; private final List<Cut> cuts;
    private final Map<Shade, Integer> places = new IdentityHashMap<>();
    private int used;

    /** A phase of 1 on the anchor puts poison on every blade. */
    static final int COATED = 1;
    Troupe(Anchor anchor, List<Shade> shades, List<Cut> cuts) { super(anchor, 5800, 6); this.shades = shades; this.cuts = cuts; }
    @Override public V direction() { return V.FORWARD; }
    @Override public int modelBudget() { return 64; }
    @Override public double extent() { return 32; }

    @Override protected void draw(int age, double closing, Canvas c) {
        used = 0;
        for (var all = shades.iterator(); all.hasNext(); ) {
            Shade shade = all.next();
            if (!places.containsKey(shade)) { int free = 0; while (places.containsValue(free)) free++; if (free < PLACES) places.put(shade, free); else continue; }
            if (!act(c, places.get(shade) * BODY, shade, age, closing)) { places.remove(shade); all.remove(); }
        }
        boolean heard = false;
        while (cuts.size() > CUTS) cuts.removeFirst();
        for (var all = cuts.iterator(); all.hasNext(); ) {
            Cut cut = all.next();
            if (cut.began < 0) { cut.place = free(); cut.began = age; if (!heard) sound(c, cut); heard = true; }
            if (age - cut.began > (cut.kind == PLAIN ? 5 : 9)) { all.remove(); continue; }
            wound(c, 200 + cut.place * 4, cut, age - cut.began);
        }
    }
    private int free() {
        for (int place = 0; ; place++) { int wanted = place; if (cuts.stream().noneMatch(cut -> cut.began >= 0 && cut.place == wanted)) return place; }
    }
    private V place(V at) { return at.sub(anchor.at()); }

    /** False when the double is gone for good. */
    private boolean act(Canvas c, int slot, Shade s, int age, double closing) {
        V home = place(s.at);
        if (s.born < 0) {
            s.born = age;
            c.soundAt(Layer.BODY, home, "entity.illusioner.mirror_move", .35f, 1.5f);
            for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, polar(i, .1), .03), home.add(new V(0, .1, 0)));
        }
        if (s.began < 0) s.began = age;
        int t = age - s.born, a = age - s.began;
        if (s.act == Shade.Act.THROUGH) return through(c, slot, s, home, a);
        double open = pop(span(t, 0, FOLD)), tall = 1 + .35 * (1 - out(span(t, 0, FOLD)));
        if (s.gone) {
            if (s.ended < 0) s.ended = age;
            double out = in(span(age - s.ended, 0, FOLD));
            open *= 1 - out; tall += .4 * out;
            if (out >= 1) return false;
        }
        open *= 1 - closing;
        // While its owner still stands in it, it lies flat at their feet instead of blocking their eyes.
        double apart = Math.hypot(home.x(), home.z());
        if (apart < 1.5 && Math.abs(home.y()) < 2) {
            double rise = smooth(span(apart, .75, 1.5));
            if (rise < 1 && used < 60) { c.model(slot + 11, Look.sheet(0xA0000000), home.add(new V(0, .03, 0)), .95 * (1 - rise) * Math.min(1, open) + .01, flat(age * .02)); used++; }
            tall *= .4 + .6 * rise; open *= rise;
        }
        // Near its end the double wears thin.
        if (s.left < .2) open *= .75 + .25 * s.left / .2 + .10 * Math.sin(age * 1.1);
        if (s.act == Shade.Act.LUNGE && s.goal != null && a < 15) { lunge(c, slot, s, home, a, open, tall, age); return true; }
        double[] pose = Figure.READY; double speed = 0;
        if (s.act == Shade.Act.THROW) {
            pose = a < 3 ? Figure.mix(Figure.READY, Figure.COCK, out(span(a, 0, 3))) : a < 6 ? Figure.mix(Figure.COCK, Figure.TOSS, out(span(a, 2, 5))) : Figure.mix(Figure.TOSS, Figure.READY, smooth(span(a, 7, 15)));
            speed = .5 * swell(span(a, 2, 10));
            V to = s.goal.sub(s.at);
            if (Math.hypot(to.x(), to.z()) > .2) s.facing = new V(to.x(), 0, to.z()).unit();
        }
        if (s.act == Shade.Act.STAB && s.goal != null) {
            V to = s.goal.sub(s.at);
            if (Math.hypot(to.x(), to.z()) > .2) s.facing = new V(to.x(), 0, to.z()).unit();
            pose = a < Shade.STAB ? Figure.mix(Figure.READY, Figure.COCK, out(span(a, 0, 2))) : Figure.mix(Figure.STRIKE, Figure.READY, smooth(span(a, 5, 11)));
            speed = .8 * swell(span(a, 1, 8));
            home = home.add(s.facing.mul(.45 * swell(span(a, Shade.STAB - 1, 9))));
            if (a == 0) c.soundAt(Layer.BODY, home, "entity.phantom.flap", .25f, 2);
        } else home = running(c, s, home, age);
        if (s.act == Shade.Act.STAND && s.pace > .05) { pose = Figure.mix(Figure.READY, Figure.run(s.stride), Math.min(1, s.pace)); speed = s.pace; }
        if (a >= (s.act == Shade.Act.STAB ? 11 : 15)) s.act = Shade.Act.STAND;
        body(c, slot, home, s.facing, pose, open, tall, speed, s.left < .22, age + (int) (s.seed & 63));
        return true;
    }
    /** How a double looks that is moving over the ground: how fast, which leg is in front, and dust under its feet. */
    private V running(Canvas c, Shade s, V home, int age) {
        double step = s.seen == null || !s.hunting ? 0 : s.at.sub(s.seen).length();
        s.seen = s.at;
        s.pace += (Math.min(1, step / Pack.SPEED) - s.pace) * .5; s.stride += Math.min(1, step) * 1.9;
        if (s.pace > .4 && age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SMOKE), home.add(new V(0, .1, 0)));
        return s.pace < .05 ? home : home.add(new V(0, .09 * s.pace * Math.abs(Math.sin(s.stride)), 0));
    }
    /** Out in four ticks, a cut, then it folds up at the enemy and unfolds at home. */
    private void lunge(Canvas c, int slot, Shade s, V home, int a, double open, double tall, int age) {
        V goal = place(s.goal), way = goal.sub(home).length() < .1 ? s.facing : goal.sub(home).unit(), stop = goal.sub(way.mul(.95));
        s.facing = new V(way.x(), 0, way.z()).length() < .01 ? s.facing : new V(way.x(), 0, way.z()).unit();
        if (a == 0) c.soundAt(Layer.BODY, home, "entity.phantom.flap", .35f, 1.8f);
        if (a <= Shade.LUNGE + 3) {
            double go = in(span(a, 0, Shade.LUNGE)), leave = in(span(a, Shade.LUNGE + 1, Shade.LUNGE + 4));
            V at = home.lerp(stop, go).add(new V(0, .35 * swell(go), 0));
            body(c, slot, at, s.facing, a < Shade.LUNGE ? Figure.mix(Figure.COCK, Figure.DASH, span(a, 0, 2)) : Figure.mix(Figure.DASH, Figure.STRIKE, out(span(a, Shade.LUNGE - 1, Shade.LUNGE + 1))), open * (1 - leave), tall + .3 * leave, 1, age);
            streaks(c, slot + 9, home, at, 1 - span(a, 3, 8));
            return;
        }
        double back = out(span(a, Shade.LUNGE + 4, Shade.LUNGE + 10));
        body(c, slot, home, s.facing, Figure.mix(Figure.BOWED, Figure.READY, back), open * back, tall + .3 * (1 - back), 0, age);
    }
    private boolean through(Canvas c, int slot, Shade s, V home, int a) {
        V goal = place(s.goal), way = goal.sub(home).length() < .1 ? s.facing : goal.sub(home).unit();
        int end = Shade.THROUGH + 8;
        if (a >= end) return false;
        if (a == 0) { c.soundAt(Layer.IMPACT, home, "entity.phantom.flap", .5f, 1.6f); c.soundAt(Layer.BODY, home, "item.trident.throw", .35f, 1.9f); }
        V at = a <= Shade.THROUGH ? home.lerp(goal, in(span(a, -1, Shade.THROUGH))) : goal.add(way.mul(3.2 * out(span(a, Shade.THROUGH, end))));
        double gone = in(span(a, Shade.THROUGH + 3, end));
        body(c, slot, at, way, a < Shade.THROUGH ? Figure.DASH : Figure.mix(Figure.STRIKE, Figure.PROUD, smooth(span(a, Shade.THROUGH + 1, end))), 1 - gone, 1 + .4 * gone, 1 - gone, a);
        streaks(c, slot + 9, home.lerp(goal, span(a, 2, 9)), at, 1 - span(a, 5, end));
        return true;
    }
    private void body(Canvas c, int slot, V at, V facing, double[] pose, double open, double tall, double speed, int age) { body(c, slot, at, facing, pose, open, tall, speed, false, age); }
    private void body(Canvas c, int slot, V at, V facing, double[] pose, double open, double tall, double speed, boolean worn, int age) {
        if (used + Figure.PARTS > 60 || open < .04) return;
        Figure.draw(c, slot, at, facing, pose, open, tall, speed, true, worn, anchor.phase == COATED ? VenomVfx.FRESH : Figure.STEEL, age);
        used += Figure.PARTS;
    }
    /** Two thin threads of shadow between where it was and where it is. */
    private void streaks(Canvas c, int slot, V from, V to, double life) {
        if (life <= 0 || used > 50 || to.sub(from).length() < .5) return;
        c.beam(slot, Figure.CLOTH, from.add(new V(0, 1.25, 0)), to.add(new V(0, 1.1, 0)), .14 * life);
        c.beam(slot + 1, Figure.SKIN, from.add(new V(0, .6, 0)), to.add(new V(0, .7, 0)), .07 * life);
        used += 2;
    }
    private static V polar(int i, double y) { return VfxMath.polar(1, i * Math.PI / 3, y); }

    private void wound(Canvas c, int slot, Cut cut, int t) {
        V at = place(cut.at);
        if (used > 58) return;
        if (cut.kind == PLAIN) {
            // A nick: one pale line across the body.
            V across = cut.way.cross(V.UP).length() < .05 ? new V(1, 0, 0) : cut.way.cross(V.UP).unit();
            V line = across.mul(.75).add(new V(0, (cut.place % 2 == 0 ? .5 : -.5), 0));
            c.beam(slot, Figure.STEEL, at.sub(line.mul(out(span(t, -1, 2)))), at.add(line), .05 * (1 - in(span(t, 1, 6))) + .004);
            used++;
            return;
        }
        boolean deep = cut.kind == AMBUSH;
        double reach = (deep ? 2.3 : 1.25), push = out(span(t, -1, 2)), thin = 1 - in(span(t, 2, 10));
        // A blade in from the back and out at the front, with a red core that stays a moment longer.
        c.beam(slot, Figure.STEEL, at.sub(cut.way.mul(reach * (1 - span(t, 2, 8)))), at.add(cut.way.mul(reach * push)), (deep ? .07 : .05) * thin + .004);
        c.beam(slot + 1, Figure.EYES, at.sub(cut.way.mul(reach * .45)), at.add(cut.way.mul(reach * .62 * push)), (deep ? .15 : .11) * thin + .004);
        used += 2;
        if (deep) {
            V side = cut.way.cross(V.UP).length() < .05 ? new V(1, 0, 0) : cut.way.cross(V.UP).unit();
            c.beam(slot + 2, Figure.STEEL, at.sub(side.mul(1.5 * push)).add(new V(0, 1.1 * push, 0)), at.add(side.mul(1.5 * push)).sub(new V(0, 1.1 * push, 0)), .12 * thin + .004);
            c.beam(slot + 3, Figure.STEEL, at.sub(side.mul(1.5 * push)).sub(new V(0, 1.1 * push, 0)), at.add(side.mul(1.5 * push)).add(new V(0, 1.1 * push, 0)), .06 * thin + .004);
            used += 2;
        }
        if (t == 0) burst(c, Layer.IMPACT, deep ? ParticleKind.MAGIC_CRIT : ParticleKind.CRIT, at, deep ? 18 : 7, .28);
    }
    private static void sound(Canvas c, Cut cut) {
        if (cut.kind == PLAIN) return;
        c.sound(Layer.IMPACT, "entity.player.attack.crit", cut.kind == AMBUSH ? .9f : .45f, cut.kind == AMBUSH ? .8f : 1.5f);
        if (cut.kind == AMBUSH) c.sound(Layer.IMPACT, "item.trident.hit", .7f, 1.4f);
    }
}
