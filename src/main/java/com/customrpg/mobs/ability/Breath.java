package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.Player;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Opens its jaws, breathes in, and then pours its element over the ground from one side to the other. */
final class Breath extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 6, 3, 10), ARC = new Key.Number("arc", 40, 25, 90), SWEEP = new Key.Number("sweep", 70, 0, 140), TIME = new Key.Number("time", 2, 1, 4);
    private static final int NOTICE = 10, BEAT = 4;
    /** What one beat does; five of them are all of it. */
    private static final double EACH = .2;
    Breath() { super("breath", new Usual(12, 0, 6, 20, 1.6), RADIUS, ARC, SWEEP, TIME, TOUCH); }
    @Override double reach(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override double escape(AbilitySpec spec) { return 2.5; }
    @Override public void use(Cast c) {
        double radius = RADIUS.of(c.spec), arc = ARC.of(c.spec), sweep = SWEEP.of(c.spec) * (c.combat.now() % 2 == 0 ? 1 : -1);
        int time = TIME.ticks(c.spec);
        c.hold();
        c.pose("breath", new Stream(c, radius, arc, time));
        c.aim(c.windup, NOTICE, () -> new Shape.Cone(c.at(), c.facing(), radius, Math.min(340, arc + Math.abs(sweep))), whole -> {
            V middle = c.facing();
            c.act.every(1, 1, time, i -> {
                c.fix(VfxMath.rotate(middle, V.UP, Math.toRadians(sweep * (i / (time - 1.0) - .5))));
                if (i % BEAT == 0) for (Player victim : c.combat.standing(c.self.body.getWorld(), new Shape.Cone(c.at(), c.facing(), radius, arc)))
                    if (c.self.body.hasLineOfSight(victim)) c.hit(victim, EACH);
            });
            c.recover(time + 8);
        });
    }

    /** Jaws open wide around a swelling glow; then lumps of the element roll out and grow on their way. 22 models. */
    private static final class Stream extends TrackedEffect {
        private static final int LUMPS = 11, TRAVEL = 9;
        private final Palette palette;
        private final Touch touch;
        private final double radius, half, size;
        private final int ticks, time;
        /** Where the mouth pointed on every tick since it began, so that the stream bends when the head turns. */
        private final List<V> ways = new ArrayList<>(), mouths = new ArrayList<>();
        Stream(Cast c, double radius, double arc, int time) {
            super(c.anchor, c.windup + time + TRAVEL + 3, 4);
            palette = c.palette; touch = c.touch; size = c.self.size(); ticks = c.windup; this.radius = radius; half = Math.toRadians(arc / 2); this.time = time;
        }
        @Override public double extent() { return radius + 5; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int since = age - ticks;
            double open = since < 0 ? .12 + .88 * smooth(span(age, 2, ticks)) : 1 - .9 * span(since, time - 1, time + 4), shake = since < 0 ? 0 : .05 * Math.sin(age * 2.7);
            V mouth = new V(shake, 1.5 * size, .3 * size);
            Pose.jaws(c, 0, palette, mouth, V.FORWARD, open, 1.1 * size * pop(span(age, 0, 6)) * (1 - closing));
            if (since < 0) inhale(c, age, mouth);
            else pour(c, since, mouth);
            if (age == 0) c.sound(Layer.WARNING, "entity.breeze.inhale", .9f, .6f);
            if (since == 0) { c.sound(Layer.IMPACT, "entity.ender_dragon.growl", .25f, 1.6f); c.sound(Layer.IMPACT, "entity.blaze.shoot", .7f, .5f); }
            if (since > 0 && since < time && since % 8 == 0) { c.sound(Layer.BODY, "entity.breeze.shoot", .45f, .6f); touch.sound(c, .3f, .7f); }
        }
        private void inhale(Canvas c, int age, V mouth) {
            double full = in(span(age, 3, ticks));
            V throat = mouth.add(new V(0, 0, .35 * size));
            c.model(8, palette.bright(), throat, (.12 + .34 * full) * size, Quat.axis(new V(1, 1, 0), age * .3));
            for (int i = 1; i < 7; i++) {
                double t = ((age + i * 2.0) % 10) / 10, far = (1 - t) * (1.6 + noise(c.seed(), i + age / 10));
                V from = VfxMath.polar(far, .9 * jitter(c.seed(), i + age / 10 * 7), .7 * jitter(c.seed(), i + 60) * far);
                c.model(8 + i, i % 2 == 0 ? palette.stone() : touch.matter(palette), throat.add(from), .2 * size * swell(t) + .01, Quat.axis(scatter(c.seed(), i), age * .3));
            }
        }
        private void pour(Canvas c, int since, V mouth) {
            ways.add(anchor.direction());
            mouths.add(anchor.at().add(new V(0, mouth.y(), 0)));
            for (int i = 0; i < LUMPS; i++) {
                double start = i * TRAVEL / (double) LUMPS, turn = (since - start) % TRAVEL;
                int round = (int) Math.floor((since - start) / TRAVEL), born = (int) Math.floor(since - turn);
                if (since < start || born >= Math.min(time, ways.size())) continue;
                double t = turn / TRAVEL, bend = half * .8 * jitter(c.seed(), i + round * 31);
                V way = VfxMath.rotate(ways.get(born), V.UP, bend), at = mouths.get(born).add(way.mul((.5 + t * (radius - .6)))).add(new V(0, -mouth.y() * .62 * t + .3 * jitter(c.seed(), i + round * 17) * t, 0));
                double big = (.3 + radius * .16 * out(t)) * (1 - in(span(t, .75, 1)));
                boolean lump = t > .72 && i % 2 == 1;
                Look look = t < .22 ? palette.bright() : t < .72 ? touch.matter(palette) : lump ? palette.stone() : palette.glass();
                c.model(8 + i, look, c.local(at), lump ? .55 * big : big, Quat.axis(scatter(c.seed(), i + round), since * .25 + i));
                if (i % 4 == 0) touch.adorn(c, 19 + i / 4, c.local(at), big * 1.3, since * .3 + i);
                if (i % 3 == 0) touch.mote(c, c.local(at), new V(0, .4, 1), .06);
            }
        }
    }
}
