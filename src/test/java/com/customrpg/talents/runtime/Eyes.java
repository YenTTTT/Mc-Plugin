package com.customrpg.talents.runtime;

import com.customrpg.vfx.VfxSheet;

import java.util.Locale;
import java.util.function.IntConsumer;

/** What a caster still sees while a skill runs: how much of the picture and of its middle is hidden by effects closer than two blocks, and for how many ticks. */
public record Eyes(double whole, double middle, int blind, int narrow, int ticks) {
    private static final double NEAR = 2;
    /** Before every tick the action may play on; the arena should already hold the cast. */
    public static Eyes watch(Arena arena, int ticks, IntConsumer play) {
        arena.keepFrames = true;
        double whole = 0, middle = 0; int blind = 0, narrow = 0;
        for (int i = 0; i < ticks; i++) {
            play.accept(i); arena.tick(1);
            double[] hidden = VfxSheet.hidden(arena.frames.getLast(), Arena.FLOOR, NEAR);
            whole = Math.max(whole, hidden[0]); middle = Math.max(middle, hidden[1]);
            if (hidden[0] > .5) narrow++;
            if (hidden[1] > 1 / 3.0) blind++;
        }
        return new Eyes(whole, middle, blind, narrow, ticks);
    }
    public String line(String id, String name) {
        return String.format(Locale.ROOT, "EYES %-22s %-7s middle hidden %3.0f%% at most, more than a third for %2d ticks | picture %3.0f%%, more than half for %2d ticks | of %d", id, name, middle * 100, blind, whole * 100, narrow, ticks);
    }
}
