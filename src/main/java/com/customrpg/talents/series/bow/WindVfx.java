package com.customrpg.talents.series.bow;

import com.customrpg.talents.series.bow.BowVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.bow.BowVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Wind that has caught something: a leg, a body in flight, a ball with arrows in it, two bows, and the arrow that stays. */
final class WindVfx {
    private WindVfx() {}
    private static final Look LEAF = Look.block("azalea_leaves"), PETAL = Look.block("flowering_azalea_leaves");
    private static final int GREEN = 0xCFF3C4;

    /** A leg of wind sweeps low around the caster, from the right behind to the left; it strikes when it points forward. */
    static final class Kick implements Effect {
        /** When it lands in combat. The picture runs behind, so it points forward earlier. */
        static final int LAND = 5;
        private static final int STRIKE = 3, TRAIL = 7;
        @Override public int duration() { return 20; }
        /** The angle of the leg; 0 is straight ahead. */
        private static double angle(double age) { return age < STRIKE ? -2.7 * (1 - in(Math.max(0, age) / STRIKE)) : 1.9 * smooth(span(age, STRIKE, STRIKE + 8)); }
        private static V foot(double age, double reach) { double a = angle(age); return VfxMath.polar(reach, a, .62 + .3 * Math.cos(a)); }
        @Override public void frame(int age, Canvas c) {
            double grow = out(span(age, 0, 2)), gone = in(span(age, STRIKE + 5, STRIKE + 10)), leg = grow * (1 - gone);
            if (leg > .03) {
                V hip = new V(0, .82, 0), foot = foot(age, 2.15), out = foot.sub(hip).unit(), knee = hip.add(out.mul(1.15)).add(new V(0, .1, 0));
                c.beam(0, SNOW, hip.add(out.mul(.5)), knee, .3 * leg);
                c.beam(1, AIR, knee, foot, .25 * leg);
                Quat q = Quat.look(out);
                c.model(2, RED, foot.add(out.mul(.05)), new V(.36, .4, .44).mul(leg), q);
                c.model(3, BULL, foot.add(out.mul(.3)).add(new V(0, .14, 0)), new V(.38, .7, .16).mul(leg), q);
            }
            // The path of the foot stays in the air as a blade that thins out from behind.
            for (int i = 0; i < TRAIL; i++) {
                double head = Math.min(age, STRIKE + 8), a = angle(head) - i * .34, b = a - .34, p = 1 - i / (double) TRAIL, left = 1 - in(span(age, STRIKE + 3 - i * .4, STRIKE + 13 - i * .6));
                if (b < -2.8 || age < 1 || left < .03) continue;
                V from = VfxMath.polar(2, a, .62 + .3 * Math.cos(a)), to = VfxMath.polar(2, b, .62 + .3 * Math.cos(b)), along = to.sub(from);
                c.model(4 + i, i % 3 == 1 ? AIR : i % 3 == 2 ? GLASS : SNOW, from.lerp(to, .5), new V(.62 * p * left, .05, along.length() * 1.12), Quat.look(along, new V(0, 1, 0)));
            }
            int t = age - STRIKE;
            for (int i = 0; i < 2; i++) {
                double q = out(span(t, i * 2, 9 + i * 2)), r = .35 + (1.05 - .3 * i) * q;
                if (q > 0 && q < 1) hoop(c, 14 + i * 8, i == 0 ? SNOW : GLASS, new V(0, .95, 1.9 + (3 - i) * q), Quat.IDENTITY, r, r, 8 - 2 * i, .19 * (1 - q) + .01, i * .4);
            }
            if (age == 0) { c.sound(Layer.WARNING, "entity.breeze.inhale", .5f, 1.7f); gather(c, Layer.WARNING, 0x9FDCF2, new V(-.9, .5, -.6), .9, 5, age, 3); }
            if (t == 0) {
                V met = new V(0, .95, 1.9);
                burst(c, Layer.IMPACT, ParticleKind.CRIT, met, 10, .35); c.point(Layer.IMPACT, Paint.of(ParticleKind.SMALL_GUST), met);
                for (int i = 0; i < 8; i++) c.point(Layer.OUTLINE, Paint.moving(ParticleKind.CLOUD, new V(jitter(c.seed(), i) * .3, .1, 1), .3), met);
                c.sound(Layer.IMPACT, "entity.player.attack.knockback", .9f, .8f); c.sound(Layer.IMPACT, "entity.breeze.shoot", .6f, 1.1f);
            }
            if (t > 0 && t < 5) c.point(Layer.OUTLINE, Paint.of(ParticleKind.CLOUD), foot(age, 2.2).sub(new V(0, .4, 0)));
        }
    }

    /** Somebody flies: lines behind the body and a coil around it. A gate on the way leaves rings where it shot them out, and phase counts it. */
    static final class Thrown extends TrackedEffect {
        private final double height; private int shot = -1; private V gate = V.ZERO, flown;
        Thrown(Anchor body, double height) { super(body, 40, 7); this.height = height; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (shot < 0 && anchor.phase > 0) { shot = age; gate = anchor.at(); }
            double pace = flown == null ? 0 : anchor.at().sub(flown).length(), left = 1 - in(closing), fast = Math.min(1, pace / .8) * left;
            flown = anchor.at();
            boolean strong = shot >= 0;
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + .6, l = (strong ? 2.6 : 1.6) * fast * (.7 + .3 * noise(c.seed(), i));
                V at = new V(Math.cos(a) * .42, Math.sin(a) * height * .36, -.3);
                if (l > .1) c.beam(i, i % 2 == 0 ? SNOW : AIR, at, at.sub(new V(0, 0, l)), .075);
            }
            for (int i = 0; i < (strong ? 2 : 1); i++) ribbon(c, 4 + i * 5, i == 0 ? GLASS : SNOW, new V(0, 0, .15), Quat.IDENTITY, .75 + .1 * i, age * .9 + i * Math.PI, 260, 5, .17 * left * (.35 + .65 * fast), -.9);
            if (!strong) return;
            int t = age - shot;
            double back = -anchor.at().sub(gate).length();
            for (int i = 0; i < 2; i++) {
                double q = out(span(t, i * 2, 10 + i * 2));
                if (q > 0 && q < 1 && back > -14) hoop(c, 14 + i * 8, i == 0 ? SNOW : AIR, new V(0, .4, back + 2.2 * i * q), Quat.IDENTITY, .8 + 1.5 * q, .8 + 1.5 * q, 8 - 2 * i, .24 * (1 - q) + .01, i * .4 + age * .1);
            }
            if (t == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 12, .4); c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), V.ZERO); c.sound(Layer.IMPACT, "entity.wind_charge.wind_burst", .9f, .9f); c.sound(Layer.IMPACT, "entity.breeze.shoot", .7f, .7f); }
        }
    }

    /** Ribbons run round a middle that stays empty, with leaves in them. Arrows circle inside until the ball bursts open. */
    static final class Ball extends TrackedEffect {
        private static final Look[] BANDS = {SNOW, MINT, GLASS};
        private final Whirl whirl; private final double radius; private int letting = -1, seen, joined = -100;
        Ball(Whirl whirl, int ticks, double radius) { super(whirl.anchor, ticks, 14); this.whirl = whirl; this.radius = radius; }
        @Override public int modelBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (whirl.letting && letting < 0) letting = age;
            if (anchor.phase != seen) { seen = anchor.phase; joined = age; c.sound(Layer.IMPACT, "entity.breeze.deflect", .6f, .9f + .2f * seen); burst(c, Layer.BODY, ParticleKind.CLOUD, V.ZERO, 5, .1); }
            double open = pop(span(age, 0, 9)), hit = Math.max(0, 1 - (age - joined) / 8.0), let = letting < 0 ? 0 : span(age, letting, letting + Whirl.PULL);
            double bye = closing, life = 1 - in(bye), spin = age * (.13 + .035 * whirl.held.size()) + 3.2 * in(let);
            // Three bands on three axes, like the hoops of a globe: always round, always open. When it bursts they lie down and climb with whom they toss.
            for (int i = 0; i < 3; i++) {
                V axis = VfxMath.rotate(VfxMath.polar(1, i * Math.PI * 2 / 3, .75).unit(), V.UP, age * .02).lerp(V.UP, out(Math.min(1, bye * 1.6))).unit();
                double r = Whirl.RADIUS * Math.max(.05, open) * (1 + .1 * hit - .28 * Math.sin(Math.PI * let)) + (.7 - .35 * i) * out(bye);
                ribbon(c, i * 7, BANDS[i], new V(0, (i * 1.15 - .9) * out(bye) + 1.3 * bye, 0), Quat.look(axis), r, (spin + bye * 5) * (i == 1 ? -2 : 2) + i * 2.1, 265, 7, (.3 + .12 * hit + .2 * swell(bye)) * life, 0, .06, false);
            }
            for (int i = 0; i < 5; i++) {
                double a = -spin * 1.3 + i * 1.257, h = .95 * Math.sin(i * 2.3 + age * .05), r = Math.sqrt(Math.max(.1, 2.1 - h * h)) * open + 2.2 * out(bye) * (.6 + .4 * noise(c.seed(), i));
                double size = (i % 2 == 0 ? .34 : .25) * Math.min(1, open) * life;
                if (size > .02) c.model(21 + i, i == 2 ? PETAL : LEAF, VfxMath.polar(r, a, h + 2.4 * swell(bye)), new V(size, size * .35, size), Quat.axis(scatter(c.seed(), i), age * .3));
            }
            if (closing == 0) for (int i = 0; i < whirl.held.size(); i++) {
                V at = Whirl.seat(i, age), way = Whirl.seat(i, age + .5).sub(at).unit();
                // A real arrow is there itself; the wind only takes it by the tail.
                if (whirl.held.get(i) == Dart.Kind.REAL) c.beam(26 + i * 5, AIR, at.sub(way.mul(.4)), at.sub(way.mul(1)), .08);
                else { arrow(c, 26 + i * 5, at.add(way.mul(.45)), way, .95, .075, age * .4); c.beam(30 + i * 5, GLASS, at.sub(way.mul(.5)), Whirl.seat(i, age - 3.4), .06); }
            }
            if (letting >= 0 && closing == 0) {
                // The wind of the whole neighbourhood comes in along the ground, turning.
                double from = radius * (1 - .68 * smooth(let));
                for (int i = 0; i < 3; i++) {
                    ribbon(c, 41 + i * 4, i == 1 ? MINT : i == 0 ? SNOW : GLASS, new V(0, -1.2 + .5 * let, 0), flat(0), from, -let * 4 + i * Math.PI * 2 / 3, 75, 4, .5 * swell(.2 + let * .75), 0, -.12, true);
                    c.point(Layer.OUTLINE, Paint.of(ParticleKind.CLOUD), VfxMath.polar(from, let * 4 + i * 2.1, -1.1));
                }
                if (age == letting) { c.sound(Layer.WARNING, "entity.breeze.inhale", .9f, .8f); c.sound(Layer.WARNING, "entity.breeze.whirl", .7f, 1.2f); }
            }
            if (closing > 0) {
                double t = out(bye);
                for (int i = 0; i < 6; i++) {
                    V foot = VfxMath.polar(.9 + 1.5 * t, i * Math.PI / 3 + t, -1.2 + 1.8 * t);
                    c.beam(41 + i, i % 2 == 0 ? SNOW : AIR, foot, foot.add(new V(foot.x() * .1, 1.7 * swell(.25 + bye * .75), foot.z() * .1)), .13 * life);
                }
                if (closing < .1) {
                    c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), V.ZERO); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, -1, 0), 22, .3);
                    c.sound(Layer.IMPACT, "entity.wind_charge.wind_burst", 1f, .8f); c.sound(Layer.IMPACT, "block.azalea_leaves.break", .8f, .8f);
                }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.whirl", .7f, 1.4f); c.sound(Layer.BODY, "block.azalea_leaves.place", .7f, 1.2f); }
            if (age % 5 == 0 && closing == 0) c.point(Layer.DECORATION, Paint.dust(GREEN, .8f), scatter(c.seed(), age).mul(Whirl.RADIUS));
            if (age % 50 == 30 && letting < 0) c.sound(Layer.DECORATION, "entity.breeze.idle_air", .35f, 1.5f);
        }
    }

    /** Two bows of wind, wherever their anchors are. Its space has the axes of the world and goes with the owner. */
    static final class Guardians extends TrackedEffect {
        private final Anchor[] bows; private final int[] seen = new int[2], drawn = {-100, -100};
        Guardians(Anchor body, Anchor[] bows, int ticks) { super(body, ticks, 9); this.bows = bows; }
        @Override public V direction() { return V.FORWARD; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < 2; i++) {
                if (bows[i].phase != seen[i]) { seen[i] = bows[i].phase; drawn[i] = age; if (i == 0) c.sound(Layer.WARNING, "item.crossbow.loading_middle", .3f, 1.6f); }
                V at = bows[i].at().sub(anchor.at()), way = bows[i].direction() == null ? V.FORWARD : bows[i].direction();
                if (at.length() > 14) continue;
                int t = age - drawn[i], loose = Spirits.LOOSE[i];
                boolean pulling = t < loose;
                double late = t - loose, pull = pulling ? smooth(span(t, 0, loose - 1)) : -.4 * Math.exp(-late * .45) * Math.cos(late * 1.5) + .05 * Math.sin(age * .15 + i);
                double size = pop(span(age, i * 3, 10 + i * 3)) * (1 - in(closing)) * .82;
                if (size < .05) continue;
                V grip = at.add(new V(0, .07 * Math.sin(age * .12 + i * 2) + 1.4 * in(closing), 0)).sub(way.mul(pulling || late > 8 ? 0 : .2 * Math.exp(-late * .5)));
                V up = new V((i == 0 ? 1 : -1) * .3 * way.z(), 1, (i == 0 ? -1 : 1) * .3 * way.x());
                bow(c, i * 14, grip, way, up, size, pull, pulling);
                // A tail of wind instead of a body.
                ribbon(c, i * 14 + 11, i == 0 ? MINT : GLASS, grip.sub(way.mul(.15)).sub(new V(0, .55 * size, 0)), flat(0), .3 * size, age * (i == 0 ? .35 : -.35), 200, 3, .13 * size, -.75);
                if (age == i * 3) { burst(c, Layer.BODY, ParticleKind.CLOUD, at, 6, .1); if (i == 0) { c.soundAt(Layer.IMPACT, at, "entity.breeze.jump", .5f, 1.6f); c.soundAt(Layer.IMPACT, at, "entity.breeze.idle_air", .6f, 1.4f); } }
                if (t == loose) c.point(Layer.BODY, Paint.moving(ParticleKind.CLOUD, way, .15), grip.add(way.mul(.6)));
            }
            if (closing > 0 && closing < .12) c.sound(Layer.BODY, "entity.breeze.land", .4f, 1.7f);
        }
    }

    /** An arrow as long as a man. It stands at an angle where it struck, and its feathers tremble as long as its gate stands. */
    static final class Pole implements Effect {
        static final int FALL = 8;
        private static final double LENGTH = 3.3;
        private final double radius, height; private int closed = -1;
        /** The gate it holds, once it has struck. */
        Anchor gate;
        Pole(double radius, double height) { this.radius = radius; this.height = height; }
        @Override public int duration() { return FALL + 460; }
        @Override public double extent() { return 24; }
        @Override public boolean done(int age) { return closed >= 0 && age - closed >= 10; }
        @Override public void frame(int age, Canvas c) {
            int t = age - FALL;
            if (closed < 0 && (gate == null ? t > 24 : gate.ended())) closed = age;
            double left = closed < 0 ? 1 : 1 - in(span(age, closed, closed + 9));
            // It leans back toward the caster, beside the opening of its gate and not across it.
            V way = new V(.2, -1, .34).unit(), foot = new V(0, 0, 0);
            if (t >= 0) way = VfxMath.rotate(way, new V(1, 0, 0), Math.sin(t * 1.9) * .12 * Math.exp(-t * .16));
            V tip = foot.add(way.mul(t < 0 ? t * height / FALL : .45)), d = way.mul(-1);
            double long_ = LENGTH * left;
            if (long_ < .1) return;
            c.beam(0, WOOD, tip, tip.add(d.mul(long_)), .2 * left);
            c.model(1, SNOW, tip.add(d.mul(.55)), new V(.52, .52, .2).mul(left), orient(d, V.FORWARD).mul(Quat.axis(V.FORWARD, .785)));
            for (int i = 0; i < 3; i++) {
                double shake = t < 0 ? 0 : Math.sin(age * 2.1 + i * 2) * (.03 + .3 * Math.exp(-t * .08));
                V side = VfxMath.rotate(orient(d, V.FORWARD).rotate(V.FORWARD), d, i * Math.PI * 2 / 3 + shake);
                c.model(2 + i, i == 0 ? BULL : RED, tip.add(d.mul(long_ * .82)).add(side.mul(.25 * left)), new V(.06, 1.05, .36).mul(left), orient(d, side));
            }
            if (t < 0) { double q = 1 - age / (double) FALL; hoop(c, 6, RED, new V(0, .06, 0), flat(0), radius * (.55 + .45 * q), radius * (.55 + .45 * q), 8, .1, 0); }
            else if (t < 12) {
                double q = out(span(t, 0, 11));
                hoop(c, 6, SNOW, new V(0, .08, 0), flat(0), radius * (.3 + .7 * q), radius * (.3 + .7 * q), 8, .3 * (1 - q) + .01, 0);
                debris(c, 16, CLAY, 6, new V(0, .1, 0), .16, .3, t, .22);
            }
            if (age == 0) c.sound(Layer.WARNING, "item.trident.riptide_1", .4f, 1.6f);
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .3, 0), 14, .4); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 14, .1 * radius);
                c.sound(Layer.IMPACT, "item.trident.hit_ground", 1f, .6f); c.sound(Layer.IMPACT, "entity.player.big_fall", .6f, .7f);
            }
        }
    }
}
