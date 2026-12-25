package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.equipment.*;
import com.customrpg.equipment.EquipmentSlot;
import com.customrpg.items.Purse;
import com.customrpg.items.weapon.WeaponText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

import java.util.*;

import static com.customrpg.equipment.EquipmentText.plain;

/**
 * Everything a player wears on one screen. What lies in the upper half are pictures: every click and every drag is
 * cancelled, whatever kind it is, and the wish behind it is carried out by {@link EquipmentManager}. So nothing can
 * be doubled, lost or put where it does not belong.
 */
public final class EquipmentGUI implements Listener {
    static final int SIZE = 54, HEAD = 4, EFFECTS = 34, ENHANCE = 43, HELP = 49;
    static final int[] SETS = {16, 25};
    static final Map<Integer, EquipmentSlot> PLACES = Map.ofEntries(
            Map.entry(10, EquipmentSlot.HELMET), Map.entry(19, EquipmentSlot.CHESTPLATE), Map.entry(28, EquipmentSlot.LEGGINGS), Map.entry(37, EquipmentSlot.BOOTS),
            Map.entry(20, EquipmentSlot.MAIN_HAND), Map.entry(29, EquipmentSlot.OFF_HAND), Map.entry(12, EquipmentSlot.NECKLACE), Map.entry(13, EquipmentSlot.SHOULDER),
            Map.entry(21, EquipmentSlot.RING_1), Map.entry(22, EquipmentSlot.RING_2), Map.entry(30, EquipmentSlot.BRACELET), Map.entry(31, EquipmentSlot.CLOAK),
            Map.entry(39, EquipmentSlot.BELT), Map.entry(40, EquipmentSlot.CHARM));
    /** Grey things that stand for what could be worn there. */
    private static final Map<EquipmentSlot, String> SHADOWS = Map.ofEntries(
            Map.entry(EquipmentSlot.HELMET, "chainmail_helmet"), Map.entry(EquipmentSlot.CHESTPLATE, "chainmail_chestplate"), Map.entry(EquipmentSlot.LEGGINGS, "chainmail_leggings"),
            Map.entry(EquipmentSlot.BOOTS, "chainmail_boots"), Map.entry(EquipmentSlot.MAIN_HAND, "stone_sword"), Map.entry(EquipmentSlot.OFF_HAND, "flint"),
            Map.entry(EquipmentSlot.NECKLACE, "string"), Map.entry(EquipmentSlot.SHOULDER, "light_gray_carpet"), Map.entry(EquipmentSlot.RING_1, "clay_ball"), Map.entry(EquipmentSlot.RING_2, "clay_ball"),
            Map.entry(EquipmentSlot.BRACELET, "iron_nugget"), Map.entry(EquipmentSlot.CLOAK, "phantom_membrane"), Map.entry(EquipmentSlot.BELT, "gray_bundle"), Map.entry(EquipmentSlot.CHARM, "gray_dye"));
    private static final TextColor GREY = NamedTextColor.GRAY, DIM = NamedTextColor.DARK_GRAY, WHITE = NamedTextColor.WHITE,
            GOLD = TextColor.color(0xE8B84B), GOOD = TextColor.color(0x7FD77F), BAD = TextColor.color(0xE07A6A);

    private static final class Screen implements InventoryHolder {
        private final UUID owner;
        private Inventory inventory;
        private EquipmentSlot chosen;
        Screen(Player owner) { this.owner = owner.getUniqueId(); }
        @Override public Inventory getInventory() { return inventory; }
    }
    private final CustomRPG plugin;
    private final EquipmentManager equipment;

    public EquipmentGUI(CustomRPG plugin, EquipmentManager equipment) { this.plugin = plugin; this.equipment = equipment; }

    public void openEquipmentGUI(Player player) {
        Screen screen = new Screen(player);
        screen.inventory = plugin.getServer().createInventory(screen, SIZE, Component.text("裝備"));
        draw(player, screen);
        player.openInventory(screen.inventory);
    }
    /** Draws it anew when the player is looking at it. */
    public void refresh(Player player) {
        Screen screen = screen(player.getOpenInventory());
        if (screen != null) draw(player, screen);
    }
    public void cleanup() { for (Player player : plugin.getServer().getOnlinePlayers()) if (screen(player.getOpenInventory()) != null) player.closeInventory(); }
    private static Screen screen(InventoryView view) {
        Inventory top = view == null ? null : view.getTopInventory();
        return top != null && top.getHolder() instanceof Screen screen ? screen : null;
    }

    // ---- what a click means

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        Screen screen = screen(event.getView());
        if (screen == null) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || player.isDead() || !player.getUniqueId().equals(screen.owner)) return;
        ClickType click = event.getClick();
        boolean left = click == ClickType.LEFT || click == ClickType.SHIFT_LEFT, right = click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT;
        int slot = event.getRawSlot();
        if (!left && !right || slot < 0) return;
        EquipmentManager.Result result;
        if (slot >= SIZE) {
            ItemStack item = player.getInventory().getItem(event.getSlot());
            if (item == null || item.getType() == Material.AIR) return;
            result = equipment.equip(player, event.getSlot());
        } else if (slot == ENHANCE) {
            if (screen.chosen == null) return;
            result = equipment.enhance(player, screen.chosen);
        } else {
            EquipmentSlot place = PLACES.get(slot);
            if (place == null || place.isWeapon() || equipment.worn(player, place) == null) return;
            if (right) {
                screen.chosen = place;
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, .4f, 1.4f);
                draw(player, screen);
                return;
            }
            result = equipment.unequip(player, place);
        }
        ActionBar.say(player, result.message());
        player.playSound(player.getLocation(), !result.done() ? Sound.BLOCK_NOTE_BLOCK_BASS : slot == ENHANCE ? Sound.BLOCK_ANVIL_USE : Sound.ITEM_ARMOR_EQUIP_GENERIC, .6f, 1.2f);
        draw(player, screen);
    }
    @EventHandler(priority = EventPriority.LOW)
    public void onDrag(InventoryDragEvent event) { if (screen(event.getView()) != null) event.setCancelled(true); }

    // ---- the picture

    private void draw(Player player, Screen screen) {
        Inventory view = screen.inventory;
        ItemStack empty = icon("gray_stained_glass_pane", Component.empty(), List.of());
        for (int i = 0; i < SIZE; i++) view.setItem(i, empty);
        int level = plugin.getPlayerStatsManager().getStats(player).getLevel();
        Map<String, Integer> counts = equipment.setCounts(player);
        view.setItem(HEAD, totals(player, level));
        PLACES.forEach((slot, place) -> {
            ItemStack worn = equipment.worn(player, place);
            view.setItem(slot, worn == null ? shadow(place, level, counts) : worn(worn, place));
        });
        sets(player, view, counts);
        view.setItem(EFFECTS, effects(player, level));
        if (screen.chosen != null && equipment.worn(player, screen.chosen) == null) screen.chosen = null;
        view.setItem(ENHANCE, enhancing(player, screen.chosen));
        view.setItem(HELP, icon("book", plain("怎麼用", WHITE), List.of(plain("點背包裡的裝備：穿上", GREY), plain("點上面的裝備：脫下", GREY), plain("右鍵點上面的裝備：選來強化", GREY),
                plain("第二枚戒指的屬性算一半，同一枚不能戴兩次", DIM), plain("飾品倒下了也不會掉", DIM))));
    }
    private static ItemStack icon(String model, Component name, List<Component> lore) {
        ItemStack item = EquipmentItems.trinket();
        var meta = item.getItemMeta();
        meta.setItemModel(NamespacedKey.minecraft(model));
        meta.displayName(name);
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }
    /** A picture of the thing with a hint below. */
    private static ItemStack worn(ItemStack worn, EquipmentSlot place) {
        ItemStack item = worn.clone();
        if (place.isWeapon()) return item;
        var meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
        lore.add(Component.empty());
        lore.add(plain("左鍵脫下・右鍵選來強化", DIM));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }
    private ItemStack totals(Player player, int level) {
        var totals = equipment.totals(player);
        var own = equipment.primary(player);
        List<Component> lore = new ArrayList<>();
        new TreeMap<>(totals.values()).forEach((attribute, value) -> lore.add(
                plain(attribute.getDisplayName() + (attribute == EquipmentAttribute.PRIMARY ? "（你的是" + own.getDisplayName() + "）" : "") + " ", GREY).append(plain("+" + EquipmentText.number(value), WHITE))));
        if (lore.isEmpty()) lore.add(plain("身上什麼都沒有。風很涼。", GREY));
        lore.add(plain("手上的武器　", GREY).append(totals.weapon().isEmpty() ? plain("沒有加屬性", DIM) : WeaponText.stats(totals.weapon())));
        lore.add(Component.empty());
        lore.add(plain("你這個等級，裝備加武器最多算 " + totals.cap() + " 點", DIM));
        if (totals.capped()) lore.add(plain("現在有 " + EquipmentText.number(totals.sum()) + " 點，多的沒有用", BAD));
        return icon("armor_stand", plain("身上的裝備　Lv." + level, GOLD), lore);
    }
    private ItemStack shadow(EquipmentSlot place, int level, Map<String, Integer> counts) {
        Component name = plain(place.getDisplayName() + "・空", GREY);
        if (place.isWeapon()) return icon(SHADOWS.get(place), name, List.of(plain("拿在手上就會出現在這裡", DIM)));
        List<Component> lore = new ArrayList<>();
        if (place == EquipmentSlot.RING_2) lore.add(plain("屬性只算一半，效果照樣", DIM));
        EquipmentData idea = suggestion(place, level, counts);
        if (idea != null) {
            lore.add(plain("可以去找：", GREY).append(EquipmentText.name(idea)).append(plain("　Lv." + idea.getRequiredLevel(), GREY)));
            lore.add(plain("來自：" + idea.getSource(), DIM));
        }
        return icon(SHADOWS.get(place), name, lore);
    }
    /** The missing piece of a set already begun, or else the best thing for this place the player could wear, or the next one to come. */
    private EquipmentData suggestion(EquipmentSlot place, int level, Map<String, Integer> counts) {
        EquipmentData best = null, next = null;
        int most = 0;
        for (EquipmentData data : equipment.getEquipmentTemplates().values()) {
            if (!place.accepts(data.getSlot()) || data.getSource().isEmpty()) continue;
            if (data.getRequiredLevel() > level) { if (next == null || data.getRequiredLevel() < next.getRequiredLevel()) next = data; continue; }
            int begun = counts.getOrDefault(data.getSetId(), 0);
            if (best == null || begun > most || begun == most && data.getRequiredLevel() > best.getRequiredLevel()) { best = data; most = begun; }
        }
        return best == null ? next : best;
    }
    private void sets(Player player, Inventory view, Map<String, Integer> counts) {
        List<String> order = counts.keySet().stream().sorted(Comparator.comparingInt(id -> -counts.get(id))).toList();
        if (order.isEmpty()) view.setItem(SETS[0], icon("gray_dye", plain("套裝・還沒有", GREY), List.of(plain("同一套穿兩件就有效果，四件再多一個", DIM))));
        for (int i = 0; i < Math.min(SETS.length, order.size()); i++) {
            GearSet set = equipment.sets().get(order.get(i));
            int worn = counts.get(set.id());
            List<Component> lore = new ArrayList<>(EquipmentText.bonuses(new EquipmentText.SetView(set, worn)));
            List<String> missing = missing(player, set);
            lore.add(Component.empty());
            lore.add(missing.isEmpty() ? plain("一件都沒少", GOOD) : plain("還缺：" + String.join("、", missing), GREY));
            if (!missing.isEmpty()) lore.add(plain("來自：" + set.source(), DIM));
            view.setItem(SETS[i], icon(worn >= 2 ? "lantern" : "gray_dye", plain("套裝", GOLD), lore));
        }
    }
    private List<String> missing(Player player, GearSet set) {
        Set<String> worn = new HashSet<>();
        equipment.getPlayerEquipment(player).values().forEach(data -> worn.add(data.getId()));
        return set.members().stream().filter(id -> !worn.contains(id)).map(id -> equipment.getEquipmentTemplates().get(id).getName()).toList();
    }
    private ItemStack effects(Player player, int level) {
        List<Component> lore = new ArrayList<>();
        for (EquipmentData data : equipment.getPlayerEquipment(player).values()) {
            if (data.getPassive() == null) continue;
            boolean works = data.getRequiredLevel() <= level;
            lore.add(EquipmentText.name(data).append(works ? Component.empty() : plain("　還沒有用，要 " + data.getRequiredLevel() + " 級", BAD)));
            if (works) lore.addAll(data.getPassive().lines(GREY, WHITE));
        }
        if (lore.isEmpty()) lore.add(plain("八個格子，八個小習慣。現在一個也沒有。", GREY));
        return icon("amethyst_shard", plain("飾品的效果", GOLD), lore);
    }

    // ---- enhancing

    private ItemStack enhancing(Player player, EquipmentSlot chosen) {
        EquipmentData data = chosen == null ? null : equipment.toEquipmentData(equipment.worn(player, chosen), chosen);
        if (data == null || data.getId().isEmpty()) return icon("anvil", plain("強化", GREY),
                List.of(plain(chosen == null ? "先用右鍵點一件身上的裝備" : "這件不能強化", GREY), plain("有名字的防具和飾品都能強化，原版盔甲不行", DIM)));
        List<Component> lore = new ArrayList<>();
        lore.add(EquipmentText.name(data));
        if (data.getBaseAttributes().isEmpty()) lore.add(plain("它不帶屬性，強化沒有東西可以加", GREY));
        else if (!data.enhanceable()) lore.add(plain("到頂了", GREY));
        else offer(player, chosen, data, lore);
        return icon("anvil", plain("強化", GOLD), lore);
    }
    private void offer(Player player, EquipmentSlot chosen, EquipmentData data, List<Component> lore) {
        var before = data.getAllAttributes();
        var price = equipment.price(data);
        data.enhance();
        data.getAllAttributes().forEach((attribute, value) -> lore.add(plain(attribute.getDisplayName() + " ", GREY)
                .append(plain(EquipmentText.number(before.getOrDefault(attribute, 0.0)) + " → " + EquipmentText.number(value), WHITE))));
        int gain = equipment.gain(player, chosen);
        lore.add(gain > 0 ? plain("你真的會多 " + gain + " 點", GOOD)
                : equipment.totals(player).capped() ? plain("你的裝備已經滿點，現在敲了也不會變強", BAD) : plain("這一下只湊到零頭，還不會變強", BAD));
        lore.add(Component.empty());
        lore.add(price("綠寶石", price.emeralds(), Purse.of(player)));
        if (price.material() != null) lore.add(price(plugin.getCraftingModule().catalog().materials().get(price.material()).name(), price.amount(), equipment.carries(player, price)));
        lore.add(plain("一定成功，不會壞", GREY));
        lore.add(plain("點一下就敲", GOLD));
    }
    private static Component price(String name, int needed, int has) { return plain(name + " ", GREY).append(plain(has + "/" + needed, has >= needed ? WHITE : BAD)); }
}
