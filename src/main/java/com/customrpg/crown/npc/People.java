package com.customrpg.crown.npc;

import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;

/** Reads crown/people.yml. A broken entry is named in {@link #problems()}; that character then looks like a plain traveller. */
public final class People {
    private final Map<String, Gear> gear = new LinkedHashMap<>();
    private final Map<String, Person> people = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();

    public People(YamlConfiguration yaml) {
        each(yaml, "gear", (id, row) -> gear.put(id, Gear.read(row)));
        each(yaml, "people", (id, row) -> people.put(id, read(row)));
    }
    private interface Entry { void read(String id, ConfigurationSection row); }
    private void each(YamlConfiguration yaml, String path, Entry entry) {
        var all = yaml.getConfigurationSection(path);
        if (all == null) { problems.add("people.yml 少了 " + path); return; }
        for (String id : all.getKeys(false)) {
            try {
                var row = all.getConfigurationSection(id);
                if (row == null) throw new IllegalArgumentException("要寫成 {…} 的樣子，底下要有欄位");
                entry.read(id, row);
            } catch (RuntimeException broken) { problems.add("people.yml 的 " + path + "." + id + "：" + Explain.why(broken)); }
        }
    }
    /** For features that bring their own characters: an entry in the same form as those of people.yml. */
    public Person read(ConfigurationSection row) { return Person.read(row, gear); }
    public Person of(String npc) { return people.getOrDefault(npc, Person.STRANGER); }
    public Set<String> ids() { return Collections.unmodifiableSet(people.keySet()); }
    public List<String> problems() { return Collections.unmodifiableList(problems); }
}
