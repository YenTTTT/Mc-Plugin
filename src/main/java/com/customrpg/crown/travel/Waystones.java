package com.customrpg.crown.travel;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownData.Waystone;
import com.customrpg.crown.CrownModule;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;

import java.util.*;

/** The fourteen stones along the road: who may use which, what it costs, and the list that opens on a click. */
final class Waystones implements Listener {
    /** @param step the main quest step after which it is open anyway; @param chapter counted from 0, the row of the list */
    record Stone(Waystone at, int step, int chapter, String icon) {
        String id() { return at.id(); }
    }
    private static final String FOUND = "stone.";
    private static final double FINDS = 6, REACH = 6;
    private static final TextColor GOLD = TextColor.color(0xFFD97A);
    private static final class Menu implements InventoryHolder {
        private final Stone from;
        private final Map<Integer, Stone> offers = new HashMap<>();
        private Inventory inventory;
        private Menu(Stone from) { this.from = from; }
        @Override public Inventory getInventory() { return inventory; }
    }
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Journey journey;
    private final Map<String, Stone> stones = new LinkedHashMap<>();
    private int near, far;

    Waystones(CustomRPG plugin, CrownModule crown, Journey journey) { this.plugin = plugin; this.crown = crown; this.journey = journey; }

    void read(YamlConfiguration story) {
        stones.clear();
        near = Math.max(0, story.getInt("fares.near", 1));
        far = Math.max(near, story.getInt("fares.far", 2));
        for (Waystone at : crown.data().waystones().values()) {
            int step = story.getInt("waystones." + at.id(), -1);
            if (step < 0 || step > crown.data().lastStep()) {
                plugin.getLogger().warning("[Crown] story.yml：waystones." + at.id() + " 要寫主線的步數；先當成只能自己走到才會開通");
                step = crown.data().lastStep();
            }
            int chapter = step == 0 ? 0 : crown.quests().chapter(crown.data().step(step));
            stones.put(at.id(), new Stone(at, step, chapter, story.getString("waystone-icons." + at.id(), "lodestone")));
        }
    }
    Collection<Stone> all() { return stones.values(); }
    Stone of(String id) { return stones.get(id); }
    Location place(Stone stone) { return stone.at.at().in(crown.world().world()); }
    boolean open(Player player, Stone stone) {
        var log = crown.progress().of(player);
        return stone.step == 0 || log.done(stone.step) || log.has(FOUND + stone.id());
    }
    /** Free within a chapter, a little to the next one, a little more across the world. */
    int fare(Stone from, Stone to) {
        int apart = Math.abs(from.chapter - to.chapter);
        return apart == 0 ? 0 : apart == 1 ? near : far;
    }
    /** The open stone nearest to a place. There always is one: the first. */
    Stone nearest(Player player, Location at) {
        return stones.values().stream().filter(stone -> open(player, stone)).min(Comparator.comparingDouble(stone -> stone.at.at().distance(at.getX(), at.getZ()))).orElseThrow();
    }

    /** Who walks past a stone is known to it from then on. */
    void second(Player player) {
        for (Stone stone : stones.values()) if (!open(player, stone) && player.getLocation().distance(place(stone)) <= FINDS) {
            crown.progress().of(player).mark(FOUND + stone.id());
            player.sendMessage(Component.text("傳送石記住你了：", NamedTextColor.GRAY).append(Component.text(stone.at.name(), GOLD)));
            player.playSound(place(stone), "block.amethyst_block.resonate", 1, .8f);
        }
    }

    // ---- the list

    @EventHandler public void onTouch(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || event.getClickedBlock().getType() != Material.LODESTONE) return;
        Location at = event.getClickedBlock().getLocation();
        if (!crown.world().is(at.getWorld())) return;
        for (Stone stone : stones.values()) if (place(stone).distance(at) < 4) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) open(event.getPlayer(), stone, true);
            return;
        }
    }
    private void open(Player player, Stone here, boolean touched) {
        if (touched && !open(player, here)) crown.progress().of(player).mark(FOUND + here.id());
        var menu = new Menu(here);
        int rows = stones.values().stream().mapToInt(Stone::chapter).max().orElse(0) + 1;
        menu.inventory = plugin.getServer().createInventory(menu, rows * 9, Component.text("傳送石・" + here.at.name()));
        int[] used = new int[rows];
        for (Stone stone : stones.values()) {
            int row = stone.chapter;
            if (used[row]++ == 0) menu.inventory.setItem(row * 9, icon("paper", Component.text(chapter(row), GOLD), List.of()));
            int slot = row * 9 + 1 + used[row];
            menu.inventory.setItem(slot, icon(player, here, stone));
            menu.offers.put(slot, stone);
        }
        player.openInventory(menu.inventory);
        player.playSound(player.getLocation(), "block.respawn_anchor.ambient", .5f, 1.6f);
    }
    private String chapter(int number) {
        return crown.data().steps().stream().filter(step -> crown.quests().chapter(step) == number).findFirst().orElseThrow().chapter();
    }
    private ItemStack icon(Player player, Stone here, Stone stone) {
        if (!open(player, stone)) return icon("gray_dye", Component.text(stone.at.name(), NamedTextColor.DARK_GRAY),
                List.of(Component.text("還沒走到。腿是用來走的。", NamedTextColor.GRAY)));
        if (stone == here) return icon(stone.icon, Component.text(stone.at.name(), GOLD), List.of(Component.text("你就在這裡。", NamedTextColor.GRAY)));
        int fare = fare(here, stone);
        return icon(stone.icon, Component.text(stone.at.name(), NamedTextColor.WHITE), List.of(
                Component.text(Math.round(place(stone).distance(place(here))) + " 格", NamedTextColor.GRAY),
                fare == 0 ? Component.text("同一章的路，不收錢", NamedTextColor.GREEN) : Component.text(fare + " 顆綠寶石", NamedTextColor.GREEN)));
    }
    private ItemStack icon(String type, Component name, List<Component> lore) {
        ItemStack item = plugin.getItemRefs().create("vanilla:" + type, 1);
        item.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.lore(lore.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
            meta.addItemFlags(ItemFlag.values());
        });
        return item;
    }
    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu) || !(event.getWhoClicked() instanceof Player player)) return;
        event.setCancelled(true);
        Stone to = menu.offers.get(event.getRawSlot());
        if (to == null || to == menu.from) return;
        if (!open(player, to)) { player.playSound(player.getLocation(), "block.chain.place", .6f, .7f); return; }
        player.closeInventory();
        if (!crown.world().is(player.getWorld()) || player.getLocation().distance(place(menu.from)) > REACH) { Journey.say(player, "要站在石頭旁邊。", NamedTextColor.RED); return; }
        journey.begin(player, place(to), fare(menu.from, to), Journey.Style.STAR, "");
    }
    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }
}
