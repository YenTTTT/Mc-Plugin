package com.customrpg.talents.series.tech;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.tech.TechVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** One pad of a gate: a plate between two horns that nearly meet above it. The first is amber, the second blue, and arrows in the other one's colour run to where it stands. */
final class GateVfx extends Machine {
    static final Look BLUE = Look.block("light_blue_concrete"), GLASS = Look.block("light_blue_stained_glass");
    private final int pad; private final Look own, other;
    private int left, came, leftAt = -99, cameAt = -99; private double charged;
    GateVfx(Rig rig, int duration) { super(rig, duration); pad = rig.whole == rig ? 0 : 1; own = pad == 0 ? CORE : BLUE; other = pad == 0 ? BLUE : CORE; }
    @Override public double extent() { return 32; }
    @Override V heart() { return new V(0, .35, 0); }

    @Override void draw(int age, int since, double fold, double shrink, double heat, Canvas c) {
        double open = pop(span(since, 0, 6)) * (1 - fold), rise = pop(span(since, 3, 10)) * (1 - fold), wide = .5 + 1.25 * open;
        for (int i = 0; i < 2; i++) c.model(i, DARK, new V(0, .045 + .006 * i, 0), new V(wide, .09, wide).mul(shrink), Quat.axis(V.UP, i * Math.PI / 4));
        c.model(30, COPPER, new V(0, .058, 0), new V(wide * .82, .1, wide * .82).mul(shrink), Quat.axis(V.UP, Math.PI / 8));
        boolean ready = rig.ready() && fold == 0, blink = heat > 0 && age % 4 < 2;
        double busy = rig.charge, glow = ready ? .62 + .04 * Math.sin(age * .15) + .3 * busy : .3 * open;
        for (int i = 0; i < 2; i++) c.model(2 + i, blink ? HOT : own, new V(0, .115 + .006 * i, 0), new V(glow, .02, glow), Quat.axis(V.UP, i * Math.PI / 4));
        // Two horns, one at each hand of whoever looks at the other pad.
        if (rise > .05) for (int i = 0; i < 2; i++) {
            int side = i == 0 ? 1 : -1;
            V foot = new V(.95 * side, .06, 0), knee = new V((.95 + .27 * rise) * side, .06 + .8 * rise, 0), neck = new V((.95 + .13 * rise) * side, .06 + 1.6 * rise, 0), top = new V((.95 - .3 * rise) * side, .06 + 2.2 * rise, 0);
            c.beam(4 + i * 6, COPPER, foot, knee, .19); c.beam(5 + i * 6, COPPER, knee, neck, .15); c.beam(6 + i * 6, IRON, neck, top, .11);
            c.model(7 + i * 6, DARK, knee, new V(.28, .14, .28).mul(rise), Quat.axis(V.UP, .5));
            c.model(9 + i * 6, blink ? HOT : busy > 0 || age - shotAt < 5 ? WHITE : own, top, (.2 + .1 * busy) * rise, Quat.axis(new V(1, 1, 0), age * (.05 + .3 * busy)));
        }
        // Sparks jump between the tips while it loads.
        if (busy > .25 && age % 4 < 3) path(c, 16, WHITE, trace(new V(.65, 2.25, 0), new V(-.65, 2.25, 0), c.seed() + age / 2), .03 + .05 * busy);
        if (ready) {
            if (age == TechVfx.LANDED + rig.kind.ready) { c.sound(Layer.BODY, "block.beacon.activate", .4f, 1.9f); }
            // Arrows that run toward the other pad.
            for (int i = 0; i < 2; i++) {
                double u = (age * .045 + i / 2.0) % 1, z = 1.05 + 1.5 * u, size = .4 * swell(u);
                if ((int) Math.floor(age * .045 + i / 2.0) != (int) Math.floor((age - 2) * .045 + i / 2.0) || size < .03) continue;
                V tip = new V(0, .07, z + size * .7);
                c.beam(60 + i * 2, other, new V(size, .07, z), tip, .11); c.beam(61 + i * 2, other, new V(-size, .07, z), tip, .11);
            }
        }
        if (busy > 0) {
            if (charged == 0) c.sound(Layer.WARNING, "block.respawn_anchor.charge", .5f, 1.6f);
            // Two frames climb around whoever crouches here, never as high as the eyes.
            for (int i = 0; i < 2; i++) { double u = (busy * 1.6 + i * .5) % 1; square(c, 20 + i * 4, i == 0 ? WHITE : own, new V(0, .15 + 1.0 * u, 0), .72, .05 * swell(u) + .012, 0); }
            if (age % 2 == 0) c.point(Layer.BODY, Paint.trail(pad == 0 ? 0xFFB347 : 0x5FC4FF, new V(0, .9, 0), 8), VfxMath.polar(.75, age * 1.3, .1));
        }
        charged = busy;
        if (rig.gate.left[pad] != left) { left = rig.gate.left[pad]; leftAt = age; }
        if (rig.gate.came[pad] != came) { came = rig.gate.came[pad]; cameAt = age; }
        leave(age - leftAt, c); arrive(age - cameAt, c);
        int s = age - shotAt;
        if (s < 6) for (int i = 0; i < Math.min(2, rig.struck.size()); i++) {
            V goal = local(rig.struck.get(i));
            path(c, 50 + i * 4, s < 2 ? WHITE : own, trace(new V(goal.x() < 0 ? -.65 : .65, 2.2, 0), goal, c.seed() + s / 2 + i), .12 * (1 - s / 7.0));
            if (s == 0) { VfxShapes.burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, goal, 10, .3); c.soundAt(Layer.IMPACT, goal, "entity.firework_rocket.twinkle", .4f, 1.7f); c.sound(Layer.IMPACT, "block.copper_bulb.break", .6f, 1.4f); }
        }
    }
    /** Nobody stands here any more: what is left of them is a pillar of light that is pulled thin, and a bolt to the other pad. */
    private void leave(int t, Canvas c) {
        if (t < 0 || t > 9) return;
        double thin = 1 - out(span(t, 0, 7)), tall = 1.9 + .8 * out(span(t, 0, 6));
        if (thin > .02) { column(c, 28, WHITE, new V(0, .1, 0), V.UP, tall, .42 * thin, t * .3); column(c, 29, pad == 0 ? ORANGE : GLASS, new V(0, .1, 0), V.UP, tall * .8, .78 * thin, -t * .2); }
        V goal = local((rig.whole == rig ? rig.far : rig.whole).plug());
        if (t < 7) path(c, 32, t < 3 ? WHITE : other, trace(new V(0, .4, 0), goal, c.seed() + t / 2), .13 * (1 - t / 8.0));
        if (t == 0) { VfxShapes.burst(c, Layer.BODY, ParticleKind.ELECTRIC, new V(0, 1, 0), 14, .35); c.sound(Layer.IMPACT, "entity.player.teleport", .8f, 1.3f); c.sound(Layer.BODY, "block.beacon.power_select", .5f, 1.7f); }
    }
    /** Whoever comes out looks at it from inside, so it falls around them and spreads on the ground. */
    private void arrive(int t, Canvas c) {
        if (t < 0 || t > 12) return;
        for (int i = 0; i < 2; i++) { double u = out(span(t, i * 2, 5 + i * 2)); if (u < 1) square(c, 38 + i * 4, i == 0 ? WHITE : own, new V(0, .95 * (1 - u) + .1, 0), .95, .07, 0); }
        square(c, 46, t < 6 ? WHITE : own, new V(0, .09, 0), .5 + 1.5 * out(span(t, 3, 12)), t < 3 ? 0 : .11 * (1 - in(span(t, 4, 12))), Math.PI / 4 * span(t, 3, 12));
        if (t == 3) { wave(c, Layer.BODY, ParticleKind.ELECTRIC, new V(0, .2, 0), 14, .3); c.sound(Layer.IMPACT, "block.copper.place", .8f, 1.2f); c.sound(Layer.BODY, "block.note_block.pling", .5f, 1.8f); }
    }
}
