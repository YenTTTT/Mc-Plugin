package com.customrpg.utils;

import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.logging.*;

import static org.junit.jupiter.api.Assertions.*;

class FaultsTest {
    @Test void aFaultInEveryTickIsWrittenOnceAMinute() {
        List<String> lines = new ArrayList<>(); long[] now = {0};
        Logger log = Logger.getAnonymousLogger(); log.setUseParentHandlers(false);
        log.addHandler(new Handler() { @Override public void publish(LogRecord entry) { lines.add(entry.getMessage()); } @Override public void flush() {} @Override public void close() {} });
        Faults faults = new Faults(() -> now[0]);
        for (int tick = 0; tick < 2400; tick++, now[0] += 50) faults.report(log, "fire", new IllegalStateException());
        assertEquals(List.of("fire", "fire（上次說過以後又發生了 1199 次）"), lines);
        faults.report(log, "fire", new NullPointerException()); faults.report(log, "frost", new IllegalStateException());
        assertEquals(4, lines.size(), "Something else is told at once");
    }
}
