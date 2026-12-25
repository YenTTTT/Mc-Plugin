package com.customrpg.players;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Writes the files of players on a thread of its own, in order, and only the newest text of each file.
 * Texts of one owner that are handed over together also reach the disk together. {@link #read} always gives
 * the newest text, also while it is still waiting. What cannot be written stays here and is tried again.
 * Before {@link #start} and after {@link #stop} everything is written at once by the caller.
 */
public final class PlayerFiles {
    private static final int PATIENCE = 30;
    private final Logger log;
    /** Guarded by itself. The inner order is the order on disk. */
    private final Map<UUID, Map<Path, String>> waiting = new LinkedHashMap<>();
    private final Object disk = new Object();
    private volatile ExecutorService writer;

    public PlayerFiles(Logger log) { this.log = log; }
    public void start() { if (writer == null) writer = Executors.newSingleThreadExecutor(work -> new Thread(work, "CustomRPG player files")); }

    public void write(UUID owner, Path file, String text) { write(owner, List.of(Map.entry(file, text))); }
    public void write(UUID owner, List<Map.Entry<Path, String>> texts) {
        synchronized (waiting) {
            var mine = waiting.computeIfAbsent(owner, ignored -> new LinkedHashMap<>());
            for (var text : texts) { mine.remove(text.getKey()); mine.put(text.getKey(), text.getValue()); }
        }
        submit(owner);
    }
    /** The newest text of a file, null when there is none. An empty file is what a crash leaves, not a new player. */
    public String read(UUID owner, Path file) throws IOException {
        synchronized (waiting) {
            String text = waiting.getOrDefault(owner, Map.of()).get(file);
            if (text != null) return text;
        }
        if (!Files.exists(file)) return null;
        String text = Files.readString(file);
        if (text.isBlank()) throw new IOException("Empty file: " + file);
        return text;
    }
    /** Tries again what could not be written. */
    public void retry() { owners().forEach(this::submit); }
    /** @return false when something is still not on disk */
    public boolean stop() {
        var running = writer;
        writer = null;
        if (running != null) {
            running.shutdown();
            try { if (!running.awaitTermination(PATIENCE, TimeUnit.SECONDS)) log.severe("玩家存檔寫了 " + PATIENCE + " 秒還沒寫完，硬碟可能有問題"); }
            catch (InterruptedException error) { Thread.currentThread().interrupt(); }
        }
        owners().forEach(this::save);
        return owners().isEmpty();
    }
    private List<UUID> owners() { synchronized (waiting) { return List.copyOf(waiting.keySet()); } }
    private void submit(UUID owner) {
        var running = writer;
        if (running == null) save(owner); else running.execute(() -> save(owner));
    }
    private void save(UUID owner) {
        synchronized (disk) {
            Map<Path, String> texts;
            synchronized (waiting) {
                if (!waiting.containsKey(owner)) return;
                texts = new LinkedHashMap<>(waiting.get(owner));
            }
            try { replace(texts); }
            catch (IOException error) { log.log(Level.SEVERE, "玩家 " + owner + " 的存檔寫不進去，稍後再試", error); return; }
            synchronized (waiting) {
                var mine = waiting.get(owner);
                texts.forEach(mine::remove);
                if (mine.isEmpty()) waiting.remove(owner);
            }
        }
    }
    /** All texts lie complete beside their files before the first file changes. */
    private static void replace(Map<Path, String> texts) throws IOException {
        for (var text : texts.entrySet()) {
            Files.createDirectories(text.getKey().getParent());
            try (var out = FileChannel.open(beside(text.getKey()), StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                var bytes = ByteBuffer.wrap(text.getValue().getBytes(StandardCharsets.UTF_8));
                while (bytes.hasRemaining()) out.write(bytes);
                out.force(true);
            }
        }
        for (Path file : texts.keySet()) {
            try { Files.move(beside(file), file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException error) { Files.move(beside(file), file, StandardCopyOption.REPLACE_EXISTING); }
        }
    }
    private static Path beside(Path file) { return file.resolveSibling(file.getFileName() + ".tmp"); }
}
