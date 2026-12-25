package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Missile;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.Arrays;

import static com.customrpg.vfx.VfxShapes.*;

/** Arrows, knives or stones gather in a fan above the shoulders and fly off together. There is room between them. */
final class Volley extends Ability {
    private static final Key.Number COUNT = new Key.Number("count", 5, 3, 7), SPREAD = new Key.Number("spread", 44, 10, 120), SPEED = new Key.Number("speed", 14, 8, 22);
    static final Key.Word SHOT = new Key.Word("shot", Arrays.stream(Shot.values()).map(Shot::word).toList());
    private static final int NOTICE = 6;
    /** What one shot does; a second one does the rest. */
    private static final double EACH = .65;
    Volley() { super("volley", new Usual(6, 4, 14, 16, 1), COUNT, SPREAD, SPEED, SHOT, TOUCH); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override double escape(AbilitySpec spec) { return 1; }
    @Override void check(AbilitySpec spec) {
        if (COUNT.whole(spec) % 2 == 0) throw new IllegalArgumentException("volley 的 count 要是單數，不然站著不動的人兩邊都打不到，現在是 " + COUNT.whole(spec));
    }
    @Override public void use(Cast c) {
        int count = COUNT.whole(c.spec);
        double spread = Math.toRadians(SPREAD.of(c.spec));
        Shot shot = Shot.of(SHOT.of(c.spec));
        c.hold();
        c.pose("volley", new Rack(c, shot, count, spread));
        c.act.later(c.windup - NOTICE, () -> c.fix(c.facing()));
        c.act.later(c.windup, () -> {
            c.swing();
            for (int i = 0; i < count; i++) fly(c, shot, perch(i, count).mul(c.self.size()), bend(i, count, spread));
            c.recover(8);
        });
    }
    /** Where a shot waits, relative to a monster of ordinary size. */
    private static V perch(int i, int count) {
        double a = (i / (count - 1.0) - .5) * 2.5;
        return new V(Math.sin(a) * 1.15, 1.3 + Math.cos(a) * .85, -.2);
    }
    private static double bend(int i, int count, double spread) { return spread * (i / (count - 1.0) - .5); }
    private static void fly(Cast c, Shot shot, V perch, double bend) {
        V way = c.facing(), left = new V(way.z(), 0, -way.x()), at = VisualStage.v(c.self.body.getLocation()), prey = VisualStage.v(c.target.getLocation());
        double speed = SPEED.pace(c.spec), far = Math.clamp(prey.sub(at).length(), 4, 20);
        V from = c.open(at.add(left.mul(perch.x())).add(new V(0, perch.y(), 0)).add(way.mul(perch.z())));
        V goal = at.add(VfxMath.rotate(way, V.UP, bend).mul(far)).add(new V(0, Math.clamp(prey.y() - at.y(), -4, 4) + 1, 0)), flight = goal.sub(from).unit();
        Missile missile = c.launch(from, flight.mul(speed)).life((int) (26 / speed)).onWall(wall -> smash(c, VisualStage.v(wall)));
        missile.onHit((self, victim) -> { c.hit(victim, EACH); smash(c, VisualStage.v(self.at())); return true; });
        c.last("volley_shot", from, flight, new Shot.Flight(missile.anchor, c.palette, c.touch, shot, 1, shot == Shot.ARROW ? 0 : .55));
    }
    private static void smash(Cast c, V at) { c.last("volley_hit", at, V.FORWARD, new Shot.Smash(c.palette, c.touch, .7)); }

    /** One after the other the shots snap into place, then all draw back at once. Thin lines show where they will fly. */
    private static final class Rack extends TrackedEffect {
        private final Palette palette;
        private final Shot shot;
        private final int count, ticks;
        private final double spread, size;
        Rack(Cast c, Shot shot, int count, double spread) {
            super(c.anchor, c.windup + 2, 2);
            palette = c.palette; ticks = c.windup; size = c.self.size(); this.shot = shot; this.count = count; this.spread = spread;
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            double draw = smooth(span(age, ticks - NOTICE, ticks - 1)), line = 6.5 * out(span(age, ticks - NOTICE - 1, ticks - 1));
            for (int i = 0; i < count; i++) {
                double born = i * (ticks - 8.0) / count, big = pop(span(age, born, born + 5)) * .95 * (1 - closing), bend = bend(i, count, spread);
                if (big < .05) continue;
                V way = VfxMath.polar(1, bend * smooth(span(age, born, ticks - 4)), -.05);
                V at = perch(i, count).mul(size).add(new V(0, .05 * Math.sin(age * .5 + i), 0)).sub(way.mul(.4 * draw));
                shot.draw(c, i * Shot.SLOTS, palette, at, way, big, 0);
                if (line > 0) c.model(28 + i, Look.sheet(palette.theme().accent((int) (170 * (1 - closing)))), VfxMath.polar(1 + line / 2, bend, .07), new V(.12, line, 1), flat(bend));
                if (age == (int) Math.ceil(born)) c.soundAt(Layer.WARNING, at, "item.crossbow.quick_charge_1", .5f, 1 + i * .12f);
            }
            if (age == ticks - 1) { c.sound(Layer.IMPACT, "item.crossbow.shoot", .9f, .8f); c.sound(Layer.BODY, "entity.breeze.shoot", .35f, 1.2f); }
        }
    }
}
