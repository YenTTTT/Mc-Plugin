package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.managers.TalentManager;
import com.customrpg.players.PlayerTalents;
import com.customrpg.talents.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

import java.util.*;

/** All branches on one page, and the page that puts a learned skill into a slot. */
public class TalentMainMenuGUI implements Listener {
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 30, 31, 32};
    private static final int BACK = 45, FIRST_SLOT = 47, ULTIMATE = 52, RACIAL = 53, RESPEC = 53;
    /** @param binding the skill that is being put into a slot, or null on the overview
     *  @param sure the player has clicked the grindstone once */
    private record View(Inventory inventory, String binding, boolean sure) {}
    private final CustomRPG plugin;
    private final TalentManager talents;
    private final TalentTreeGUI trees;
    private final Map<UUID, View> views = new HashMap<>();

    public TalentMainMenuGUI(CustomRPG plugin, TalentManager talents, TalentTreeGUI trees) { this.plugin = plugin; this.talents = talents; this.trees = trees; }

    private static Inventory create(String title) {
        Inventory inventory = Bukkit.createInventory(null, 54, title);
        ItemStack filler = TalentTreeGUI.icon(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < 54; slot++) inventory.setItem(slot, filler);
        return inventory;
    }
    private void display(Player player, Inventory inventory, String binding) {
        views.put(player.getUniqueId(), new View(inventory, binding, false));
        player.openInventory(inventory);
    }
    public void open(Player player) {
        Inventory inventory = create("§6§l選擇天賦流派");
        PlayerTalents own = talents.getPlayerTalents(player);
        for (TalentBranch branch : TalentBranch.values()) {
            TalentTree tree = talents.getTalentTree(branch);
            List<String> lore = new ArrayList<>();
            lore.add("§6" + tree.signature().name());
            tree.signature().lines().forEach(line -> lore.add("§7" + line));
            lore.add("");
            if (own.points(tree) > 0) lore.add("§a已投入 " + own.points(tree) + " 點");
            lore.add("§8拿著這樣物品右鍵也能施放，蹲下右鍵換招");
            lore.add("§e點擊打開天賦樹");
            lore.add("§7按 Q 看這一系的大絕");
            inventory.setItem(SLOTS[branch.ordinal()], TalentTreeGUI.icon(TalentTreeGUI.material(tree.focus()), "§e§l" + branch.getDisplayName(), lore));
        }
        inventory.setItem(49, TalentTreeGUI.icon(Material.EXPERIENCE_BOTTLE, "§e可用點數 " + own.getAvailablePoints(),
                List.of("§7每升一級得到 1 點", "§7每一系都能混著學", "§7一般技能帶五招，大絕帶一招")));
        if (own.getTotalPointsSpent() > 0) inventory.setItem(RESPEC, respec(player, own, false));
        display(player, inventory, null);
    }
    private ItemStack respec(Player player, PlayerTalents own, boolean sure) {
        int price = talents.respecPrice(player);
        return TalentTreeGUI.icon(sure ? Material.TNT : Material.GRINDSTONE, sure ? "§c§l確定？再點一次就全部重來" : "§e重新分配天賦",
                List.of("§7忘掉所有天賦，退回 §f" + own.getTotalPointsSpent() + "§7 點", price == 0 ? "§a第一次免費" : "§7價錢：§a" + price + " 顆綠寶石", sure ? "§7離開選單就當沒這回事" : "§e點擊"));
    }
    public void openBindings(Player player, String id) {
        Talent talent = talents.findTalent(id);
        PlayerTalents own = talents.getPlayerTalents(player);
        if (talent == null) return;
        if (!talent.type().castable() || own.getTalentLevel(id) <= 0) { player.sendMessage("§c請選擇已學會的主動技能。"); return; }
        Inventory inventory = create("§6§l攜帶技能：" + talent.name());
        inventory.setItem(22, TalentTreeGUI.icon(TalentTreeGUI.material(talent.icon()), "§e" + talent.name(), TalentLore.describe(talent, talents.getTalentTree(talent.branch()), own, com.customrpg.players.SkillSheet.of(plugin, player))));
        inventory.setItem(BACK, TalentTreeGUI.icon(Material.ARROW, "§e返回天賦樹", List.of()));
        for (int slot = 0; slot < PlayerTalents.SLOTS; slot++)
            inventory.setItem(FIRST_SLOT + slot, slot(own.getSelectedSkills()[slot], "§a" + (slot == 4 ? "F" : String.valueOf(slot + 1)), talent.ultimate() ? "§8大絕不能放這裡" : "§7點擊放入"));
        inventory.setItem(ULTIMATE, slot(own.getUltimateSkill(), "§dShift＋F", talent.ultimate() ? "§7點擊放入" : "§8只能放大絕"));
        inventory.setItem(RACIAL, TalentTreeGUI.icon(Material.SHIELD, "§b5　種族技能", List.of("§7固定，不佔天賦槽")));
        display(player, inventory, id);
    }
    private ItemStack slot(String skill, String key, String hint) {
        Talent equipped = talents.findTalent(skill);
        return TalentTreeGUI.icon(equipped == null ? Material.LIGHT_GRAY_STAINED_GLASS_PANE : TalentTreeGUI.material(equipped.icon()),
                key + "　§f" + (equipped == null ? "空" : equipped.name()), List.of(hint));
    }
    @EventHandler public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        View view = views.get(player.getUniqueId());
        if (view == null || view.inventory != event.getView().getTopInventory()) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54) return;
        if (view.binding != null) {
            Talent talent = talents.findTalent(view.binding);
            if (slot == BACK && talent != null) trees.open(player, talent.branch());
            else if (slot >= FIRST_SLOT && slot <= ULTIMATE && talents.bindSkill(player, view.binding, slot - FIRST_SLOT, slot == ULTIMATE)) openBindings(player, view.binding);
            return;
        }
        PlayerTalents own = talents.getPlayerTalents(player);
        if (slot == RESPEC && own.getTotalPointsSpent() > 0) {
            if (view.sure) { talents.respec(player); open(player); return; }
            views.put(player.getUniqueId(), new View(view.inventory, null, true));
            view.inventory.setItem(RESPEC, respec(player, own, true));
            return;
        }
        for (TalentBranch branch : TalentBranch.values()) if (SLOTS[branch.ordinal()] == slot) {
            if (event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP)
                trees.demonstrate(player, talents.getTalentTree(branch).talents().values().stream().filter(Talent::ultimate).findFirst().orElse(null), () -> open(player));
            else trees.open(player, branch);
            return;
        }
    }
    @EventHandler public void onDrag(InventoryDragEvent event) {
        View view = views.get(event.getWhoClicked().getUniqueId());
        if (view != null && view.inventory == event.getView().getTopInventory()) event.setCancelled(true);
    }
    @EventHandler public void onClose(InventoryCloseEvent event) {
        View view = views.get(event.getPlayer().getUniqueId());
        if (view != null && view.inventory == event.getInventory()) views.remove(event.getPlayer().getUniqueId());
    }
    public void cleanup() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            View view = views.get(player.getUniqueId());
            if (view != null && view.inventory == player.getOpenInventory().getTopInventory()) player.closeInventory();
        }
        views.clear();
    }
}
