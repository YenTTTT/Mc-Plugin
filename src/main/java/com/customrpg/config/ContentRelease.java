package com.customrpg.config;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Content files are copied to the server once and belong to its owner from then on. When a release replaces the
 * content itself, the old files have to leave first, or they would keep loading next to the new ones. They are
 * moved, never deleted. Everything about players lives in data/ and stays.
 */
public final class ContentRelease {
    /** Raise this only when the files of the last release no longer fit the code: owners then have to repeat their own changes. */
    public static final int CURRENT = 3;
    static final String MARK = "data/content-release.txt", ARCHIVE = "data/old-content";
    private static final List<String> CONTENT = List.of("config", "equipment", "chicken-nests.yml", "data/village_merchants.yml", "data/wilderness_bosses.yml");
    private ContentRelease() {}

    /** Returns the folder that now holds the old files, or null when there was nothing to move. Can be repeated after a crash. */
    public static Path apply(Path home, LocalDateTime now) throws IOException {
        Path mark = home.resolve(MARK);
        if (release(mark) >= CURRENT) return null;
        Path archive = home.resolve(ARCHIVE).resolve(now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        boolean moved = false;
        for (String name : CONTENT) {
            Path old = home.resolve(name);
            if (!Files.exists(old)) continue;
            Path goal = archive.resolve(name);
            Files.createDirectories(goal.getParent());
            Files.move(old, goal);
            moved = true;
        }
        Files.createDirectories(mark.getParent());
        Files.writeString(mark, CURRENT + System.lineSeparator());
        return moved ? archive : null;
    }
    private static int release(Path mark) throws IOException {
        if (!Files.exists(mark)) return 0;
        String text = Files.readString(mark).strip();
        return text.matches("\\d{1,6}") ? Integer.parseInt(text) : 0;
    }
}
