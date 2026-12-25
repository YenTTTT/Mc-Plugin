package com.customrpg.talents.series.light;

import com.customrpg.talents.runtime.TalentRuntime.Preview;
import com.customrpg.talents.runtime.TalentRuntime.Stand;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Light is architecture: quartz and lamps held in gold frames, thin exact lines, and large surfaces that stay almost clear. */
final class LightVfx {
    private LightVfx() {}
    static final Look QUARTZ = Look.block("quartz_pillar[axis=y]").light(13), RAIL = Look.block("quartz_pillar[axis=z]").light(13), STONE = Look.block("smooth_quartz").light(12),
            LAMP = Look.block("sea_lantern"), WARM = Look.block("ochre_froglight[axis=y]"), GOLD = Look.block("gold_block").light(9), GLASS = Look.block("white_stained_glass");
    private static final int PALE = 0xFFF1C4, GILT = 0xE8B64A;
    private static final V LEFT = new V(1, 0, 0);
    /** Turns a cube so that it stands on one corner. */
    private static final Quat CORNER = Quat.between(new V(1, 1, 1).unit(), V.UP);

    private static V up(double y) { return new V(0, y, 0); }
    /** An upright, see-through sheet standing on a line. */
    private static void curtain(Canvas c, int slot, int argb, V a, V b, double height) {
        V d = b.sub(a);
        if (height < .02 || d.length() < .05) return;
        V normal = d.cross(V.UP).unit(), up = normal.cross(d).unit();
        c.model(slot, Look.panel(argb), a.lerp(b, .5).add(up.mul(height / 2)), new V(d.length(), height, 1), Quat.look(normal, up));
    }
    private static void lantern(Canvas c, int slot, V at, double size, double turn) {
        if (size > .01) c.model(slot, LAMP, at, size, Quat.axis(V.UP, turn).mul(CORNER));
    }
    /** 4 slots. A flashing star: two long and two short rays around an axis. */
    private static void star(Canvas c, int slot, V at, V axis, double size, double width, double turn) {
        if (width < .01) return;
        for (int i = 0; i < 4; i++) {
            V ray = around(V.ZERO, axis, size * (i % 2 == 0 ? 1 : .55), turn + i * Math.PI / 4);
            c.beam(slot + i, i % 2 == 0 ? WARM : GOLD, at.sub(ray), at.add(ray), i % 2 == 0 ? width : width * .7);
        }
    }

    /**
     * A post of quartz driven into the ground, a lamp standing on its corner above it inside a golden frame.
     * The anchor's value is the share of its time that is left: the lamp shrinks with it and flickers at the end.
     */
    static final class Sigil extends TrackedEffect {
        private final boolean grown;
        Sigil(Anchor anchor) { this(anchor, false); }
        /** Grown sigils come out of the ground, where a lance went in. The others drop from above. */
        Sigil(Anchor anchor, boolean grown) { super(anchor, 6000, 10); this.grown = grown; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double s = 1 - closing, y = grown ? -1.6 * (1 - pop(span(age, 3, 10))) : 2.6 * (1 - in(span(age, 0, 5))), spread = pop(span(age, 4, 12)) * s;
            if (s <= .01) return;
            Quat turn = Quat.axis(V.UP, Math.PI / 4);
            double left = anchor.value, dim = left < .2 && age % 8 < 3 ? .6 : 1;
            c.model(0, QUARTZ, up(y + .36 * s), new V(.17, .78 * s, .17), turn);
            c.model(1, GOLD, up(y + .74 * s), new V(.3, .08, .3).mul(s), turn);
            lantern(c, 2, up(y + 1.1 + .05 * Math.sin(age * .12) + .8 * in(closing)), (.17 + .13 * left) * dim * s * (.4 + .6 * span(age, 2, 8)), age * .05);
            if (age >= 4) {
                c.model(3, STONE, up(.04), new V(.7 * spread, .1, .7 * spread), turn);
                c.model(4, GOLD, up(.05), new V(.44 * spread, .14, .44 * spread), Quat.IDENTITY);
                // The frame: four thin bars around the lamp, tilted, turning against it.
                Quat tilt = Quat.axis(V.UP, -age * .035).mul(Quat.axis(LEFT, .42));
                double r = .27 * spread;
                for (int i = 0; i < 4; i++) {
                    V a = tilt.rotate(VfxMath.polar(r, i * Math.PI / 2, 0)), b = tilt.rotate(VfxMath.polar(r, (i + 1) * Math.PI / 2, 0)), mid = up(1.1 + .05 * Math.sin(age * .12) + .8 * in(closing));
                    if (r > .02) c.beam(5 + i, GOLD, mid.add(a), mid.add(b), .045);
                }
                mark(c, 9, 0x4CFFDf8A, up(.11), 1.35 * spread + .01, .2);
            }
            if (age == 5) {
                wave(c, Layer.IMPACT, ParticleKind.END_ROD, up(.1), 8, .07);
                c.sound(Layer.IMPACT, "block.end_portal_frame.fill", .6f, 1.5f); c.sound(Layer.BODY, "block.amethyst_block.chime", .8f, 1.2f);
            }
            if (age % 14 == 0 && age > 8) c.point(Layer.DECORATION, Paint.moving(ParticleKind.END_ROD, V.UP, .02), up(1.2));
        }
    }

    /** The lines between the sigils and the clear floor they enclose. Corners and the middle of every edge are local. */
    static final class Sanctum extends TrackedEffect {
        static final int DRAW = 9;
        private final List<V> corners, tops; private final boolean fresh;
        Sanctum(Anchor anchor, List<V> corners, List<V> tops, boolean fresh) { super(anchor, 6000, 9); this.corners = corners; this.tops = tops; this.fresh = fresh; }
        @Override public double extent() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int n = corners.size();
            double s = 1 - closing, drawn = fresh ? out(span(age, 0, DRAW)) : 1, risen = (fresh ? pop(span(age, DRAW, DRAW + 8)) : 1) * s, breath = .85 + .15 * Math.sin(age * .1);
            for (int i = 0; i < n; i++) {
                V a = corners.get(i), b = corners.get((i + 1) % n), top = tops.get(i).add(up(.1));
                // Every line starts at its own sigil and runs to the next one.
                V from = a.add(up(.1)), to = b.add(up(.1));
                boolean bent = top.sub(from.lerp(to, .5)).length() > .2;
                if (!bent) { top = from.lerp(to, drawn); stretch(c, i * 6, from, top, s, risen * breath); }
                else {
                    stretch(c, i * 6, from, from.lerp(top, span(drawn, 0, .5)), s, risen * breath);
                    if (drawn > .5) stretch(c, i * 6 + 3, top, top.lerp(to, span(drawn, .5, 1)), s, risen * breath);
                }
                if (fresh && age < DRAW) c.point(Layer.OUTLINE, Paint.of(ParticleKind.END_ROD), from.lerp(to, drawn));
            }
            // One small lamp walks the whole border.
            double walk = age * .035 % n;
            int leg = (int) walk;
            V a = corners.get(leg), b = corners.get((leg + 1) % n), mid = tops.get(leg);
            double t = walk - leg;
            if (risen > .1) lantern(c, 40, (t < .5 ? a.lerp(mid, t * 2) : mid.lerp(b, t * 2 - 1)).add(up(.34)), .17 * s, age * .2);
            floor(c, 24, age, risen);
            // Once a second, when the light works, a thin outline runs from the border to the middle.
            double beat = (age - DRAW) % 20 / 20.0, inner = 1 - .97 * smooth(beat), thin = .05 * swell(beat) * s;
            if (age > DRAW + 1 && thin > .006) for (int i = 0; i < n; i++) c.beam(41 + i, WARM, corners.get(i).mul(inner).add(up(.08)), corners.get((i + 1) % n).mul(inner).add(up(.08)), thin);
            if (fresh && age == DRAW) {
                c.sound(Layer.IMPACT, "block.beacon.activate", .7f, 1.5f); c.sound(Layer.IMPACT, "block.note_block.chime", .7f, 1.2f);
                for (V corner : corners) burst(c, Layer.IMPACT, ParticleKind.END_ROD, corner.add(up(1.1)), 6, .08);
            }
            if (closing == 0 && age % 6 == 0) {
                double u = noise(c.seed(), age), w = noise(c.seed(), age + 1);
                V in = corners.get(age / 6 % n).lerp(corners.get((age / 6 + 1) % n), u).mul(1 - w);
                c.point(Layer.DECORATION, Paint.moving(ParticleKind.END_ROD, V.UP, .035), in.add(up(.2)));
            }
        }
        /** Dark gold below, a bright line on top, and a low clear sheet standing on it. */
        private static void stretch(Canvas c, int slot, V a, V b, double s, double risen) {
            if (b.sub(a).length() < .05) return;
            c.beam(slot, GOLD, a.sub(up(.05)), b.sub(up(.05)), .15 * s + .005);
            c.beam(slot + 1, WARM, a.add(up(.04)), b.add(up(.04)), .065 * s + .005);
            curtain(c, slot + 2, 0x30FFE9AE, a, b, .75 * risen);
        }
        /** A triangle out of clear strips, one tilted plane for every three corners. */
        private void floor(Canvas c, int slot, int age, double risen) {
            if (risen < .05) return;
            int fans = corners.size() - 2, strips = fans == 1 ? 6 : 4;
            for (int f = 0; f < fans; f++) {
                V p = corners.getFirst(), q = corners.get(f + 1), r = corners.get(f + 2);
                // The longest side is the base, so the strips stay long and few.
                for (int turn = 0; turn < 2 && (q.sub(p).length() < r.sub(q).length() || q.sub(p).length() < p.sub(r).length()); turn++) { V keep = p; p = q; q = r; r = keep; }
                V base = q.sub(p), normal = base.cross(r.sub(p)).unit();
                if (normal.y() < 0) normal = normal.mul(-1);
                V rise = r.sub(p), toward = rise.sub(base.unit().mul(rise.dot(base.unit())));
                double deep = toward.length() / strips;
                for (int i = 0; i < strips; i++) {
                    double t = (i + .5) / strips;
                    V a = p.lerp(r, t), b = q.lerp(r, t);
                    int alpha = (int) ((0x2E - i * 2) * Math.min(1, risen) * (.8 + .2 * Math.sin(age * .08 - i * .9)));
                    if (alpha > 4) c.model(slot + f * 8 + i, Look.sheet(alpha << 24 | 0xFFE6A0), a.lerp(b, .5).add(normal.mul(.05)), new V(b.sub(a).length(), deep, 1), Quat.look(normal, toward));
                }
            }
        }
    }

    /** A long lance: a tapering head of light, golden fins, a fluted shaft. */
    static final class Lance extends TrackedEffect {
        Lance(Anchor anchor) { super(anchor, 40, 3); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double s = out(span(age, 0, 3)) * (1 - closing), spin = age * .35;
            if (s < .03) return;
            V ahead = V.FORWARD;
            column(c, 0, WARM, new V(0, 0, .1), ahead, .75 * s, .2 * s, spin);
            column(c, 1, WARM, new V(0, 0, .1), ahead, 1.15 * s, .12 * s, spin + .78);
            column(c, 2, GOLD, new V(0, 0, -.06), ahead, .2 * s, .28 * s, spin + .78);
            c.beam(3, RAIL, new V(0, 0, -1.7 * s), V.ZERO, .1 * s);
            c.model(4, GOLD, new V(0, 0, -1.72 * s), .16 * s, CORNER);
            for (int i = 0; i < 3; i++) {
                V out = VfxMath.rotate(V.UP, V.FORWARD, spin + i * Math.PI * 2 / 3);
                c.beam(5 + i, GOLD, out.mul(.09), out.mul(.5 * s).add(new V(0, 0, -.6 * s)), .065 * s);
            }
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.END_ROD), new V(0, 0, -1.6));
            if (age == 0) { c.sound(Layer.IMPACT, "item.trident.throw", .6f, 1.4f); c.sound(Layer.BODY, "block.amethyst_block.hit", .7f, 1.6f); }
        }
    }
    /** The lance goes straight through: a star on the body and a streak that dives into the ground behind. */
    static final class Pierce implements Effect {
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            double fade = 1 - in(span(age, 2, 11)), open = out(span(age, 0, 4));
            star(c, 0, V.ZERO, V.FORWARD, 1.15 * open, .1 * fade, .4 + age * .02);
            if (fade > .05) ring(c, 4, GOLD, new V(0, 0, .25 + .3 * open), V.FORWARD, .25 + .6 * open, 8, .07 * fade, age * .1);
            V from = new V(0, 0, .3), to = new V(0, -.9, 3), tail = from.lerp(to, out(span(age, 2, 8)));
            if (age < 8) c.beam(12, WARM, tail, from.lerp(to, out(span(age, 0, 4)) + .02), .09);
            for (int i = 0; i < 3; i++) {
                V way = new V(.6 * jitter(c.seed(), i), .5 * jitter(c.seed(), i + 5) + .2, 1.1);
                column(c, 13 + i, QUARTZ, way.mul(.3 + age * .16).sub(up(.012 * age * age)), way, .34 * fade, .08, i);
            }
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.END_ROD, V.ZERO, 10, .12);
                c.sound(Layer.IMPACT, "item.trident.hit_ground", .7f, 1.5f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .7f, 1.1f);
            }
        }
    }

    record Line(V a, V b) {}
    /** Light lies down as a hair-thin line; then the line splits open between two golden rails and snaps shut. */
    static final class Slit implements Effect {
        static final int OPEN = 5;
        private final List<Line> lines;
        Slit(List<Line> lines) { this.lines = lines.size() > 8 ? lines.subList(0, 8) : List.copyOf(lines); }
        @Override public int duration() { return OPEN + 15; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            int t = age - OPEN;
            for (int i = 0; i < lines.size(); i++) {
                V a = lines.get(i).a, b = lines.get(i).b, d = b.sub(a);
                // The caster's own line starts in front of the face, not inside it.
                if (i == 0) { a = a.add(d.unit().mul(Math.min(1.1, d.length() * .3))); d = b.sub(a); }
                V side = d.cross(V.UP).unit();
                int slot = i * 8;
                if (t < 0) {
                    c.beam(slot, WARM, a, a.lerp(b, out(span(age, 0, OPEN - 1)) + .02), .035);
                    lantern(c, slot + 1, a.lerp(b, out(span(age, 0, OPEN - 1))), .2, age);
                    continue;
                }
                if (i > 0) { blade(c, slot, a.sub(up(.86)), b.sub(up(.86)), t); continue; }
                double open = .42 * out(span(t, 0, 2)) * (1 - in(span(t, 4, 12))), fade = 1 - span(t, 3, 13);
                if (open > .01) {
                    for (int k = -1; k <= 1; k += 2) c.beam(slot + 2 + (k + 1) / 2, GOLD, a.add(side.mul(k * open)), b.add(side.mul(k * open)), .075);
                    c.model(slot + 4, Look.panel(0x96FFF3CC), a.lerp(b, .5), new V(d.length(), open * 2, 1), Quat.look(d.cross(side).unit(), side));
                }
                c.beam(slot, WARM, a, b, (.05 + .17 * (1 - out(span(t, 0, 5)))) * fade + .004);
                for (int k = 0; k < 3; k++) {
                    double at = (k + .25 + .5 * noise(c.seed(), slot + k)) / 3, way = k % 2 == 0 ? 1 : -1;
                    V off = side.mul(way * (.25 + t * .13)).add(up(.28 * t * .6 - .02 * t * t));
                    c.model(slot + 5 + k, k == 1 ? GOLD : QUARTZ, a.lerp(b, at).add(off), new V(.1, .42, .1).mul(fade + .01), Quat.axis(d.unit(), way * (.6 + t * .35)));
                }
                if (t == 0) for (int k = 0; k < 6; k++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.END_ROD, side.mul(k % 2 == 0 ? 1 : -1).add(up(.3)), .12), a.lerp(b, (k + .5) / 6));
            }
            if (age == 0) c.sound(Layer.WARNING, "block.note_block.harp", .7f, 1.9f);
            if (t == 0) { c.sound(Layer.IMPACT, "block.glass.break", .5f, 1.7f); c.sound(Layer.IMPACT, "block.beacon.power_select", .5f, 2f); c.sound(Layer.BODY, "block.amethyst_block.resonate", .9f, 1.5f); }
        }
    }

    /** 5 slots. A border of the sanctum shoots up as one tall clear blade with a golden edge and drops again. */
    private static void blade(Canvas c, int slot, V a, V b, int t) {
        double tall = 2.5 * pop(span(t, -1, 3)) * (1 - in(span(t, 4, 13)));
        if (tall < .04) return;
        V top = up(tall), d = b.sub(a).unit().mul(.35);
        curtain(c, slot + 2, 0x80FFF0BE, a, b, tall);
        c.beam(slot, GOLD, a.add(top).sub(d), b.add(top).add(d), .13);
        c.beam(slot + 1, WARM, a.add(top).add(up(.09)), b.add(top).add(up(.09)), .07);
        c.beam(slot + 3, WARM, a.add(up(.1)), b.add(up(.1)), .16 * (1 - span(t, 3, 13)) + .01);
        for (int k = 0; k < 4; k++) if (t < 3) c.point(Layer.IMPACT, Paint.moving(ParticleKind.END_ROD, V.UP, .14), a.lerp(b, (k + .5) / 4).add(top));
    }

    /** A golden halo appears above a head, drops around the body on four threads, and opens on the ground. */
    static final class Mend extends TrackedEffect {
        static final int TOUCH = 9;
        Mend(Anchor anchor) { super(anchor, 32, 6); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double drop = in(span(age, 5, TOUCH)), y = 2.65 - 2.55 * drop, wide = .58 * pop(span(age, 0, 5)) + .75 * out(span(age, TOUCH, 18)), thin = 1 - in(span(age, 15, 26));
            if (thin > .02 && wide > .02) {
                ring(c, 0, GOLD, up(y), V.UP, wide, 8, .085 * thin, age * .06);
                ring(c, 8, WARM, up(y + .07), V.UP, wide * .86, 8, .045 * thin, age * .06);
            }
            double threads = 1 - in(span(age, 14, 24));
            for (int i = 0; i < 4 && age >= 5; i++) {
                V at = VfxMath.polar(.62, i * Math.PI / 2 + .4, y + (age > TOUCH ? (age - TOUCH) * .1 : 0));
                column(c, 16 + i, WARM, at, V.UP, (2.6 - y) * threads, .04 * threads, 0);
            }
            // Two small crosses climb out of the light.
            for (int i = 0; i < 2; i++) {
                double t = span(age, TOUCH + i * 3, TOUCH + 15 + i * 2), size = .3 * swell(t);
                if (size < .03) continue;
                V at = VfxMath.polar(.8, 1.2 + i * 3.4 + t, .9 + t * 1.2);
                Quat face = Quat.axis(V.UP, t * 2 + i);
                c.model(20 + i * 2, WARM, at, new V(size, size * .34, size * .3), face); c.model(21 + i * 2, WARM, at, new V(size * .34, size, size * .34), face);
            }
            if (age == 0) c.sound(Layer.BODY, "block.note_block.harp", .7f, 1.4f);
            if (age == TOUCH) {
                wave(c, Layer.IMPACT, ParticleKind.END_ROD, up(.2), 12, .07);
                for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.of(ParticleKind.HEART), VfxMath.polar(.6, i * 2.1, 1.4 + i * .2));
                c.sound(Layer.IMPACT, "block.amethyst_block.chime", 1f, 1.6f); c.sound(Layer.IMPACT, "entity.allay.item_given", .6f, 1.3f);
            }
        }
    }

    /** A sundial counts one turn, then a fluted column drops on it. Columns on the corners slide in and shatter against it. */
    static final class Judgement implements Effect {
        static final int FALL = 14, GLIDE = 12;
        private static final int DROP = 5;
        private final double radius; private final List<V> corners;
        Judgement(double radius, List<V> corners) { this.radius = radius; this.corners = corners; }
        /** Share of the way to the middle a corner column has gone. */
        static double glide(double t) { return t * t; }
        @Override public int duration() { return FALL + (corners.isEmpty() ? 20 : GLIDE + 18); }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas c) {
            int t = age - FALL, last = corners.isEmpty() ? 5 : GLIDE + 1;
            double laid = out(span(age, 0, 5)), gone = in(span(t, last, last + 10)), ring = 1 - in(span(t, 0, 8));
            V low = up(.06);
            if (ring > .02) {
                ring(c, 0, GOLD, low, V.UP, radius * laid, 12, .09 * ring, 0);
                for (int i = 0; i < 4; i++) c.beam(12 + i, STONE, VfxMath.polar(radius * .74 * laid, i * Math.PI / 2, .07), VfxMath.polar(radius * .98 * laid, i * Math.PI / 2, .07), .12 * ring);
            }
            if (t < 0) {
                double hand = Math.PI * 2 * smooth(span(age, 1, FALL));
                c.beam(16, WARM, up(.12), VfxMath.polar(radius * .9 * laid + .05, hand, .12), .1);
                column(c, 17, QUARTZ, V.ZERO, V.UP, .5 * laid, .14, .78);
                for (int i = 0; i < corners.size(); i++) mark(c, 18 + i, 0x78FFDF8A, corners.get(i).add(up(.13)), 1.7 * laid, age * .12);
                if (age % 4 == 0) c.point(Layer.WARNING, Paint.of(ParticleKind.END_ROD), VfxMath.polar(radius, hand, .15));
                if (age % 4 == 1) c.sound(Layer.WARNING, "block.note_block.bell", .45f, 1f + age * .06f);
            }
            double y = 13 * (1 - in(span(age, FALL - DROP, FALL)));
            if (age > FALL - DROP && gone < 1) {
                double w = radius * .48 * (1 - gone), tall = 6.2 * (1 + .5 * gone), squash = t >= 0 ? 1 + .22 * Math.sin(t * 1.1) * Math.exp(-t * .45) : 1;
                column(c, 22, QUARTZ, up(y + .3), V.UP, tall, w, 0);
                c.model(23, GOLD, up(y + .16), new V(radius * 1.05 * squash, .32, radius * 1.05 * squash).mul(1 - gone), Quat.IDENTITY);
                c.model(24, STONE, up(y + .42), new V(radius * .86 * squash, .24, radius * .86 * squash).mul(1 - gone), Quat.IDENTITY);
                c.model(25, GOLD, up(y + tall + .2), new V(radius * .68, .22, radius * .68).mul(1 - gone), Quat.IDENTITY);
                // Four lines of light down the corners of the shaft keep it from being a grey block.
                for (int i = 0; i < 4; i++) column(c, 26 + i, WARM, VfxMath.polar(w * .7071, Math.PI / 4 + i * Math.PI / 2, y + .5), V.UP, tall - .4, .09 * (1 - gone) + .06 * ring * (t >= 0 ? 1 : 0), 0);
            }
            if (age > FALL - DROP && t <= GLIDE) for (int i = 0; i < corners.size(); i++) {
                double go = glide(span(t, 1, GLIDE + 1));
                V at = corners.get(i).lerp(V.ZERO, go), lean = V.UP.add(corners.get(i).mul(-.55 * span(t, 1, 6) / Math.max(1, corners.get(i).length())));
                column(c, 30 + i * 3, QUARTZ, at.add(up(y + .2)), lean, 3.2, .42, 0);
                c.model(31 + i * 3, GOLD, at.add(up(y + .12)), new V(.8, .24, .8), Quat.axis(V.UP, age * .3));
                lantern(c, 32 + i * 3, at.add(up(y)).add(lean.unit().mul(3.6)), .46, age * .3);
                if (t >= 0) { c.point(Layer.OUTLINE, Paint.of(ParticleKind.END_ROD), at.add(up(.2))); c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "quartz_block"), at.add(up(.1))); }
            }
            int clash = t - GLIDE - 1;
            if (!corners.isEmpty() && clash >= 0) {
                double fade = 1 - in(span(clash, 2, 12)), open = out(span(clash, 0, 5));
                star(c, 42, up(1.4), V.UP, (radius + 1) * open, .16 * fade, .3);
                debris(c, 46, QUARTZ, 8, up(.8), .2, .4, clash, .34 * fade + .01);
            } else if (t >= 0 && t < 14) debris(c, 46, STONE, 6, low, .17, .34, t, .28 * (1 - span(t, 7, 14)) + .01);
            if (t == 0) {
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.1), 16, .2); burst(c, Layer.IMPACT, ParticleKind.END_ROD, up(.5), 14, .16);
                c.sound(Layer.IMPACT, "item.mace.smash_ground", .9f, .8f); c.sound(Layer.IMPACT, "block.bell.use", .9f, .7f); c.sound(Layer.BODY, "block.beacon.power_select", .5f, 1.2f);
            }
            if (!corners.isEmpty() && clash == 0) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, up(1), 20, .22); c.sound(Layer.IMPACT, "block.bell.use", 1f, 1.1f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .9f, .7f); }
        }
    }

    /** A door of light closes behind the traveller, one ray, and a second door opens at the other end. The goal is local. */
    static final class Gate implements Effect {
        static final int RAY = 3;
        private final V goal;
        Gate(V goal) { this.goal = goal; }
        @Override public int duration() { return 24; }
        @Override public double extent() { return 32; }
        private static void door(Canvas c, int slot, V at, double open, double tall) {
            if (open < .03 || tall < .03) return;
            double w = .68 * open, h = 2.15 * tall;
            c.model(slot, Look.panel(0x72FFF4D2), at.add(up(h / 2)), new V(w * 2, h, 1), Quat.IDENTITY);
            for (int side = -1; side <= 1; side += 2) {
                column(c, slot + 2 + side, QUARTZ, at.add(new V(side * w, 0, 0)), V.UP, h, .16, 0);
                // The two halves of a pointed arch.
                c.beam(slot + 5 + side, GOLD, at.add(new V(side * (w + .12), h - .03, 0)), at.add(up(h + .62 * tall)), .15);
            }
            lantern(c, slot + 2, at.add(up(h + .18 * tall)), .28 * open, 0);
        }
        @Override public void frame(int age, Canvas c) {
            V way = goal.length() < .1 ? V.FORWARD : goal.unit();
            door(c, 0, new V(0, 0, -.1), pop(span(age, 0, 3)) * (1 - in(span(age, 7, 13))), 1);
            door(c, 10, goal.sub(way.mul(.75)), pop(span(age, 2, 7)) * (1 - in(span(age, 14, 22))), 1);
            V a = up(1), b = goal.sub(way.mul(.8)).add(up(1));
            double width = age < RAY ? .05 : .3 * (1 - in(span(age, RAY, 13)));
            if (width > .01 && age >= 1) {
                c.beam(20, WARM, a.lerp(b, out(span(age, 5, 13))), b, width);
                for (int k = -1; k <= 1; k += 2) c.beam(22 + k, GOLD, a.lerp(b, out(span(age, 4, 12))).add(new V(k * (.12 + width), 0, 0)), b.add(new V(k * (.12 + width), 0, 0)), .05);
            }
            if (age == RAY) for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.END_ROD, new V(i % 2 == 0 ? 1 : -1, .4, 0), .09), a.lerp(b, (i + .5) / 12));
            if (age == 0) { c.sound(Layer.IMPACT, "block.beacon.power_select", .5f, 1.8f); c.soundAt(Layer.IMPACT, goal, "item.trident.return", .9f, 1.5f); }
            if (age == RAY) c.soundAt(Layer.IMPACT, goal, "block.amethyst_block.chime", 1f, 1.4f);
        }
    }

    /** Small kite shields circle every protected body: three for the caster, two for each friend. Phase counts blows answered. */
    static final class Aegis extends TrackedEffect {
        private static final int BODIES = 4;
        private final List<Anchor> bodies; private final V way;
        private final int[] seen = new int[BODIES], flare = new int[BODIES], ended = new int[BODIES];
        /** Way is the direction the effect is shown with; the bodies are found from there. */
        Aegis(List<Anchor> bodies, V way, int ticks) {
            super(bodies.getFirst(), ticks + 8, 8);
            this.bodies = bodies.size() > BODIES ? List.copyOf(bodies.subList(0, BODIES)) : List.copyOf(bodies); this.way = way;
            Arrays.fill(flare, -100); Arrays.fill(ended, -1);
        }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            VfxMath.Frame frame = VfxMath.Frame.facing(anchor.at(), way, 0);
            for (int b = 0, slot = 0; b < bodies.size(); b++) {
                Anchor body = bodies.get(b);
                V at = b == 0 ? V.ZERO : frame.local(body.at());
                if (body.phase != seen[b]) { seen[b] = body.phase; flare[b] = age; }
                if (body.ended() && ended[b] < 0) ended[b] = age;
                double shut = Math.max(closing, ended[b] < 0 ? 0 : span(age, ended[b], ended[b] + 8)), hit = Math.max(0, 1 - (age - flare[b]) / 8.0);
                int shields = b == 0 ? 3 : 2;
                for (int i = 0; i < shields; i++, slot += 4) {
                    double grow = pop(span(age, 2 + i * 2 + b, 10 + i * 2 + b)) * (1 - in(shut)), a = age * .085 + i * Math.PI * 2 / shields + b;
                    if (grow < .03 || at.length() > 28) continue;
                    double reach = .3 + .95 * span(age, 2 + i * 2 + b, 10 + i * 2 + b) + .35 * hit + shut;
                    kite(c, slot, at.add(VfxMath.polar(reach, a, .82 + .07 * Math.sin(age * .1 + i * 2))), Quat.look(VfxMath.polar(1, a, 0), V.UP), grow * (1.2 + .3 * hit));
                }
                if (hit == 1) { wave(c, Layer.IMPACT, ParticleKind.END_ROD, at.add(up(1)), 12, .16); c.soundAt(Layer.IMPACT, at, "block.bell.use", .7f, 1.8f); c.soundAt(Layer.IMPACT, at, "block.amethyst_block.hit", .9f, 1.2f); }
            }
            // The call goes out once, as far as it reaches friends.
            double open = out(span(age, 0, 9)), thin = 1 - in(span(age, 5, 14));
            if (thin > .02) ring(c, 40, GOLD, up(.1), V.UP, 8 * open + .1, 12, .1 * thin, 0);
            if (age == 0) { c.sound(Layer.IMPACT, "item.armor.equip_gold", 1f, .9f); c.sound(Layer.IMPACT, "block.beacon.activate", .5f, 1.8f); }
            if (age == 6) c.sound(Layer.BODY, "block.note_block.chime", .6f, 1.5f);
        }
        private static void kite(Canvas c, int slot, V at, Quat face, double s) {
            c.model(slot, STONE, at.add(up(.08 * s)), new V(.5 * s, .46 * s, .07), face);
            c.model(slot + 1, STONE, at.sub(up(.15 * s)), new V(.354 * s, .354 * s, .066), face.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            c.model(slot + 2, GOLD, at.sub(up(.04 * s)), new V(.09 * s, .74 * s, .13), face);
            c.model(slot + 3, GOLD, at.add(up(.12 * s)), new V(.54 * s, .09 * s, .13), face);
        }
    }

    /** The lines are drawn together like a purse net, sigils on the knots, and everything bursts upward in the middle. */
    static final class Net implements Effect {
        static final int SHUT = 12;
        private final List<V> corners; private final double radius;
        /** Without corners a single sigil sinks and bursts where it stands. */
        Net(List<V> corners, double radius) { this.corners = corners; this.radius = radius; }
        @Override public int duration() { return SHUT + 20; }
        @Override public double extent() { return 30; }
        @Override public void frame(int age, Canvas c) {
            int n = corners.size(), t = age - SHUT;
            if (t < 0) {
                double pull = 1 - .97 * in(span(age, 1, SHUT)), high = .75 + 1.7 * in(span(age, 1, SHUT));
                for (int i = 0; i < n; i++) {
                    V a = corners.get(i).mul(pull), b = corners.get((i + 1) % n).mul(pull);
                    c.beam(i * 6, GOLD, a.add(up(.08)), b.add(up(.08)), .16);
                    c.beam(i * 6 + 1, WARM, a.add(up(high)), b.add(up(high)), .07);
                    curtain(c, i * 6 + 2, 0x58FFE9AE, a.add(up(.1)), b.add(up(.1)), high);
                    column(c, i * 6 + 3, QUARTZ, a, V.UP, high, .15, .78);
                    lantern(c, i * 6 + 4, a.add(up(high + .3)), .34, age * .4);
                    if (age % 2 == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.END_ROD), a.add(up(.3)));
                }
                if (n == 0) {
                    double sink = in(span(age, 0, SHUT));
                    lantern(c, 0, up(1.1 - 1.2 * sink), .3 + .5 * sink, age * .5);
                    ring(c, 1, GOLD, up(.07), V.UP, radius * (1 - .8 * sink), 10, .08, age * .1);
                }
                if (age == 0) { c.sound(Layer.WARNING, "block.beacon.deactivate", .6f, 1.7f); c.sound(Layer.WARNING, "block.amethyst_block.resonate", 1f, .8f); }
                return;
            }
            double open = out(span(t, 0, 5)), fade = 1 - in(span(t, 5, 18));
            // A crown of prisms, the middle one tallest.
            for (int i = 0; i < 7; i++) {
                double late = i == 0 ? 0 : 1 + i % 2, tall = (i == 0 ? 4.4 : 2.5 + .7 * noise(c.seed(), i)) * radius / 2.7 * out(span(t, late, late + 5)) * fade;
                V way = i == 0 ? V.UP : VfxMath.polar(.62, i * Math.PI / 3, 1);
                column(c, i * 2, i == 0 ? WARM : GLASS, VfxMath.polar(i == 0 ? 0 : radius * .25, i * Math.PI / 3, 0), way, tall, (i == 0 ? .5 : .42) * fade, i);
                column(c, i * 2 + 1, i == 0 ? GLASS : WARM, VfxMath.polar(i == 0 ? 0 : radius * .25, i * Math.PI / 3, 0), way, tall * (i == 0 ? .72 : .82), i == 0 ? .95 * fade : .15 * fade, i + .4);
            }
            if (t < 12) ring(c, 14, GOLD, up(.12), V.UP, radius * (.25 + .75 * open), Math.max(3, n) * 4, .2 * (1 - in(span(t, 2, 12))), 0);
            debris(c, 32, STONE, 7, up(.3), .2, .5, t, .3 * (1 - span(t, 10, 18)) + .01);
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.END_ROD, up(.6), 18 + n * 4, .24); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.1), 14, .18);
                c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", n == 0 ? .25f : .5f, 1.6f); c.sound(Layer.IMPACT, "block.bell.use", .9f, n == 0 ? 1.6f : 1f); c.sound(Layer.BODY, "block.glass.break", .7f, .9f);
            }
        }
    }
    /** A ring washes a friend from the feet up and shakes off what clung to them. */
    static final class Rinse implements Effect {
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            double t = smooth(span(age, 0, 12)), thin = 1 - in(span(age, 9, 16));
            if (thin > .02) ring(c, 0, WARM, up(.1 + 2.1 * t), V.UP, .72 + .25 * swell(t), 10, .07 * thin, age * .12);
            if (thin > .02) ring(c, 10, GOLD, up(.02 + 2.0 * t), V.UP, .72 + .25 * swell(t), 10, .05 * thin, age * .12);
            if (age < 12) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, V.UP.mul(-1), .05), VfxMath.polar(.8, age * 2.4, .1 + 2 * t));
            if (age == 0) c.sound(Layer.IMPACT, "block.amethyst_block.chime", .9f, 1.9f);
        }
    }

    /** One pillar of judgement of the great sanctuary: where, and the tick of the effect on which it is announced. */
    record Blow(V at, int when) {}
    /** Dawn: a star is drawn, ribs of quartz grow into a vault, wings open over it, and light walks over the enemies below. */
    static final class Dawn implements Effect {
        static final int RISE = 40, DROP = 6;
        private static final double[][] RIB = {{1, 0}, {.97, 4.4}, {.66, 8.2}, {.1, 10.6}};
        private final double radius; private final int hold; private final List<Blow> blows;
        /** The list may still grow while the effect runs. */
        Dawn(double radius, int hold, List<Blow> blows) { this.radius = radius; this.hold = hold; this.blows = blows; }
        @Override public int duration() { return RISE + hold + 26; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            int t = age - RISE, end = t - hold;
            double gone = in(span(end, 2, 24)), s = 1 - gone, pulse = .85 + .15 * Math.sin(age * .12);
            // The star: two triangles, each line drawn from corner to corner.
            for (int i = 0; i < 6 && s > .02; i++) {
                double from = (i / 2) * Math.PI * 2 / 3 + (i % 2) * Math.PI / 3;
                V a = VfxMath.polar(radius, from, .09), b = VfxMath.polar(radius, from + Math.PI * 2 / 3, .09);
                double drawn = out(span(age, i, i + 11));
                if (drawn > .01) c.beam(i, WARM, a, a.lerp(b, drawn), (t >= 0 && t < 8 ? .28 - .02 * t : .12 * pulse) * s);
            }
            double circle = out(span(age, 6, 18)) * (1 + .25 * out(span(end, 0, 10)));
            if (circle > .02 && s > .02) ring(c, 6, GOLD, up(.06), V.UP, radius * circle, 12, (t >= 0 ? .2 : .15) * s, Math.PI / 12);
            // The vault. Ribs rise one after another and fall open like a flower at the end.
            double fold = in(span(end, 0, 20));
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + Math.PI / 6;
                for (int k = 0; k < 3; k++) {
                    double grown = out(span(age, 12 + i + k * 5, 18 + i + k * 5));
                    if (grown < .02 || s < .03) continue;
                    V from = rib(a, k, fold), to = rib(a, k + 1, fold);
                    to = from.lerp(to, grown);
                    c.model(18 + i * 3 + k, k == 2 ? STONE : QUARTZ, from.lerp(to, .5), new V(.55 - k * .13, to.sub(from).length() + .12, .55 - k * .13).mul(k == 0 ? s : s * .98), Quat.stand(to.sub(from)).mul(Quat.axis(V.UP, a)));
                }
                if (age == 12 + i) c.soundAt(Layer.BODY, VfxMath.polar(radius, a, 0), "block.amethyst_block.chime", .8f, .7f + i * .12f);
            }
            double key = pop(span(age, 26, 34)) * s;
            V crown = up(10.9 + 3 * fold);
            lantern(c, 36, crown, 1.5 * key, age * .06);
            if (key > .03) c.model(37, GOLD, crown.sub(up(.55)), new V(2, .22, 2).mul(key), Quat.axis(V.UP, age * -.02));
            for (int side = -1; side <= 1; side += 2) wing(c, 38 + (side + 1) / 2 * 8, crown.add(new V(side * .7, -.1, -.8)), side, pop(span(age, 28, RISE + 2)), s,
                    .07 * Math.sin(age * .08) + .4 * swell(span(end, 0, 14)) + .22 * swell(span(t, 0, 9)), age);
            if (t >= 0 && t < 8) {
                double fade = 1 - in(span(t, 2, 8));
                column(c, 54, WARM, V.ZERO, V.UP, 10.6, 1.1 * fade, 0); column(c, 55, GLASS, V.ZERO, V.UP, 10.4, 2.4 * fade, .78);
            }
            int live = 0;
            for (Blow blow : List.copyOf(blows)) {
                int b = age - blow.when;
                if (b < 0 || b >= DROP + 8 || live >= 3) continue;
                int slot = 54 + live++ * 3;
                double down = in(span(b, 1, DROP)), fade = 1 - in(span(b, DROP + 1, DROP + 8));
                mark(c, slot, 0x90FFD060, blow.at.add(up(.13)), (b < DROP ? 1.2 + 1.2 * (1 - down) : 2.4 * fade) + .01, b * .15);
                if (b < 1) continue;
                V foot = blow.at.add(up(9 * (1 - down)));
                column(c, slot + 1, QUARTZ, foot, V.UP, 4.5 * (b < DROP ? 1 : fade), .62 * fade, .4);
                column(c, slot + 2, WARM, foot.sub(up(.05)), V.UP, 5.6 * (b < DROP ? 1 : fade), .3 * fade + (b >= DROP && b < DROP + 3 ? .5 : 0), 0);
                if (b == DROP) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, blow.at.add(up(.3)), 8, .15); c.soundAt(Layer.IMPACT, blow.at, "block.bell.use", .6f, 1.3f); c.soundAt(Layer.BODY, blow.at, "block.amethyst_cluster.break", .6f, .8f); }
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.bell.resonate", .9f, .6f); c.sound(Layer.WARNING, "block.conduit.activate", .7f, 1.2f); }
            if (age == 24) c.sound(Layer.WARNING, "block.beacon.activate", 1f, .7f);
            if (t == 0) {
                c.shake(14);
                burst(c, Layer.IMPACT, ParticleKind.END_ROD, up(1), 40, .4); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.2), 30, .45);
                c.sound(Layer.IMPACT, "block.end_portal.spawn", .5f, 1.5f); c.sound(Layer.IMPACT, "block.bell.use", 1f, .5f); c.sound(Layer.IMPACT, "item.totem.use", .4f, 1.5f);
            }
            if (end == 0) {
                wave(c, Layer.IMPACT, ParticleKind.END_ROD, up(.4), 36, .42);
                c.sound(Layer.IMPACT, "block.bell.use", 1f, .8f); c.sound(Layer.IMPACT, "block.beacon.deactivate", .8f, 1.3f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .6f, .8f);
            }
            if (t > 0 && end < 0 && age % 4 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.END_ROD, up(-1), .06), VfxMath.polar(radius * noise(c.seed(), age), age * 1.7, 6));
            if (t > 0 && end < 0 && age % 40 == 0) c.sound(Layer.DECORATION, "block.beacon.ambient", .8f, 1.4f);
        }
        /** 8 slots. A golden arm of two bones; long feathers fan out from the wrist, shorter ones hang along the arm. */
        private static void wing(Canvas c, int slot, V shoulder, int side, double open, double size, double beat, int age) {
            if (open < .03 || size < .03) return;
            double arm = .15 + .85 * open - beat;
            V bone = new V(side * Math.sin(arm), Math.cos(arm), -.1).unit(), wrist = shoulder.add(bone.mul(4 * open * size));
            V hand = new V(side * Math.sin(arm + .75), Math.cos(arm + .75), -.1).unit();
            c.beam(slot, GOLD, shoulder, wrist, .36 * size); c.beam(slot + 1, GOLD, wrist, wrist.add(hand.mul(3.2 * open * size)), .28 * size);
            for (int i = 0; i < 6; i++) {
                double target = i < 3 ? 1.5 + i * .42 : 2.5 + (i - 3) * .2, a = 2.9 + (target - 2.9) * open - beat * (1.2 - i * .15) + .03 * Math.sin(age * .09 - i * .6);
                double tall = (i < 3 ? 5.4 - i * .5 : 3.9 - (i - 3) * .75) * Math.min(1.05, open) * size;
                V root = i < 3 ? wrist.add(hand.mul((1.1 - i * .55) * open * size)) : shoulder.lerp(wrist, .78 - (i - 3) * .3), way = new V(side * Math.sin(a), Math.cos(a), -.1 - i * .015);
                c.model(slot + 2 + i, i % 2 == 0 ? STONE : WARM, root.add(way.unit().mul(tall / 2)).add(new V(0, 0, -.07 * i)), new V((1.3 - i * .04) * size, tall, .1), orient(way, V.FORWARD));
            }
        }
        private V rib(double angle, int joint, double fold) { return VfxMath.polar(radius * (RIB[joint][0] + fold * joint * .32), angle, RIB[joint][1] * (1 - .45 * fold)); }
    }

    /** Wings close around somebody who should have fallen, then throw themselves open and lose their feathers. */
    static final class Catch extends TrackedEffect {
        private static final int OPEN = 9;
        Catch(Anchor anchor) { super(anchor, 42, 8); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = out(span(age, 0, 5)) * (1 - in(closing)), open = pop(span(age, OPEN, OPEN + 8)), t = span(age, 24, 42);
            for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 6; i++) {
                double a = .12 + open * (.35 + i * .27) + .05 * Math.sin(age * .2 - i * .5), tall = (1.9 - i * .17) * grow;
                V root = new V(side * (.28 + .1 * open), 1.35, -.42), way = new V(side * Math.sin(a), Math.cos(a) * (age < OPEN ? -1 : 1) * Math.max(.2, 1 - .0 * i), age < OPEN ? .15 : -.25);
                V drift = new V(side * .5 * t * i * .3, -t * t * (.3 + .2 * i), 0);
                if (tall > .05) c.model((side + 1) / 2 * 12 + i, i % 2 == 0 ? STONE : WARM, root.add(way.unit().mul(tall / 2)).add(drift), new V(.36 - i * .02, tall, .06), orient(way, V.FORWARD));
            }
            if (grow > .03) ring(c, 30, GOLD, up(2.35 + .1 * Math.sin(age * .15)), V.UP, .42 * grow, 8, .07 * grow, age * .05);
            if (age == 0) c.sound(Layer.IMPACT, "item.totem.use", .5f, 1.6f);
            if (age == OPEN) {
                wave(c, Layer.IMPACT, ParticleKind.END_ROD, up(1), 24, .2); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.1), 14, .16);
                c.sound(Layer.IMPACT, "block.bell.use", 1f, 1.4f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .5f, 1.4f);
            }
        }
    }

    // ---- demonstrations, acted on a small stage of their own

    private static final List<V> TRIANGLE = List.of(new V(-3.6, 0, 2.6), new V(3.8, 0, 3.4), new V(.4, 0, 9));
    private static V centre(List<V> corners) { V sum = V.ZERO; for (V corner : corners) sum = sum.add(corner.mul(1.0 / corners.size())); return sum; }
    private static List<V> seen(List<V> corners, V from) { return corners.stream().map(p -> p.sub(from)).toList(); }
    private static Timeline area(Timeline stage, List<V> corners, int at, int end, boolean fresh) {
        V middle = centre(corners);
        Anchor lines = new Anchor(middle);
        List<V> local = seen(corners, middle), tops = new ArrayList<>();
        for (int i = 0; i < local.size(); i++) tops.add(local.get(i).lerp(local.get((i + 1) % local.size()), .5));
        return stage.each(t -> { if (t >= end) lines.end(); }).add(at, new Sanctum(lines, local, tops, fresh), middle);
    }
    private static Timeline sigil(Timeline stage, V at, int start, int end) { return sigil(stage, at, start, end, false); }
    private static Timeline sigil(Timeline stage, V at, int start, int end, boolean grown) {
        Anchor anchor = new Anchor(at);
        anchor.value = 1;
        return stage.each(t -> { if (t >= end) anchor.end(); }).add(start, new Sigil(anchor, grown), at);
    }
    static Preview demonstration(String skill) {
        Anchor a = new Anchor(V.ZERO);
        V middle = centre(TRIANGLE);
        return switch (skill) {
            case "light_lance" -> {
                V hand = new V(-.35, 1.4, .5), met = new V(0, 1, 8);
                yield new Preview(sigil(Timeline.of(60).each(t -> { if (t <= 6) a.move(hand.lerp(met, t / 6.0).sub(hand)); else a.end(); })
                        .add(0, new Lance(a), hand).add(6, new Pierce(), met), new V(0, 0, 11), 7, 48, true), Stand.FEET);
            }
            case "light_edge" -> {
                List<Line> lines = new ArrayList<>(List.of(new Line(up(1.1), new V(0, 1, 13))));
                for (int i = 0; i < 3; i++) lines.add(new Line(TRIANGLE.get(i).add(up(.9)), TRIANGLE.get((i + 1) % 3).add(up(.9))));
                yield new Preview(area(Timeline.of(56), TRIANGLE, 0, 42, true).add(16, new Slit(lines)), Stand.FEET);
            }
            case "light_mend" -> new Preview(sigil(Timeline.of(56).add(0, new Mend(a)), new V(0, 0, -1.1), 9, 44), Stand.AHEAD);
            case "light_fourth" -> {
                List<V> four = List.of(new V(-3.4, 0, -2.6), new V(3.6, 0, -2.2), new V(2.8, 0, 3.4), new V(-3, 0, 3));
                Timeline stage = Timeline.of(90);
                sigil(stage, four.get(3), 0, 78);
                yield new Preview(area(area(stage, four.subList(0, 3), 4, 24, true), four, 24, 78, false), Stand.AHEAD);
            }
            case "light_pillar" -> new Preview(area(Timeline.of(70), TRIANGLE, 0, 46, true).add(14, new Judgement(2.2, seen(TRIANGLE, middle)), middle), Stand.FEET);
            case "light_step" -> new Preview(sigil(Timeline.of(40), new V(0, 0, 10), 0, 36).add(8, new Gate(new V(0, 0, 10))), Stand.FEET);
            case "light_aegis" -> {
                Anchor friend = new Anchor(new V(2.6, 0, 2)), other = new Anchor(new V(-2.8, 0, 1.4));
                yield new Preview(Timeline.of(110).each(t -> { a.phase = t < 40 ? 0 : 1; friend.phase = t < 62 ? 0 : 1; }).add(0, new Aegis(List.of(a, friend, other), V.FORWARD, 96)), Stand.AHEAD);
            }
            case "light_purge" -> new Preview(area(Timeline.of(64), TRIANGLE, 0, 18, true).add(19, new Net(seen(TRIANGLE, middle), 3), middle), Stand.FEET);
            case "light_overflow" -> new Preview(Timeline.of(80).add(0, new Mend(a)).add(10, new Aegis(List.of(a), V.FORWARD, 60)), Stand.AHEAD);
            case "light_sanctuary" -> {
                List<Blow> blows = new ArrayList<>();
                for (int i = 0; i < 5; i++) for (int k = 0; k < 2; k++) blows.add(new Blow(VfxMath.polar(2 + k * 2.4, i * 1.9 + k * 2.6, 0), Dawn.RISE + 8 + i * 16));
                yield new Preview(new Dawn(7, 96, blows), Stand.AHEAD);
            }
            case "light_catch" -> new Preview(new Catch(a), Stand.AHEAD);
            default -> null;
        };
    }
}
