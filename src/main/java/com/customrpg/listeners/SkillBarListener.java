package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.managers.SkillBarManager;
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

/** Vanilla hotbar selection bindings: talent slots 1-4, racial ability 5, held equipment 6-9. */
public class SkillBarListener implements Listener {
    /** Below this level the keys are explained after every login. */
    private static final int BEGINNER = 5;
    /** The step of the main quest that ends with the first weapon. */
    private static final int ARMED = 4;
    private final CustomRPG plugin;
    private final SkillBarManager manager;
    private final Map<UUID, BukkitTask> hudTasks = new HashMap<>();
    private final Map<UUID, BossBar> hudBars = new HashMap<>();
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
            if (plugin.getRacialSkillManager() != null) success = plugin.getRacialSkillManager().cast(player);
        } else if (plugin.getTalentManager() != null && plugin.getTalentSkillManager() != null) {
            String id = plugin.getTalentManager().getPlayerTalents(player).getSelectedSkills()[slot];
            if (id == null && plugin.getTalentRuntimes() != null && plugin.getTalentRuntimes().keys(player) != null) success = plugin.getTalentRuntimes().press(player, slot);
            else if (id == null) player.sendMessage("§c技能槽 " + (slot + 1) + " 是空的。打開 /talent 挑一個。");
            else success = plugin.getTalentSkillManager().castSkillDirectly(player, id);
        }
        showSkillBarHud(player, slot);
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
        bar.setTitle(buildHudText(player, activeSlot));
        bar.setProgress(1.0);
        bar.setVisible(true);
        if (hudTasks.containsKey(playerId)) return;
        final BossBar displayedBar = bar;
        BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || !manager.isEnabled(player)) {
                hideSkillBarHud(player);
                return;
            }
            displayedBar.setTitle(buildHudText(player, activeSlots.getOrDefault(playerId, -1)));
        }, 0L, 10L);
        hudTasks.put(playerId, task);
    }
    private String buildHudText(Player player, int active) {
        StringBuilder text = new StringBuilder();
        var talents = plugin.getTalentManager();
        if (talents != null) {
            var own = talents.getPlayerTalents(player);
            String[] selected = own.getSelectedSkills();
            var keys = plugin.getTalentRuntimes() == null ? null : plugin.getTalentRuntimes().keys(player);
            for (int slot = 0; slot < 4; slot++) {
                if (keys == null) entry(text, player, String.valueOf(slot + 1), selected[slot], slot == active);
                else if (slot < keys.size()) text.append(keys.get(slot).left() > 0 ? "§8" : "§b").append(slot + 1).append(' ').append(keys.get(slot).name()).append(keys.get(slot).left() > 0 ? " " + (keys.get(slot).left() + 19) / 20 : "").append("  ");
            }
            entry(text, player, "F", selected[4], active == 5);
            if (own.getUltimateSkill() != null) entry(text, player, "⇧F", own.getUltimateSkill(), active == 6);
        }
        var racial = plugin.getRacialSkillManager();
        var skill = racial == null ? null : racial.getSkill(player);
        if (skill != null) {
            long wait = racial.remainingSeconds(player), lasts = racial.activeSeconds(player);
            text.append(lasts > 0 ? "§a" : wait > 0 ? "§8" : active == 4 ? "§e" : "§d").append("5 ").append(skill.name()).append(lasts > 0 ? " " + lasts : wait > 0 ? " " + wait : "");
        }
        if (plugin.getTalentRuntimes() != null) for (String gauge : plugin.getTalentRuntimes().gauges(player)) text.append("  ").append(gauge);
        return text.toString();
    }
    /** Ready skills are white, cooling ones grey with the seconds left. */
    private void entry(StringBuilder text, Player player, String key, String id, boolean active) {
        var talent = plugin.getTalentManager().findTalent(id);
        if (talent == null) return;
        long wait = plugin.getTalentSkillManager() == null ? 0 : (plugin.getTalentSkillManager().remaining(player, id) + 999) / 1000;
        // The first use still offers something: pressing the key again is free.
        if (plugin.getTalentRuntimes() != null && plugin.getTalentRuntimes().open(player, talent)) { text.append("§a").append(key).append(" ▶").append(talent.name()).append("  "); return; }
        text.append(wait > 0 ? "§8" : active ? "§e" : "§f").append(key).append(' ').append(talent.name()).append(wait > 0 ? " " + wait : "").append("  ");
    }
    private void stopHudTask(Player player) {
        BukkitTask task = hudTasks.remove(player.getUniqueId());
        if (task != null) task.cancel();
    }
    public void hideSkillBarHud(Player player) {
        stopHudTask(player);
        activeSlots.remove(player.getUniqueId());
        BossBar bar = hudBars.remove(player.getUniqueId());
        if (bar != null) bar.removeAll();
    }
    public void cleanup() {
        hudTasks.values().forEach(BukkitTask::cancel);
        hudTasks.clear();
        hudBars.values().forEach(BossBar::removeAll);
        hudBars.clear();
        activeSlots.clear();
    }
}
