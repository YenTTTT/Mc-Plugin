package com.customrpg.utils;

import java.util.*;
import java.util.function.LongSupplier;
import java.util.logging.*;

/** Tells about a fault at once, and again only once a minute. Something that breaks every tick must not fill the disk. */
public final class Faults {
    private static final long PAUSE = 60_000;
    private static final int MOST = 256;
    private static final class Seen { long next; int hidden; }
    private final Map<String, Seen> seen = new HashMap<>();
    private final LongSupplier clock;

    public Faults() { this(() -> System.nanoTime() / 1_000_000); }
    Faults(LongSupplier clock) { this.clock = clock; }

    public void report(Logger log, String what, RuntimeException error) {
        if (seen.size() >= MOST) seen.clear();
        long now = clock.getAsLong();
        Seen before = seen.computeIfAbsent(what + " " + error.getClass().getName(), key -> { Seen fresh = new Seen(); fresh.next = now; return fresh; });
        if (now < before.next) { before.hidden++; return; }
        String times = before.hidden == 0 ? "" : "（上次說過以後又發生了 " + before.hidden + " 次）";
        before.next = now + PAUSE; before.hidden = 0;
        log.log(Level.SEVERE, what + times, error);
    }
}
