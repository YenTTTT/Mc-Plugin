package com.customrpg.crown.road.side;

import com.customrpg.crown.CrownData.Point;
import com.customrpg.crown.CrownMap;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;

/**
 * Names for positions, so that the stories follow the map when it is built anew: {@code npc:guard way:elf spot:7 place:hen
 * area:slime boss:mill special:seat_13}, or three numbers.
 */
public final class Places {
    private final CrownMap map;
    private final Map<String, Point> guests = new HashMap<>();
    private final Map<String, String> names = new HashMap<>();

    /** @param story crown/story.yml, which places the few characters the map does not know */
    public Places(CrownMap map, YamlConfiguration story) {
        this.map = map;
        var banks = story.getConfigurationSection("ferry.banks");
        if (banks != null) for (String id : banks.getKeys(false)) {
            var at = banks.getDoubleList(id + ".at");
            if (at.size() < 3) continue;
            guests.put(id, new Point(at.get(0), at.get(1), at.get(2), 0));
            names.put(id, banks.getString(id + ".name", id));
        }
    }
    public Point npc(String id) {
        var known = map.data().npcs().get(id);
        return known != null ? known.at() : need(guests.get(id), "npc:" + id);
    }
    public Point at(String ref) {
        String[] numbers = ref.trim().split("\\s+");
        if (numbers.length == 3) return new Point(Double.parseDouble(numbers[0]), Double.parseDouble(numbers[1]), Double.parseDouble(numbers[2]), 0);
        int colon = ref.indexOf(':');
        String kind = colon < 0 ? "" : ref.substring(0, colon), id = ref.substring(colon + 1);
        var data = map.data();
        return switch (kind) {
            case "npc" -> npc(id);
            case "way" -> need(data.waystones().get(id), ref).at();
            case "place" -> need(data.places().get(id), ref).arrive();
            case "area" -> need(data.areas().get(id), ref).points().getFirst();
            case "boss" -> need(data.bosses().get(id), ref).entry();
            case "special" -> need(data.special().get(id), ref);
            case "spot" -> {
                int number = Integer.parseInt(id);
                yield data.spots().stream().filter(spot -> spot.number() == number).findFirst().orElseThrow(() -> new IllegalArgumentException("地圖上沒有 " + ref)).at();
            }
            default -> throw new IllegalArgumentException("位置要寫成 npc:guard、spot:7 或 12 70 -30 的樣子，現在是「" + ref + "」");
        };
    }
    /** The name of a character, or the id of one who is no part of the map data. */
    public String name(String npc) {
        var known = map.data().npcs().get(npc);
        return known != null ? known.name() : names.getOrDefault(npc, npc);
    }
    /** The middle of the level band of an area. */
    int levels(String area) { var levels = need(map.data().areas().get(area), "area:" + area).levels(); return (levels.min() + levels.max()) / 2; }
    public boolean area(String id) { return map.data().areas().containsKey(id); }
    public String named(Point at) { return map.zone(at.x() + .5, at.y(), at.z() + .5).name(); }
    private static <T> T need(T found, String ref) {
        if (found == null) throw new IllegalArgumentException("地圖上沒有 " + ref);
        return found;
    }
}
