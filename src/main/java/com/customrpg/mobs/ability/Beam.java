package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import static com.customrpg.vfx.VfxShapes.*;

/** A ray that keeps turning after its target, slower than anybody runs. Walls stop it. */
final class Beam extends Ability {
    private static final Key.Number LENGTH = new Key.Number("length", 12, 6, 20), WIDTH = new Key.Number("width", 1.2, .8, 2.5), TIME = new Key.Number("time", 2.5, 1.5, 5), TURN = new Key.Number("turn", 20, 6, 50);
    private static final int NOTICE = 9, BEAT = 5;
    private static final double EACH = .2;
    Beam() { super("beam", new Usual(14, 3, 12, 24, 1.6), LENGTH, WIDTH, TIME, TURN, TOUCH); }
    @Override double reach(AbilitySpec spec) { return LENGTH.of(spec); }
    @Override double escape(AbilitySpec spec) { return WIDTH.of(spec) / 2 + .8; }
    @Override public void use(Cast c) {
        double length = LENGTH.of(c.spec), width = WIDTH.of(c.spec);
        int time = TIME.ticks(c.spec);
        Ray ray = new Ray(c, width, time);
        c.hold();
        c.act.every(1, 1, c.windup, i -> ray.point(free(c, length), slope(c)));
        c.pose("beam", ray);
        c.aim(c.windup, NOTICE, () -> new Shape.Lane(c.at(), c.facing(), free(c, length), width), area -> {
            c.act.every(1, 1, time, i -> {
                c.fix(c.toward(TURN.pace(c.spec)));
                double free = free(c, length);
                ray.point(free, slope(c));
                if (i % BEAT == 0) for (Player victim : c.combat.standing(c.self.body.getWorld(), new Shape.Lane(c.at(), c.facing(), free, width)))
                    if (c.self.body.hasLineOfSight(victim)) c.hit(victim, EACH);
            });
            c.recover(time + 8);
        });
    }
    private static double free(Cast c, double length) {
        V way = c.facing();
        return Math.max(1, c.combat.reach(c.place(c.at().add(new V(0, 1.35, 0))), new Vector(way.x(), 0, way.z()), length));
    }
    private static double slope(Cast c) {
        V way = VisualStage.v(c.target.getLocation()).sub(VisualStage.v(c.self.body.getLocation()));
        return Math.clamp(way.y() / Math.max(2, Math.hypot(way.x(), way.z())), -.4, .4);
    }

    /** Four petals open around an eye; a wire shows the line; then the ray stands in the air with collars racing along it. 16 models. */
    private static final class Ray extends TrackedEffect {
        private final Palette palette;
        private final Touch touch;
        private final double width, size;
        private final int ticks, time;
        private double length = 1, slope;
        Ray(Cast c, double width, int time) { super(c.anchor, c.windup + time + 8, 7); palette = c.palette; touch = c.touch; size = c.self.size(); ticks = c.windup; this.width = width; this.time = time; }
        void point(double length, double slope) { this.length = length; this.slope = slope; }
        @Override public double extent() { return 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double charge = smooth(span(age, 0, ticks - 3)), on = out(span(age, ticks - 1, ticks + 2)) * (1 - span(age, ticks + time, ticks + time + 5)), grow = pop(span(age, 0, 7)) * (1 - closing);
            V eye = new V(0, 1.4 * size, .8 * size), way = new V(0, slope, 1).unit();
            for (int i = 0; i < 4 && grow > .03; i++) {
                double a = i * Math.PI / 2 + age * (.06 + .2 * charge * (1 - on) + .12 * on), wide = (.3 + .3 * charge + .12 * on) * size;
                V out = new V(Math.cos(a), Math.sin(a), 0), petal = eye.add(out.mul(wide));
                c.model(i, palette.stone(), petal, new V(.2, .62, .12).mul(size * grow), Quat.look(way).mul(Quat.axis(V.FORWARD, a - Math.PI / 2)).mul(Quat.axis(new V(1, 0, 0), -.5 * charge)));
            }
            c.model(4, palette.bright(), eye, (.12 + .3 * charge + .08 * on * Math.sin(age * 1.3)) * size * Math.max(.05, 1 - closing), Quat.axis(new V(1, 1, 0), age * .25));
            if (on < .05) { if (charge > .3 && age < ticks) column(c, 5, palette.glass(), eye, way, length, .05, age * .1); }
            else ray(c, age, eye, way, on);
            if (age == 0) c.sound(Layer.WARNING, "block.beacon.power_select", .6f, .6f);
            if (age == ticks / 2) c.sound(Layer.WARNING, "block.respawn_anchor.charge", .5f, 1.4f);
            if (age == ticks) { c.sound(Layer.IMPACT, "entity.warden.sonic_boom", .35f, 1.5f); touch.sound(c, .4f, 1.2f); }
            if (age > ticks && age < ticks + time && (age - ticks) % 10 == 0) c.sound(Layer.BODY, "block.beacon.ambient", .9f, 1.7f);
        }
        private void ray(Canvas c, int age, V eye, V way, double on) {
            double pulse = 1 + .12 * Math.sin(age * 1.9);
            column(c, 5, palette.bright(), eye, way, length, width * .2 * on * pulse, age * .3);
            column(c, 6, palette.glass(), eye, way, length, width * .52 * on, -age * .2);
            Quat across = Quat.look(way);
            for (int i = 0; i < 4; i++) {
                double t = (age * .09 + i / 4.0) % 1;
                c.model(7 + i, i % 2 == 0 ? palette.glass() : palette.stone(), eye.add(way.mul(length * t)), new V(width * .95, width * .95, .07).mul(on * (.6 + .4 * swell(t))), across.mul(Quat.axis(V.FORWARD, age * .25 + i)));
            }
            V end = eye.add(way.mul(length));
            for (int i = 0; i < 4; i++) {
                double t = ((age + i * 2) % 8) / 8.0;
                c.model(11 + i, i % 2 == 0 ? palette.stone() : palette.bright(), end.add(scatter(c.seed(), i + age / 8 * 4).mul(.9 * t)), .22 * (1 - t) * on + .01, Quat.axis(scatter(c.seed(), i), age * .4));
            }
            touch.adorn(c, 15, end.sub(new V(0, .3, 0)), .9 * on, age * .5);
            touch.mote(c, eye.add(way.mul(length * noise(c.seed(), age))), new V(0, 1, 0), .04);
        }
    }
}
