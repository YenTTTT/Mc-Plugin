package com.customrpg.crown.travel;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.npc.Conversation;
import com.customrpg.crown.npc.NpcService.Choice;
import com.customrpg.items.Purse;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.*;

/** Two people with boats, one on each bank of the ash ford. Who cannot pay takes the oar. */
final class Ferry implements Conversation {
    /** @param to where the boat lands on the other side */
    record Bank(String npc, Location to, List<String> lines, String welcome) {}
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Journey journey;
    private final Map<String, Bank> banks = new LinkedHashMap<>();
    private final Set<String> guests = new HashSet<>();
    private int fare;
    Ferry(CustomRPG plugin, CrownModule crown, Journey journey) { this.plugin = plugin; this.crown = crown; this.journey = journey; }

    void read(YamlConfiguration story) {
        banks.clear();
        fare = Math.max(0, story.getInt("ferry.fare", 1));
        var rows = story.getConfigurationSection("ferry.banks");
        if (rows == null) return;
        for (String npc : rows.getKeys(false)) {
            var row = Objects.requireNonNull(rows.getConfigurationSection(npc), "story.yml 的 ferry.banks." + npc + " 底下沒有內容");
            Location to = spot(row.getDoubleList("to")), at = spot(row.getDoubleList("at"));
            if (to == null || at == null && !crown.data().npcs().containsKey(npc)) { plugin.getLogger().warning("[Crown] story.yml：ferry.banks." + npc + " 要有 to: [x, y, z, yaw]；地圖沒有這個人的話還要有 at"); continue; }
            banks.put(npc, new Bank(npc, to, row.getStringList("lines"), row.getString("welcome", "")));
            if (at == null) continue;
            crown.npcs().add(npc, row.getString("name", npc), at, crown.npcs().people().of(npc));
            guests.add(npc);
        }
    }
    private Location spot(List<Double> at) {
        return at.size() < 3 ? null : new Location(crown.world().world(), at.get(0) + .5, at.get(1), at.get(2) + .5, at.size() > 3 ? at.get(3).floatValue() : 0, 0);
    }
    Collection<Bank> banks() { return List.copyOf(banks.values()); }
    void shutdown() { guests.forEach(crown.npcs()::dismiss); guests.clear(); banks.clear(); }

    @Override public Sign sign(Player player, String npc) { return banks.containsKey(npc) ? Sign.SHOP : Sign.NONE; }
    @Override public String topic(Player player, String npc) { return "我要過河。"; }
    @Override public boolean talk(Player player, String npc) {
        Bank bank = banks.get(npc);
        if (bank == null) return false;
        crown.npcs().say(player, npc, bank.lines, () -> {
            List<Choice> choices = new ArrayList<>();
            if (Purse.of(player) >= fare) choices.add(new Choice("過河。（" + fare + " 顆綠寶石）", "兩秒鐘，不包含暈船", () -> cross(player, bank, fare)));
            else choices.add(new Choice("我沒錢。我來划。", "今天的船票是你的手臂", () -> cross(player, bank, 0)));
            choices.add(new Choice("先聊聊。", "", () -> chat(player, npc)));
            crown.npcs().ask(player, npc, choices);
        });
        return true;
    }
    private void cross(Player player, Bank bank, int price) { journey.begin(player, bank.to, price, Journey.Style.BOAT, bank.welcome); }
    private void chat(Player player, String npc) {
        var person = crown.npcs().people().of(npc);
        var lines = crown.quests().finished(player) && !person.thanks().isEmpty() ? person.thanks() : person.remarks();
        if (!lines.isEmpty()) crown.npcs().say(player, npc, List.of(lines.get(new Random().nextInt(lines.size()))), () -> {});
    }
}
