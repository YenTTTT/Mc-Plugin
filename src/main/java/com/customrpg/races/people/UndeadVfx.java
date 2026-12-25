package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Hands that will not let go. */
final class UndeadVfx {
    private UndeadVfx() {}
    private static final Look GRAVE = Look.block("mud_bricks"), SOUL = Look.block("verdant_froglight"), MIST = Look.block("lime_stained_glass"), DARK = Look.block("black_concrete"),
            WISP = Look.block("soul_fire"), EYE = Look.block("diamond_block"), EARTH = Look.block("soul_soil"), STONE = Look.block("polished_deepslate"), CRACKED = Look.block("cobbled_deepslate");
    private static final int CYAN = 0x6FE3D8;

    /** Four arms of bone come out of the ground and hold on. */
    static final class Hands extends TrackedEffect {
        static final int GRIP = 8;
        private final double wide, tall;
        Hands(Anchor anchor, double width, double height, int ticks) { super(anchor, GRIP + ticks + 14, 9); wide = width / 2; tall = Math.clamp(height, .8, 4); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grip = smooth(span(age, 4, GRIP)), sink = in(closing);
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + .6, up = pop(span(age, i, i + 6)) * (1 - sink), shake = grip * Math.sin(age * 1.4 + i * 2) * .05;
                if (up < .03) continue;
                V foot = VfxMath.polar(wide + .75, a, -.05 - sink * .6), wrist = VfxMath.polar(wide + .85 - .55 * grip, a + shake, tall * (.5 + .12 * (i % 2)) * up);
                c.model(i * 6, GRAVE, foot.add(new V(0, .08, 0)), new V(.46, .24, .46).mul(1 - sink), Quat.axis(V.UP, a + .4));
                c.beam(i * 6 + 1, BONE, foot, wrist, .15);
                c.model(i * 6 + 2, BONE, wrist, new V(.27, .22, .27), Quat.axis(V.UP, a));
                for (int f = -1; f <= 1; f++) {
                    V knuckle = wrist.add(VfxMath.polar(.12, a + f * 1.3 + Math.PI, .08)), open = VfxMath.polar(.12, a + f * .9, .34), shut = VfxMath.polar(-.36, a + f * .35, .1);
                    c.beam(i * 6 + 4 + f, BONE, knuckle, knuckle.add(open.lerp(shut, grip)), .075);
                }
                if (age == i) { for (int k = 0; k < 5; k++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "mud"), foot.add(scatter(c.seed(), k + i * 9).mul(.25))); c.sound(Layer.IMPACT, "block.bone_block.break", .7f, .6f + .1f * i); }
            }
            if (age == GRIP) { c.sound(Layer.IMPACT, "entity.skeleton.hurt", .8f, .5f); c.sound(Layer.IMPACT, "entity.wither_skeleton.ambient", .6f, .7f); }
        }
    }
    /** Small grinning souls fly from the victim to the one who called them. Both anchors share one space. */
    static final class Souls extends TrackedEffect {
        private static final int FLIGHT = 11;
        private final Anchor victim; private final double tall; private final int step, count;
        Souls(Anchor self, Anchor victim, double height, int step, int count) {
            super(self, Hands.GRIP + step * count + FLIGHT + 4, 3);
            this.victim = victim; tall = height; this.step = step; this.count = count;
        }
        @Override public double extent() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V from = victim.at().sub(anchor.at()).add(new V(0, tall * .6, 0)), to = new V(0, 1.05, 0), away = from.sub(to), across = V.UP.cross(away).unit();
            for (int i = 0; i < count; i++) {
                int t = age - Hands.GRIP - i * step;
                if (t < 0 || t > FLIGHT) continue;
                if (t == 0) c.soundAt(Layer.IMPACT, from, "particle.soul_escape", 1f, .7f + .08f * i);
                double bend = (i % 2 == 0 ? 1 : -1) * (.7 + .5 * noise(c.seed(), i));
                V one = from.add(new V(0, 1.5, 0)).add(across.mul(bend)), two = to.add(away.mul(.35)).add(new V(0, 1.1, 0)).sub(across.mul(bend));
                for (int k = 0; k < 4; k++) {
                    double s = smooth(Math.clamp((t - k * .9) / FLIGHT, 0, 1));
                    V at = VfxMath.bezier(from, one, two, to, s), ahead = VfxMath.bezier(from, one, two, to, Math.min(1, s + .04));
                    int slot = i % 3 * 7 + k;
                    Quat face = Quat.look(ahead.sub(at).length() < 1e-6 ? away.mul(-1) : ahead.sub(at));
                    double size = (k == 0 ? .34 : .24 - .05 * k) * (1 - .5 * span(t, FLIGHT - 2, FLIGHT));
                    c.model(slot, k == 0 ? SOUL : MIST, at, size, face);
                    if (k == 0) for (int eye = -1; eye <= 1; eye++) c.model(i % 3 * 7 + 5 + eye, DARK, at.add(face.rotate(new V(eye * .09, eye == 0 ? -.07 : .05, .16))), eye == 0 ? new V(.13, .06, .04) : new V(.08, .09, .04), face);
                }
                if (t % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SCULK_SOUL), VfxMath.bezier(from, one, two, to, smooth(t / (double) FLIGHT)));
                if (t == FLIGHT) { circle(c, Layer.OUTLINE, Paint.dust(0x9FE07A, 1.2f), to, away, .5, 14, i); c.sound(Layer.BODY, "entity.vex.charge", .25f, 1.5f); }
            }
        }
    }

    /** What is still owed circles at the hips: the more, the more of them. Forgiven, they fly up and are gone. */
    static final class Wisps extends TrackedEffect {
        static final int FORGIVEN = 1 << 20;
        private int paid = 0, paidAt = -99;
        Wisps(Anchor anchor) { super(anchor, 6000, 12); }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean free = anchor.phase >= FORGIVEN;
            if (anchor.phase != paid && !free) { paid = anchor.phase; paidAt = age; c.sound(Layer.BODY, "particle.soul_escape", .5f, .8f); }
            int count = closing > 0 ? free ? 3 : 1 : Math.clamp((int) Math.ceil(anchor.value / .06), 1, 4);
            double dive = swell(span(age, paidAt, paidAt + 8));
            for (int i = 0; i < count; i++) {
                double a = age * .16 + i * Math.PI * 2 / count, r = 1.25 * (i == 0 ? 1 - .6 * dive : 1) * (1 + (free ? closing * .4 : 0));
                double size = (.26 + .05 * Math.sin(age * .5 + i * 2)) * Math.min(1, out(span(age, 0, 6))) * (1 - in(closing));
                if (size < .02) continue;
                V at = VfxMath.polar(r, a, .75 + .12 * Math.sin(age * .2 + i * 2.1) + (free ? 2.2 * in(closing) : 0));
                c.model(i, WISP, at, new V(size, size * 1.35, size), Quat.axis(V.UP, a));
                if (age % 3 == i % 3) c.point(Layer.BODY, Paint.dust(CYAN, .6f), at.sub(VfxMath.polar(.25, a + Math.PI / 2, .05)));
            }
            if (free && closing > 0 && closing < .1) { c.sound(Layer.IMPACT, "block.bell.use", .35f, 1.7f); circle(c, Layer.OUTLINE, Paint.dust(CYAN, 1), new V(0, .8, 0), V.UP, 1.3, 18, 0); }
        }
    }
    /** 9 slots. A skull that looks along +z, about as large as the size. The mouth opens by an angle. */
    private static void skull(Canvas c, int slot, V at, Quat turn, double size, double gape) {
        bone(c, slot, BONE, at, turn, size, new V(0, .14, -.02), new V(.86, .68, .9)); bone(c, slot + 1, BONE, at, turn, size, new V(0, -.25, .16), new V(.6, .2, .54));
        bone(c, slot + 2, DARK, at, turn, size, new V(0, -.1, .44), new V(.1, .13, .04));
        for (int s = -1; s <= 1; s += 2) { bone(c, slot + (s < 0 ? 3 : 5), DARK, at, turn, size, side(s, .21, .1, .41), new V(.27, .25, .06)); bone(c, slot + (s < 0 ? 4 : 6), EYE, at, turn, size, side(s, .2, .08, .44), new V(.1, .1, .05)); }
        V hinge = new V(0, -.3, -.12); Quat jaw = Quat.axis(LEFT, gape);
        c.model(slot + 7, BONE, at.add(turn.rotate(hinge.add(jaw.rotate(new V(0, -.13, .3))).mul(size))), new V(.58, .15, .6).mul(size), turn.mul(jaw));
        c.model(slot + 8, DARK, at.add(turn.rotate(hinge.add(jaw.rotate(new V(0, -.04, .27))).mul(size))), new V(.46, .06, .48).mul(size), turn.mul(jaw));
    }
    private static void bone(Canvas c, int slot, Look look, V at, Quat turn, double size, V place, V scale) { c.model(slot, look, at.add(turn.rotate(place.mul(size))), scale.mul(size), turn); }
    /** It tumbles away, lies and chatters, and comes home with its mouth open. */
    static final class Head extends TrackedEffect {
        static final int LIES = 1, RETURNS = 2;
        private int phase, since;
        Head(Anchor anchor, int ticks) { super(anchor, ticks, 3); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != phase) { phase = anchor.phase; since = age; }
            if (closing > .9) return;
            int t = age - since; double size = .66 * (.6 + .4 * span(age, 0, 4)) * (1 - closing);
            switch (phase) {
                case LIES -> {
                    double hop = Math.abs(Math.sin(t * .8)) * .35 * (1 - span(t, 0, 10)), chatter = t < 5 ? .1 : .16 + .16 * Math.sin(t * 1.9);
                    skull(c, 0, new V(0, .33 + hop, 0), Quat.axis(LEFT, -.12), size, chatter);
                    if (t == 1) { c.sound(Layer.IMPACT, "block.bone_block.fall", 1f, .7f); for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.DUST_PLUME), VfxMath.polar(.3, i, .1)); }
                    if (t > 4 && t % 8 == 0) c.sound(Layer.BODY, "entity.skeleton.step", .5f, 1.6f);
                }
                case RETURNS -> {
                    skull(c, 0, V.ZERO, Quat.axis(LEFT, -.2), size, .35 + .35 * Math.cos(t * 1.3));
                    for (int i = 0; i < 3; i++) c.model(9 + i, WISP, new V(.12 * Math.sin(t + i * 2), 0, -.45 - .32 * i), .34 - .08 * i, Quat.axis(V.UP, t + i));
                    if (t == 0) c.sound(Layer.IMPACT, "entity.vex.charge", .7f, .7f);
                }
                default -> {
                    skull(c, 0, V.ZERO, Quat.axis(LEFT, age * .75), size, .3);
                    if (age == 0) { c.sound(Layer.IMPACT, "entity.snowball.throw", 1f, .5f); c.sound(Layer.IMPACT, "block.bone_block.break", .8f, .8f); }
                    if (age > 1 && age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SCULK_SOUL), new V(0, 0, -.4));
                }
            }
        }
    }
    /** Teeth run along the way the skull will take home, faster the sooner it leaves. */
    static final class Way extends TrackedEffect {
        private static final int TEETH = 6;
        private final Anchor self; private double run;
        Way(Anchor head, Anchor self, int ticks) { super(head, ticks, 2); this.self = self; }
        @Override public V direction() { return V.FORWARD; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != Head.LIES || closing > 0) return;
            V to = self.at().sub(anchor.at()), from = new V(0, .35, 0); double far = to.length();
            if (far < 2.5 || far > 30) return;
            run = (run + .02 + .05 * anchor.value) % 1;
            Quat turn = Quat.look(to);
            for (int i = 0; i < TEETH; i++) {
                double t = (i + run) / TEETH, size = .17 * swell(t) * (.5 + .5 * anchor.value);
                if (t * far > far - 1.4 || size < .02) continue;
                c.model(i, BONE, from.lerp(to, t), new V(size * .7, size * .7, size * 2), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            if (age % 4 == 0) for (double d = 1; d < far - 1.5; d += 1.2) c.point(Layer.WARNING, Paint.dust(CYAN, .7f), from.lerp(to, d / far));
        }
    }
    /** Two rows of teeth snap shut around somebody. */
    static final class Bite implements Effect {
        private final double wide;
        Bite(double width) { wide = Math.clamp(width, .6, 2) * .5 + .3; }
        @Override public int duration() { return 13; }
        @Override public void frame(int age, Canvas c) {
            double open = .75 * (1 - out(span(age, -1, 2))) + .1, gone = in(span(age, 6, 13));
            for (int row = 0; row < 2; row++) for (int i = 0; i < 7; i++) {
                double a = (i - 3) * .42 + Math.PI, up = row == 0 ? 1 : -1, long_ = (i % 3 == 0 ? .42 : .3) * (1 - gone) * wide / .6;
                V root = VfxMath.polar(wide, a, up * (open + .3)), tip = VfxMath.polar(wide * .8, a, up * (open - .02) - up * long_ * .2);
                if (long_ > .03) spikeless(c, row * 7 + i, root, tip.sub(root).unit(), long_);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", .8f, 1.3f); c.sound(Layer.IMPACT, "entity.skeleton.hurt", .6f, 1.2f); burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 8, .3); }
        }
        private static void spikeless(Canvas c, int slot, V root, V way, double length) { column(c, slot, BONE, root, way, length, length * .38, Math.PI / 4); }
    }
    /** The body falls to pieces where it stood, or the pieces find together again. */
    static final class Bones implements Effect {
        private static final V[] STAND = {new V(-.14, .4, 0), new V(.14, .4, 0), new V(-.36, 1, 0), new V(.36, 1, 0), new V(0, 1.05, -.12), new V(0, 1.2, 0), new V(0, .98, 0)};
        private static final V[] SIZE = {new V(.13, .74, .13), new V(.13, .74, .13), new V(.11, .66, .11), new V(.11, .66, .11), new V(.12, .7, .12), new V(.5, .1, .24), new V(.42, .1, .22)};
        private final boolean whole;
        Bones(boolean whole) { this.whole = whole; }
        @Override public int duration() { return whole ? 9 : 26; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < STAND.length; i++) {
                double fall = whole ? 1 - out(span(age, 0, 5)) : in(span(age, i % 3, 6 + i % 3)), gone = whole ? span(age, 5, 8) : in(span(age, 17, 25)), a = noise(c.seed(), i) * 6.28;
                if (gone > .95) continue;
                V heap = VfxMath.polar(.35 + .5 * noise(c.seed(), i + 20), a, .08 - gone * .2), at = STAND[i].lerp(heap, fall);
                Quat lie = Quat.axis(V.UP, a).mul(Quat.axis(LEFT, Math.PI / 2));
                c.model(i, BONE, at, SIZE[i].mul(1 - gone), Quat.IDENTITY.slerp(lie, fall));
            }
            if (age == 0) { c.sound(Layer.IMPACT, whole ? "block.bone_block.place" : "entity.skeleton.death", .9f, whole ? .8f : 1.1f); c.sound(Layer.BODY, "particle.soul_escape", .9f, whole ? 1.2f : .7f); for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.of(ParticleKind.SCULK_SOUL), VfxMath.polar(.5, i * .8, .3 + .1 * i)); }
        }
    }
    /** A stone with a name on it, a mound before it, and a flame that burns down with the time. */
    static final class Grave extends TrackedEffect {
        private final String name; private final int ticks;
        Grave(Anchor place, String name, int ticks) { super(place, ticks + 12, 12); this.name = name; this.ticks = ticks; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double up = pop(span(age, 2, 9)) * (1 - in(closing)), dug = out(span(age, 0, 5)) * (1 - in(closing)), lean = .1 + .5 * in(closing);
            if (up < .03) return;
            V foot = new V(0, 0, 1.95); Quat turn = Quat.axis(LEFT, lean);
            c.model(0, STONE, foot.add(turn.rotate(new V(0, .42 * up, 0))), new V(.82, .84 * up, .17), turn);
            c.model(1, STONE, foot.add(turn.rotate(new V(0, .9 * up, 0))), new V(.56, .16 * up, .16), turn);
            c.model(2, CRACKED, foot.add(new V(0, .06, 0)), new V(1.05, .14 * up, .4), Quat.IDENTITY);
            c.model(3, EARTH, new V(0, .03, .75), new V(.86, .16 * dug, 1.9), Quat.axis(V.UP, .04)); c.model(4, EARTH, new V(.03, .07, .8), new V(.56, .18 * dug, 1.4), Quat.axis(V.UP, -.08));
            if (age > 8 && closing == 0) c.model(5, Look.glyph(name, 0xFFBFEFE8), foot.add(turn.rotate(new V(0, .5, -.1))), Math.min(.17, 1.3 / Math.max(1, name.length())), turn.mul(Quat.axis(V.UP, Math.PI)));
            double left = 1 - span(age, 0, ticks), flame = (.12 + .24 * left) * (.9 + .1 * Math.sin(age * .7)) * up;
            c.model(6, GRAVE, new V(-.62, .12 * up, 1.8), new V(.2, .24 * up, .2), Quat.IDENTITY); c.model(7, WISP, new V(-.62, .24 * up + flame / 2, 1.8), new V(flame * .8, flame, flame * .8), Quat.axis(V.UP, age * .05));
            if (age == 0) { c.sound(Layer.IMPACT, "block.rooted_dirt.break", 1f, .6f); c.sound(Layer.IMPACT, "block.gravel.break", .8f, .7f); }
            if (age < 14) debris(c, 8, EARTH, 6, new V(0, .1, .6), .09, .28, age, .16);
            if (age == 6) c.sound(Layer.IMPACT, "block.deepslate.place", 1f, .6f);
            if (age % 100 == 60) c.sound(Layer.BODY, "block.bell.use", .2f, .5f);
        }
    }
    /** A hand comes out of the ground first, then the rest of him. */
    static final class Rise implements Effect {
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas c) {
            double up = pop(span(age, 0, 5)) * (1 - in(span(age, 14, 25)));
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 6; double grab = smooth(span(age, 5, 10)), tall = (s < 0 ? 1.15 : .85) * up;
                if (tall < .05) continue;
                V foot = side(s, .95, 0, .9), wrist = foot.add(side(s, -.05 + .3 * grab, tall * (1 - .45 * grab), .1 + .25 * grab));
                c.beam(k, BONE, foot, wrist, .14); c.model(k + 1, BONE, wrist, new V(.24, .2, .24), Quat.IDENTITY);
                for (int f = -1; f <= 1; f++) c.beam(k + 3 + f, BONE, wrist.add(new V(f * .09, .06, 0)), wrist.add(new V(f * (.14 - .05 * grab), .3 - .3 * grab, .05 + .26 * grab)), .065);
            }
            double crater = out(span(age, 0, 4)) * (1 - in(span(age, 16, 25)));
            for (int i = 0; i < 7; i++) if (crater > .03) c.model(12 + i, i % 2 == 0 ? EARTH : GRAVE, VfxMath.polar(1.05, i * .9, .06), new V(.5, .26, .3).mul(crater), Quat.axis(V.UP, i * .9).mul(Quat.axis(LEFT, -.5)));
            debris(c, 20, EARTH, 8, new V(0, .1, 0), .13, .4, age, .2);
            if (age == 0) { c.sound(Layer.IMPACT, "block.rooted_dirt.break", 1f, .5f); c.sound(Layer.IMPACT, "entity.zombie_villager.converted", .35f, .6f); c.sound(Layer.BODY, "entity.skeleton.ambient", .9f, .6f); wave(c, Layer.IMPACT, ParticleKind.SCULK_SOUL, new V(0, .1, 0), 16, .12); }
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO), other = new Anchor(new V(0, 0, 5));
        return switch (skill) {
            case "undead_drain" -> Timeline.of(60).add(0, new Statue(hero, 60)).add(0, new Dummy(60), new V(0, 0, 5)).add(0, new Hands(other, .6, 1.8, 30), new V(0, 0, 5)).add(0, new Souls(hero, other, 1.8, 5, 6));
            case "undead_head" -> {
                // Once with nobody following, so that it bites twice; once with the body after it.
                Anchor first = new Anchor(new V(0, 1.5, .4)).turn(V.FORWARD), second = new Anchor(new V(0, 1.5, .4)).turn(V.FORWARD), self = new Anchor(new V(0, 1.2, 0)); V down = new V(0, 0, 6.6);
                yield Timeline.of(130).each(age -> {
                    fly(first, down, age); if (age >= 10 && age < 38) first.value = (age - 9) / 28.0;
                    if (age == 38) first.phase = Head.RETURNS;
                    if (age >= 38 && age < 45) first.turn(new V(0, .2, -1)).move(down.lerp(self.at(), (age - 38) / 7.0));
                    if (age == 45) first.end();
                    fly(second, down, age - 70); if (age == 92) { second.end(); hero.move(down); }
                }).add(0, new Statue(hero, 130)).add(0, new Dummy(130), new V(0, 0, 5)).add(0, new Head(first, 60), first.at()).add(0, new Way(first, self, 60), first.at()).add(6, new Bite(.6), new V(0, 1, 5)).add(40, new Bite(.6), new V(0, 1, 5), new V(0, 0, -1))
                        .add(70, new Head(second, 50), second.at()).add(76, new Bite(.6), new V(0, 1, 5)).add(92, new Bones(false)).add(92, new Bones(true), down);
            }
            case "undead_grave" -> {
                Anchor place = new Anchor(new V(-1.5, 0, 0)); V far = new V(1.5, 0, 4); hero.move(place.at());
                yield Timeline.of(120).each(age -> { if (age > 12 && age <= 32) hero.move(place.at().lerp(far, (age - 12) / 20.0)); if (age == 60) { hero.end(); place.end(); } })
                        .add(0, new Statue(hero, 120), place.at()).add(63, new Statue(new Anchor(place.at()), 57), place.at()).add(0, new Dummy(120), new V(1.5, 0, 5.4)).add(0, new Grave(place, "這裡有人", 110), place.at()).add(60, new Bones(false), far).add(62, new Rise(), place.at());
            }
            default -> null;
        };
    }
    private static void fly(Anchor head, V down, int age) {
        if (age < 0 || age > 12) return;
        head.phase = age < 10 ? 0 : Head.LIES;
        if (age < 10) head.move(new V(0, 1.5 - (age < 6 ? 0 : (age - 6) * .3), .4 + Math.min(6.2, age * .8))); else head.move(down).turn(new V(0, 0, -1));
    }
}
