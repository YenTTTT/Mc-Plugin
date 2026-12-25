package com.customrpg.crown.road;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownPart;
import com.customrpg.crown.road.side.Errands;
import com.customrpg.crown.road.side.SideStage;
import org.bukkit.scheduler.BukkitTask;

/** Small stories beside the main road, told in crown/sidequests.yml, and the notice boards of the towns. */
public final class SideQuests implements CrownPart {
    private final CustomRPG plugin;
    private final SideStage stage;
    private BukkitTask clock;

    public SideQuests(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; stage = new SideStage(plugin, crown); }
    /** Who is doing what for whom. */
    public Errands errands() { return stage.errands(); }
    @Override public void start() {
        stage.start();
        clock = plugin.getServer().getScheduler().runTaskTimer(plugin, stage::tick, 2, 2);
    }
    @Override public void shutdown() {
        if (clock != null) { clock.cancel(); clock = null; }
        stage.shutdown();
    }
    @Override public void second() { stage.second(); }
    @Override public void reload() { stage.reload(); }
}
