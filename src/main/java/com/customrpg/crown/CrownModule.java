package com.customrpg.crown;

import com.customrpg.CustomRPG;
import com.customrpg.crown.boss.BossService;
import com.customrpg.crown.field.AreaSpawner;
import com.customrpg.crown.keep.Keeper;
import com.customrpg.crown.keep.Treasures;
import com.customrpg.crown.keep.Truce;
import com.customrpg.crown.music.Music;
import com.customrpg.crown.npc.NpcService;
import com.customrpg.crown.quest.QuestService;
import com.customrpg.crown.quest.play.Plays;
import com.customrpg.crown.road.RoadsideEvents;
import com.customrpg.crown.road.SideQuests;
import com.customrpg.crown.travel.Travel;
import com.customrpg.utils.Faults;
import org.bukkit.entity.Entity;
import org.bukkit.event.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/** The story of 《碎冠紀元》: quests, characters, monster areas, bosses, travel and roadside encounters on the crown map. */
public final class CrownModule implements Listener {
    private final CustomRPG plugin;
    private final CrownWorld world;
    private final Progress progress;
    private final NpcService npcs;
    private final QuestService quests;
    private final Plays plays;
    private final Travel travel;
    private final AreaSpawner areas;
    private final BossService bosses;
    private final SideQuests sideQuests;
    private final RoadsideEvents roadside;
    private final Music music;
    private final CrownCommand command;
    private final List<CrownPart> parts = new ArrayList<>(), running = new ArrayList<>();
    private final Faults faults = new Faults();
    private BukkitTask clock;
    private int seconds;

    public CrownModule(CustomRPG plugin, CrownWorld world) {
        this.plugin = plugin;
        this.world = world;
        progress = new Progress(plugin);
        command = new CrownCommand(plugin, this);
        npcs = new NpcService(plugin, this);
        quests = new QuestService(plugin, this);
        plays = new Plays(plugin, this);
        travel = new Travel(plugin, this);
        areas = new AreaSpawner(plugin, this);
        bosses = new BossService(plugin, this);
        areas.fights(bosses::busy);
        areas.scenes(plays::occupied);
        sideQuests = new SideQuests(plugin, this);
        roadside = new RoadsideEvents(plugin, this);
        music = new Music(plugin, this);
        parts.addAll(List.of(new Keeper(plugin, this), new Truce(plugin, this), new Treasures(plugin, this), npcs, quests, plays, travel, areas, bosses, sideQuests, roadside, music));
    }
    public CrownWorld world() { return world; }
    public CrownData data() { return world.data(); }
    public Progress progress() { return progress; }
    public NpcService npcs() { return npcs; }
    public QuestService quests() { return quests; }
    /** Steps of the main quest that are played. */
    public Plays plays() { return plays; }
    public Travel travel() { return travel; }
    public AreaSpawner areas() { return areas; }
    public BossService bosses() { return bosses; }
    public SideQuests sideQuests() { return sideQuests; }
    public RoadsideEvents roadside() { return roadside; }
    public Music music() { return music; }
    /** Admin words of the features live here. */
    public CrownCommand command() { return command; }
    public boolean running() { return clock != null; }

    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.command("crown", command);
        if (world.active()) begin();
    }
    private void begin() {
        if (running()) return;
        retireDatapack();
        world.world().getEntities().forEach(this::clean);
        plugin.getServer().getPluginManager().registerEvents(progress, plugin);
        for (CrownPart part : parts) {
            running.add(part);
            guard(part, "啟動", part::start);
        }
        clock = plugin.getServer().getScheduler().runTaskTimer(plugin, this::second, 20, 20);
        plugin.getLogger().info("[Crown] 故事世界：" + world.world().getName());
    }
    private void second() {
        for (CrownPart part : running) guard(part, "執行", part::second);
        if (++seconds % 60 == 0) progress.saveAll();
    }
    /** One broken feature must not take the others down with it. */
    private void guard(CrownPart part, String what, Runnable action) {
        try { action.run(); }
        catch (RuntimeException error) { faults.report(plugin.getLogger(), "[Crown] " + part.getClass().getSimpleName() + " " + what + "的時候出錯，其他部分照常", error); }
    }
    public void shutdown() {
        end();
        HandlerList.unregisterAll(this);
    }
    private void end() {
        if (clock != null) { clock.cancel(); clock = null; }
        for (int i = running.size() - 1; i >= 0; i--) { CrownPart part = running.get(i); guard(part, "關閉", part::shutdown); }
        running.clear();
        progress.saveAll();
        HandlerList.unregisterAll(progress);
    }
    /** Reads the data files again. Broken files change nothing. */
    public void reload() {
        world.check();
        String broken = plugin.getConfigManager().reload("config/config.yml");
        if (broken != null) throw new IllegalArgumentException(broken);
        world.load();
        for (CrownPart part : running) guard(part, "重讀", part::reload);
    }

    /** The map ships with a datapack that tells the same story for servers without this plugin. Both at once would fight. */
    private void retireDatapack() {
        for (var pack : plugin.getServer().getDatapackManager().getPacks())
            if (pack.getName().contains("crown_quests") && pack.isEnabled()) {
                pack.setEnabled(false);
                plugin.getLogger().info("[Crown] 關掉了資料包 " + pack.getName() + "，故事由插件來說");
            }
    }
    /** Actors and monsters of an earlier run, and everything the datapack left behind. */
    private void clean(Entity entity) {
        if (!CrownTags.owner(entity).isEmpty() || entity.getScoreboardTags().contains("crown")) entity.remove();
    }
    @EventHandler public void onEntities(EntitiesLoadEvent event) {
        if (world.is(event.getWorld())) event.getEntities().forEach(this::clean);
    }
    @EventHandler public void onWorld(WorldLoadEvent event) {
        if (running()) return;
        world.find();
        if (world.active()) begin();
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onUnload(WorldUnloadEvent event) {
        if (running() && world.is(event.getWorld())) end();
    }
}
