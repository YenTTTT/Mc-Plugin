package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The ground grows horns. */
final class DemonVfx {
    private DemonVfx() {}
    private static final Look NETHER = Look.block("nether_bricks"), HORN = Look.block("red_nether_bricks"), FIRE = Look.block("fire");

    /** Three rings of horns, one after the other from the inside out. */
    static final class Horns implements Effect {
        static final int FIRST = 5, NEXT = 4, RINGS = 3;
        private static final int[] COUNT = {4, 6, 8};
        private static final double[] LEAN = {.62, .16, -.55}, SHARE = {.42, .34, .3}, WIDE = {1, .66, .34};
        private final double radius;
        Horns(double radius) { this.radius = radius; }
        @Override public int duration() { return 42; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            if (age < FIRST) {
                circle(c, Layer.WARNING, Paint.dust(age % 2 == 0 ? 0xFF7A1E : 0xB8322A, 1.5f), new V(0, .06, 0), V.UP, radius * (1 - age / (double) FIRST) + .4, 30, age);
                if (age == 0) { c.sound(Layer.WARNING, "block.respawn_anchor.charge", .7f, .6f); c.sound(Layer.WARNING, "entity.blaze.burn", .8f, .6f); }
            }
            int slot = 0;
            for (int ring = 0; ring < RINGS; ring++) {
                int start = FIRST + ring * NEXT;
                double reach = radius * (ring + .78) / RINGS, up = pop(span(age, start, start + 4)), gone = in(span(age, start + 15, start + 25));
                for (int i = 0; i < COUNT[ring]; i++, slot += 3) {
                    double a = (i + ring * .37) * Math.PI * 2 / COUNT[ring] + .1 * jitter(c.seed(), slot), long_ = (1.5 + .5 * ring) * (.85 + .3 * noise(c.seed(), slot)) * up, thick = (.46 + .08 * ring) * Math.min(1, up);
                    if (age < start || long_ < .03 || gone > .97) continue;
                    V at = VfxMath.polar(reach, a, -.12 - gone * long_ * 1.1), face = VfxMath.polar(1, a, 0);
                    // Thick and leaning outward at the root, thin and turned back inward at the tip, as horns are.
                    for (int k = 0; k < 3; k++) {
                        V way = VfxMath.polar(LEAN[k], a, 1).unit(); double part = long_ * SHARE[k];
                        c.model(slot + k, k == 0 ? NETHER : k == 2 && age < start + 11 ? MAGMA : HORN, at.add(way.mul(part * .5)), new V(thick * WIDE[k], part * 1.16, thick * WIDE[k]), orient(way, face));
                        at = at.add(way.mul(part));
                    }
                }
                if (age == start) {
                    circle(c, Layer.IMPACT, Paint.moving(ParticleKind.FLAME, V.UP, .16), new V(0, .2, 0), V.UP, reach, 14 + 10 * ring, 0);
                    circle(c, Layer.BODY, Paint.of(ParticleKind.LAVA), new V(0, .3, 0), V.UP, reach, 4 + 2 * ring, 1);
                    c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", .8f, .9f - .15f * ring); c.sound(Layer.IMPACT, "block.nether_bricks.break", 1f, .7f - .08f * ring);
                }
            }
            for (int i = 0; i < 4; i++) {
                int lit = FIRST + 2 + NEXT * (i % 3);
                double size = pop(span(age, lit, lit + 4)) * (1 - in(span(age, lit + 12, lit + 22))) * (.85 + .2 * Math.sin(age * .5 + i));
                if (size > .05) c.model(56 + i, FIRE, VfxMath.polar(radius * (.3 + .28 * (i % 3)), i * 2.2, size / 2), size, Quat.axis(V.UP, i + age * .05));
            }
            if (age == FIRST + 2 * NEXT) c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .5f);
        }
    }

    /** A hand burnt into the one who touched him. */
    static final class Palm extends TrackedEffect {
        private final double half;
        Palm(Anchor chest, double half) { super(chest, 18, 8); this.half = half + .06; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 4)) * (1 - in(closing)); Look hot = closing < .4 ? MAGMA : HORN;
            if (size < .03) return;
            V palm = new V(0, 0, half);
            c.model(0, hot, palm, new V(.26, .24, .07).mul(size), Quat.IDENTITY);
            for (int i = 0; i < 4; i++) { double a = (i - 1.5) * .24; c.model(1 + i, hot, palm.add(new V(Math.sin(a) * .3, Math.cos(a) * .27 - .01, 0).mul(size)), new V(.055, .22 - .03 * Math.abs(i - 1.4), .06).mul(size), Quat.axis(V.FORWARD, -a)); }
            c.model(5, hot, palm.add(new V(.2, .0, 0).mul(size)), new V(.06, .18, .06).mul(size), Quat.axis(V.FORWARD, -1));
            if (age == 0) { c.sound(Layer.IMPACT, "block.lava.extinguish", .5f, 1.5f); for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SMALL_FLAME, scatter(c.seed(), i).add(V.FORWARD), .06), palm); }
        }
    }
    /** Low flames where he has run. They leave the last step free, so that he does not look through them. */
    static final class Line extends TrackedEffect {
        private static final int SHOWN = 44;
        private final FireLine line;
        Line(Anchor start, FireLine line, int ticks) { super(start, ticks, 8); this.line = line; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 48; }
        @Override protected void draw(int age, double closing, Canvas c) {
            List<V> points = line.points(); V last = points.isEmpty() ? null : points.getLast();
            for (int i = Math.max(0, points.size() - SHOWN * 2); i < points.size(); i++) {
                int id = line.gone() + i; V at = points.get(i).sub(anchor.at());
                if (id % 2 != 0 || at.length() > 30 || points.get(i).sub(last).length() < 1.1) continue;
                double tall = (.5 + .14 * Math.sin(age * .6 + id) + .16 * noise(c.seed(), id)) * (1 - in(closing));
                if (tall < .04) continue;
                c.model(id % 900, FIRE, at.add(new V(.08 * jitter(c.seed(), id), tall / 2 - .02, .08 * jitter(c.seed(), id + 500))), new V(.5, tall, .5), Quat.axis(V.UP, id * .7));
                if ((age + id) % 12 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .03), at.add(new V(0, .3, 0)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.firecharge.use", .7f, .7f); c.sound(Layer.IMPACT, "entity.blaze.ambient", .5f, .6f); }
            if (closing == 0 && age % 14 == 7) c.sound(Layer.BODY, "block.fire.ambient", .8f, 1.1f);
        }
    }
    /** What he has drawn fills with embers from the edge inward, and when they meet in the middle everything goes up. The points are seen from the middle. */
    static final class Ring implements Effect {
        static final int FILL = 9;
        private static final int RIM = 14;
        private static final double[] LEVEL = {.98, .66, .34}; private static final int[] SKIP = {1, 1, 2};
        private final V[] rim = new V[RIM]; private final double reach;
        Ring(List<V> ring) {
            // Even steps along the edge, whatever the pace of the runner was.
            double way = 0, whole = 0; for (int i = 0; i < ring.size(); i++) whole += ring.get(i).sub(ring.get((i + 1) % ring.size())).length();
            int next = 0;
            for (int i = 0; i < ring.size() && next < RIM; i++) {
                V a = ring.get(i), b = ring.get((i + 1) % ring.size()); double step = b.sub(a).length();
                while (next < RIM && way + step >= whole * next / RIM - 1e-9) { rim[next] = a.lerp(b, step < 1e-9 ? 0 : Math.clamp((whole * next / RIM - way) / step, 0, 1)); next++; }
                way += step;
            }
            while (next < RIM) rim[next++] = ring.getLast();
            double most = 0; for (V point : rim) most += point.length() / RIM;
            reach = most;
        }
        @Override public int duration() { return FILL + 26; }
        @Override public int modelBudget() { return 60; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            int slot = 0; double gone = in(span(age, FILL + 13, FILL + 25));
            for (int level = 0; level < LEVEL.length; level++) for (int i = 0; i < RIM; i += SKIP[level], slot++) {
                double lit = FILL * (1 - LEVEL[level]) / (1 - LEVEL[2]) - 1.5, up = pop(span(age, lit, lit + 3)) * (1 - gone);
                if (rim[i].length() > 30 || up < .03) continue;
                V at = rim[i].mul(LEVEL[level]); double wide = Math.min(1.5, reach * LEVEL[level] * 6.28 / RIM * SKIP[level] * 1.02);
                Look look = age < FILL + 5 + i % 3 * 2 ? MAGMA : NETHER;
                c.model(slot, look, new V(at.x(), rim[i].y() * LEVEL[level] + .02, at.z()), new V(wide, .14 + .1 * noise(c.seed(), slot), Math.max(.4, reach * .3)).mul(up), Quat.axis(V.UP, Math.atan2(at.x(), at.z())));
            }
            // One tall flame in the heart of it and low ones around, so that whoever stands at the edge sees past them.
            for (int i = 0; i < 9; i++) {
                double from = i == 0 ? 0 : i < 4 ? .3 : .55; int start = FILL + (i == 0 ? 0 : i < 4 ? 1 : 2);
                double tall = (i == 0 ? 3.4 : i < 4 ? 1.5 : .8) * Math.min(1.2, .55 + reach * .16) * pop(span(age, start - 1, start + 2)) * (1 - smooth(span(age, start + 3, start + 9)));
                if (tall < .06) continue;
                V at = VfxMath.polar(reach * from, i * 2.09 + (i < 4 ? 0 : .5) * i, 0); double wide = Math.min(1.2, .5 + reach * .17) * (i == 0 ? 1.1 : .85);
                c.model(slot + i, FIRE, at.add(new V(0, tall / 2, 0)), new V(wide, tall, wide), Quat.axis(V.UP, i + age * .12));
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.respawn_anchor.charge", .8f, .8f); c.sound(Layer.WARNING, "item.firecharge.use", .8f, .5f); }
            if (age < FILL && age % 2 == 0) for (V point : rim) if (point.length() < 30) c.point(Layer.WARNING, Paint.moving(ParticleKind.FLAME, point.mul(-1), .12), point.mul(1 - .7 * age / FILL).add(new V(0, .25, 0)));
            if (age == FILL) {
                c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .7f); c.sound(Layer.IMPACT, "entity.blaze.shoot", 1f, .5f); c.sound(Layer.IMPACT, "entity.ghast.shoot", .5f, .5f);
                circle(c, Layer.IMPACT, Paint.moving(ParticleKind.FLAME, V.UP, .3), new V(0, .3, 0), V.UP, reach * .6, 24, 0); circle(c, Layer.BODY, Paint.of(ParticleKind.LAVA), new V(0, .5, 0), V.UP, reach * .4, 8, .3);
            }
        }
    }
    /** The line leaps up, from his heels back to where it began. */
    static final class Flare implements Effect {
        static final int HIT = 3;
        private final List<V> line;
        Flare(List<V> line) { this.line = line; }
        @Override public int duration() { return 22; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 50; }
        @Override public void frame(int age, Canvas c) {
            int drawn = 0;
            for (int i = line.size() - 1; i >= 0 && drawn < 48; i -= 2) {
                V at = line.get(i); double t = age - HIT * (1 - i / (double) line.size()) * 1.4 + 1, tall = 1.75 * pop(span(t, 0, 3)) * (1 - smooth(span(t, 6, 17))) * (.8 + .4 * noise(c.seed(), i));
                if (at.length() > 30 || tall < .05) continue;
                boolean spine = i % 6 < 2; double wide = at.length() < 1.3 ? .35 : .75;
                c.model(drawn++, spine ? MAGMA : FIRE, at.add(new V(0, spine ? tall * .3 : tall / 2, 0)), spine ? new V(.22, tall * .9, .22) : new V(wide, at.length() < 1.3 ? tall * .4 : tall, wide), Quat.axis(V.UP, i * .7).mul(Quat.axis(LEFT, spine ? .3 * jitter(c.seed(), i) : 0)));
                if (age == HIT) c.point(Layer.IMPACT, Paint.moving(ParticleKind.FLAME, V.UP, .2), at.add(new V(0, .4, 0)));
            }
            if (age == 0) c.sound(Layer.IMPACT, "entity.blaze.shoot", .9f, .8f);
            if (age == HIT) { c.sound(Layer.IMPACT, "item.firecharge.use", 1f, .5f); c.sound(Layer.IMPACT, "block.lava.extinguish", .4f, .6f); }
        }
    }
    /** What is left of him flies into the other one. */
    static final class Slip implements Effect {
        private final V to;
        Slip(V to) { this.to = to; }
        @Override public int duration() { return 12; }
        @Override public void frame(int age, Canvas c) {
            V from = new V(0, 1, 0), away = to.sub(from), across = V.UP.cross(away).unit();
            for (int i = 0; i < 6; i++) {
                double t = smooth(span(age, i * .7, 5 + i * .9)), size = .36 * (1 - .06 * i) * (1 - .75 * t); double bend = (i % 2 == 0 ? 1 : -1) * (.4 + .12 * i);
                if (t >= 1 || age == 0 && i > 2) continue;
                c.model(i, i % 3 == 0 ? MAGMA : i % 3 == 1 ? NETHER : HORN, VfxMath.bezier(from.add(new V(0, .1 * i - .4, 0)), from.add(across.mul(bend)).add(away.mul(.3)), to.add(across.mul(-bend * .5)).sub(away.mul(.2)), to, t), new V(size, size, size * 1.7), Quat.look(away).mul(Quat.axis(V.FORWARD, age * .5 + i)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .8f, .6f); c.sound(Layer.IMPACT, "entity.blaze.burn", .7f, .5f); for (int i = 0; i < 10; i++) c.point(Layer.BODY, Paint.of(ParticleKind.LARGE_SMOKE), new V(.3 * jitter(c.seed(), i), .3 + .13 * i, .3 * jitter(c.seed(), i + 20))); }
        }
    }
    /** The host has grown horns. They grow with the time, and its eyes glow. */
    static final class Horned extends TrackedEffect {
        private final double wide, tall;
        Horned(Anchor host, double width, double height, int ticks) { super(host, ticks + 6, 4); wide = Math.clamp(width, .5, 3); tall = height; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 5, 11)) * (.75 + .45 * anchor.value) * (1 - in(closing)), head = Math.min(.6, wide) * .5 + (wide > 1 ? wide * .18 : 0), shake = .03 * Math.sin(age * 2.1) * anchor.value;
            if (size < .03) return;
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 5; V at = side(s, head * .7, tall - .08, 0), way = side(s, 1, .45, -.1).unit(); double part = .34 * size * Math.max(1, wide * .8);
                for (int i = 0; i < 3; i++) {
                    c.model(k + i, i == 2 ? MAGMA : i == 1 ? HORN : NETHER, at.add(way.mul(part * .5)), new V(part * (.5 - .13 * i), part * 1.1, part * (.5 - .13 * i)), Quat.stand(way.add(new V(shake, 0, 0))));
                    at = at.add(way.mul(part * .92)); way = way.add(side(s, -.55, .5, .25)).unit();
                }
                c.model(k + 3, GLOW, side(s, head * .45, tall - .27, head + .04), new V(.12, .07, .04).mul(Math.max(1, wide * .8) * Math.min(1, size)), Quat.axis(V.FORWARD, s * .35));
                // Fingers over the shoulder: he is holding on inside.
                c.model(k + 4, HORN, side(s, wide * .55, tall * .72, .08), new V(.12, .3, .3).mul(Math.min(1, size) * Math.max(1, wide * .7)), Quat.axis(LEFT, .3));
            }
            if (age % 5 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .04), new V(.4 * wide * jitter(c.seed(), age), tall * noise(c.seed(), age + 3), .4 * wide * jitter(c.seed(), age + 7)));
            if (age == 6) c.sound(Layer.IMPACT, "entity.zoglin.angry", .6f, .7f);
            if (age > 10 && age % Math.max(5, 13 - (int) (8 * anchor.value)) == 0) c.sound(Layer.BODY, "entity.warden.heartbeat", .8f, 1.2f + .5f * (float) anchor.value);
        }
    }
    /** Three claws across somebody's chest. */
    static final class Claws implements Effect {
        @Override public int duration() { return 9; }
        @Override public void frame(int age, Canvas c) {
            double cut = out(span(age, -1, 3)), gone = in(span(age, 3, 9));
            for (int i = 0; i < 3; i++) {
                V top = new V(.5 - .3 * i, .5, -.38), low = new V(.1 - .3 * i, -.55, -.38), end = top.lerp(low, cut), from = top.lerp(low, gone);
                if (end.sub(from).length() > .03) c.model(i, i == 1 ? MAGMA : HORN, from.lerp(end, .5), new V(.09, end.sub(from).length(), .05), Quat.stand(end.sub(from)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.ravager.attack", .5f, 1.4f); burst(c, Layer.IMPACT, ParticleKind.SMALL_FLAME, new V(0, 0, -.35), 6, .12); }
        }
    }
    /** Two hands tear the host open and somebody climbs out. It looks at the one who was inside. */
    static final class Burst implements Effect {
        static final double REACH = 2.5;
        private final double wide;
        Burst(double width) { wide = Math.clamp(width, .6, 2.4); }
        @Override public int duration() { return 22; }
        @Override public int modelBudget() { return 40; }
        @Override public void frame(int age, Canvas c) {
            double tear = out(span(age, -1, 3)), gone = in(span(age, 9, 20)), big = .8 + .3 * wide;
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 5; if (gone > .95) continue;
                V palm = side(s, (.15 + 1.05 * tear) * big, .1 + .35 * tear, .1 - .5 * gone);
                c.model(k, HORN, palm, new V(.24, .42, .36).mul(big * (1 - gone)), Quat.axis(V.FORWARD, -s * .5 * tear));
                for (int f = 0; f < 4; f++) {
                    V root = palm.add(new V(s * .08, (.2 - .13 * f) * big, .1)), way = side(s, .8, .75 - .5 * f, .35).unit(); double long_ = (.5 - .06 * f) * big * tear * (1 - gone);
                    if (long_ > .03) c.model(k + 1 + f, f == 0 ? MAGMA : NETHER, root.add(way.mul(long_ * .5)), new V(.12 * big, long_, .12 * big), Quat.stand(way));
                }
            }
            blast(c, 10, 7, V.ZERO, .75 * big, span(age, 0, 14), GLOW, MAGMA, HORN, NETHER);
            debris(c, 20, HORN, 7, V.ZERO, .16, .34, age, .2 * (1 - span(age, 12, 21)) + .01);
            if (age == 0) {
                circle(c, Layer.IMPACT, Paint.dust(0xFF7A1E, 1.4f), new V(0, -.6, 0), V.UP, REACH, 32, 0); wave(c, Layer.IMPACT, ParticleKind.FLAME, V.ZERO, 18, .22);
                c.sound(Layer.IMPACT, "entity.generic.explode", .6f, 1f); c.sound(Layer.IMPACT, "entity.zoglin.angry", .8f, .6f); c.sound(Layer.IMPACT, "block.nether_bricks.break", 1f, .5f);
            }
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "demon_burst" -> Timeline.of(46).add(0, new Statue(hero, 46)).add(0, new Horns(5));
            case "demon_circle" -> {
                Anchor start = new Anchor(V.ZERO); FireLine line = new FireLine(); V dummy = new V(0, 0, 3); List<V> ring = new ArrayList<>(); for (int i = 0; i < 40; i++) ring.add(lap(i, 40).sub(dummy));
                yield Timeline.of(140).each(age -> {
                    int run = age < 90 ? age : age - 90;
                    if (age == 58 || age == 125) line.clear();
                    if (run <= 58 && (age < 90 || run <= 34)) { hero.move(lap(run, 58)); if (run < 58 && age != 125) line.add(hero.at()); }
                }).add(0, new Statue(hero, 140)).add(0, new Dummy(140), dummy).add(0, new Line(start, line, 138)).add(58, new Ring(ring), dummy)
                        .add(124, new Flare(laps(34)), lap(34, 58));
            }
            case "demon_possess" -> {
                V host = new V(0, 0, 4), chest = new V(0, 1, 4), prey = new V(1.7, 0, 4.2), out = new V(-.6, 0, 2.2); Anchor body = new Anchor(host).turn(new V(0, 0, -1));
                yield Timeline.of(90).each(age -> { if (age == 2) hero.end(); body.value = Math.min(1, age / 50.0); if (age == 14) body.turn(new V(1, 0, .1)); if (age == 52) body.end(); })
                        .add(0, new Statue(hero, 90)).add(52, new Statue(new Anchor(out), 38), out).add(0, new Dummy(90), host).add(0, new Dummy(90), prey).add(2, new Slip(chest)).add(4, new Horned(body, .6, 1.95, 50), host)
                        .add(18, new Claws(), prey.add(new V(0, 1, 0)), new V(1, 0, 0)).add(32, new Claws(), prey.add(new V(0, 1, 0)), new V(1, 0, 0)).add(52, new Burst(.6), chest, new V(0, 0, -1));
            }
            default -> null;
        };
    }
    /** Where the stone hero is on his way around the dummy. */
    private static V lap(int step, int steps) { double a = Math.PI * 2 * step / steps; return new V(-3 * Math.sin(a), 0, 3 - 3 * Math.cos(a)); }
    private static List<V> laps(int steps) { List<V> line = new ArrayList<>(); for (int i = 0; i <= steps; i += 2) line.add(lap(i, 58).sub(lap(steps, 58))); return line; }
}
