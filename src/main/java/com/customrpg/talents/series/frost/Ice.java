package com.customrpg.talents.series.frost;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The cut of ice: pointed glass and opaque shards. Every shape takes a run of model slots; its comment says how many. */
final class Ice {
    private Ice() {}
    static final Look SNOW = Look.block("snow_block"), PACKED = Look.block("packed_ice"), BLUE = Look.block("blue_ice"), ICE = Look.block("ice"),
            GLASS = Look.block("light_blue_stained_glass"), CLEAR = Look.block("white_stained_glass");
    /** Plain light first, then the three colours a prism makes of it. */
    static final Look[] TINTS = {GLASS, Look.block("magenta_stained_glass"), Look.block("yellow_stained_glass"), Look.block("cyan_stained_glass")};

    /** 2 slots. A flat blade of ice whose end is cut to a point. Spin turns its flat side around the axis. */
    static void blade(Canvas c, int slot, Look body, Look point, V base, V way, double length, double wide, double thin, double spin) {
        double straight = length - wide * .5;
        if (straight < .01 || wide < .01) return;
        V axis = way.unit(), end = base.add(axis.mul(straight)); Quat turn = Quat.stand(axis).mul(Quat.axis(V.UP, spin));
        c.model(slot, body, base.add(axis.mul(straight / 2)), new V(wide, straight, thin), turn);
        c.model(slot + 1, point, end, new V(wide * .7071, wide * .7071, thin * .97), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** 4 slots. A broad short blade and a slim long one through each other: a cut crystal that narrows in steps toward its point. */
    static void gem(Canvas c, int slot, Look body, Look point, V base, V way, double length, double wide, double thin, double spin) {
        blade(c, slot, body, point, base, way, length * .88, wide, thin, spin);
        blade(c, slot + 2, body, point, base, way, length, wide * .8, thin * .85, spin + Math.PI / 2);
    }
    /** 1 slot. A flat splinter that stands askew, so that one corner points up. */
    static void fin(Canvas c, int slot, Look look, V foot, double facing, double lean, double out, double length, double wide) {
        if (length < .03 || wide < .01) return;
        Quat turn = Quat.axis(V.UP, facing).mul(Quat.axis(new V(1, 0, 0), out)).mul(Quat.axis(V.FORWARD, lean));
        c.model(slot, look, foot.add(turn.rotate(new V(0, length * .42, 0))), new V(wide, length, wide * .3), turn);
    }
    /** 3 slots. A flat hexagon facing along the normal. Side is the length of one edge. */
    static void plate(Canvas c, int slot, Look look, V at, V normal, double side, double thick, double spin) {
        if (side < .02) return;
        Quat face = Quat.look(normal);
        for (int i = 0; i < 3; i++) c.model(slot + i, look, at, new V(side, side * 1.732, thick * (1 + i * .04)), face.mul(Quat.axis(V.FORWARD, spin + i * Math.PI / 3)));
    }
    /** 3 slots. A small glint of light. */
    static void star(Canvas c, int slot, Look look, V at, double size, double spin) {
        if (size < .06) return;
        Quat turn = Quat.axis(new V(.5, 1, .35), spin + .5); double thin = .02 + size * .03;
        c.model(slot, look, at, new V(thin, size, thin), turn);
        c.model(slot + 1, look, at, new V(size * .8, thin, thin), turn);
        c.model(slot + 2, look, at, new V(thin, thin, size * .8), turn);
    }
    /**
     * One slot per splinter. Flat slivers burst away from a point: white first and pointing outward, then each one
     * turns blue, tumbles, falls and melts on its own. Size is the length of a sliver, t counts ticks since the break.
     */
    static void splinters(Canvas c, int slot, int count, V from, double speed, double lift, double t, double size, double life) {
        long seed = c.seed() ^ slot * 131L;
        if (t < 0) return;
        for (int i = 0; i < count; i++) {
            double left = 1 - in(span(t, life * (.45 + .2 * noise(seed, i + 200)), life * (.8 + .2 * noise(seed, i + 200))));
            if (left <= .05) continue;
            double a = (i + .7 * noise(seed, i)) * Math.PI * 2 / count * 3, s = speed * (.45 + .55 * noise(seed, i + 40)), up = lift * (noise(seed, i + 80) * 1.6 - .3);
            // Air slows them at once; that makes a break snap instead of drift.
            double flown = 7 * (1 - Math.pow(.84, t + 1)), y = up * flown - .018 * t * t;
            V way = new V(Math.sin(a) * s, up, Math.cos(a) * s), at = from.add(new V(way.x() * flown, Math.max(y, .05 - from.y()), way.z() * flown));
            double l = size * (.55 + .75 * noise(seed, i + 120)) * left, tumble = Math.max(0, t - 2) * (.2 + .35 * noise(seed, i + 160));
            Look look = t < 2 || i % 5 == 0 ? SNOW : i % 3 == 0 ? GLASS : i % 3 == 1 ? BLUE : PACKED;
            c.model(slot + i, look, at, new V(l * .34, l, l * .07 + .015), Quat.axis(scatter(seed, i), tumble).mul(Quat.stand(way)).mul(Quat.axis(V.UP, i * 2.4)).mul(Quat.axis(V.FORWARD, .35)));
        }
    }
}
