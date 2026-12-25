package com.customrpg.talents.series.sukuna;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;
import static com.customrpg.talents.series.sukuna.SukunaVfx.*;

/** Slack threads run from every cut to one small hook. The hook curls, the threads go tight and hold their breath; then everybody comes along. */
final class BeckonVfx extends TrackedEffect {
    /** Ticks until the threads are tight, until they pull, and how long they pull. */
    static final int TIGHT = 6, YANK = 10, PULL = 7;
    private static final int THREADS = 3, SLOTS = 10;
    /** A body on the threads. The anchor is at its feet. */
    record Catch(Anchor body, double width, double height, int lines, long seed) {}
    private final List<Catch> caught; private final V[] torn;

    /** The anchor stands at the feet of whoever beckons and looks where he looks. */
    BeckonVfx(Anchor self, List<Catch> caught) { super(self, YANK + PULL + 9, 6); this.caught = caught; torn = new V[caught.size()]; }
    @Override public double extent() { return 24; }
    @Override protected void draw(int age, double closing, Canvas c) {
        Frame own = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0);
        double curl = smooth(span(age, 0, TIGHT)), jerk = out(span(age, YANK - 1, YANK + 2)) * (1 - smooth(span(age, YANK + 4, YANK + PULL + 4))), left = 1 - closing;
        // At the right side, below the line of sight.
        V hand = new V(-.55, 1.02 + .1 * jerk, 1.05 - .3 * jerk), joint = hand;
        for (int i = 0; i < 3; i++) {
            V next = joint.add(VfxMath.rotate(V.FORWARD, LEFT, -.5 - (i + .4) * 1.25 * curl - .4 * jerk).mul(.12 * left));
            stroke(c, i * 2, joint.lerp(next, .5), next.sub(joint), LEFT, joint.sub(next).length() * 1.15, .014 * left);
            joint = next;
        }
        for (int b = 0; b < caught.size(); b++) {
            Catch one = caught.get(b);
            V feet = own.local(one.body.at()), flat = new V(-feet.x(), 0, -feet.z()), toward = flat.length() < .3 ? BACK : flat.unit();
            int slot = 6 + b * SLOTS;
            for (int k = 0; k < Math.clamp(one.lines, 1, THREADS); k++) {
                Cut cut = Cut.on(one.seed, k, one.width, one.height, toward);
                V wound = feet.add(cut.at()).add(toward.mul(one.width * .5 + .07)), way = hand.sub(wound);
                double grown = out(span(age, -1, 4)), slack = 1 - in(span(age, 1, TIGHT)), hum = age < TIGHT ? 0 : .05 * Math.sin(age * 2.7 + k * 2) * (1 - span(age, TIGHT, YANK));
                boolean tight = age >= TIGHT;
                double thin = (.007 + .0013 * way.length()) * (tight ? 1.5 : 1) * left;
                V end = wound.add(way.mul(grown * left)), middle = wound.lerp(end, .5).add(new V(0, hum - (.3 + .07 * way.length()) * slack * grown, 0));
                c.beam(slot + k * 2, tight ? WHITE : RED, wound, middle, thin); c.beam(slot + k * 2 + 1, tight ? WHITE : RED, middle, end, thin);
            }
            int t = age - YANK;
            if (t < 0) continue;
            if (torn[b] == null) torn[b] = one.body.at();
            flash(c, slot + 6, feet.add(new V(0, one.height * .6, 0)).add(toward.mul(one.width * .5 + .1)), V.UP.cross(toward).add(new V(0, b % 2 == 0 ? .7 : -.7, 0)).unit(), toward, 1.6 + one.width * 1.4, .042, t, 9);
            // Heels drag two furrows behind them.
            V start = own.local(torn[b]), track = feet.sub(start), side = V.UP.cross(toward).mul(one.width * .22);
            start = start.add(track.mul(in(closing)));
            if (track.length() > .3 && closing < 1) for (int s = 0; s < 2; s++) {
                V foot = side.mul(s == 0 ? 1 : -1).add(new V(0, .014, 0));
                c.beam(slot + 8 + s, SLIT, start.add(foot), feet.add(foot), .06);
            }
        }
        if (age == 0) c.sound(Layer.WARNING, "block.tripwire.attach", .9f, .8f);
        if (age == TIGHT) { c.sound(Layer.WARNING, "block.tripwire.click_on", 1f, 1.9f); c.sound(Layer.WARNING, "item.trident.return", .5f, 2f); }
        if (age == YANK) { c.sound(Layer.IMPACT, "item.trident.throw", 1f, 1.2f); c.sound(Layer.IMPACT, "entity.fishing_bobber.retrieve", 1f, .6f); }
        if (age == YANK + PULL) c.sound(Layer.BODY, "item.shears.snip", .7f, 1f);
    }
}
