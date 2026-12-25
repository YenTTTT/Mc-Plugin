package com.customrpg.talents.runtime;

import java.util.function.*;

/**
 * A state a player is in for some seconds, such as another body, a frenzy or a flight. One per player and series.
 * However it ends, the end action runs exactly once, so whatever was lent to the player is given back there.
 */
public final class Mode {
    /** It ran out, the player ended it, or something cut it off: death, a town, somebody else's teleport, leaving. */
    public enum End { TIME, CHOICE, BROKEN }
    public final Cast cast;
    private final SeriesRuntime series;
    private final long since;
    private long until;
    private boolean over;
    private IntConsumer each = age -> {};
    private Consumer<End> end = how -> {};

    Mode(SeriesRuntime series, Cast cast, int ticks) { this.series = series; this.cast = cast; since = series.now(); until = since + Math.max(1, ticks); }

    /** Runs every tick with the age in ticks, beginning with 1. */
    public Mode each(IntConsumer action) { each = action; return this; }
    /** After {@link End#BROKEN} the cast is dead already: give back what was lent, but neither hit nor show anything. */
    public Mode onEnd(Consumer<End> action) { end = action; return this; }
    public int age() { return (int) (series.now() - since); }
    public int left() { return (int) Math.max(0, until - series.now()); }
    public boolean over() { return over; }
    public void extend(int ticks) { until += ticks; }
    /** The player has had enough. */
    public void stop() { finish(End.CHOICE); }
    /** A status for the skill bar: the name and the seconds left. */
    public String bar(String name) { return name + " " + (left() + 19) / 20; }

    void tick() {
        if (!series.alive(cast)) finish(End.BROKEN);
        else if (left() == 0) finish(End.TIME);
        else series.guarded(cast, () -> each.accept(age()));
    }
    void finish(End how) {
        if (over) return;
        over = true;
        series.left(this);
        series.guarded(cast, () -> end.accept(how));
    }
}
