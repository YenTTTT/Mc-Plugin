package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Knocking.Barrel;
import com.customrpg.crown.quest.play.kinds.Knocking.Inside;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.CrownVfx.star;
import static com.customrpg.vfx.VfxShapes.*;

/** Barrels that knock, burst open and roll. */
final class KnockingVfx {
    private static final int SLOTS = 5;
    private static final String[] FINDS = {"iron_chestplate", "golden_helmet", "torch"};
    private static final Look STAVE = Look.block("stripped_spruce_wood").shaded(), GLIMMER = Look.block("ochre_froglight");
    private KnockingVfx() {}

    /** Ticks between two knocks. */
    static int beat(Barrel barrel) { return barrel.inside == Inside.SCOUT ? 9 : 5; }
    private static String facing(V way) { return Math.abs(way.x()) > Math.abs(way.z()) ? way.x() > 0 ? "east" : "west" : way.z() > 0 ? "south" : "north"; }

    /** Every barrel as it is right now. The real ones stand behind these, so these are a little larger. */
    static Draw barrels(List<Barrel> barrels, V middle) {
        return (age, canvas) -> {
            for (int i = 0; i < barrels.size(); i++) {
                Barrel barrel = barrels.get(i);
                V at = barrel.at.sub(middle).add(new V(0, .5, 0));
                if (barrel.opened < 0) closed(canvas, i * SLOTS, barrel, at, age + i * 13); else opened(canvas, i * SLOTS, barrel, at, age - barrel.opened);
            }
        };
    }
    private static void closed(Canvas canvas, int slot, Barrel barrel, V at, int age) {
        int since = age - barrel.knock;
        // Bumped from inside: a jerk towards the lid that dies away before the next one.
        double jerk = 0;
        int knocks = barrel.inside == Inside.SCOUT ? 3 : 2, beat = beat(barrel);
        for (int k = 0; k < knocks; k++) if (since >= k * beat) jerk = Math.max(jerk, Math.exp(-(since - k * beat) * .45));
        double tilt = Math.sin(since * 1.7) * .1 * jerk;
        if (jerk > .02) {
            canvas.model(slot, Look.block("barrel[facing=" + facing(barrel.open) + "]").shaded(), at.add(barrel.open.mul(.09 * jerk)), 1.03, Quat.axis(VfxMath.rotate(barrel.open, V.UP, Math.PI / 2), tilt));
            if (since % beat == 0 && since / beat < knocks) burst(canvas, Layer.BODY, ParticleKind.DUST_PLUME, at.add(barrel.open.mul(.6)), 3, .05);
        }
        // Something to look for in a dark cellar, no more than a glint.
        double glint = Math.pow(Math.max(0, Math.sin(age * .06)), 6);
        star(canvas, slot + 1, at.add(barrel.open.mul(.62)).add(new V(0, .28, 0)), .34 * glint, age * .05, GLIMMER);
    }
    private static void opened(Canvas canvas, int slot, Barrel barrel, V at, int age) {
        canvas.model(slot, Look.block("barrel[facing=" + facing(barrel.open) + ",open=true]").shaded(), at, 1.03 + .1 * swell(span(age, 0, 6)), Quat.IDENTITY);
        V mouth = at.add(barrel.open.mul(.55));
        if (barrel.inside == Inside.GOODS) {
            // What was hidden floats out and hangs there, so everybody who comes along can read the lie.
            double up = out(span(age, 2, 14)), size = .75 * up;
            V hang = mouth.add(barrel.open.mul(.35 * up)).add(new V(0, .45 * up + .05 * Math.sin(age * .1), 0));
            if (size > .02) canvas.model(slot + 1, Look.item(FINDS[Math.clamp(barrel.find, 1, 3) - 1]), hang, size, Quat.look(barrel.open).mul(Quat.axis(V.UP, .5 * Math.sin(age * .05))));
            star(canvas, slot + 2, hang.sub(barrel.open.mul(.1)), 1.3 * up * (.75 + .25 * Math.sin(age * .15)), age * .03, Look.sheet(0x55FFD97A));
            if (age == 3) burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, hang, 10, .4);
        } else if (age < 24) {
            debris(canvas, slot + 1, STAVE, 4, mouth, .16, .24, age, .24);
            if (age == 1) burst(canvas, Layer.IMPACT, ParticleKind.POOF, mouth, 6, .12);
        }
    }

    /** Kicked over, wobbling while it is still in the way, then rolling off along its lane and falling to pieces. */
    record Roll(int start, double speed, double length) implements Effect {
        private static final int PIECES = 12;
        @Override public int duration() { return start + arrival() + 18; }
        private int arrival() { return (int) Math.ceil(length / speed); }
        @Override public double extent() { return Math.min(32, length + 4); }
        @Override public void frame(int age, Canvas canvas) {
            int end = start + arrival();
            if (age >= end) {
                debris(canvas, 1, STAVE, PIECES, new V(0, .5, length), .2, .32, age - end, .3);
                if (age == end) { canvas.soundAt(Layer.IMPACT, new V(0, .5, length), "entity.zombie.break_wooden_door", .5f, 1.4f); burst(canvas, Layer.IMPACT, ParticleKind.POOF, new V(0, .5, length), 8, .15); }
                return;
            }
            double fall = pop(span(age, 0, 8)), way = Math.max(0, age - start) * speed, hop = .12 * Math.abs(Math.sin(way * 2.1));
            // It lies on its side, the bottom to the left, and turns as fast as it moves.
            Quat side = Quat.axis(V.FORWARD, Math.PI / 2 * fall), turn = Quat.axis(new V(1, 0, 0), way / .5 + .14 * Math.sin(age * 1.3) * (1 - span(age, 8, start)));
            canvas.model(0, Look.block("barrel[facing=up]").shaded(), new V(0, .5 + hop, way), 1, turn.mul(side));
            if (age > start && age % 2 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.DUST_PLUME), new V(0, .1, way - .5));
            if (age >= start && (age - start) % 6 == 0) canvas.soundAt(Layer.BODY, new V(0, .5, way), "block.wood.step", .9f, .6f);
        }
    }
}
