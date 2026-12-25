package com.customrpg.talents.series.necromancer;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.necromancer.Bones.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The scythe that nobody holds. Angles are turned from straight ahead toward the caster's left. */
final class ReapVfx {
    private ReapVfx() {}
    static final int DRAW = 10, SWEEP = 8, TURN = 6, TAIL = 12, BACK = 1;
    /** Half of the half circle it cuts, with a little for the width of a body. */
    static final double HALF = Math.toRadians(95);
    /** The middle of the blade runs this far ahead of the pole. */
    private static final double LEAD = .42, START = Math.toRadians(-108), REACH = Math.toRadians(212);

    /** Where the edge is this many ticks after the cut began. */
    static double edge(double t) { double x = Math.clamp(t / SWEEP, 0, 1); return START + REACH * (.45 * x + .55 * smooth(x)); }

    static final class Sweep extends TrackedEffect {
        private static final int LINKS = 5, PLATES = 8;
        private static final Look STEEL = Look.block("netherite_block"), EDGE = Look.block("sea_lantern");
        private final double range;
        private int turned = -1;
        Sweep(Anchor body, double range) { super(body, DRAW + 2 * SWEEP + TURN + TAIL + 6, TAIL); this.range = range; }
        @Override public int modelBudget() { return 56; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase == BACK && turned < 0) turned = age;
            int cut = age - DRAW, back = turned < 0 ? -1 : age - turned - TURN;
            double end = edge(SWEEP) - LEAD, over = .25, home = START - LEAD;
            // The pole's angle, and how far the blade has rolled over the pole to cut the other way.
            double pole, roll = 0;
            if (cut < 0) pole = home + 1.5 - 1.5 * smooth(span(age, 4, DRAW));
            else if (turned < 0) pole = edge(cut) - LEAD + over * out(span(cut, SWEEP, SWEEP + 6));
            else if (back < 0) { double t = smooth(span(age, turned, turned + TURN)); pole = (end + over * .4) + (-home - end - over * .4) * t; roll = Math.PI * t; }
            else { pole = -(edge(back) - LEAD + over * out(span(back, SWEEP, SWEEP + 6))); roll = Math.PI; }
            boolean cutting = cut >= 0 && cut <= SWEEP || back >= 0 && back <= SWEEP;
            double gone = in(closing);
            Arm arm = new Arm(pole, roll, .95 - .5 * gone);
            // The pole grows link by link out of the ground beside the caster: a spine.
            for (int i = 0; i < LINKS; i++) {
                double grown = pop(span(age, i, i + 4)) * (1 - span(closing, .1 * i, .5 + .1 * i));
                V a = arm.at(1.45 + (range - 2.05) * i / LINKS, 0, 0), b = arm.at(1.45 + (range - 2.05) * (i + 1) / LINKS, 0, 0);
                if (grown < .05) continue;
                V sink = new V(0, -1 * (1 - Math.min(1, grown)), 0);
                bone(c, i * 2, i % 2 == 0 ? BONE : DARK, a.add(sink), b.add(sink), .2 * grown);
                c.model(i * 2 + 1, PALE, a.lerp(b, .5).add(sink), new V(.5, .12, .16).mul(grown), Quat.look(b.sub(a)));
            }
            double born = span(age, 3, 7);
            V joint = arm.at(range - .6, 0, 0);
            if (gone < .9 && born > 0) head(c, 10, BONE, joint.add(new V(0, .1, 0)), Quat.look(arm.out()), .56 * born * (1 - gone), .3 + (cutting ? .4 : 0));
            for (int i = 0; i < PLATES; i++) {
                double t0 = i / (double) PLATES, t1 = (i + 1.0) / PLATES, grown = pop(span(age, 3 + i * .6, 7 + i * .6)) * (1 - span(closing, .08 * (PLATES - i), .3 + .08 * (PLATES - i)));
                if (grown < .05) continue;
                V a = arm.blade(range, t0), b = arm.blade(range, t1), along = b.sub(a), middle = a.lerp(b, .5);
                V up = arm.up(), in = up.cross(along.unit());
                double wide = (.95 * (1 - Math.pow((t0 + t1) / 2, 1.8)) + .1) * grown, length = along.length() * 1.12;
                Quat turn = Quat.look(along, up);
                c.model(16 + i, STEEL, middle.add(in.mul(wide * .5)), new V(wide, .08, length), turn);
                c.model(26 + i, BONE, middle, new V(.2 * grown * (1 - .5 * t0), .2 * grown, length), turn);
                c.model(36 + i, EDGE, middle.add(in.mul(wide)), new V(.17 * grown, .1, length), turn);
            }
            if (cutting) {
                // Torn air behind the edge, in the colour of souls.
                int side = back >= 0 ? -1 : 1;
                double from = back >= 0 ? edge(back) : edge(cut);
                for (int i = 0; i < 8; i++) {
                    double a = side * (from - .1 - i * .19), width = 1.1 * (1 - i / 9.0);
                    if (side * a < START) break;
                    c.model(46 + i, GHOST, VfxMath.polar(range - .5, a, .95), new V(width, .03, range * .2), Quat.axis(V.UP, a + Math.PI / 2));
                    if (i % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .05), VfxMath.polar(range * (.5 + .5 * noise(age, i)), a, .8));
                }
                c.point(Layer.OUTLINE, Paint.of(ParticleKind.SOUL_FLAME), arm.blade(range, 1));
            }
            if (cut < 0 && age % 3 == 0) for (int i = 0; i <= 14; i++) c.point(Layer.WARNING, Paint.dust(DEEP, 1), VfxMath.polar(range, (i / 14.0 - .5) * Math.PI, .12));
            if (age == 0) { c.sound(Layer.WARNING, "entity.wither_skeleton.ambient", .7f, .5f); c.sound(Layer.WARNING, "item.armor.equip_netherite", 1f, .5f); }
            if (cut == 0 || back == 0) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1f, .5f); c.sound(Layer.IMPACT, "item.trident.riptide_1", .6f, .6f); }
            if (cut == 4 || back == 4) c.sound(Layer.BODY, "particle.soul_escape", 1f, .6f);
            if (turned == age) c.sound(Layer.WARNING, "item.trident.return", .8f, .5f);
            if (closing > 0 && closing <= 1.01 / TAIL) { c.sound(Layer.BODY, "block.bone_block.break", .7f, .6f); burst(c, Layer.BODY, ParticleKind.SOUL, joint, 10, .06); }
        }
        /** Places on the scythe: r along the pole, d ahead of it, h above it, rolled about the pole. */
        private record Arm(double pole, double roll, double high) {
            V out() { return VfxMath.polar(1, pole, 0); }
            V up() { return VfxMath.rotate(V.UP, out(), -roll); }
            V at(double r, double d, double h) { return new V(0, high, 0).add(out().mul(r)).add(VfxMath.rotate(VfxMath.polar(1, pole + Math.PI / 2, 0).mul(d).add(V.UP.mul(h)), out(), -roll)); }
            /** The back of the blade, from the joint to the tip. */
            V blade(double range, double t) { return at(range - .55 + .55 * Math.sin(Math.PI * Math.min(1, t * 1.25)) - 1.25 * t * t, range * .72 * t, 0); }
        }
    }
    /** A soul cut loose: it is torn out in two halves. */
    static final class Rip implements Effect {
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            double open = out(span(age, 0, 6)), gone = in(span(age, 6, 16));
            for (int side = -1; side <= 1; side += 2) {
                V at = new V(side * .5 * open, .2 + .9 * open + .6 * gone, .1);
                Quat lean = Quat.axis(V.FORWARD, -side * .7 * open);
                c.model(side < 0 ? 0 : 1, GHOST, at, new V(.3, .72, .5).mul(1 - gone), lean);
                c.model(side < 0 ? 2 : 3, VOID, at.add(lean.rotate(new V(-side * .02, .12, -.24).mul(1 - gone))), new V(.16, .14, .08).mul(1 - gone), lean);
                flame(c, side < 0 ? 4 : 5, at.sub(new V(0, .75 * (1 - gone), 0)), .6 * (1 - gone), age * .3);
            }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, V.ZERO, 12, .16); c.sound(Layer.IMPACT, "entity.vex.hurt", .7f, .5f); c.sound(Layer.IMPACT, "entity.player.attack.crit", .8f, .6f); }
        }
    }
}
