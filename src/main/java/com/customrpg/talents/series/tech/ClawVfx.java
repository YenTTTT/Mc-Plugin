package com.customrpg.talents.series.tech;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.tech.TechVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The claw of the machine in the arcade: a bridge with coloured lamps in the sky, a cable, a chrome hub and three fingers. */
final class ClawVfx implements Effect {
    private static final Look CHROME = Look.block("iron_block");
    private static final List<Look> LAMPS = List.of(Look.block("red_concrete"), Look.block("yellow_concrete"), Look.block("lime_concrete"), Look.block("light_blue_concrete"), Look.block("magenta_concrete"), Look.block("orange_concrete"));
    /** The tune while it carries, and the one for bad luck, in halftones above the lowest note. */
    private static final int[] TUNE = {12, 16, 19, 16, 21, 19, 16, 12, 14, 17, 21, 17, 19, 16, 14, 11}, MISSED = {13, 12, 11, 10};
    private static final double LIFT = 1.7; private static final int HOME = 16;
    private final Grab grab; private final Frame stage;
    private V hub, trolley, before; private int gripped = -1, slipped = -1, loose = -1, overAt = -1, landedAt = -1; private double open = .35, crashes;
    private final double floor;
    /** Feet: where the victim stands when it begins. */
    ClawVfx(Grab grab, V feet, V facing) { this.grab = grab; stage = Frame.facing(feet, facing, 0); floor = feet.y(); }
    @Override public int duration() { return 220; }
    @Override public boolean done(int age) { return overAt >= 0 && age - overAt >= HOME; }
    @Override public double extent() { return 32; }
    private static float note(int step) { return (float) Math.min(2, .5 * Math.pow(2, step / 12.0)); }

    @Override public void frame(int age, Canvas c) {
        V head = stage.local(grab.head.at()), lead = before == null ? V.ZERO : head.sub(before);
        before = head;
        if (lead.length() > 1.5) lead = V.ZERO;
        double roof = Math.max(grab.roof - floor, grab.phase == Grab.Phase.HOLD ? head.y() + 1.2 : 0), size = Math.clamp(grab.width / .6 * 1.05, .95, 1.7);
        V grip = head.add(new V(0, .5 * size, 0)), top = new V(head.x(), roof - .75, head.z());
        if (hub == null) { hub = top; trolley = top; }
        if (grab.phase == Grab.Phase.HOLD && gripped < 0) { gripped = age; crash(c, grip, false); }
        if (grab.phase == Grab.Phase.SLIP && slipped < 0) slipped = age;
        if (grab.crashes > crashes) { crashes = grab.crashes; crash(c, head, true); }
        if (grab.phase == Grab.Phase.FALL && loose < 0) { loose = age; c.soundAt(Layer.IMPACT, hub, "block.piston.contract", .9f, 1.7f); c.soundAt(Layer.IMPACT, hub, "block.iron_trapdoor.open", .9f, 1.3f); }
        if (grab.phase == Grab.Phase.OVER && overAt < 0) { overAt = age; if (loose < 0) loose = age; }
        if (grab.landed != null && landedAt < 0) landedAt = age;

        double wanted = .35;
        switch (grab.phase) {
            case DROP -> {
                double t = span(age, 1, Grab.DROP);
                wanted = 1; hub = top.lerp(grip, in(t));
                if (age == 0) { c.soundAt(Layer.BODY, hub, "block.chain.place", 1f, .8f); c.sound(Layer.WARNING, "block.note_block.bit", .7f, note(12)); }
                if (age % 3 == 0) c.soundAt(Layer.BODY, hub, "block.chain.step", .7f, 1.3f);
                double half = .5 + .9 * (1 - t);
                brackets(c, 60, age % 4 < 2 ? HOT : CORE, new V(head.x(), .06, head.z()), half * size, .34, .06, .4 * (1 - t));
            }
            case HOLD -> {
                wanted = 0; hub = grip;
                if ((age - gripped) % 4 == 0) c.sound(Layer.BODY, "block.note_block.bit", .4f, note(TUNE[(age - gripped) / 4 % TUNE.length]));
            }
            case SLIP -> {
                // It snaps shut on nothing, goes up in shock and comes down once more.
                int t = age - slipped; double up = t < 9 ? out(t / 9.0) : 1 - in(span(t, 11, Grab.SECOND));
                wanted = t < 2 ? .8 : t < 10 ? 0 : t < Grab.SECOND ? 1 : 0;
                hub = grip.add(new V(.22 * Math.sin(t * 1.3) * up, LIFT * up, 0));
                if (t > 2 && t % 5 == 3 && t / 5 < MISSED.length) c.sound(Layer.BODY, "block.note_block.didgeridoo", .8f, note(MISSED[t / 5]));
            }
            case FALL, OVER -> { wanted = age - loose < 9 ? 1.15 : .25; hub = hub.add(new V(0, age - loose < 4 ? .05 : .32, 0)); if (hub.y() > roof - .7) hub = new V(hub.x(), roof - .7, hub.z()); }
        }
        open += (wanted - open) * (wanted < open ? .6 : .45);
        // The trolley runs ahead of what hangs below it, so the cable leans into the way.
        trolley = trolley.lerp(new V(hub.x() + Math.clamp(lead.x() * 4, -1.2, 1.2), roof, hub.z() + Math.clamp(lead.z() * 4, -1.2, 1.2)), .4);
        double gone = overAt < 0 ? 1 : 1 - in(span(age, overAt + 6, overAt + HOME)), grown = pop(span(age, 0, 5)) * gone;
        if (grown > .03) { machine(age, roof, size, grown, c); }
        if (grab.phase == Grab.Phase.HOLD && grab.below != null && head.y() - stage.local(grab.below).y() > 2.4 * size) {
            // A line of light shows where the prize would fall; it turns green above a machine.
            V below = stage.local(grab.below); Look guide = grab.prize ? LAMPS.get(2) : age % 6 < 3 ? HOT : CORE;
            square(c, 54, guide, below.add(new V(0, .07, 0)), grab.radius * .8, .06, age * .06);
            c.beam(58, guide, below.add(new V(0, .05, 0)), head.sub(new V(0, 2.1 * size, 0)), .035);
        }
        if (landedAt >= 0) impact(age - landedAt, c);
        // Whoever got the claw on the head sees stars.
        if (slipped >= 0 && gone > .05) for (int i = 0; i < 3; i++) c.model(50 + i, LAMPS.get(1), head.add(VfxMath.polar(.62 * size, age * .3 + i * Math.PI * 2 / 3, .22 + .08 * Math.sin(age * .5 + i))), .19 * gone, Quat.axis(new V(1, 1, 0), age * .3));
    }
    private void machine(int age, double roof, double size, double grown, Canvas c) {
        V up = trolley.sub(hub).length() < .1 ? V.UP : trolley.sub(hub).unit();
        double shake = gripped >= 0 && age - gripped < 14 ? .35 * Math.exp(-(age - gripped) / 5.0) * Math.sin((age - gripped) * 1.2) : loose >= 0 && age - loose < 16 ? .4 * Math.exp(-(age - loose) / 6.0) * Math.sin((age - loose) * 1.1) : .05 * Math.sin(age * .25);
        Quat turn = Quat.stand(up).mul(Quat.axis(V.FORWARD, shake)).mul(Quat.axis(V.UP, age < Grab.DROP ? (Grab.DROP - age) * .12 : 0));
        V eye = hub.add(turn.rotate(new V(0, .3 * size, 0)));
        // Bridge, trolley and cable.
        double half = 2.6 * grown;
        for (int i = 0; i < 2; i++) c.beam(i, COPPER, new V(trolley.x() - half, roof + .1, trolley.z() + (i == 0 ? .2 : -.2)), new V(trolley.x() + half, roof + .1, trolley.z() + (i == 0 ? .2 : -.2)), .17);
        c.model(2, DARK, trolley, new V(.7, .36, .7).mul(grown), Quat.IDENTITY);
        int lit = (int) Math.ceil(grab.left * LAMPS.size());
        for (int i = 0; i < LAMPS.size(); i++) {
            // While it carries they go out one after the other: that is the time left.
            boolean on = grab.phase == Grab.Phase.HOLD ? i < lit : (age / 3 + i) % 3 != 0;
            c.model(3 + i, on ? LAMPS.get(i) : SOOT, new V(trolley.x() + (i - 2.5) * .84 * grown, roof - .08, trolley.z()), .3 * grown, Quat.axis(V.UP, Math.PI / 4));
        }
        c.beam(9, IRON, trolley, eye, .09);
        // The hub.
        c.model(10, CHROME, hub.add(turn.rotate(new V(0, .12 * size, 0))), new V(.42, .34, .42).mul(size * grown), turn);
        c.model(11, WHITE, hub.add(turn.rotate(new V(0, .12 * size, 0))), new V(.4, .3, .4).mul(size * grown), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
        c.model(12, LAMPS.get(age / 4 % LAMPS.size()), hub.add(turn.rotate(new V(0, .3 * size, 0))), new V(.3, .09, .3).mul(size * grown), turn);
        c.model(13, DARK, hub.sub(turn.rotate(new V(0, .08 * size, 0))), new V(.5, .1, .5).mul(size * grown), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
        for (int i = 0; i < 3; i++) {
            V out = VfxMath.polar(1, i * Math.PI * 2 / 3 + .5, 0);
            V root = hub.add(turn.rotate(out.mul(.2 * size).sub(new V(0, .08 * size, 0)))), knuckle = hub.add(turn.rotate(out.mul((.5 + .32 * open) * size).add(new V(0, (-.2 + .12 * open) * size, 0)))),
                    nail = hub.add(turn.rotate(out.mul((.5 + .45 * open) * size).add(new V(0, (-.82 + .1 * open) * size, 0)))), tip = hub.add(turn.rotate(out.mul((.26 + .5 * open) * size).add(new V(0, (-1.05 + .1 * open) * size, 0))));
            c.beam(14 + i * 4, CHROME, root, knuckle, .13 * size * grown); c.beam(15 + i * 4, CHROME, knuckle, nail, .11 * size * grown);
            c.beam(16 + i * 4, WHITE, nail, tip, .09 * size * grown); c.model(17 + i * 4, HOT, knuckle, .16 * size * grown, turn);
        }
    }
    /** The moment the claw meets a head. */
    private void crash(Canvas c, V at, boolean hard) {
        for (int i = 0; i < (hard ? 12 : 6); i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + (int) crashes, i).add(new V(0, .3, 0))), at);
        c.soundAt(Layer.IMPACT, at, "block.anvil.land", hard ? .7f : .3f, hard ? 1.2f : 1.8f); c.soundAt(Layer.IMPACT, at, hard ? "block.bell.use" : "block.iron_trapdoor.close", .8f, hard ? 1.6f : 1.4f);
    }
    private void impact(int t, Canvas c) {
        V at = stage.local(grab.landed);
        if (t > 14) return;
        square(c, 30, t < 3 ? WHITE : CORE, at.add(new V(0, .08, 0)), 2.1 * out(span(t, -1, 8)), .16 * (1 - in(span(t, 3, 14))), Math.PI / 4);
        square(c, 34, PLATE, at.add(new V(0, .06, 0)), 1.4 * out(span(t, 1, 10)), t < 1 ? 0 : .12 * (1 - in(span(t, 4, 14))), 0);
        debris(c, 38, SOIL, 6, at.add(new V(0, .1, 0)), .2, .38, t, .26 * (1 - span(t, 7, 14)) + .01);
        if (grab.spark != null && t < 9) path(c, 44, t % 4 < 2 ? WHITE : CORE, trace(stage.local(grab.spark), at.add(new V(0, .9, 0)), c.seed() + t / 2), .16 * (1 - t / 10.0));
        if (t != 0) return;
        wave(c, Layer.BODY, ParticleKind.POOF, at.add(new V(0, .1, 0)), 14, .22);
        c.soundAt(Layer.IMPACT, at, "entity.iron_golem.attack", .9f, .8f); c.soundAt(Layer.IMPACT, at, "item.mace.smash_ground", .8f, 1.2f); c.sound(Layer.BODY, "block.note_block.bit", .7f, 2f);
        if (grab.spark != null) { VfxShapes.burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, at.add(new V(0, 1, 0)), 14, .4); c.soundAt(Layer.IMPACT, at, "entity.firework_rocket.twinkle", .6f, 1.6f); }
    }
}
