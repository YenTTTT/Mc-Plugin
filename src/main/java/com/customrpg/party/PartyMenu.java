package com.customrpg.party;

import com.customrpg.CustomRPG;
import com.customrpg.gui.Face;
import com.customrpg.party.PartyService.Party;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.function.Consumer;

/** The party as a small window: heads above, what one can do below. Alone, the heads are people one could ask. */
final class PartyMenu implements Listener {
    private static final int SIZE = 27, MOST = 18;
    private static final class Page implements InventoryHolder {
        private final Map<Integer, Consumer<ClickType>> buttons = new HashMap<>();
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
        private void put(int slot, ItemStack item, Consumer<ClickType> action) {
            inventory.setItem(slot, item);
            if (action != null) buttons.put(slot, action);
        }
    }
    private final CustomRPG plugin;
    private final PartyService parties;
    private final PartyDesk desk;

    PartyMenu(CustomRPG plugin, PartyService parties, PartyDesk desk) { this.plugin = plugin; this.parties = parties; this.desk = desk; }

    void open(Player player) {
        Party party = parties.of(player.getUniqueId());
        if (party == null) { strangers(player); return; }
        var page = page("隊伍　" + party.members().size() + "／" + PartyService.MAX_MEMBERS);
        members(player, party, page);
        if (party.leader().equals(player.getUniqueId()) && !party.full())
            page.put(18, icon("writable_book", "邀請", PartyDesk.GOLD, "看看還有誰在線上"), click -> strangers(player));
        page.put(20, icon("paper", desk.whispers(player) ? "隊伍頻道：開" : "隊伍頻道：關", PartyDesk.GROUP, "開著的時候，你說的話只有隊伍聽得到"),
                click -> { desk.toggleChat(player); open(player); });
        page.put(22, icon("glowstone_dust", desk.glowing(player) ? "隊友的光：開" : "隊友的光：關", PartyDesk.GROUP, "隔著牆也看得見隊友", "只有你看得到"),
                click -> { desk.glow(player); open(player); });
        page.put(24, icon("experience_bottle", "經驗平分", PartyDesk.GOLD, "離得近的隊友一起分，" + (int) PartyService.REACH + " 格內都算", "打怪時每多一個人，總共多四分之一", "只有任務的經驗各領各的"), null);
        page.put(26, icon("oak_door", "離開隊伍", NamedTextColor.RED, "門沒鎖"), click -> { player.closeInventory(); desk.leave(player); });
        player.openInventory(page.inventory);
    }
    private Page page(String title) {
        var page = new Page();
        page.inventory = plugin.getServer().createInventory(page, SIZE, Component.text(title));
        return page;
    }
    private void members(Player player, Party party, Page page) {
        boolean leader = party.leader().equals(player.getUniqueId());
        int slot = 1;
        for (UUID id : party.members()) {
            Player member = plugin.getServer().getPlayer(id);
            boolean other = leader && !id.equals(player.getUniqueId());
            List<String> lore = new ArrayList<>();
            if (id.equals(party.leader())) lore.add("隊長");
            lore.add(member == null ? "離線，位子還留著" : "等級 " + level(member));
            if (other && member != null) lore.add("左鍵：交出隊長");
            if (other) lore.add("Shift＋右鍵：請出隊伍");
            page.put(slot++, head(member, party.name(id), lore), !other ? null : click -> {
                if (click == ClickType.SHIFT_RIGHT) desk.kick(player, id);
                else if (click == ClickType.LEFT) desk.lead(player, id);
                else return;
                open(player);
            });
        }
    }
    /** Who waits for an answer, then everybody who has no party. */
    private void strangers(Player player) {
        var page = page("組隊・找個伴");
        var waiting = parties.inviters(player.getUniqueId());
        int slot = 0;
        for (UUID id : waiting) {
            Player from = plugin.getServer().getPlayer(id);
            if (from == null || slot >= MOST) continue;
            page.put(slot++, head(from, from.getName(), List.of("他在等你回答", "左鍵：加入", "右鍵：下次")), click -> {
                player.closeInventory();
                if (click.isRightClick()) desk.decline(player, from.getName()); else desk.accept(player, from.getName());
            });
        }
        for (Player other : plugin.getServer().getOnlinePlayers()) {
            UUID id = other.getUniqueId();
            if (slot >= MOST || other.equals(player) || !player.canSee(other) || parties.of(id) != null || waiting.contains(id)) continue;
            page.put(slot++, head(other, other.getName(), List.of("等級 " + level(other), "左鍵：邀請")), click -> { player.closeInventory(); desk.invite(player, plugin.getServer().getPlayer(id)); });
        }
        if (slot == 0) page.put(4, icon("dead_bush", "沒有人可以邀", NamedTextColor.GRAY, "不是在別的隊伍，就是在睡覺"), null);
        player.openInventory(page.inventory);
    }
    private int level(Player player) { return plugin.getPlayerStatsManager().getStats(player).getLevel(); }

    private ItemStack head(Player owner, String name, List<String> lore) {
        ItemStack item = icon("player_head", name, NamedTextColor.WHITE, lore.toArray(String[]::new));
        Face.paint(item, owner);
        return item;
    }
    private ItemStack icon(String type, String name, TextColor color, String... lore) {
        ItemStack item = plugin.getItemRefs().create("vanilla:" + type, 1);
        item.editMeta(meta -> {
            meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
            meta.lore(Arrays.stream(lore).map(line -> (Component) Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).toList());
        });
        return item;
    }

    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Page page)) return;
        event.setCancelled(true);
        var button = page.buttons.get(event.getRawSlot());
        if (button != null) button.accept(event.getClick());
    }
    @EventHandler public void onDrag(InventoryDragEvent event) { if (event.getView().getTopInventory().getHolder() instanceof Page) event.setCancelled(true); }
}
