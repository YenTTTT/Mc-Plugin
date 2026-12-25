package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.hud.TextWrap;
import com.customrpg.managers.SkillBarManager;
import com.customrpg.races.RacialSkillManager;
import com.customrpg.talents.Talent;
import org.bukkit.GameMode;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/** Vanilla hotbar selection bindings: talent slots 1-4, racial skills 5 and Shift+5, held equipment 6-9. */
public class SkillBarListener implements Listener {
    /** Below this level the keys are explained after every login. */
    private static final int BEGINNER = 5;
    /** The step of the main quest that ends with the first weapon. */
    private static final int ARMED = 4;
    /** Ticks between two looks at the bar; it is only sent when it says something new. */
    private static final int REFRESH = 4;
    private final CustomRPG plugin;
    private final SkillBarManager manager;
    private final Map<UUID, BukkitTask> hudTasks = new HashMap<>();
    /** Pixels for the line of keys: a screen of 480 with something left at both ends. */
    private static final int ROOM = 420;
    private final Map<UUID, BossBar> hudBars = new HashMap<>();
    private final Map<UUID, String> shown = new HashMap<>();
    private final Map<UUID, Integer> activeSlots = new HashMap<>();

    public SkillBarListener(CustomRPG plugin, SkillBarManager manager) { this.plugin = plugin; this.manager = manager; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        int slot = event.getNewSlot();
        if (slot < 0 || slot > 4 || !manager.isEnabled(player)) return;
        event.setCancelled(true);
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return;
        // Also repairs an externally-selected reserved slot before the next repeated key press.
        manager.prepareHeldSlot(player);
        boolean success = false;
        if (slot == 4) {
            if (plugin.getRacialSkillManager() != null) success = plugin.getRacialSkillManager().cast(player, player.isSneaking() ? 1 : 0);
        } else if (plugin.getTalentManager() != null && plugin.getTalentSkillManager() != null) {
            String id = plugin.getTalentManager().getPlayerTalents(player).getSelectedSkills()[slot];
            if (id == null && plugin.getTalentRuntimes() != null && plugin.getTalentRuntimes().keys(player) != null) success = plugin.getTalentRuntimes().press(player, slot);
            else if (id == null) player.sendMessage("§c技能槽 " + (slot + 1) + " 是空的。打開 /talent 挑一個。");
            else success = plugin.getTalentSkillManager().castSkillDirectly(player, id);
        }
        showSkillBarHud(player, slot == 4 && player.isSneaking() ? 7 : slot);
        if (!success) player.playSound(player.getLocation(), "block.note_block.bass", 0.5f, 0.7f);
    }
    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || !manager.isEnabled(player)) return;
            manager.prepareHeldSlot(player);
            if (plugin.getPlayerStatsManager().getStats(player).getLevel() < BEGINNER && armed(player)) player.sendMessage("§e1～4 和 F 放天賦，5 放種族技能，武器放 6～9。不習慣就打 /skillbar 關掉。");
            showSkillBarHud(player, -1);
        });
    }
    /** In the story the keys mean nothing before the trainer has handed out a weapon; until then the opening has the word. */
    private boolean armed(Player player) {
        var crown = plugin.getCrownModule();
        return crown == null || !crown.running() || !crown.world().is(player.getWorld()) || crown.progress().of(player).step() > ARMED;
    }
    /** What lies on the ground goes to the first free place of the bag, which is mostly one of the keys. There nobody could hold it. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player) || !manager.isEnabled(player)) return;
        ItemStack found = event.getItem().getItemStack().clone();
        plugin.getServer().getScheduler().runTask(plugin, () -> { if (player.isOnline()) plugin.getItemRefs().reach(player, found); });
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { hideSkillBarHud(event.getPlayer()); }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (!manager.isEnabled(player)) return;
        var investment = plugin.getTalentManager().getPlayerTalents(player);
        if (player.isSneaking() && investment.getUltimateSkill() == null) return;
        event.setCancelled(true);
        if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return;
        String id = player.isSneaking()?investment.getUltimateSkill():investment.getSelectedSkills()[4];
        if (id == null) player.sendMessage("§cF 還沒有放技能。打開 /talent 挑一個。");
        else plugin.getTalentSkillManager().castSkillDirectly(player, id);
        showSkillBarHud(player, player.isSneaking() ? 6 : 5);
    }

    public void showSkillBarHud(Player player, int activeSlot) {
        UUID playerId = player.getUniqueId();
        activeSlots.put(playerId, activeSlot);
        // Health and mana own the ActionBar. Keep this BossBar visible while skill hotkeys are enabled.
        BossBar bar = hudBars.get(playerId);
        if (bar == null) {
            bar = plugin.getServer().createBossBar(buildHudText(player, activeSlot), BarColor.BLUE, BarStyle.SOLID);
            bar.addPlayer(player);
            hudBars.put(playerId, bar);
        }
        title(player, bar);
        bar.setProgress(1.0);
        bar.setVisible(true);
        if (hudTasks.containsKey(playerId)) return;
        final BossBar displayedBar = bar;
        BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || !manager.isEnabled(player)) {
                hideSkillBarHud(player);
                return;
            }
            title(player, displayedBar);
        }, 0L, REFRESH);
        hudTasks.put(playerId, task);
    }
    private void title(Player player, BossBar bar) {
        String text = buildHudText(player, activeSlots.getOrDefault(player.getUniqueId(), -1));
        if (!text.equals(shown.put(player.getUniqueId(), text))) bar.setTitle(text);
    }
    private String buildHudText(Player player, int active) {
        List<String> parts = new ArrayList<>();
        var talents = plugin.getTalentManager(); var runtimes = plugin.getTalentRuntimes(); var racial = plugin.getRacialSkillManager();
        if (talents != null) {
            var own = talents.getPlayerTalents(player);
            String[] selected = own.getSelectedSkills();
            var keys = runtimes == null ? null : runtimes.keys(player);
            for (int slot = 0; slot < 4; slot++) {
                if (keys == null) talent(parts, player, String.valueOf(slot + 1), selected[slot], slot == active);
                else if (slot < keys.size()) parts.add(entry(String.valueOf(slot + 1), keys.get(slot).name(), "§b", false, 0, (keys.get(slot).left() + 19) / 20));
            }
            talent(parts, player, "F", selected[4], active == 5);
            talent(parts, player, "⇧F", own.getUltimateSkill(), active == 6);
        }
        var gifts = racial == null ? List.<Talent>of() : racial.carried(player);
        for (int key = 0; key < gifts.size(); key++) {
            Talent skill = gifts.get(key);
            parts.add(entry(RacialSkillManager.KEYS.get(key), skill.name(), active == (key == 0 ? 4 : 7) ? "§e" : "§d", racial.open(player, skill), racial.activeSeconds(player, skill), racial.remainingSeconds(player, skill)));
        }
        if (runtimes != null) parts.addAll(runtimes.gauges(player));
        String line = String.join("  ", parts);
        // Eight long names stand a little closer together.
        return TextWrap.width(line.replaceAll("§.", "")) <= ROOM ? line : String.join(" ", parts);
    }
    private void talent(List<String> parts, Player player, String key, String id, boolean active) {
        var talent = plugin.getTalentManager().findTalent(id);
        if (talent == null) return;
        long wait = plugin.getTalentSkillManager() == null ? 0 : (plugin.getTalentSkillManager().remaining(player, id) + 999) / 1000;
        parts.add(entry(key, talent.name(), active ? "§e" : "§f", plugin.getTalentRuntimes() != null && plugin.getTalentRuntimes().open(player, talent), 0, wait));
    }
    /**
     * A key and what lies on it. Green: it still lasts, or with a ▶ pressing it again is free. Grey: it cools down. Beside a number two letters
     * of the name have to do. So the line keeps its length and fits a screen of 480 pixels.
     */
    static String entry(String key, String name, String ready, boolean open, long lasts, long wait) {
        long seconds = open ? 0 : lasts > 0 ? lasts : wait;
        String colour = open || lasts > 0 ? "§a" : wait > 0 ? "§8" : ready;
        return (colour.equals("§8") ? "§8" : "§7") + key + colour + (open ? "▶" : "") + (seconds > 0 ? name.substring(0, Math.min(2, name.length())) + " " + seconds : name);
    }
    private void stopHudTask(Player player) {
        BukkitTask task = hudTasks.remove(player.getUniqueId());
        if (task != null) task.cancel();
    }
    public void hideSkillBarHud(Player player) {
        stopHudTask(player);
        activeSlots.remove(player.getUniqueId()); shown.remove(player.getUniqueId());
        BossBar bar = hudBars.remove(player.getUniqueId());
        if (bar != null) bar.removeAll();
    }
    public void cleanup() {
        hudTasks.values().forEach(BukkitTask::cancel);
        hudTasks.clear();
        hudBars.values().forEach(BossBar::removeAll);
        hudBars.clear(); shown.clear();
        activeSlots.clear();
    }
}
