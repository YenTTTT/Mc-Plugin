package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.hunter.HunterVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The ultimate: hands pressed together, and behind the caster rises a thin golden shape without a head, only a body, a
 * floating jewel, a halo and arms. It walks with them. Every click throws one palm at one enemy; in the end two great
 * hands close around the last one.
 */
final class KannonVfx {
    private KannonVfx() {}
    /** Until the first palm can be thrown. */
    static final int RISE = 12;
    private static final double BACK = 3.6;
    private static final int SHINE = 0xFFD75A;
    /** By aura: brittle light, gold, white heat. */
    private static final Look[] PALM = {AMBER, GOLD, SUN}, FINGER = {GOLD, SUN, GOLD};

    /** Two hands meet in front of the chest; the moment they touch, it begins. */
    static final class Prayer implements Effect {
        private static final int CLAP = 6, END = 15;
        @Override public int duration() { return END; }
        @Override public void frame(int age, Canvas c) {
            double apart = 1.15 * (1 - in(span(age, 0, CLAP))) + .085, size = .82 * pop(span(age, -1, 4)) * (1 - in(span(age, END - 5, END - 1))), high = .86 + .3 * smooth(span(age, END - 10, END - 1));
            for (int s = -1; s <= 1; s += 2) Hand.plain(c, s < 0 ? 0 : 6, GOLD, SUN, new V(s * apart, high, 1.3), new V(-s * .05, 1, .12), new V(-s, 0, 0), size, .02, .03, -s);
            int t = age - CLAP;
            if (t >= 0 && t < 10) ring(c, 12, SUN, new V(0, high + .1, 1.3), V.FORWARD, .45 + 2.4 * out(t / 9.0), 10, .1 * (1 - t / 10.0) + .004, 0);
            if (age == 0) c.sound(Layer.WARNING, "block.beacon.activate", .8f, .8f);
            if (t == 0) {
                c.sound(Layer.IMPACT, "block.bell.use", 1, .5f); c.sound(Layer.IMPACT, "block.bell.resonate", .9f, .7f); c.sound(Layer.IMPACT, "block.conduit.activate", 1, .7f);
                for (int i = 0; i < 20; i++) c.point(Layer.IMPACT, Paint.trail(SHINE, VfxMath.polar(2.4, i * .314, .4 * noise(c.seed(), i)), 14), new V(0, high + .2, 1.3));
            }
        }
    }

    /**
     * What stands behind the caster. The anchor is their body: its value counts the palms thrown, its phase becomes
     * {@link #CLOSING} when the last blow begins and {@link #STRUCK} when it lands.
     */
    static final class Statue extends TrackedEffect {
        static final int CLOSING = 1, STRUCK = 2;
        private static final int TAIL = 24, ARMS = 6, PETALS = 6;
        private final int[] thrown = new int[ARMS];
        private int count, closing = -1, struck = -100, beat = -100;
        Statue(Anchor body, int ticks) { super(body, ticks + TAIL, TAIL); java.util.Arrays.fill(thrown, -100); }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double leaving, Canvas c) {
            for (; count < (int) anchor.value; count++) { int way = Palm.way(count), arm = count / 2 % 3; beat = age; thrown[way == Palm.RIGHT ? 2 - arm : 3 + arm] = age; }
            if (anchor.phase >= CLOSING && closing < 0) closing = age;
            if (anchor.phase < CLOSING) closing = -1;
            if (anchor.phase == STRUCK && struck < 0) struck = age;
            double gone = in(leaving), folded = closing < 0 ? 0 : smooth(span(age, closing, closing + 6)), heat = Math.max(1 - (age - beat) / 5.0, 1 - (age - struck) / 10.0);
            heat = Math.clamp(heat, 0, 1);
            V root = new V(0, .07 * Math.sin(age * .12) + 2.4 * gone, -BACK);
            // A flower opens, lets it out and closes again: nothing of it stays.
            double shut = in(span(age, RISE - 2, RISE + 5));
            for (int i = 0; i < PETALS && shut < 1; i++) petal(c, 20 + i, i % 2 == 0 ? EMERALD : GOLD, new V(0, 0, -BACK), (i + .5) * Math.PI * 2 / PETALS, span(age, i * .4, 11 + i * .4), shut);
            part(c, 0, ORE, root, 2.5, new V(.8, 2.3, .5), age, 3, gone);
            part(c, 1, GOLD, root, 3.9, new V(2.3, .42, .55), age, 5, gone);
            double jewel = pop(span(age, 7, 14)) * (1 - gone);
            c.model(2, SUN, root.add(new V(0, 4.95 + .1 * Math.sin(age * .15), 0)), .6 * jewel * (1 + .25 * heat) + .004, Quat.axis(V.UP, age * .07).mul(Quat.axis(new V(1, 0, 1), .955)));
            V halo = root.add(new V(0, 4.95, -.45));
            double wheel = out(span(age, 6, 14)) * (1 - gone);
            if (wheel > .02) ring(c, 3, GOLD, halo, V.FORWARD, (1.35 + .2 * heat) * wheel, 6, .13 * wheel, age * .014);
            // The two hands of the body stay folded. Behind them stand the ones that strike.
            for (int s = -1; s <= 1; s += 2) {
                double grown = pop(span(age, 8, 15)) * (1 - gone);
                V hand = root.add(new V(s * (.12 + .9 * (1 - Math.min(1, grown))), 3.3, .85));
                if (grown > .03) { c.beam(s < 0 ? 11 : 12, GOLD, root.add(new V(s * 1.05, 3.8, .1)), hand.add(new V(s * .1, -.4, 0)), .22 * grown); c.model(s < 0 ? 13 : 14, SUN, hand, new V(.17, 1.05, .52).mul(grown), Quat.axis(V.FORWARD, s * .1)); }
            }
            for (int i = 0; i < ARMS; i++) {
                double off = i - (ARMS - 1) / 2.0, grown = pop(span(age, 7 + Math.abs(off) * 1.3, 15 + Math.abs(off) * 1.3)) * (1 - gone) * (1 - .97 * folded);
                if (grown < .05) continue;
                int t = age - thrown[i];
                double lunge = t < 8 ? 1 - smooth(span(t, 2, 8)) : 0, a = -off * .6 + .03 * Math.sin(age * .09 + i);
                V out = new V(-Math.sin(a), Math.cos(a) * .9 + .1, 0).unit(), shoulder = root.add(new V(-off * .42, 4.1, -.25)), way = out.lerp(new V(out.x() * .5, .1, 1), .85 * lunge).unit(), wrist = shoulder.add(way.mul((3.1 - .18 * Math.abs(off)) * grown));
                // A palm that is out there is missing here for a moment.
                double open = grown * (1 - .9 * lunge);
                c.beam(26 + i * 3, ORE, shoulder, wrist.add(way.mul(.2 * open)), .17 * grown);
                V face = way.cross(new V(way.y(), -way.x(), 0)).length() < .05 ? V.UP : V.FORWARD, across = face.cross(way).unit();
                for (int f = 0; f < 2; f++) { V finger = way.add(across.mul((f * 2 - 1) * .13)).unit(); c.model(27 + i * 3 + f, f == 0 ? GOLD : SUN, wrist.add(across.mul((f * 2 - 1) * .13 * open)).add(finger.mul(.5 * open)), new V(.27, 1, .17).mul(open), orient(finger, face)); }
            }
            if (age == 2) c.sound(Layer.WARNING, "block.respawn_anchor.charge", 1, .5f);
            if (age == RISE) c.sound(Layer.WARNING, "block.beacon.power_select", .9f, .6f);
            if (leaving > 0 && age % 2 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.trail(SHINE, new V(0, 2.5, 0), 24), root.add(new V(jitter(age, i) * 2, 1.5 + 4 * noise(age, i + 5), jitter(age, i + 9))));
            else if (age % 5 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), root.add(new V(jitter(age, 1) * 2.4, 2 + 4 * noise(age, 2), 0)));
        }
        private static void petal(Canvas c, int slot, Look look, V root, double a, double open, double shut) {
            double grown = out(span(open, 0, .55)) * (1 - shut), tilt = 1.0 * pop(span(open, .3, 1));
            if (grown < .02) return;
            V out = VfxMath.polar(1, a, 0), way = V.UP.mul(Math.cos(tilt)).add(out.mul(Math.sin(tilt)));
            c.model(slot, look, root.add(out.mul(.8)).add(new V(0, .1, 0)).add(way.mul(1.1 * grown)), new V(1.25 * grown, 2.2 * grown, .16), orient(way, out));
        }
        private static void part(Canvas c, int slot, Look look, V root, double high, V size, int age, int from, double gone) {
            double up = pop(span(age, from, from + 8)), big = up * (1 - gone);
            if (big > .02) c.model(slot, look, root.add(new V(0, high - 1.6 * (1 - up), 0)), size.mul(big), Quat.IDENTITY);
        }
    }

    /**
     * One palm. Shown at the caster's feet; it comes in from the edge of their view and stops at the side of the enemy
     * it hits, so the enemy stays visible. The anchor is the middle of that enemy.
     */
    static final class Palm implements Effect {
        /** The blow lands this many ticks after the click. The client needs two ticks for the way, so the hand is sent at once. */
        static final int HIT = 3;
        static final int LEFT = 0, RIGHT = 1, ABOVE = 2, BOTH = 3;
        static final int LIFE = 8;
        private static final int[] ORDER = {LEFT, RIGHT, ABOVE, RIGHT, LEFT, ABOVE};
        private static final double[] SIZE = {1.25, 1.6, 2.0};
        private final Anchor goal; private final int number, hands, form; private final double width; private final boolean staged;
        /** The first of its palms has this number. Two hands strike together, from the left and from the right. */
        Palm(Anchor goal, int number, int hands, int form, double width, boolean staged) { this.goal = goal; this.number = number; this.hands = hands; this.form = form; this.width = width; this.staged = staged; }
        static int way(int number) { return ORDER[number % ORDER.length]; }
        @Override public int duration() { return LIFE; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            V at = seen(c, staged, goal.at()), eye = new V(0, 1.62, 0), view = at.sub(eye);
            double far = view.length();
            V ahead = far < .1 ? V.FORWARD : view.unit(), left = V.UP.cross(ahead);
            left = left.length() < .05 ? HunterVfx.LEFT : left.unit();
            double near = Math.max(1.6, far - 6), wide = Math.clamp(near, 2.4, 5), size = (SIZE[form] + .3 * Math.clamp(width - .6, 0, 3)) * (.75 + .25 * span(age, 0, 2)) * (1 - in(span(age, 5, LIFE)));
            int way = hands > 1 ? BOTH : way(number);
            V contact = at;
            for (int i = 0; i < (way == BOTH ? 2 : 1); i++) {
                int side = way == RIGHT || i == 1 ? -1 : 1;
                boolean above = way == ABOVE;
                V blow = above ? new V(0, -.85, 0).add(ahead.mul(.5)).unit() : left.mul(-side).add(ahead.mul(.4)).unit();
                V start = eye.add(ahead.mul(near)).add(above ? new V(0, wide * .75, 0) : left.mul(side * wide).add(new V(0, .5 * jitter(c.seed(), 3), 0)));
                contact = at.add(new V(0, above ? .7 : .25 * jitter(c.seed(), 4), 0)).sub(blow.mul(width / 2 + .2 * size));
                V hand = start.lerp(contact, in(span(age, 0, 2))).sub(blow.mul(.45 * smooth(span(age, 5, LIFE))));
                V flat = new V(ahead.x(), 0, ahead.z()), fingers = (above ? flat.length() < .05 ? V.FORWARD : flat.unit() : V.UP.add(ahead.mul(.25)).add(left.mul(side * .25 * jitter(c.seed(), 5 + i)))).unit();
                Hand.plain(c, i * 7, PALM[form], FINGER[form], hand, fingers, blow, size, .04, .2, side);
                V wrist = hand.sub(fingers.mul(.34 * size));
                double arm = 1 - span(age, 3, 7);
                if (arm > .02) c.beam(i * 7 + 6, form == 0 ? AMBER : ORE, wrist, wrist.sub(blow.mul(2.2 * size * arm)).sub(fingers.mul(.3 * size)), .2 * size * arm + .01);
            }
            if (way != BOTH && age >= 2 && age < 7) ring(c, 14, SUN, contact, at.sub(contact).length() < .05 ? V.FORWARD : at.sub(contact), size * (.4 + .35 * out(span(age, 2, 7))), 6, .06 * size * (1 - span(age, 2, 7)) + .004, .3 * number);
            if (age == 0) c.soundAt(Layer.BODY, at, "entity.player.attack.sweep", .35f, .7f + .02f * number);
            if (age == HIT) {
                float rise = Math.min(20, number) / 20f;
                burst(c, Layer.IMPACT, ParticleKind.WAX_ON, contact, 5 + 2 * form, .5); burst(c, Layer.IMPACT, ParticleKind.CRIT, contact, 6, .35);
                c.soundAt(Layer.IMPACT, at, "item.mace.smash_ground", .75f, 1.15f - .2f * form + .5f * rise); c.soundAt(Layer.IMPACT, at, "entity.iron_golem.attack", .6f, 1.0f - .12f * form + .4f * rise); c.soundAt(Layer.IMPACT, at, "block.bell.use", way == BOTH ? .4f : .22f, .8f + rise);
            }
        }
    }

    /** The last blow. Two great hands stand open, close around the enemy, nothing happens, and then everything does. The anchor is the enemy's feet. */
    static final class Zero extends TrackedEffect {
        static final int CLASP = 7, STROKE = 18;
        private static final int TAIL = 12;
        private static final double[] SIZE = {2.6, 3.3, 4};
        private final int form; private final double width, height; private final boolean staged;
        /** The strength is what is left for this blow, from 0 to 1. */
        private final double strength;
        Zero(Anchor feet, int form, double width, double height, double strength, boolean staged) {
            super(feet, STROKE + 26, TAIL); this.form = form; this.width = width; this.height = height; this.strength = strength; this.staged = staged;
        }
        /** It is shown where the enemy stood when it began, so the effect itself moves with the anchor. */
        @Override public V offset() { return staged ? V.ZERO : anchor.offset(); }
        @Override public V direction() { return null; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int t = age - STROKE;
            boolean lost = t < 0 && closing > 0;
            double size = (SIZE[form] + .55 * Math.clamp(width - .6, 0, 3)) * (.75 + .25 * strength), close = in(span(age, 3, CLASP)), open = out(span(t, 0, 5)), fade = lost ? in(closing) : in(span(t, 3, 12));
            V heart = new V(0, Math.max(height * .5, .42 * size), 0);
            double apart = 3.4 + width / 2;
            for (int s = -1; s <= 1; s += 2) {
                double gap = apart + (width / 2 + .1 * size - apart) * close + 2.2 * open, still = t < 0 && age > CLASP ? .012 * (age - CLASP) : 0;
                V way = new V(-s, 0, 0), at = heart.add(new V(s * (gap - still), .5 * open, 0));
                Hand.draw(c, s < 0 ? 0 : 12, new Hand.Skin(PALM[form], FINGER[form], form == 0 ? AMBER : GOLD, EMERALD), at, new V(-s * (.12 - .5 * open), 1, .1).unit(), way, size * pop(span(age, -1, 4)) * (1 - fade), .04 + .1 * close * (1 - open), .16 * (1 - close) + .3 * open, -s);
            }
            if (age >= CLASP && age < CLASP + 5) ring(c, 24, GOLD, heart, new V(1, 0, 0), size * (.4 + .5 * out(span(age, CLASP, CLASP + 5))), 8, .14 * (1 - span(age, CLASP, CLASP + 5)) + .004, 0);
            if (t >= 0) {
                double thin = 1 - in(span(t, 1, 11)), tall = (6 + 5 * strength) * out(span(t, -1, 3));
                // Light squeezed out between two palms: a blade, not a circle, for only one enemy is meant.
                if (thin > .02) for (int i = 0; i < 2; i++) c.model(32 + i, i == 0 ? SUN : AMBER, new V(0, tall * (i == 0 ? .5 : .4), 0), new V((.1 + .16 * i) * size * thin, tall * (1 - .2 * i), (.34 + .3 * i) * size * (.4 + .6 * out(span(t, 0, 4))) * Math.sqrt(thin)), Quat.IDENTITY);
                if (t < 9) ring(c, 34, SUN, new V(0, .12, 0), V.UP, width / 2 + .5 + 1.2 * out(span(t, 0, 8)), 8, .22 * (1 - span(t, 0, 9)) + .004, 0);
                debris(c, 42, GOLD, 8, heart, .22, .4, t, .24 * (1 - span(t, 12, 20)) + .01);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.evoker.prepare_summon", .6f, .7f);
            if (age == CLASP && !lost) { c.sound(Layer.WARNING, "block.bell.use", .8f, .5f); c.sound(Layer.WARNING, "block.beacon.deactivate", .5f, .6f); }
            if (t == 0) {
                c.shake(12);
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .2, 0), 14, .18); burst(c, Layer.IMPACT, ParticleKind.FIREWORK, heart, 30, .5);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .9f, .7f); c.sound(Layer.IMPACT, "block.bell.resonate", 1, .5f);
            }
        }
    }
}
