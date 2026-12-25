package com.customrpg.mobs.combat;

import java.util.*;
import java.util.function.*;

/**
 * One thing a monster is doing: a wind-up, the strike, what follows. Everything scheduled here ends together when the
 * monster dies, leaves or is stunned, so nothing hits from beyond the grave.
 */
public final class Act {
    private static final class Job {
        final int interval;
        final IntConsumer run;
        long at;
        int left, turn;
        Job(long at, int interval, int left, IntConsumer run) { this.at = at; this.interval = interval; this.left = left; this.run = run; }
    }
    private final BooleanSupplier alive, stunned;
    private final List<Job> jobs = new ArrayList<>();
    private final List<Consumer<Boolean>> endings = new ArrayList<>();
    private boolean steadfast, over;
    private long now;

    Act(BooleanSupplier alive, BooleanSupplier stunned, long now) { this.alive = alive; this.stunned = stunned; this.now = now; }

    /** A stun does not break this one off. For bosses, and for everything that follows a strike. */
    public Act steadfast() { steadfast = true; return this; }
    public Act later(int ticks, Runnable run) { return every(ticks, 1, 1, i -> run.run()); }
    /** Runs a number of times; the turn counts from 0. */
    public Act every(int delay, int interval, int times, IntConsumer run) {
        if (delay < 0 || interval < 1 || times < 1) throw new IllegalArgumentException("招式的時間不對：等 " + delay + " 刻、每 " + interval + " 刻一次、共 " + times + " 次，間隔和次數至少要 1");
        if (!over) jobs.add(new Job(now + Math.max(1, delay), interval, times, run));
        return this;
    }
    /** Told once: true when everything was done, false when it was broken off. */
    public Act onEnd(Consumer<Boolean> ending) {
        if (over) ending.accept(false); else endings.add(ending);
        return this;
    }
    public boolean running() { return !over; }
    /** Breaks it off. */
    public void stop() { end(false); }
    private void end(boolean finished) {
        if (over) return;
        over = true;
        jobs.clear();
        endings.forEach(ending -> ending.accept(finished));
        endings.clear();
    }
    void tick(long tick) {
        if (over) return;
        now = tick;
        if (!alive.getAsBoolean() || !steadfast && stunned.getAsBoolean()) { end(false); return; }
        for (Job job : List.copyOf(jobs)) {
            if (over) return;
            if (job.at > now) continue;
            job.at = now + job.interval;
            if (--job.left <= 0) jobs.remove(job);
            job.run.accept(job.turn++);
        }
        if (jobs.isEmpty()) end(true);
    }
}
