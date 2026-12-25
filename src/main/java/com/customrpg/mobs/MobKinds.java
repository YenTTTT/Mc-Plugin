package com.customrpg.mobs;

import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;

/** All kinds of monsters. One that is written down wrongly is left out and reported; the rest still works. */
public final class MobKinds {
    private final Map<String, MobKind> kinds;
    private final List<String> errors;
    private MobKinds(Map<String, MobKind> kinds, List<String> errors) { this.kinds = Collections.unmodifiableMap(kinds); this.errors = List.copyOf(errors); }

    /** Reads every file of a folder. One that is no YAML at all is reported like any other mistake. */
    public static MobKinds load(File folder, Consumer<AbilitySpec> ability) {
        Map<String, YamlConfiguration> files = new TreeMap<>();
        List<String> broken = new ArrayList<>();
        File[] found = folder.listFiles((at, name) -> name.endsWith(".yml"));
        if (found != null) for (File file : found) try {
            var yaml = new YamlConfiguration();
            yaml.load(file);
            files.put(file.getName(), yaml);
        } catch (IOException | InvalidConfigurationException error) { broken.add(file.getName() + "：整個檔案讀不懂，裡面的怪物都沒有載入。" + Explain.why(error)); }
        MobKinds read = read(files, ability);
        broken.addAll(read.errors);
        return new MobKinds(read.kinds, broken);
    }

    /**
     * @param files   name of a file to its content. A file holds {@code kinds:} and may set {@code area:}, {@code lines:}
     *                and {@code family:} for all of them
     * @param ability checks one ability and throws IllegalArgumentException when something is wrong with it
     */
    public static MobKinds read(Map<String, ? extends ConfigurationSection> files, Consumer<AbilitySpec> ability) {
        Map<String, MobKind> kinds = new TreeMap<>();
        List<String> errors = new ArrayList<>();
        files.forEach((file, yaml) -> {
            var section = yaml.getConfigurationSection("kinds");
            if (section == null) { errors.add(file + "：少了 kinds，裡面沒有怪物"); return; }
            for (String id : section.getKeys(false)) try {
                var kind = MobKind.parse(id, Objects.requireNonNull(section.getConfigurationSection(id), "底下沒有內容"), yaml);
                kind.abilities().forEach(ability);
                if (kinds.putIfAbsent(id, kind) != null) throw new IllegalArgumentException("這個代號在別的檔案已經有了");
            } catch (RuntimeException broken) { errors.add(file + " 的 " + id + "：" + Explain.why(broken)); }
        });
        return new MobKinds(kinds, errors);
    }
    public MobKind get(String id) { return id == null ? null : kinds.get(id); }
    public Collection<MobKind> all() { return kinds.values(); }
    public Set<String> ids() { return kinds.keySet(); }
    /** Who lives in an area of the crown map, of one tier. */
    public List<MobKind> in(String area, MobKind.Tier tier) {
        return kinds.values().stream().filter(kind -> kind.tier() == tier && kind.areas().containsKey(area)).toList();
    }
    public List<MobKind> wild() { return kinds.values().stream().filter(kind -> kind.wild() != null).toList(); }
    public List<String> errors() { return errors; }
}
