package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Two fists, no finesse. */
final class GolemVfx {
    private GolemVfx() {}
    private static final Look IRON = Look.block("iron_block"), FLAGSTONE = Look.block("polished_andesite");

    /** Fists as large as a man come down left and right. The floor answers in two rings. */
    static final class Fists implements Effect {
        static final int SLAM = 10;
        private final double radius;
        Fists(double radius) { this.radius = radius; }
        @Override public int duration() { return SLAM + 30; }
        @Override public void frame(int age, Canvas c) {
            double size = pop(span(age, 0, 5)) * (1 - in(span(age, SLAM + 14, SLAM + 22)));
            double y = age < 6 ? 2.6 + 1.2 * smooth(span(age, 1, 6)) : 3.8 * (1 - in(span(age, 6, SLAM))) + (age < SLAM ? 0 : .1 * Math.max(0, 1 - (age - SLAM) / 5.0) * Math.cos(age * 2)) + 1.6 * in(span(age, SLAM + 12, SLAM + 22));
            if (size > .03) for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 10;
                V fist = side(s, 1.62, y, .45);
                Quat tilt = Quat.axis(V.FORWARD, s * .1 * (1 - span(age, 6, SLAM)));
                set(c, k, IRON, fist, tilt, size, new V(0, .5, 0), new V(1.12, .92, 1.0));
                for (int f = 0; f < 4; f++) set(c, k + 1 + f, IRON, fist, tilt, size, new V(-.42 + .28 * f, .42, .56), new V(.25, .66, .26));
                set(c, k + 5, IRON, fist, tilt.mul(Quat.axis(V.UP, s * .3)), size, side(s, -.64, .42, .3), new V(.28, .34, .66));
                set(c, k + 6, FLAGSTONE, fist, tilt, size, new V(0, 1.06, -.04), new V(.9, .24, .86));
                set(c, k + 7, IRON, fist, tilt, size, new V(0, 1.85, -.08), new V(.78, 1.4, .74));
                set(c, k + 8, Look.block("vine[south=true]"), fist, tilt, size, new V(0, 1.75, .32), new V(.8, 1.1, .8));
            }
            if (age >= SLAM) {
                int t = age - SLAM;
                for (int ring = 0; ring < 2; ring++) {
                    int count = ring == 0 ? 6 : 10;
                    double reach = radius * (ring == 0 ? .5 : .93), lift = out(span(t, ring * 3, ring * 3 + 3)) * (1 - smooth(span(t, ring * 3 + 6, 24))), gone = 1 - in(span(t, 20, 30));
                    for (int i = 0; i < count; i++) {
                        double a = (i + ring * .5) * Math.PI * 2 / count + .08 * jitter(c.seed(), i + ring * 12);
                        if (t < ring * 3 || gone < .03) continue;
                        V out = VfxMath.polar(1, a, 0);
                        Quat flat = Quat.look(out).mul(Quat.axis(LEFT, -(.15 + .75 * lift)));
                        c.model(24 + ring * 6 + i, i % 3 == 0 ? Look.block("cracked_stone_bricks") : FLAGSTONE, VfxMath.polar(reach, a, .02 + .42 * lift), new V((.95 + .3 * noise(c.seed(), i)) * gone, .17, .8 * gone), flat);
                    }
                    if (t == ring * 3) { circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "stone"), new V(0, .2, 0), V.UP, reach, 18 + 16 * ring, 0); c.sound(Layer.BODY, "block.stone.break", 1f, .6f); }
                }
                debris(c, 42, FLAGSTONE, 6, new V(0, .1, .5), .22, .4, t, .24 * (1 - span(t, 14, 22)) + .005);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.iron_golem.repair", .8f, .5f);
            if (age == SLAM) {
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 30, .36);
                c.sound(Layer.IMPACT, "entity.iron_golem.attack", 1f, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .5f, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .55f, .6f);
            }
        }
        private static void set(Canvas c, int slot, Look look, V center, Quat turn, double size, V at, V scale) { c.model(slot, look, center.add(turn.rotate(at.mul(size))), scale.mul(size), turn); }
    }
    /** Stone around the waist while it lasts. */
    static final class Plates extends TrackedEffect {
        Plates(Anchor anchor, int ticks) { super(anchor, ticks, 7); }
        @Override public int sampleBudget() { return 20; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2, size = pop(span(age, Fists.SLAM + i * 2, Fists.SLAM + 6 + i * 2)) * (1 - in(closing));
                if (size < .03) continue;
                Quat face = Quat.look(VfxMath.polar(1, a, 0));
                V at = VfxMath.polar(.5 + .5 * closing, a, .92 - .5 * closing);
                c.model(i * 2, FLAGSTONE, at, new V(.52, .5, .1).mul(size), face); c.model(i * 2 + 1, IRON, at.add(VfxMath.polar(.04, a, 0)), new V(.2, .2, .08).mul(size), face.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
                if (age == Fists.SLAM + i * 2) c.sound(Layer.BODY, "block.stone.place", .7f, .7f + .1f * i);
            }
        }
    }

    /** He landed. The floor noticed. */
    static final class Landing implements Effect {
        private final double radius;
        Landing(double radius) { this.radius = radius; }
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            double lift = out(span(age, 0, 2)) * (1 - smooth(span(age, 3, 11))), gone = 1 - in(span(age, 8, 14));
            for (int i = 0; i < 7; i++) {
                double a = i * Math.PI * 2 / 7 + .2 * jitter(c.seed(), i);
                c.model(i, i % 3 == 0 ? Look.block("cracked_stone_bricks") : FLAGSTONE, VfxMath.polar(radius * .8, a, .02 + .25 * lift), new V(.8 * gone + .01, .14, .55 * gone + .01), Quat.look(VfxMath.polar(1, a, 0)).mul(Quat.axis(LEFT, -.7 * lift)));
            }
            if (age != 0) return;
            circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "stone"), new V(0, .12, 0), V.UP, radius, 22, 0); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 12, .2);
            c.sound(Layer.IMPACT, "entity.iron_golem.attack", .8f, .5f);
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "golem_quake" -> Timeline.of(80).add(0, new Statue(hero, 80)).add(0, new Fists(4.5)).add(0, new Plates(hero, 76));
            case "golem_throw" -> {
                int press = 40, fly = 8; V stood = new V(0, 0, 2.4), over = new V(0, 2.1, 0), goal = new V(0, 0, 8); Anchor load = new Anchor(stood);
                yield Timeline.of(90).each(age -> {
                    if (age <= GolemThrow.UP) { double t = span(age, 0, GolemThrow.UP); load.move(new V(0, over.y() * out(t), stood.z() * (1 - in(t)))); }
                    if (age == press) load.phase = 1;
                    if (age >= press) { double t = span(age, press, press + fly); load.move(over.lerp(goal, t).add(new V(0, .9 * swell(t), 0))); }
                    if (age == press + fly) load.end();
                }).add(0, new Statue(hero, 90)).add(0, new Straw(load, press + fly + 6), stood).add(0, new Dummy(90), goal).add(0, new GolemThrow.Grip(load, hero, V.FORWARD, false, 80), stood).add(press + fly, new GolemThrow.Crash(2.2, false), goal);
            }
            case "golem_word" -> {
                double range = 8, angle = Math.toRadians(70); int second = 44, third = 84; V foe = new V(0, 0, 4); Anchor straw = new Anchor(foe);
                yield Timeline.of(130).each(age -> { if (age >= second + GolemWord.SAID) { double t = span(age, second + GolemWord.SAID, second + GolemWord.SAID + 12); straw.move(foe.add(new V(0, 1.1 * swell(t), 5 * out(t)))); } })
                        .add(0, new Statue(hero, 130)).add(0, new Straw(straw, 130), foe).add(0, new GolemWord.Letter(GolemWord.HALT, range, angle, .62)).add(GolemWord.SAID, new GolemWord.Stones(java.util.List.of(foe), V.ZERO, V.FORWARD, 24))
                        .add(second, new GolemWord.Letter(GolemWord.BEGONE, range, angle, .62)).add(third, new GolemWord.Letter(GolemWord.WELL, range, angle, .62));
            }
            default -> null;
        };
    }
    /** A dummy that is thrown about. */
    private static final class Straw extends TrackedEffect {
        Straw(Anchor anchor, int ticks) { super(anchor, ticks, 1); }
        @Override protected void draw(int age, double closing, Canvas c) { if (closing == 0) new Dummy(1).frame(1, c); }
    }
}
