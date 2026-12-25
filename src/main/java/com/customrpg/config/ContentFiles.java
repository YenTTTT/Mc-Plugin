package com.customrpg.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/**
 * Keeps the content files on the server in step with the plugin. The services copy a file only when it is missing, so
 * a number changed in the sources would never arrive on a server that already has the file.
 * One that nobody touched since the plugin put it there follows the jar. One that the owner changed is never touched:
 * the new version goes into a folder of its own, and the log says so once.
 */
public final class ContentFiles {
    static final String RECORD = "data/content-files.txt", FRESH = "data/new-content";
    private static final Pattern VERSION = Pattern.compile("(?m)^version:\\s*(\\d{1,6})\\b");
    /** What one start did, as paths below the plugin folder. */
    public record Report(List<String> renewed, List<String> kept, List<String> retired) {
        /** For the log. Empty when there is nothing to tell. */
        public List<String> lines() {
            List<String> lines = new ArrayList<>();
            if (!renewed.isEmpty()) lines.add("設定檔跟著這一版更新了 " + names(renewed));
            if (!kept.isEmpty()) lines.add("這一版也改了你動過的設定檔，已經留著你的，沒有覆蓋。新版放在 " + FRESH + "/，要用的話自己換過去。一共 " + names(kept));
            if (!retired.isEmpty()) lines.add("這一版不用的設定檔收到 " + ContentRelease.ARCHIVE + "/ 裡 " + names(retired));
            return lines;
        }
        private static String names(List<String> paths) {
            return paths.size() + " 個：" + String.join("、", paths.subList(0, Math.min(8, paths.size()))) + (paths.size() > 8 ? "……" : "");
        }
    }
    private ContentFiles() {}

    /** Every content file that lies in the jar. */
    public static Map<String, byte[]> bundled(Path jar) throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        try (var zip = new ZipFile(jar.toFile())) {
            for (var entry : Collections.list(zip.entries())) {
                if (!entry.getName().startsWith("config/") || !entry.getName().endsWith(".yml")) continue;
                try (var in = zip.getInputStream(entry)) { files.put(entry.getName(), in.readAllBytes()); }
            }
        }
        return files;
    }

    /** Runs before anything reads the files. Can be repeated after a crash: what was replaced already counts as up to date. */
    public static Report apply(Path home, Map<String, byte[]> bundled, LocalDateTime now) throws IOException {
        Map<String, String> before = read(home.resolve(RECORD)), after = new TreeMap<>();
        var report = new Report(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (var file : bundled.entrySet()) {
            String path = file.getKey(), fresh = print(file.getValue()), put = before.get(path);
            after.put(path, fresh);
            Path here = home.resolve(path);
            if (!Files.exists(here)) continue; // the service that reads it puts it there
            byte[] mine = Files.readAllBytes(here);
            String found = print(mine);
            if (found.equals(fresh)) continue;
            if (found.equals(put)) { write(here, file.getValue()); report.renewed().add(path); }
            else if (outdated(path, mine, file.getValue())) continue;
            else if (!fresh.equals(put)) { write(home.resolve(FRESH).resolve(path), file.getValue()); report.kept().add(path); }
        }
        Path archive = home.resolve(ContentRelease.ARCHIVE).resolve(now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        for (var old : before.entrySet()) {
            Path here = home.resolve(old.getKey());
            // Folders are read as a whole, so a file the plugin gave up would go on loading. One that the owner changed is theirs.
            if (bundled.containsKey(old.getKey()) || !Files.exists(here) || !print(Files.readAllBytes(here)).equals(old.getValue())) continue;
            Files.createDirectories(archive.resolve(old.getKey()).getParent());
            Files.move(here, archive.resolve(old.getKey()));
            report.retired().add(old.getKey());
        }
        if (!after.equals(before)) {
            var text = new StringBuilder("# 插件放在這裡的設定檔原本的樣子。沒有人動過的檔案會跟著新版更新，所以請不要改這一份。\n");
            after.forEach((path, print) -> text.append(print).append("  ").append(path).append('\n'));
            write(home.resolve(RECORD), text.toString().getBytes(StandardCharsets.UTF_8));
        }
        return report;
    }
    /**
     * Talents of an older release do not fit the skills of this one, so the talent manager puts a copy aside and takes the
     * new file. It says so itself; to call such a file kept would be wrong.
     */
    private static boolean outdated(String path, byte[] mine, byte[] fresh) { return path.startsWith("config/talents/") && version(mine) < version(fresh); }
    private static int version(byte[] content) {
        var line = VERSION.matcher(new String(content, StandardCharsets.UTF_8));
        return line.find() ? Integer.parseInt(line.group(1)) : 0;
    }
    /** A line that makes no sense is left out. Its file then counts as changed by the owner, which is the safe side. */
    private static Map<String, String> read(Path record) throws IOException {
        Map<String, String> prints = new TreeMap<>();
        if (Files.exists(record)) for (String line : new String(Files.readAllBytes(record), StandardCharsets.UTF_8).split("\\R"))
            if (line.matches("[0-9a-f]{64}  config/(?!.*\\.\\.).+")) prints.put(line.substring(66), line.substring(0, 64));
        return prints;
    }
    private static void write(Path file, byte[] content) throws IOException {
        Files.createDirectories(file.getParent());
        Path beside = Files.write(file.resolveSibling(file.getFileName() + ".part"), content);
        Files.move(beside, file, StandardCopyOption.REPLACE_EXISTING);
    }
    /** Line ends do not count: they change with every editor and every copy of the sources. */
    private static String print(byte[] content) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (byte one : content) if (one != '\r') digest.update(one);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
