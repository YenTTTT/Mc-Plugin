package com.customrpg.party;

import com.customrpg.CustomRPG;
import com.customrpg.players.PlayerFiles;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.file.YamlConfiguration;

import java.nio.file.Path;
import java.util.*;

/** Carries the parties over a restart of the server. data/parties.yml is written a moment after every change. */
final class PartyBook {
    /** The file belongs to nobody in particular. */
    private static final UUID NOBODY = new UUID(0, 0);
    private final CustomRPG plugin;
    private final PartyService parties;
    private final Path file;
    private long written;

    PartyBook(CustomRPG plugin, PartyService parties) {
        this.plugin = plugin;
        this.parties = parties;
        file = plugin.getDataFolder().toPath().resolve("data/parties.yml");
    }
    private PlayerFiles files() { return plugin.getPlayerStatsManager().files(); }

    /** A file nobody can read costs a party, which is founded again in a moment. It is no reason to stop anything. */
    void open() {
        try {
            String text = files().read(NOBODY, file);
            if (text != null) parties.restore(read(text));
        } catch (Exception error) {
            plugin.getLogger().warning("data/parties.yml 讀不懂，隊伍要重新組：" + Explain.why(error));
        }
        written = parties.changes();
    }
    void save() {
        if (written == parties.changes()) return;
        written = parties.changes();
        files().write(NOBODY, file, write(parties.kept()));
    }

    static String write(List<PartyService.Kept> kept) {
        var yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of("誰跟誰一隊。伺服器重開以後，五分鐘內回來的人還在同一隊。"));
        yaml.set("parties", kept.stream().map(party -> {
            Map<String, Object> people = new LinkedHashMap<>();
            party.members().forEach((id, name) -> people.put(id.toString(), name));
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("leader", party.leader().toString());
            entry.put("members", people);
            return entry;
        }).toList());
        return yaml.saveToString();
    }
    static List<PartyService.Kept> read(String text) throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        List<PartyService.Kept> kept = new ArrayList<>();
        for (Map<?, ?> entry : yaml.getMapList("parties")) {
            Map<UUID, String> people = new LinkedHashMap<>();
            if (entry.get("members") instanceof Map<?, ?> members) members.forEach((id, name) -> people.put(UUID.fromString(String.valueOf(id)), String.valueOf(name)));
            kept.add(new PartyService.Kept(UUID.fromString(String.valueOf(entry.get("leader"))), people));
        }
        return kept;
    }
}
