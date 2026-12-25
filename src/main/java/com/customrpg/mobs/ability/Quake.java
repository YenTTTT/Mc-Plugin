package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.Player;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Rams a stake into the ground, and the ground breaks open in a line that races toward its target. */
final class Quake extends Ability {
    private static final Key.Number LENGTH = new Key.Number("length", 10, 5, 16), WIDTH = new Key.Number("width", 2, 1.2, 4), COUNT = new Key.Number("count", 1, 1, 3);
    private static final int NOTICE = 8;
    /** Blocks per tick of the crack, and degrees between two of them. */
    private static final double SPEED = .9, FAN = 32;
    Quake() { super("quake", new Usual(9, 2, 10, 18, 1.3), LENGTH, WIDTH, COUNT, TOUCH); }
    @Override double reach(AbilitySpec spec) { return LENGTH.of(spec); }
    @Override double escape(AbilitySpec spec) { return WIDTH.of(spec) / 2; }
    @Override public void use(Cast c) {
        List<Shape.Lane> lanes = new ArrayList<>();
        c.hold();
        c.pose("quake_stake", new Pose.Stake(c, 14));
        c.aim(c.windup, NOTICE, () -> lane(c, 0), middle -> {
            lanes.add((Shape.Lane) middle);
            for (int i = 1; i < COUNT.whole(c.spec); i++) { lanes.add(lane(c, i == 1 ? FAN : -FAN)); c.warn(lanes.getLast(), NOTICE); }
        }, middle -> {
            c.act.steadfast();
            lanes.forEach(lane -> run(c, lane));
            c.recover(10);
        });
    }
    /** A lane that ends at the first wall. */
    private static Shape.Lane lane(Cast c, double degrees) {
        V way = VfxMath.rotate(c.facing(), V.UP, Math.toRadians(degrees)), at = c.at();
        double free = c.combat.reach(c.place(at.add(new V(0, 1.1, 0))), new org.bukkit.util.Vector(way.x(), 0, way.z()), LENGTH.of(c.spec));
        return new Shape.Lane(at, way, Math.max(2, free), WIDTH.of(c.spec));
    }
    private static void run(Cast c, Shape.Lane lane) {
        Set<UUID> met = new HashSet<>();
        c.show("quake", lane.at(), lane.direction(), new Rift(c, lane));
        c.act.every(1, 1, (int) Math.ceil(lane.length() / SPEED), i -> {
            double from = i * SPEED;
            Shape piece = new Shape.Lane(lane.at().add(lane.direction().mul(from)), lane.direction(), Math.max(.1, Math.min(SPEED + .4, lane.length() - from)), lane.width());
            for (Player victim : c.combat.standing(c.self.body.getWorld(), piece)) if (met.add(victim.getUniqueId())) {
                c.hit(victim, 1);
                c.combat.shove(victim, c.place(lane.at()), .15, .42);
            }
        });
    }

    /** A fin of rock cuts through the ground; the crust breaks open to both sides behind it and sinks again. */
    private static final class Rift implements Effect {
        private static final V LEFT = new V(1, 0, 0);
        private final Palette palette;
        private final Touch touch;
        private final double length, width;
        private final double[] floor;
        Rift(Cast c, Shape.Lane lane) {
            palette = c.palette; touch = c.touch; length = lane.length(); width = lane.width();
            floor = new double[(int) Math.clamp(Math.round(length / 1.15), 2, 10)];
            for (int i = 0; i < floor.length; i++) {
                V at = lane.at().add(lane.direction().mul(along(i)));
                floor[i] = Math.clamp(c.height(at.x(), at.z()) - lane.at().y(), -3, 3);
            }
        }
        private double along(int i) { return (i + .6) * length / floor.length; }
        @Override public int duration() { return (int) (length / SPEED) + 24; }
        @Override public double extent() { return length + 3; }
        @Override public void frame(int age, Canvas c) {
            double front = Math.min(length, (age + 1) * SPEED), gone = in(span(age, length / SPEED, length / SPEED + 7));
            int last = (int) Math.clamp(front / length * floor.length - .6, 0, floor.length - 1);
            if (gone < 1) {
                V way = new V(.06 * Math.sin(age * 1.7), 1, .5).unit();
                Shot.THORN.draw(c, 0, palette, new V(0, floor[last] + .35 - gone * 1.2, front).add(way.mul(.3)), way, (1.5 + width * .35) * (1 - gone * .5), .5);
                touch.adorn(c, 3, new V(0, floor[last] + .2, front - .7), 1.1 * (1 - gone), age * .5);
                for (int i = 0; i < 3; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, palette.dust()), new V(width * .3 * (i - 1), floor[last] + .3, front));
            }
            for (int i = 0; i < floor.length; i++) {
                double since = age - along(i) / SPEED, up = pop(span(since, 0, 4)), sink = in(span(since, 11, 21));
                if (since < 0 || sink >= 1) continue;
                double deep = length / floor.length * 1.05, uneven = .7 + .5 * noise(c.seed(), i);
                for (int side = -1; side <= 1; side += 2)
                    c.model(4 + i * 2 + (side + 1) / 2, (i + side) % 3 == 0 ? Palette.DARK : palette.stone(), new V(side * width * .29, floor[i] + (.16 * up - .75 * sink) * uneven, along(i)),
                            new V(width * .46, .2, deep), Quat.axis(V.UP, .16 * jitter(c.seed(), i)).mul(Quat.axis(V.FORWARD, -side * .62 * up * uneven)).mul(Quat.axis(LEFT, .12 * jitter(c.seed(), i + 30))));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.warden.dig", .9f, .7f); touch.sound(c, .4f, .9f); }
            if (age > 0 && age % 3 == 0 && gone == 0) c.soundAt(Layer.IMPACT, new V(0, 0, front), "block.deepslate.break", .9f, .6f);
        }
    }
}
