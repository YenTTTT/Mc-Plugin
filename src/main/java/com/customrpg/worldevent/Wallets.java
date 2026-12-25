package com.customrpg.worldevent;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.*;

/**
 * Event currencies. Changes are collected and written together on a thread of their own, and once more on stop.
 * Files of older releases also hold events; those are over and only the money is kept.
 */
public final class Wallets {
    public static final Map<String, String> NAMES = names();
    private static final int VERSION = 4;
    private final Path file;
    private final Logger log;
    private final Map<UUID, Map<String, Long>> money = new LinkedHashMap<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "CustomRPG event wallets");
        thread.setDaemon(true);
        return thread;
    });
    private volatile boolean dirty;
    private boolean locked;
    /** When the next event is due, in milliseconds. */
    private long next;

    public Wallets(Path file, Logger log) { this.file = file; this.log = log; }
    private static Map<String, String> names() {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("meteor_fragment", "隕石碎片");
        names.put("astral_crystal", "星界水晶");
        names.put("meteor_core_fragment", "隕石核心碎片");
        names.put("blood_moon_essence", "血月精華");
        names.put("blood_moon_crystal", "血月晶核");
        return Collections.unmodifiableMap(names);
    }

    /** A file nobody can read is never overwritten: without it no money comes in or goes out until somebody has looked at it. */
    public void load() {
        if (!Files.exists(file)) return;
        try {
            var yaml = new YamlConfiguration();
            yaml.loadFromString(Files.readString(file));
            int version = yaml.getInt("version");
            if (version < 1 || version > VERSION) throw new IOException("version 要在 1 到 " + VERSION + " 之間，現在是 " + version);
            Map<UUID, Map<String, Long>> read = new LinkedHashMap<>();
            ConfigurationSection wallets = yaml.getConfigurationSection("wallets");
            if (wallets != null) for (String player : wallets.getKeys(false)) {
                ConfigurationSection wallet = Objects.requireNonNull(wallets.getConfigurationSection(player), "wallets." + player + " 底下沒有內容");
                Map<String, Long> own = new LinkedHashMap<>();
                for (String key : wallet.getKeys(false)) {
                    long amount = wallet.getLong(key, -1);
                    if (amount < 0) throw new IOException("wallets." + player + "." + key + " 要寫 0 以上的數字");
                    own.put(key, amount);
                }
                read.put(UUID.fromString(player), own);
            }
            money.clear();
            money.putAll(read);
            next = yaml.getLong("next-trigger-at");
            if (version < VERSION) dirty = true;
        } catch (Exception error) {
            locked = true;
            log.log(Level.SEVERE, "[WorldEvents] 讀不懂 " + file + "。為了不弄丟大家的事件貨幣，在修好之前不收也不發", error);
        }
    }
    public boolean locked() { return locked; }
    public long next() { return next; }
    public void next(long when) { next = when; dirty = true; }

    public long balance(UUID player, String key) { return money.getOrDefault(player, Map.of()).getOrDefault(key, 0L); }
    /** What a player owns, in the usual order. */
    public Map<String, Long> all(UUID player) {
        Map<String, Long> own = new LinkedHashMap<>();
        for (String key : NAMES.keySet()) if (balance(player, key) > 0) own.put(key, balance(player, key));
        return own;
    }
    public boolean add(UUID player, String key, long amount) {
        if (locked || amount <= 0 || !NAMES.containsKey(key)) return false;
        long before = balance(player, key), after = before + amount;
        if (after < before) return false;
        money.computeIfAbsent(player, id -> new LinkedHashMap<>()).put(key, after);
        return dirty = true;
    }
    /** Takes the whole price or nothing. */
    public boolean spend(UUID player, Map<String, Long> price) {
        if (locked) return false;
        for (var part : price.entrySet()) if (part.getValue() < 0 || balance(player, part.getKey()) < part.getValue()) return false;
        price.forEach((key, amount) -> { if (amount > 0) money.get(player).merge(key, -amount, Long::sum); });
        return dirty = true;
    }

    /** Writes when something changed. Called every few seconds. */
    public void flush() {
        if (!dirty || locked) return;
        String text = text();
        dirty = false;
        writer.execute(() -> write(text));
    }
    public void close() {
        writer.shutdown();
        try { if (!writer.awaitTermination(10, TimeUnit.SECONDS)) log.warning("[WorldEvents] 事件貨幣的存檔還沒寫完"); }
        catch (InterruptedException stop) { Thread.currentThread().interrupt(); }
        if (dirty && !locked) write(text());
    }
    private String text() {
        var yaml = new YamlConfiguration();
        yaml.set("version", VERSION);
        yaml.set("next-trigger-at", next);
        money.forEach((player, own) -> own.forEach((key, amount) -> yaml.set("wallets." + player + "." + key, amount)));
        return yaml.saveToString();
    }
    private void write(String text) {
        try { replace(file, text); }
        catch (IOException error) {
            dirty = true;
            log.log(Level.SEVERE, "[WorldEvents] 事件貨幣存不進 " + file + "，等一下再試", error);
        }
    }
    /** The old file stays complete until the new one is. */
    public static void replace(Path file, String text) throws IOException {
        Path folder = file.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path fresh = Files.createTempFile(folder, file.getFileName().toString(), ".tmp");
        try {
            try (var channel = FileChannel.open(fresh, StandardOpenOption.WRITE)) {
                var bytes = StandardCharsets.UTF_8.encode(text);
                while (bytes.hasRemaining()) channel.write(bytes);
                channel.force(true);
            }
            Files.move(fresh, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(fresh); }
    }
}
