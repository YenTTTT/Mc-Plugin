package com.customrpg.crown;

import com.customrpg.CustomRPG;
import com.customrpg.listeners.StatsListener;
import com.customrpg.players.PlayerFiles;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

import java.io.File;
import java.nio.file.Path;
import java.util.*;
import java.util.logging.Level;

/**
 * What every player has done in the story: the main quest step and whatever else a feature wants to remember.
 * Features name their keys after themselves, such as {@code road.7} or {@code side.bread}.
 */
public final class Progress implements Listener {
    public static final class Log {
        private int step = 1, count;
        private final Map<String, Integer> numbers = new TreeMap<>();
        private final Map<String, Long> times = new TreeMap<>();
        private final Set<String> flags = new TreeSet<>();
        private boolean dirty;

        /** The main quest step the player is on, one more than the last when the story is over. */
        public int step() { return step; }
        public boolean done(int number) { return step > number; }
        /** How far the present step has come, such as monsters slain. */
        public int count() { return count; }
        public void step(int next) { step = Math.max(1, next); count = 0; dirty = true; }
        public void count(int value) { count = Math.max(0, value); dirty = true; }
        public int number(String key) { return numbers.getOrDefault(key, 0); }
        public int add(String key, int amount) { dirty = true; return numbers.merge(key, amount, Integer::sum); }
        public void number(String key, int value) { dirty = true; if (value == 0) numbers.remove(key); else numbers.put(key, value); }
        public boolean has(String flag) { return flags.contains(flag); }
        /** @return true when this is new */
        public boolean mark(String flag) { boolean fresh = flags.add(flag); dirty |= fresh; return fresh; }
        public void unmark(String flag) { dirty |= flags.remove(flag); }
        public Set<String> flags() { return Collections.unmodifiableSet(flags); }
        /** A moment in milliseconds, 0 when it never happened. */
        public long time(String key) { return times.getOrDefault(key, 0L); }
        public void time(String key, long when) { dirty = true; if (when == 0) times.remove(key); else times.put(key, when); }
    }
    private final CustomRPG plugin;
    private final PlayerFiles files;
    private final File folder;
    private final Map<UUID, Log> logs = new HashMap<>();
    /** A file that could not be read is never overwritten. */
    private final Set<UUID> broken = new HashSet<>();
    private final Queue<UUID> unsettled = new ArrayDeque<>();

    public Progress(CustomRPG plugin) { this(plugin, plugin.getPlayerStatsManager().files()); }
    public Progress(CustomRPG plugin, PlayerFiles files) {
        this.plugin = plugin;
        this.files = files;
        folder = new File(plugin.getDataFolder(), "crown/players");
    }
    public Log of(Player player) { return of(player.getUniqueId()); }
    public Log of(UUID player) { return logs.computeIfAbsent(player, this::read); }

    public boolean isReadable(UUID player) { of(player); return !broken.contains(player); }

    private Path file(UUID player) { return folder.toPath().resolve(player + ".yml"); }
    private Log read(UUID player) {
        var log = new Log();
        var yaml = new YamlConfiguration();
        try {
            String text = files.read(player, file(player));
            if (text == null) return log;
            yaml.loadFromString(text);
            log.step = Math.max(1, yaml.getInt("step", 1));
            log.count = Math.max(0, yaml.getInt("count"));
            log.flags.addAll(yaml.getStringList("flags"));
            for (var row : yaml.getMapList("numbers")) log.numbers.put(String.valueOf(row.get("key")), ((Number) row.get("value")).intValue());
            for (var row : yaml.getMapList("times")) log.times.put(String.valueOf(row.get("key")), ((Number) row.get("value")).longValue());
        } catch (Exception error) {
            broken.add(player);
            plugin.getLogger().log(Level.SEVERE, "[Crown] 玩家 " + player + " 的故事進度讀不出來，修好以前不會存檔：" + file(player), error);
        }
        return log;
    }
    public void save(UUID player) {
        var log = logs.get(player);
        if (log == null || !log.dirty || broken.contains(player)) return;
        var yaml = new YamlConfiguration();
        yaml.set("step", log.step);
        yaml.set("count", log.count);
        yaml.set("flags", List.copyOf(log.flags));
        // Keys hold dots, which would become nested sections.
        yaml.set("numbers", log.numbers.entrySet().stream().map(e -> Map.of("key", e.getKey(), "value", e.getValue())).toList());
        yaml.set("times", log.times.entrySet().stream().map(e -> Map.of("key", e.getKey(), "value", e.getValue())).toList());
        files.write(player, file(player), yaml.saveToString());
        log.dirty = false;
    }
    /**
     * Writes down what was just handed over together with the bag it went into. Otherwise a crash in the next minutes takes
     * the gift although the story says it was given, or gives it twice.
     */
    public void settle(Player player) {
        save(player.getUniqueId());
        plugin.getPlayerStatsManager().saveStats(player);
        player.saveData();
    }
    /** The same for many at once, such as everybody who beat a boss: one after the other, because writing a bag takes a moment. */
    public void settleSoon(Player player) {
        if (!plugin.isEnabled() || unsettled.contains(player.getUniqueId())) return;
        unsettled.add(player.getUniqueId());
        if (unsettled.size() == 1) settleNext();
    }
    private void settleNext() {
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player player = plugin.getServer().getPlayer(unsettled.element());
            if (player != null) settle(player);
            unsettled.remove();
            if (!unsettled.isEmpty()) settleNext();
        }, 2);
    }
    public void saveAll() { List.copyOf(logs.keySet()).forEach(this::save); }
    /** Somebody without a past would get every reward of the story a second time, and lose what they do today. */
    @EventHandler public void onJoin(PlayerJoinEvent event) {
        if (!isReadable(event.getPlayer().getUniqueId())) StatsListener.turnAway(event.getPlayer(), "劇情");
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        save(event.getPlayer().getUniqueId());
        logs.remove(event.getPlayer().getUniqueId());
        broken.remove(event.getPlayer().getUniqueId());
    }
}
