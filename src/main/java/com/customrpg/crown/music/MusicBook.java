package com.customrpg.crown.music;

import com.customrpg.utils.Explain;
import com.customrpg.world.Zone;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;
import java.util.function.*;

/** What crown/music.yml says: the pieces, what plays on which occasion, and what plays where. */
final class MusicBook {
    static final String FILE = "crown/music.yml", LAST = ".last";
    private static final String NONE = "none";
    /**
     * @param seconds length of the longest piece behind this sound
     * @param pieces how many there are; the client picks one and tells nobody which
     */
    record Track(String sound, String title, String by, int seconds, int pieces) {}
    /** @param track null for an occasion on which nothing may play */
    record Cue(String id, Track track, float volume, boolean loop) {}
    /** @param strong whoever enters or leaves hears the change at once */
    record Spot(String id, List<Track> day, List<Track> night, float volume, boolean strong) {
        List<Track> tracks(boolean dark) { return dark && !night.isEmpty() ? night : day; }
    }

    private final Map<String, Track> tracks = new LinkedHashMap<>();
    private final Map<String, Cue> cues = new LinkedHashMap<>();
    private final Map<String, Spot> spots = new LinkedHashMap<>();
    private final int from, to;

    MusicBook(ConfigurationSection file, Consumer<String> problems) {
        each(file, "tracks", problems, (id, entry) -> tracks.put(id, new Track(id, entry.getString("title", id), entry.getString("by", ""),
                whole(entry, "seconds", 0, 3600), whole(entry, "pieces", 1, 1000))));
        float loud = volume(file, "volumes.cues", .8f, problems), quiet = volume(file, "volumes.places", .45f, problems);
        each(file, "cues", problems, (id, entry) -> {
            String piece = entry.getString("track", "");
            var cue = new Cue(id, piece.equals(NONE) ? null : track(piece), share(entry, "volume", loud), entry.getBoolean("loop", true));
            Track last = entry.contains("last") ? track(entry.getString("last")) : null;
            cues.put(id, cue);
            if (last != null) cues.put(id + LAST, new Cue(id + LAST, last, cue.volume, cue.loop));
        });
        each(file, "places", problems, (id, entry) -> {
            if (!entry.isList("tracks")) throw new IllegalArgumentException("少了 tracks，想要安靜就寫 []");
            spots.put(id, new Spot(id, list(entry, "tracks"), list(entry, "night"), share(entry, "volume", quiet), entry.getBoolean("strong")));
        });
        if (spots.putIfAbsent("default", new Spot("default", List.of(), List.of(), quiet, false)) == null) problems.accept(FILE + " 的 places 少了 default，路上會很安靜");
        List<Integer> pause = file.getIntegerList("pause");
        boolean fits = pause.size() == 2 && pause.get(0) >= 0 && pause.get(1) >= pause.get(0);
        if (!fits) problems.accept(FILE + " 的 pause 要寫兩個數字，前面的不比後面大，先用 [40, 90]");
        from = fits ? pause.get(0) : 40;
        to = fits ? pause.get(1) : 90;
    }

    private interface Reader { void read(String id, ConfigurationSection entry); }
    private static void each(ConfigurationSection file, String part, Consumer<String> problems, Reader reader) {
        var section = file.getConfigurationSection(part);
        if (section == null) problems.accept(FILE + " 少了 " + part); else each(section, part, "", problems, reader);
    }
    /** Bukkit splits a name at its dots, so an entry is a section that holds no other section. */
    private static void each(ConfigurationSection section, String part, String before, Consumer<String> problems, Reader reader) {
        for (String key : section.getKeys(false)) {
            String id = before + key;
            var entry = section.getConfigurationSection(key);
            try {
                if (entry == null) throw new IllegalArgumentException("後面要接 { }，現在是 " + section.get(key));
                if (entry.getKeys(false).stream().anyMatch(entry::isConfigurationSection)) each(entry, part, id + ".", problems, reader);
                else reader.read(id, entry);
            } catch (IllegalArgumentException broken) { problems.accept(FILE + " 的 " + part + "." + id + "：" + Explain.why(broken)); }
        }
    }
    private Track track(String id) {
        Track track = tracks.get(id);
        if (track == null) throw new IllegalArgumentException(id.isEmpty() ? "少了 track" : "tracks 裡沒有 " + id);
        return track;
    }
    private List<Track> list(ConfigurationSection entry, String key) { return entry.getStringList(key).stream().map(this::track).toList(); }
    private static int whole(ConfigurationSection entry, String key, int otherwise, int most) {
        int value = entry.getInt(key, otherwise);
        if (value < 1 || value > most) throw new IllegalArgumentException(key + " 要在 1 到 " + most + " 之間，現在是 " + entry.get(key));
        return value;
    }
    private static float share(ConfigurationSection entry, String key, float otherwise) {
        double value = entry.isSet(key) ? entry.getDouble(key, -1) : otherwise;
        if (!(value >= 0 && value <= 1)) throw new IllegalArgumentException(key + " 要在 0 到 1 之間，現在是 " + entry.get(key));
        return (float) value;
    }
    private static float volume(ConfigurationSection file, String key, float otherwise, Consumer<String> problems) {
        try { return share(file, key, otherwise); }
        catch (IllegalArgumentException broken) { problems.accept(FILE + " 的 " + broken.getMessage()); return otherwise; }
    }

    Collection<Track> tracks() { return tracks.values(); }
    Set<String> cues() { return cues.keySet(); }
    Set<String> places() { return spots.keySet(); }
    /** Null when nobody wrote it down. */
    Cue cue(String id) { return cues.get(id); }
    Spot road() { return spots.get("default"); }
    /** The area goes first: a hunting ground may sound different from the place around it. */
    Spot spot(Zone zone) { return spots.getOrDefault(zone.area(), spots.getOrDefault(zone.place(), road())); }
    int pause(Random random) { return random.nextInt(from, to + 1); }
}
