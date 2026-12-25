package com.customrpg.crown.npc;

import com.customrpg.utils.Explain;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.*;

/**
 * How a character looks, sounds and behaves: one entry of crown/people.yml. Name, place and the lines of the main quest come
 * from the map data.
 * @param title small line under the name; @param hello what one hears when they are spoken to; @param voice what their speech sounds like
 * @param remarks said when there is nothing to say; @param thanks said instead once the story is over
 */
public record Person(String title, Side side, List<Figure> figures, Voice hello, Voice voice, Habit habit, List<String> remarks, List<String> thanks) {
    /** Whom somebody belongs to, as the colour of the name. */
    public enum Side {
        STAR(0xFFD97A), DAWN(0xE8B84B), DEEP(0xA98BDD), EMBER(0xE8742C), NAMELESS(0xB8BCC6);
        public final TextColor color;
        Side(int rgb) { color = TextColor.color(rgb); }
    }
    public record Voice(String sound, float pitch) {
        static Voice parse(String text) {
            String[] words = text.strip().split("\\s+");
            float pitch = words.length > 1 ? Float.parseFloat(words[1]) : 1;
            if (words.length > 2 || pitch < .5f || pitch > 2) throw new IllegalArgumentException("聲音要寫成 entity.villager.ambient 0.8 的樣子，音高在 0.5 到 2 之間，現在是「" + text + "」");
            return new Voice(words[0], pitch);
        }
    }
    /** Somebody without an entry: a plain traveller. */
    public static final Person STRANGER = new Person("", Side.STAR, List.of(Figure.PLAIN), new Voice("entity.villager.ambient", 1), new Voice("block.note_block.guitar", 1), Habit.NONE, List.of(), List.of());

    /** The same person with a line of the map data in front of their own remarks. */
    Person saying(String line) {
        if (line == null || line.isBlank()) return this;
        List<String> all = new ArrayList<>(List.of(line));
        all.addAll(remarks);
        return new Person(title, side, figures, hello, voice, habit, List.copyOf(all), thanks);
    }
    static Person read(ConfigurationSection row, Map<String, Gear> gear) {
        List<Figure> figures = new ArrayList<>();
        if (row.contains("look")) figures.add(Figure.read(section(row, "look"), gear));
        for (var map : row.getMapList("looks")) figures.add(Figure.read(new MemoryConfiguration().createSection("look", map), gear));
        if (figures.isEmpty()) throw new IllegalArgumentException("少了 look 或 looks");
        return new Person(row.getString("title", ""), Explain.word(Side.class, "side", row.getString("side", "star")), List.copyOf(figures),
                Voice.parse(row.getString("hello", "entity.villager.ambient")), Voice.parse(row.getString("voice", "block.note_block.guitar")),
                Explain.word(Habit.class, "habit", row.getString("habit", "none")), List.copyOf(row.getStringList("remarks")), List.copyOf(row.getStringList("thanks")));
    }
    private static ConfigurationSection section(ConfigurationSection row, String key) {
        var found = row.getConfigurationSection(key);
        if (found == null) throw new IllegalArgumentException(key + " 要寫成 {…} 的樣子，底下要有欄位");
        return found;
    }
}
