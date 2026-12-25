package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.listeners.DamageNumbers;
import com.customrpg.managers.TalentManager;
import com.customrpg.players.*;
import com.customrpg.talents.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;

import java.util.*;

/** One branch: its signature rule on top, its talents where the file puts them. */
public class TalentTreeGUI implements Listener {
    private record View(Inventory inventory, TalentBranch branch) {}
    private final CustomRPG plugin;
    private final TalentManager talents;
    private final Map<UUID, View> views = new HashMap<>();

    public TalentTreeGUI(CustomRPG plugin, TalentManager talents) { this.plugin = plugin; this.talents = talents; }

    public void open(Player player, TalentBranch branch) {
        show(player, branch);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
    }
    private void show(Player player, TalentBranch branch) {
        Inventory inventory = Bukkit.createInventory(null, 54, "§6§l" + branch.getDisplayName());
        TalentTree tree = talents.getTalentTree(branch);
        PlayerTalents own = talents.getPlayerTalents(player);
        List<String> card = new ArrayList<>(List.of("§8這一系的戰鬥方式"));
        tree.signature().lines().forEach(line -> card.add("§7" + line));
        inventory.setItem(TalentCatalog.SIGNATURE_SLOT, icon(material(tree.signature().icon()), "§6§l" + tree.signature().name(), card));
        if (tree.talents().values().stream().anyMatch(Talent::variant)) inventory.setItem(TalentCatalog.VARIANT_SLOT, icon(Material.KNOWLEDGE_BOOK, "§d§l變招", List.of(
                "§7下面這一排不是新技能。", "§7把一招練滿，再花 1 點，", "§7那一招就多一種玩法。", "§7學會就有效，不佔技能槽。")));
        SkillSheet reader = SkillSheet.of(plugin, player);
        for (Talent talent : tree.talents().values()) inventory.setItem(talent.slot(), icon(talent, tree, own, reader));
        inventory.setItem(TalentCatalog.BACK_SLOT, icon(Material.ARROW, "§e返回流派選單", List.of()));
        inventory.setItem(TalentCatalog.PLAYER_SLOT, summary(player, tree, own, reader));
        views.put(player.getUniqueId(), new View(inventory, branch));
        player.openInventory(inventory);
    }
    /** Closes the menu, acts the skill out in front of the player and brings the menu back, unless the player has gone on with something else. */
    void demonstrate(Player player, Talent talent, Runnable back) {
        int ticks = talent == null || plugin.getVfxService() == null ? 0 : plugin.getVfxService().preview(player, talent.id());
        if (ticks <= 0) player.sendMessage("§7這個天賦沒有動畫可以示範。"); else demonstrate(player, talent.name(), ticks, back);
    }
    /** Closes the menu while a demonstration runs and opens it again when the player stayed to watch. */
    void demonstrate(Player player, String name, int ticks, Runnable back) {
        Location stand = player.getLocation();
        player.closeInventory();
        ActionBar.say(player, Component.text("示範：" + name + "　只有你看得到", NamedTextColor.GOLD));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !player.isDead() && player.getOpenInventory().getType() == InventoryType.CRAFTING
                    && player.getWorld().equals(stand.getWorld()) && player.getLocation().distanceSquared(stand) < 4) back.run();
        }, Math.min(ticks, 240) + 5L);
    }
    static Material material(String name) { Material found = Material.matchMaterial(name); return found == null ? Material.BOOK : found; }
    static ItemStack icon(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        var meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name); meta.setLore(lore); meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            item.setItemMeta(meta);
        }
        return item;
    }
    private ItemStack icon(Talent talent, TalentTree tree, PlayerTalents own, SkillSheet reader) {
        int rank = own.getTalentLevel(talent.id());
        String locked = talent.locked(own.getTalentLevels(), own.points(tree), tree.talents());
        boolean full = rank >= talent.maxRank(), open = rank > 0 || locked == null;
        List<String> lore = TalentLore.describe(talent, tree, own, reader);
        lore.add("");
        if (full) lore.add("§a已經練滿"); else if (locked != null) lore.add("§c" + locked); else lore.add("§e點擊花 1 點" + (rank == 0 ? "學習" : "升級"));
        if (talent.type().castable() || talent.variant()) lore.add("§7按 Q 看動畫");
        if (rank > 0 && talent.type().castable()) lore.add(talent.ultimate() ? "§7右鍵放入大絕槽" : "§7指著它按 1～4 放入技能槽，右鍵看全部槽位");
        ItemStack item = icon(open ? material(talent.icon()) : Material.GRAY_DYE,
                (rank > 0 ? "§a" : open ? "§e" : "§8") + talent.name() + " §7" + rank + "／" + talent.maxRank(), lore);
        if (rank > 1) item.setAmount(rank);
        if (own.carries(talent.id())) { var meta = item.getItemMeta(); if (meta != null) { meta.setEnchantmentGlintOverride(true); item.setItemMeta(meta); } }
        return item;
    }
    private ItemStack summary(Player player, TalentTree tree, PlayerTalents own, SkillSheet reader) {
        List<String> lore = new ArrayList<>(List.of("§7可用點數 §e" + own.getAvailablePoints(), "§7此系已投入 §e" + own.points(tree), ""));
        String[] selected = own.getSelectedSkills();
        for (int slot = 0; slot < selected.length; slot++) lore.add("§7" + (slot == 4 ? "F" : String.valueOf(slot + 1)) + "　" + name(selected[slot]));
        lore.add("§75　§f種族技能");
        lore.add("§7Shift＋F　" + name(own.getUltimateSkill()));
        lore.add("");
        lore.add("§7你的技能 100% 是 §c" + DamageNumbers.format(reader.damage(1, Scaling.BEST)) + "§7 傷害");
        lore.add("§8" + reader.feeds(Scaling.BEST));
        lore.add("§8有些技能把兩種屬性加起來算，寫在那一招上");
        ItemStack head = icon(Material.PLAYER_HEAD, "§b" + player.getName(), lore);
        Face.paint(head, player);
        return head;
    }
    private String name(String id) { Talent talent = talents.findTalent(id); return talent == null ? "§8空" : "§f" + talent.name(); }

    @EventHandler public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        View view = views.get(player.getUniqueId());
        if (view == null || view.inventory != event.getView().getTopInventory()) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54) return;
        if (slot == TalentCatalog.BACK_SLOT) { plugin.getTalentMainMenuGUI().open(player); return; }
        Talent talent = talents.getTalentTree(view.branch).talents().values().stream().filter(t -> t.slot() == slot).findFirst().orElse(null);
        if (talent == null) return;
        if (event.getClick() == ClickType.NUMBER_KEY) {
            if (event.getHotbarButton() >= 0 && event.getHotbarButton() < 4 && talents.bindSkill(player, talent.id(), event.getHotbarButton(), false)) show(player, view.branch);
        } else if (event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP) {
            demonstrate(player, talent, () -> show(player, view.branch));
        } else if (event.isRightClick()) {
            if (!talent.type().castable()) return;
            if (talent.ultimate()) { if (talents.bindSkill(player, talent.id(), -1, true)) show(player, view.branch); }
            else plugin.getTalentMainMenuGUI().openBindings(player, talent.id());
        } else if (event.isLeftClick() && talents.upgradeTalent(player, talent.id())) show(player, view.branch);
    }
    @EventHandler public void onDrag(InventoryDragEvent event) {
        View view = views.get(event.getWhoClicked().getUniqueId());
        if (view != null && view.inventory == event.getView().getTopInventory()) event.setCancelled(true);
    }
    @EventHandler public void onClose(InventoryCloseEvent event) {
        View view = views.get(event.getPlayer().getUniqueId());
        if (view != null && view.inventory == event.getInventory()) views.remove(event.getPlayer().getUniqueId());
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { views.remove(event.getPlayer().getUniqueId()); }
    public void cleanup() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            View view = views.get(player.getUniqueId());
            if (view != null && view.inventory == player.getOpenInventory().getTopInventory()) player.closeInventory();
        }
        views.clear();
    }
}
