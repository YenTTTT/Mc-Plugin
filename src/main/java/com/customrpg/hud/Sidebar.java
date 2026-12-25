package com.customrpg.hud;

import com.customrpg.CustomRPG;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.*;

import java.util.*;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * The small panel at the right edge of the screen. Features add sections; a section without lines is left out.
 * Every player has a scoreboard of their own while there is something to show. The teams of the main scoreboard are copied
 * to it, so coloured names and friendships between players stay as they are. Somebody else's scoreboard is never replaced.
 */
public final class Sidebar implements Listener {
    /** The client shows no more. */
    public static final int MOST = 15;
    /** Room for fourteen Chinese characters and a mark: {@code TextWrap.wrap(text, Sidebar.WIDTH)}. */
    public static final int WIDTH = 126;
    private static final NamespacedKey HIDDEN = new NamespacedKey("customrpg", "panel_hidden");
    private record Section(String id, int order, Function<Player, List<Component>> lines) {}
    private static final class Panel {
        private final Scoreboard board;
        private final Objective objective;
        private List<Component> lines = List.of();
        private Map<String, Friends> teams = Map.of();
        private Panel(Scoreboard board, Objective objective) { this.board = board; this.objective = objective; }
    }
    /** Everything a team of the main scoreboard says about its members. */
    private record Friends(Component name, Component prefix, Component suffix, TextColor color, boolean fire, boolean ghosts,
                           Map<Team.Option, Team.OptionStatus> options, Set<String> members) {
        static Friends of(Team team) {
            var options = new EnumMap<Team.Option, Team.OptionStatus>(Team.Option.class);
            for (Team.Option option : Team.Option.values()) options.put(option, team.getOption(option));
            return new Friends(team.displayName(), team.prefix(), team.suffix(), team.hasColor() ? team.color() : null,
                    team.allowFriendlyFire(), team.canSeeFriendlyInvisibles(), options, Set.copyOf(team.getEntries()));
        }
        void write(Team team) {
            team.displayName(name);
            team.prefix(prefix);
            team.suffix(suffix);
            team.color(color == null ? null : NamedTextColor.nearestTo(color));
            team.setAllowFriendlyFire(fire);
            team.setCanSeeFriendlyInvisibles(ghosts);
            options.forEach((option, status) -> { if (status != null) team.setOption(option, status); });
            for (String entry : Set.copyOf(team.getEntries())) if (!members.contains(entry)) team.removeEntry(entry);
            for (String entry : members) if (!team.hasEntry(entry)) team.addEntry(entry);
        }
    }
    private final CustomRPG plugin;
    private final List<Section> sections = new ArrayList<>();
    private final Map<UUID, Panel> panels = new HashMap<>();
    /** Sections whose fault is in the log already. */
    private final Set<String> broken = new HashSet<>();
    private BukkitTask clock;

    public Sidebar(CustomRPG plugin) { this.plugin = plugin; }
    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        clock = plugin.getServer().getScheduler().runTaskTimer(plugin, this::second, 20, 20);
    }
    public void shutdown() {
        if (clock != null) clock.cancel();
        clock = null;
        HandlerList.unregisterAll(this);
        for (Player player : plugin.getServer().getOnlinePlayers()) close(player);
        panels.clear();
        sections.clear();
        broken.clear();
    }

    /**
     * Adds a section, or replaces the one with the same id.
     * @param order sections with a small number stand higher: 10 main quest, 20 side quests, 30 party, 40 event nearby
     * @param lines asked once a second; at most 15 lines fit for all sections together
     */
    public void section(String id, int order, Function<Player, List<Component>> lines) {
        remove(id);
        sections.add(new Section(id, order, lines));
        sections.sort(Comparator.comparingInt(Section::order));
    }
    public void remove(String id) { sections.removeIf(section -> section.id.equals(id)); }
    public boolean hidden(Player player) { return player.getPersistentDataContainer().has(HIDDEN, PersistentDataType.BYTE); }
    /** Remembered until the player wants the panel back, also after a restart. */
    public void hide(Player player, boolean hidden) {
        if (hidden) player.getPersistentDataContainer().set(HIDDEN, PersistentDataType.BYTE, (byte) 1);
        else player.getPersistentDataContainer().remove(HIDDEN);
        refresh(player);
    }
    /** Asks all sections again right now, for a change nobody should wait a second for. */
    public void refresh(Player player) { refresh(player, null); }
    /** @param friends the teams of the main scoreboard when somebody has read them already */
    private void refresh(Player player, Map<String, Friends> friends) {
        List<Component> lines = hidden(player) ? List.of() : lines(player);
        if (lines.isEmpty()) { close(player); return; }
        Map<String, Friends> now = friends == null ? friends() : friends;
        Panel panel = open(player, now);
        if (panel == null) return;
        teams(panel, now);
        draw(panel, lines);
    }
    private void second() {
        var online = plugin.getServer().getOnlinePlayers();
        if (online.isEmpty()) return;
        // A server may have a team for every player, so they are read once for all panels.
        Map<String, Friends> friends = friends();
        for (Player player : online) refresh(player, friends);
    }

    /** One broken section must not take the panel away from the others, and what breaks it for one player may work for the next. */
    private List<Component> lines(Player player) {
        List<Component> all = new ArrayList<>();
        for (Section section : List.copyOf(sections)) {
            List<Component> lines;
            try { lines = section.lines.apply(player); }
            catch (RuntimeException error) {
                if (broken.add(section.id)) plugin.getLogger().log(Level.SEVERE, "[Panel] 側欄的 " + section.id + " 在 " + player.getName() + " 身上出錯，先不顯示", error);
                continue;
            }
            if (lines == null || lines.isEmpty()) continue;
            if (!all.isEmpty()) all.add(Component.empty());
            all.addAll(lines);
        }
        return all.size() <= MOST ? all : all.subList(0, MOST);
    }
    private Panel open(Player player, Map<String, Friends> friends) {
        var manager = plugin.getServer().getScoreboardManager();
        Panel panel = panels.get(player.getUniqueId());
        if (panel != null && player.getScoreboard() == panel.board) return panel;
        panels.remove(player.getUniqueId());
        // Another plugin shows its own scoreboard. Two of them fighting for one screen would flicker.
        if (player.getScoreboard() != manager.getMainScoreboard()) return null;
        Scoreboard board = manager.getNewScoreboard();
        Objective objective = board.registerNewObjective("crown_panel", Criteria.DUMMY, Component.text("碎冠紀元", TextColor.color(0xE8B84B), TextDecoration.BOLD));
        objective.numberFormat(NumberFormat.blank());
        panel = new Panel(board, objective);
        panels.put(player.getUniqueId(), panel);
        teams(panel, friends);
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        player.setScoreboard(board);
        return panel;
    }
    private void close(Player player) {
        Panel panel = panels.remove(player.getUniqueId());
        if (panel != null && player.getScoreboard() == panel.board) player.setScoreboard(plugin.getServer().getScoreboardManager().getMainScoreboard());
    }
    /** Line i always has the same entry and the same score; only its text changes. */
    private static void draw(Panel panel, List<Component> lines) {
        for (int i = 0; i < lines.size(); i++) {
            boolean fresh = i >= panel.lines.size();
            if (!fresh && panel.lines.get(i).equals(lines.get(i))) continue;
            Score score = panel.objective.getScore("line" + i);
            if (fresh) score.setScore(MOST - i);
            score.customName(lines.get(i));
        }
        for (int i = lines.size(); i < panel.lines.size(); i++) panel.board.resetScores("line" + i);
        panel.lines = List.copyOf(lines);
    }
    private Map<String, Friends> friends() {
        Map<String, Friends> now = new TreeMap<>();
        for (Team team : plugin.getServer().getScoreboardManager().getMainScoreboard().getTeams()) now.put(team.getName(), Friends.of(team));
        return now;
    }
    private static void teams(Panel panel, Map<String, Friends> now) {
        if (now.equals(panel.teams)) return;
        for (String name : panel.teams.keySet()) if (!now.containsKey(name) && panel.board.getTeam(name) != null) panel.board.getTeam(name).unregister();
        now.forEach((name, friends) -> {
            if (friends.equals(panel.teams.get(name))) return;
            Team copy = panel.board.getTeam(name);
            friends.write(copy == null ? panel.board.registerNewTeam(name) : copy);
        });
        panel.teams = now;
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { panels.remove(event.getPlayer().getUniqueId()); }
}
