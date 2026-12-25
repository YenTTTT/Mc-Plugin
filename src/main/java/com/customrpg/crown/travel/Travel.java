package com.customrpg.crown.travel;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownPart;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

import java.util.List;

/** Waystones, the ferry, seals, respawn places, the first and the last scene, and the pedestals and steles of the first village. */
public final class Travel implements CrownPart {
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Monuments monuments;
    private final Journey journey;
    private final Waystones stones;
    private final Gates gates;
    private final Ferry ferry;
    private final Respawns respawns;
    private final Scenes scenes;
    public Travel(CustomRPG plugin, CrownModule crown) {
        this.plugin = plugin;
        this.crown = crown;
        monuments = new Monuments(plugin, crown);
        journey = new Journey(plugin, crown);
        stones = new Waystones(plugin, crown, journey);
        gates = new Gates(plugin, crown, journey);
        ferry = new Ferry(plugin, crown, journey);
        respawns = new Respawns(plugin, crown, stones);
        scenes = new Scenes(plugin, crown, monuments);
    }
    @Override public void start() {
        monuments.start();
        read();
        crown.npcs().offer(40, ferry);
        for (Listener listener : listeners()) plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        crown.command().add("way", "way <傳送石>　走到那塊石頭旁", this::way, words -> words.size() < 2 ? stones.all().stream().map(Waystones.Stone::id).toList() : List.of());
        crown.command().add("scene", "scene <wake|end> [玩家]　重看開場或結局", this::scene, words -> words.size() < 2 ? List.of("wake", "end")
                : plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList());
    }
    private List<Listener> listeners() { return List.of(stones, gates, respawns, scenes); }
    private void read() {
        var story = crown.world().read("crown/story.yml");
        stones.read(story);
        gates.read(story);
        ferry.read(story);
        respawns.read(story);
        scenes.read(story);
    }
    @Override public void shutdown() {
        listeners().forEach(HandlerList::unregisterAll);
        journey.shutdown();
        gates.clear();
        ferry.shutdown();
        scenes.clear();
        monuments.shutdown();
    }
    @Override public void second() {
        monuments.second();
        var players = crown.world().world().getPlayers();
        gates.second(players);
        for (Player player : players) {
            if (!player.isDead()) stones.second(player);
            scenes.second(player);
        }
    }
    @Override public void reload() { monuments.reload(); read(); }

    /** The hall of fate and the star garden. */
    public Monuments monuments() { return monuments; }
    /** True while the ending runs for this player. */
    public boolean ending(Player player) { return scenes.ending(player); }
    Waystones stones() { return stones; }
    Gates gates() { return gates; }
    Ferry ferry() { return ferry; }
    Respawns respawns() { return respawns; }
    Journey journey() { return journey; }

    private void way(CommandSender sender, List<String> words) {
        var stone = words.isEmpty() ? null : stones.of(words.getFirst());
        if (stone == null || !(sender instanceof Player player)) { refuse(sender, "用法：/crown way <" + String.join("|", stones.all().stream().map(Waystones.Stone::id).toList()) + ">"); return; }
        player.teleport(stones.place(stone));
    }
    private void scene(CommandSender sender, List<String> words) {
        Player player = words.size() > 1 ? plugin.getServer().getPlayerExact(words.get(1)) : sender instanceof Player self ? self : null;
        String what = words.isEmpty() ? "" : words.getFirst();
        if (player == null || !crown.world().is(player.getWorld()) || !List.of("wake", "end").contains(what)) { refuse(sender, "用法：/crown scene <wake|end> [玩家]　玩家要在故事的世界裡"); return; }
        if (what.equals("wake")) scenes.wake(player); else scenes.end(player);
    }
    private static void refuse(CommandSender sender, String text) { sender.sendMessage(Component.text(text, NamedTextColor.RED)); }
}
