package com.customrpg.crown.road.side;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.road.side.Errands.Now;
import com.customrpg.crown.road.side.SideQuest.*;
import com.customrpg.rewards.Reward;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.*;

import java.util.*;

/** Everything side quests put into the world, kept in step with what the players are doing. */
public final class SideStage {
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Errands errands;
    private final Finds finds;
    private final Defences defences;
    private final Gestures gestures;
    private final Noticeboards boards;
    private final SideBook book;

    public SideStage(CustomRPG plugin, CrownModule crown) {
        this.plugin = plugin; this.crown = crown;
        errands = new Errands(plugin, crown);
        finds = new Finds(plugin, errands);
        defences = new Defences(plugin, errands, new Random());
        gestures = new Gestures(plugin, errands);
        boards = new Noticeboards(plugin, errands);
        book = new SideBook(errands, defences);
    }
    public Errands errands() { return errands; }
    private List<Listener> listeners() { return List.of(errands, errands.burdens(), finds, gestures, boards); }

    public void start() {
        read();
        listeners().forEach(listener -> plugin.getServer().getPluginManager().registerEvents(listener, plugin));
        crown.npcs().offer(10, errands);
        crown.quests().journal().add("side", 20, book);
        plugin.getSidebar().section("side", 12, book::panel);
        crown.command().add("side", "side <玩家> <支線> <目標 1、2、3……>　0 是忘記，大於目標數是完成", (sender, arguments) -> {
            Player player = arguments.isEmpty() ? null : plugin.getServer().getPlayerExact(arguments.get(0));
            SideQuest quest = arguments.size() < 2 ? null : errands.script().quests().get(arguments.get(1));
            if (player == null || quest == null || arguments.size() < 3 || !arguments.get(2).matches("\\d{1,2}") || !crown.world().is(player.getWorld())) {
                sender.sendMessage(Component.text("用法：/crown side <玩家> <支線> <目標>　玩家要在劇情世界裡", NamedTextColor.RED));
                return;
            }
            errands.set(player, quest, Integer.parseInt(arguments.get(2)));
            sender.sendMessage(Component.text(player.getName() + "　" + quest.title() + "　" + arguments.get(2), NamedTextColor.GREEN));
        }, arguments -> arguments.size() < 2 ? plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList()
                : arguments.size() == 2 ? List.copyOf(errands.script().quests().keySet()) : List.of());
    }
    public void shutdown() {
        listeners().forEach(HandlerList::unregisterAll);
        plugin.getSidebar().remove("side");
        clear();
    }
    private void clear() { errands.burdens().clear(); finds.clear(); defences.clear(); gestures.clear(); boards.clear(); }
    /** Loads and fights belong to the old text, so they begin anew; what players have reached stays. */
    public void reload() { read(); clear(); }
    private void read() {
        var script = new SideScript(crown.world().read("crown/sidequests.yml"), new Places(crown.world().map(), crown.world().read("crown/story.yml")));
        script.problems().forEach(problem -> plugin.getLogger().warning("[Crown] " + problem));
        for (SideQuest quest : script.quests().values()) {
            for (Reward.Entry item : quest.reward().items()) if (!plugin.getItemRefs().known(item.ref())) plugin.getLogger().warning("[Crown] sidequests.yml：" + quest.id() + " 的獎勵沒有這種東西：" + item.ref());
            for (Goal goal : quest.goals()) if (goal.task() instanceof Bring bring)
                for (var item : bring.items()) if (!plugin.getItemRefs().known(item.ref())) plugin.getLogger().warning("[Crown] sidequests.yml：" + quest.id() + " 要玩家交的東西不存在：" + item.ref());
        }
        errands.script(script);
    }

    public void second() {
        Map<Player, List<Now>> busy = new LinkedHashMap<>();
        for (Player player : crown.world().world().getPlayers()) {
            if (player.getGameMode() == GameMode.SPECTATOR) continue;
            for (Now now : errands.active(player)) if (now.task() instanceof Visit visit && there(player, visit)) errands.reached(player, now, false);
            gestures.second(player, errands.active(player));
            var active = errands.active(player);
            errands.burdens().second(player, active);
            finds.second(player, active);
            busy.put(player, active);
        }
        defences.second(busy);
        boards.second(crown.world().world().getPlayers());
    }
    private boolean there(Player player, Visit visit) {
        var here = player.getLocation();
        return !player.isDead() && visit.at().distance(here.getX(), here.getZ()) <= visit.radius() && Math.abs(here.getY() - visit.at().y()) < 6;
    }
    public void tick() { errands.burdens().tick(); }
}
