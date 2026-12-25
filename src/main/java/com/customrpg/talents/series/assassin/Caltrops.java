package com.customrpg.talents.series.assassin;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Eight iron thorns that fall out of the meeting of the blades and lie around, dark, with a glint now and then. */
final class Caltrops extends TrackedEffect {
    static final int COUNT = 8, FALL = 7;
    private final V from; private final double radius;
    /** Places somebody has just stepped on, measured from the middle. The combat clock adds them. */
    final List<V> pricks = new ArrayList<>();
    private final int[] kicked = new int[COUNT];

    /** They come from this point, measured from the ground in the middle. */
    Caltrops(Anchor anchor, V from, double radius, int ticks) { super(anchor, FALL + ticks + 9, 8); this.from = from; this.radius = radius; Arrays.fill(kicked, -100); }
    /** Six lie along the edge, two inside, so the ground they cover can be read. */
    private V place(Canvas c, int i) { return VfxMath.polar(radius * (i < 6 ? .86 + .10 * noise(c.seed(), i) : .35), i < 6 ? i * Math.PI / 3 + .5 * jitter(c.seed(), i + 9) : i * Math.PI + noise(c.seed(), 3), .02); }
    @Override protected void draw(int age, double closing, Canvas c) {
        for (V prick : pricks) {
            int nearest = 0;
            for (int i = 1; i < COUNT; i++) if (place(c, i).sub(prick).length() < place(c, nearest).sub(prick).length()) nearest = i;
            kicked[nearest] = age;
            c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), prick.add(new V(0, .2, 0)));
            c.soundAt(Layer.IMPACT, prick, "block.pointed_dripstone.land", .5f, 1.7f);
        }
        pricks.clear();
        int shine = age / 12 * 5 % COUNT;
        for (int i = 0; i < COUNT; i++) {
            double t = span(age, i * .3, FALL + i * .3), rest = Math.max(0, age - FALL - i * .3), kick = age - kicked[i];
            V goal = place(c, i), at = from.lerp(goal, t).add(new V(0, .7 * swell(t) * (1 - t) + .22 * swell(span(rest, 0, 5)) * (rest > 0 ? 1 : 0) + .35 * swell(span(kick, 0, 6)), 0));
            Quat turn = Quat.axis(V.UP, 6 * noise(c.seed(), i + 20)).mul(Quat.axis(scatter(c.seed(), i), (1 - t) * 7 + (kick < 6 ? 1.2 * swell(span(kick, 0, 6)) : 0)));
            double size = .40 * (1 - in(closing));
            if (size < .03) continue;
            V middle = at.add(new V(0, size * .32, 0));
            thorn(c, i * 2, Figure.SKIN, middle, turn.rotate(new V(.28, .95, .12)), size);
            thorn(c, i * 2 + 1, Figure.PLATE, middle, turn.rotate(new V(-.45, .30, .84)), size);
            if (i == shine && age > FALL + 6 && age % 12 < 3 && closing == 0) c.model(COUNT * 2, Figure.STEEL, middle.add(turn.rotate(new V(.28, .95, .12)).unit().mul(size * .5)), .045 * (3 - age % 12) / 2.0 + .015, Quat.axis(V.UP, .7));
        }
        if (age == FALL) { circle(c, Layer.WARNING, Paint.dust(0x55555C, .8f), new V(0, .06, 0), V.UP, radius, 22, 0); c.sound(Layer.IMPACT, "block.chain.fall", .7f, 1.7f); }
    }
    private static void thorn(Canvas c, int slot, Look look, V middle, V way, double size) { V half = way.unit().mul(size * .5); c.beam(slot, look, middle.sub(half), middle.add(half), .07); }
}
