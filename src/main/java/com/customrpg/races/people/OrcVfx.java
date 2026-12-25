package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** A mouth larger than its owner. */
final class OrcVfx {
    private OrcVfx() {}
    private static final Look HIDE = Look.block("red_sandstone"), HIDE_DARK = Look.block("smooth_red_sandstone");

    /** A skull of sandstone and bone rises behind the head, tears its jaws apart and roars. */
    static final class Roar extends TrackedEffect {
        static final int ROAR = 9;
        Roar(Anchor anchor) { super(anchor, 32, 7); }
        @Override public double extent() { return 14; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = 1.2 * pop(span(age, 0, 6)) * (1 - in(closing));
            if (size < .03) return;
            double gape = age < ROAR - 4 ? .12 : age < ROAR ? .12 * (1 - span(age, ROAR - 4, ROAR)) : (out(span(age, ROAR, ROAR + 3)) + .07 * Math.sin(age * 2.3)) * (1 - span(age, 22, 26));
            double rear = age < ROAR ? .28 * smooth(span(age, 3, ROAR - 1)) : .28 * (1 - out(span(age, ROAR, ROAR + 3))) - .1;
            V hinge = new V(0, 3.15 - .5 * (1 - span(age, 0, 5)), -1 - rear * .8);
            Quat head = Quat.axis(LEFT, -rear), upper = head.mul(Quat.axis(LEFT, -gape * .5)), lower = head.mul(Quat.axis(LEFT, gape * .62));
            part(c, 0, HIDE, hinge, upper, size, new V(0, .46, .42), new V(1.3, .72, 1.0));
            part(c, 1, HIDE_DARK, hinge, upper, size, new V(0, .3, 1.16), new V(1.02, .44, .78));
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 2 : 8;
                // A heavy brow, drawn down over a small hot eye, makes it angry.
                piece(c, k, BONE, hinge, upper, size, side(s, .36, .8, .86), new V(.66, .18, .3), Quat.axis(V.FORWARD, s * .42));
                part(c, k + 1, GLOW, hinge, upper, size, side(s, .36, .6, .94), new V(.2, .15, .1));
                piece(c, k + 2, BONE, hinge, upper, size, side(s, .86, .86, .12), new V(.2, .72, .2), Quat.axis(V.FORWARD, -s * .9));
                part(c, k + 3, BONE, hinge, upper, size, side(s, .36, .0, 1.4), new V(.13, .3, .13));
                part(c, k + 4, BONE, hinge, upper, size, side(s, .42, .04, .95), new V(.11, .2, .11));
                piece(c, k + 5, BONE, hinge, lower, size, side(s, .5, .3, 1.46), new V(.22, .78, .22), Quat.axis(V.FORWARD, -s * .2).mul(Quat.axis(LEFT, .18)));
            }
            part(c, 14, HIDE, hinge, lower, size, new V(0, -.14, .72), new V(1.12, .28, 1.35));
            part(c, 15, HIDE_DARK, hinge, lower, size, new V(0, -.18, 1.38), new V(.86, .34, .3));
            for (int i = 0; i < 2; i++) part(c, 16 + i, BONE, hinge, lower, size, new V(i == 0 ? -.18 : .18, .06, 1.44), new V(.12, .18, .12));
            if (age == 0) c.sound(Layer.WARNING, "entity.polar_bear.warning", .7f, .55f);
            if (age == ROAR) {
                c.sound(Layer.IMPACT, "entity.ravager.roar", 1f, .65f); c.sound(Layer.IMPACT, "entity.polar_bear.warning", 1f, .5f); c.sound(Layer.BODY, "item.goat_horn.sound.7", .35f, .8f);
            }
            // The roar itself: rings that leave the mouth and widen.
            if (age >= ROAR && age < ROAR + 12) for (int wave = 0; wave < 3; wave++) {
                double t = span(age, ROAR + wave * 3, ROAR + 5 + wave * 3);
                if (t > 0 && t < 1) circle(c, Layer.OUTLINE, Paint.dust(0xE8742C, 1.5f), new V(0, 3, .9 + 3.4 * t), V.FORWARD, .5 + 1.5 * t, 16, wave);
            }
        }
        private static void part(Canvas c, int slot, Look look, V hinge, Quat turn, double size, V at, V scale) { piece(c, slot, look, hinge, turn, size, at, scale, Quat.IDENTITY); }
        private static void piece(Canvas c, int slot, Look look, V hinge, Quat turn, double size, V at, V scale, Quat own) {
            c.model(slot, look, hinge.add(turn.rotate(at.mul(size))), scale.mul(size), turn.mul(own));
        }
    }
    /** Where the roar passes, tusks break out of the ground and sink again. The outer ring is the reach of it. */
    static final class Tusks implements Effect {
        private final double radius;
        Tusks(double radius) { this.radius = radius; }
        @Override public int duration() { return 24; }
        @Override public void frame(int age, Canvas c) {
            int slot = 0;
            for (int ring = 0; ring < 2; ring++) {
                int count = ring == 0 ? 6 : 10, start = ring * 4;
                double reach = radius * (ring == 0 ? .5 : .96), grow = pop(span(age, start, start + 4)) * (1 - in(span(age, start + 9, start + 16)));
                for (int i = 0; i < count; i++, slot += 2) {
                    double a = (i + ring * .5) * Math.PI * 2 / count + .12 * jitter(c.seed(), i + ring * 20), long_ = (.95 + .45 * noise(c.seed(), i + ring * 30)) * (ring == 0 ? .8 : 1.1) * grow;
                    if (long_ < .03) continue;
                    V foot = VfxMath.polar(reach, a, -.06), way = VfxMath.polar(.45, a, 1).unit(), elbow = foot.add(way.mul(long_ * .6));
                    column(c, slot, BONE, foot, way, long_ * .65, .27, i);
                    column(c, slot + 1, BONE, elbow, VfxMath.polar(-.25, a, 1), long_ * .55, .15, i);
                }
                if (age == start) circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "red_sandstone"), new V(0, .15, 0), V.UP, reach, ring == 0 ? 18 : 34, 0);
            }
            if (age == 0) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 26, .38); c.sound(Layer.BODY, "block.bone_block.break", 1f, .6f); }
            if (age == 4) c.sound(Layer.BODY, "entity.evoker_fangs.attack", .5f, .6f);
        }
    }
    /** Hot shoulders while the rage lasts. */
    static final class Embers extends TrackedEffect {
        Embers(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, Roar.ROAR, Roar.ROAR + 5)) * (1 - closing);
            if (size < .03) return;
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 3;
                c.model(k, MAGMA, side(s, .4, 1.45, -.06), (.22 + .03 * Math.sin(age * .5 + s)) * size, Quat.axis(new V(1, 0, 1), .5));
                column(c, k + 1, BONE, side(s, .42, 1.5, -.06), side(s, .8, 1, -.15), .42 * size, .1, 0);
                column(c, k + 2, BONE, side(s, .36, 1.5, -.16), side(s, .25, 1, -.4), .34 * size, .08, 0);
                if ((age + s) % 5 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .02), side(s, .42, 1.62, -.1));
            }
        }
    }
    /** Two tusks close on whoever was not ready yet. */
    static final class First implements Effect {
        private static final int BITE = 3;
        @Override public int duration() { return 13; }
        @Override public void frame(int age, Canvas c) {
            double open = 1 - in(span(age, 0, BITE)), gone = in(span(age, 8, 13));
            for (int s = -1; s <= 1; s += 2) {
                V root = side(s, .75 + .45 * open, -.55 - .25 * open, -.1), way = side(s, -.55, 1, 0).unit();
                column(c, s < 0 ? 0 : 2, BONE, root, way, .62 * (1 - gone), .2, 0); column(c, s < 0 ? 1 : 3, BONE, root.add(way.mul(.5)), side(s, -.95, .5, 0).unit(), .42 * (1 - gone), .12, 0);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.hoglin.attack", .5f, 1.1f);
            if (age != BITE) return;
            circle(c, Layer.IMPACT, Paint.dust(0xE8742C, 1.3f), V.ZERO, V.FORWARD, .55, 14, 0); burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 12, .35);
            c.sound(Layer.IMPACT, "entity.player.attack.knockback", .8f, .8f);
        }
    }

    /** Two long tusks and a plate of stone, carried low before the body like the head of a boar: below the eyes of whoever runs. */
    static final class Horns extends TrackedEffect {
        static final int TAIL = 7;
        Horns(Anchor anchor, int ticks) { super(anchor, ticks, TAIL); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grown = pop(span(age, 0, OrcSkills.LOWER)) * (1 - in(closing));
            if (age == 0) { c.sound(Layer.WARNING, "entity.goat.prepare_ram", .9f, .55f); c.sound(Layer.WARNING, "entity.hoglin.angry", .7f, .7f); }
            if (age == OrcSkills.LOWER) c.sound(Layer.BODY, "entity.ravager.attack", .7f, .8f);
            if (grown < .03) return;
            boolean runs = age >= OrcSkills.LOWER && closing == 0; double bob = runs ? .07 * Math.sin(age * 1.25) : 0, back = age < OrcSkills.LOWER ? -.35 * swell(span(age, 0, OrcSkills.LOWER + 2)) : 0;
            // Whoever runs is a step ahead of what the server shows him: without this he would see the tusks at his feet.
            back += OrcSkills.PACE * smooth(span(age, OrcSkills.LOWER, OrcSkills.LOWER + 3)) * (1 - closing);
            c.model(0, HIDE, new V(0, .66 + bob, .95 + back), new V(.92, .46, .4).mul(grown), Quat.axis(LEFT, .3));
            c.model(1, HIDE_DARK, new V(0, .56 + bob, 1.18 + back), new V(.62, .3, .3).mul(grown), Quat.axis(LEFT, .3));
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 2 : 6; V root = side(s, .48, .62 + bob, .95 + back), bend = root.add(side(s, .34, -.12, .42).mul(grown)), rise = bend.add(side(s, -.02, .16, .55).mul(grown));
                column(c, k, BONE, root, bend.sub(root), .62 * grown, .24, 0); column(c, k + 1, BONE, bend, rise.sub(bend), .62 * grown, .18, 0); column(c, k + 2, BONE, rise, side(s, -.3, .42, .4), .5 * grown, .11, 0);
                // The shoulders behind it, for everybody else.
                c.model(k + 3, HIDE, side(s, .38, 1.36 + bob, -.1), new V(.34, .26, .44).mul(grown), Quat.axis(V.FORWARD, -s * .3));
            }
            if (!runs) return;
            for (int i = 0; i < 4; i++) {
                double t = ((age + i * 3) % 12) / 12.0; int s = i % 2 == 0 ? 1 : -1;
                c.model(10 + i, HIDE_DARK, side(s, .25 + .5 * t * noise(c.seed(), i + age / 12), .1 + 1.5 * t * (1 - t), -.4 - 2.2 * t), .24 * (1 - t * .7), Quat.axis(scatter(c.seed(), i), t * 7));
            }
            for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "red_sandstone"), new V(.5 * jitter(c.seed() + age, i), .1, -.3));
            if (age % 5 == 0) { c.sound(Layer.BODY, "entity.ravager.step", .8f, .8f + .1f * (age % 2)); c.point(Layer.BODY, Paint.of(ParticleKind.CLOUD), new V(0, .15, -.5)); }
        }
    }
    /** Something hard met something harder: tusks burst out of the place. At a wall it cracks open. Right before the orc they stay low, out of his eyes. */
    static final class Crash implements Effect {
        private final boolean wall, low;
        Crash(boolean wall, boolean low) { this.wall = wall; this.low = low; }
        @Override public int duration() { return wall ? 26 : 18; }
        @Override public void frame(int age, Canvas c) {
            V at = new V(0, low ? .45 : 1, low ? .95 : .75); int count = wall ? 9 : 6; double gone = 1 - in(span(age, duration() - 9, duration()));
            for (int i = 0; i < count; i++) {
                double a = low ? (i % 2 == 0 ? 1 : -1) * (1.15 + .8 * i / count) : i * Math.PI * 2 / count + .25 * jitter(c.seed(), i), long_ = (wall ? 1.3 : .8) * (.75 + .5 * noise(c.seed(), i + 20)) * out(span(age, 0, 3)) * gone;
                V way = new V(Math.sin(a), Math.cos(a), -.35).unit();
                column(c, i * 2, BONE, at.add(way.mul(.3)), way, long_ * .7, .2, i); column(c, i * 2 + 1, BONE, at.add(way.mul(.3 + long_ * .6)), way.add(new V(0, .25, -.45)), long_ * .5, .11, i);
            }
            debris(c, 20, wall ? HIDE_DARK : HIDE, wall ? 9 : 5, at, .16, low ? .2 : .32, age, low ? .22 : .3);
            if (age != 0) return;
            circle(c, Layer.IMPACT, Paint.dust(0xE8742C, 1.8f), at, V.FORWARD, low ? .6 : 1.3, low ? 14 : 26, 0); burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 14, .5);
            if (low) wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, .6), wall ? 14 : 8, .2); else burst(c, Layer.IMPACT, ParticleKind.CLOUD, at, 12, .25);
            c.sound(Layer.IMPACT, "entity.goat.ram_impact", 1f, wall ? .6f : .8f); if (wall) { c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .7f, .8f); c.sound(Layer.BODY, "entity.zombie.attack_wooden_door", .5f, .5f); }
        }
    }
    /** Whoever was thrown spins a swirl of dust and bone behind him. */
    static final class Thrown extends TrackedEffect {
        Thrown(Anchor anchor, int ticks) { super(anchor, ticks, 5); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, 0, 3)) * (1 - closing);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .6f); c.sound(Layer.BODY, "entity.goat.long_jump", .8f, .6f); }
            if (size < .03) return;
            for (int arm = 0; arm < 2; arm++) for (int i = 0; i < 4; i++) {
                double a = age * .75 + arm * Math.PI - i * .5; V at = new V(Math.sin(a) * .85, Math.cos(a) * .85, -i * .32);
                c.model(arm * 4 + i, i == 0 ? GLOW : BONE, at, new V(.14, .14, .5).mul(size * (1 - i * .17)), Quat.look(new V(Math.cos(a), -Math.sin(a), .5)));
            }
            if (age % 2 == 0) c.point(Layer.BODY, Paint.dust(0xE8742C, 1.4f), new V(0, 0, -.6));
        }
    }
    /** A ring of tusks around two. Nobody carries it along: it stands where the challenge was heard. */
    static final class Ring extends TrackedEffect {
        static final int WON = 1; private static final int BEAT = 20;
        private final double radius; private final int count;
        Ring(Anchor anchor, double radius, int ticks) { super(anchor, ticks, 12); this.radius = radius; count = Math.clamp(Math.round(radius * 2), 12, 20); }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean won = anchor.phase == WON; double pulse = age > 14 ? Math.max(0, 1 - (age % BEAT) / 6.0) : 0;
            for (int i = 0; i < count; i++) {
                // It closes from both ends, behind him and behind the other.
                double a = i * Math.PI * 2 / count, late = 6 * Math.abs(Math.sin(a)), rise = pop(span(age, late, late + 6));
                double long_ = 1.55 * (.85 + .3 * noise(c.seed(), i)) * rise * (won ? 1 + .7 * swell(closing) : 1), sink = won ? 0 : 1.7 * in(closing);
                if (won) long_ *= 1 - in(Math.max(0, closing * 2 - 1));
                if (long_ < .04 || sink > 1.6) continue;
                V foot = VfxMath.polar(radius, a, -.1 - sink), lean = VfxMath.polar(won ? .55 * closing - .2 : .22, a, 1).unit(), elbow = foot.add(lean.mul(long_ * .55));
                column(c, i * 2, BONE, foot, lean, long_ * .6, .34, i); column(c, i * 2 + 1, BONE, elbow, VfxMath.polar(-.45 - .15 * pulse, a, 1), long_ * .55, .19, i);
                if (age == (int) late + 1) { c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "red_sandstone"), VfxMath.polar(radius, a, .15)); if (i % 3 == 0) c.soundAt(Layer.BODY, VfxMath.polar(radius, a, 0), "entity.evoker_fangs.attack", .5f, .6f); }
            }
            if (age == 0) { c.sound(Layer.WARNING, "item.goat_horn.sound.2", .5f, .8f); c.sound(Layer.IMPACT, "block.bone_block.break", 1f, .6f); }
            if (closing == 0 && age > 14 && age % BEAT == 0) { circle(c, Layer.OUTLINE, Paint.dust(0xE8742C, 1.2f), new V(0, .12, 0), V.UP, radius, 40, 0); c.sound(Layer.BODY, "block.note_block.basedrum", .8f, .6f); }
            if (closing == 0 && age > 14 && age % BEAT == 5) c.sound(Layer.BODY, "block.note_block.basedrum", .5f, .8f);
            if (closing > 0 && closing < .1) c.sound(Layer.IMPACT, won ? "entity.ravager.celebrate" : "block.gravel.break", won ? 1f : .8f, won ? .8f : .6f);
        }
    }
    /** Two crossed tusks above the one who was called out. */
    static final class Challenged extends TrackedEffect {
        Challenged(Anchor anchor, int ticks) { super(anchor, ticks, 6); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 2, 8)) * (1 - in(closing)), high = .5 + .5 * (1 - out(span(age, 2, 9)));
            if (size < .03) return;
            for (int s = -1; s <= 1; s += 2) {
                V root = side(s, .34, high, 0), way = side(s, -.62, .7, 0).unit();
                column(c, s < 0 ? 0 : 2, BONE, root, way, .62 * size, .15, 0); column(c, s < 0 ? 1 : 3, BONE, root.add(way.mul(.52 * size)), side(s, -.2, 1, 0).unit(), .32 * size, .09, 0);
            }
            c.model(4, GLOW, new V(0, high + .34, 0), .17 * size, Quat.axis(V.FORWARD, Math.PI / 4));
        }
    }
    /** He fell: a chain of teeth climbs up the winner and vanishes above his belt. */
    static final class Trophy extends TrackedEffect {
        Trophy(Anchor anchor) { super(anchor, 30, 8); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double up = smooth(span(age, 0, 18)), size = pop(span(age, 0, 5)) * (1 - in(closing));
            if (size > .03) for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + age * .09; V at = VfxMath.polar(1.25 - .3 * up, a, .1 + .85 * up);
                column(c, i, i % 4 == 0 ? GLOW : BONE, at, VfxMath.polar(.4, a, i % 4 == 0 ? .2 : -1), (i % 4 == 0 ? .16 : .36) * size, .13 * size, i);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.goat_horn.sound.1", .5f, 1f); c.sound(Layer.BODY, "entity.player.levelup", .3f, .6f); }
            if (age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.HEART), VfxMath.polar(.8, age, .5));
        }
    }

    // ---- demonstrations

    /** A straw enemy that can be carried away. */
    private static final class Straw extends TrackedEffect {
        private final Dummy straw;
        Straw(Anchor anchor, int ticks) { super(anchor, ticks, 1); straw = new Dummy(ticks); }
        @Override protected void draw(int age, double closing, Canvas c) { straw.frame(age, c); }
    }
    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "orc_roar" -> Timeline.of(80).add(0, new Statue(hero, 80)).add(0, new Roar(hero)).add(Roar.ROAR, new Tusks(6)).add(0, new Embers(hero, 78));
            case "orc_charge" -> {
                // He runs, somebody comes along, and out he flies.
                Anchor foe = new Anchor(new V(0, 0, .6)), flown = new Anchor(new V(-.6, 1.8, 3)); int met = 26, thrown = 46;
                yield Timeline.of(92).each(age -> {
                    double run = span(age, OrcSkills.LOWER, thrown) * 8; hero.move(new V(0, 0, run - 5));
                    if (age >= met && age < thrown) foe.move(hero.at().add(new V(-.65, .9, -.4))); else if (age >= thrown) foe.move(new V(-.65 * (1 - span(age, thrown, thrown + 14)), Math.max(0, .9 + 1.6 * span(age, thrown, thrown + 14) * (1 - span(age, thrown, thrown + 14)) - .9 * span(age, thrown, thrown + 14)), 2.6 + 4 * span(age, thrown, thrown + 14)));
                    flown.move(foe.at().add(new V(0, .9, 0)));
                    if (age == thrown + 14) flown.end();
                }).add(0, new Statue(hero, 92)).add(0, new Straw(foe, 92), new V(0, 0, .6)).add(0, new Horns(hero, thrown + Horns.TAIL)).add(met, new First(), new V(0, 1, .6)).add(thrown, new Thrown(flown, 24), new V(-.6, 1.8, 3)).add(thrown + 14, new Crash(true, false), new V(0, 0, 6));
            }
            case "orc_duel" -> {
                Anchor ring = new Anchor(V.ZERO), foe = new Anchor(V.ZERO);
                yield Timeline.of(120).each(age -> { if (age == 80) { ring.phase = Ring.WON; ring.end(); foe.end(); } })
                        .add(0, new Statue(new Anchor(V.ZERO), 120), new V(0, 0, -1.5)).add(0, new Dummy(82), new V(0, 0, 1.5)).add(0, new Ring(ring, 3.6, 110)).add(0, new Challenged(foe, 110), new V(0, 1.9, 1.5))
                        .add(50, new First(), new V(0, 1.1, 1.5)).add(68, new First(), new V(0, 1.1, 1.5)).add(80, new Trophy(new Anchor(V.ZERO)), new V(0, 0, -1.5));
            }
            default -> null;
        };
    }
}
