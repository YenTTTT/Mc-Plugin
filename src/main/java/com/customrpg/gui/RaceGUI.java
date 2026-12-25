package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.players.SkillSheet;
import com.customrpg.races.*;
import com.customrpg.talents.Talent;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;

import java.util.*;
import java.util.stream.*;

/** The twelve peoples, one row for each alliance, and a page for every one of them. Choosing is final and takes two clicks. */
public class RaceGUI implements Listener {
    static final int TRAIT = 13, STATS = 19, SKILLS = 21, WEAPONS = 25, GROWTH = 28, PASSIVES = 34, BACK = 36, CHOOSE = 40;
    private static final int ROWS = 4, PER_ROW = 6;
    private static final Map<String, Material> BANNERS = Map.of("曙光同盟", Material.YELLOW_BANNER, "深岩同盟", Material.PURPLE_BANNER, "赤焰同盟", Material.RED_BANNER);
    private static final Map<String, String> WEAPON_NAMES = new LinkedHashMap<>();
    static {
        String[] names = {"SWORD", "劍", "TWO_HAND_SWORD", "雙手劍", "AXE", "斧", "TWO_HAND_AXE", "雙手斧", "SPEAR", "長槍", "SCYTHE", "鐮刀", "TWO_HAND_SCYTHE", "雙手鐮刀",
                "STAFF", "法杖", "TWO_HAND_STAFF", "雙手長棍", "BOW", "弓", "FIREARM", "火槍", "UNKNOWN", "其他"};
        for (int i = 0; i < names.length; i += 2) WEAPON_NAMES.put(names[i], names[i + 1]);
    }
    /** The race is null on the overview; armed means the next click on the button is meant seriously. */
    private record View(Inventory inventory, String race, Map<Integer, String> slots, boolean armed) {}
    private final CustomRPG plugin;
    private final RaceManager races;
    private final Map<UUID, View> views = new HashMap<>();

    public RaceGUI(CustomRPG plugin, RaceManager races) { this.plugin = plugin; this.races = races; }

    /** Which weapon a category of the balance means, in words. */
    public static String weaponName(String category) { return WEAPON_NAMES.getOrDefault(category, category); }

    // ---- pages

    public void open(Player player) {
        Inventory inventory = page(54, "§6§l你是哪一族？", Material.BLACK_STAINED_GLASS_PANE);
        Map<String, List<RaceData>> alliances = new LinkedHashMap<>();
        for (RaceData race : races.getAllRaces()) {
            int split = race.getHome().indexOf('・');
            alliances.computeIfAbsent(split < 0 ? "" : race.getHome().substring(split + 1), key -> new ArrayList<>()).add(race);
        }
        Map<Integer, String> slots = new HashMap<>();
        int row = 1;
        for (var alliance : alliances.entrySet()) for (int from = 0; from < alliance.getValue().size() && row <= ROWS; from += PER_ROW, row++) {
            if (from == 0 && !alliance.getKey().isEmpty()) inventory.setItem(row * 9 + 1, TalentTreeGUI.icon(BANNERS.getOrDefault(alliance.getKey(), Material.WHITE_BANNER), "§f" + alliance.getKey(), List.of()));
            for (int i = from; i < Math.min(alliance.getValue().size(), from + PER_ROW); i++) {
                RaceData race = alliance.getValue().get(i);
                inventory.setItem(row * 9 + 3 + i - from, overview(player, race));
                slots.put(row * 9 + 3 + i - from, race.getId());
            }
        }
        RaceData own = races.getPlayerRaceData(player);
        inventory.setItem(4, !races.isPlayerDataAvailable(player) ? TalentTreeGUI.icon(Material.BARRIER, "§c種族資料讀不出來", List.of("§7為了不弄丟你的選擇，這裡先鎖住。", "§7請找管理員。"))
                : own != null ? TalentTreeGUI.icon(TalentTreeGUI.material(own.getIcon()), "§6你是" + own.getDisplayName(), List.of("§7種族只能選一次。", "§7想換的話，去找管理員聊聊。"))
                : TalentTreeGUI.icon(Material.LANTERN, "§6燈伯沒有問過你是哪一族", List.of("§7他說早晚會自己想起來。", "", "§e點一個種族看看")));
        show(player, new View(inventory, null, slots, false));
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
    }
    /** What /race shows: his own people with the skills he can carry, or everybody as long as he has not chosen. */
    public void openOwn(Player player) {
        RaceData own = races.getPlayerRaceData(player);
        if (own == null) open(player); else openRace(player, own.getId());
    }
    /** The page of one race, also opened by its pedestal. Does nothing when there is no such race. */
    public void openRace(Player player, String id) {
        if (races.getRaceData(id) == null) return;
        race(player, id, false);
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
    }
    private void race(Player player, String id, boolean armed) {
        RaceData race = races.getRaceData(id);
        if (race == null) { open(player); return; }
        Inventory inventory = page(45, "§6§l" + ChatColor.stripColor(race.getDisplayName()), Material.GRAY_STAINED_GLASS_PANE);
        int level = level(player); boolean own = race.getId().equals(races.getPlayerRaceId(player));
        inventory.setItem(4, TalentTreeGUI.icon(TalentTreeGUI.material(race.getIcon()), race.getDisplayName(), List.of("§7" + race.getDescription(), "§8家鄉：" + race.getHome())));
        inventory.setItem(STATS, TalentTreeGUI.icon(Material.DIAMOND, "§e種族額外加成", attributeLore(race, level)));
        inventory.setItem(GROWTH, TalentTreeGUI.icon(Material.EXPERIENCE_BOTTLE, "§6成長預覽", growthLore(race)));
        inventory.setItem(TRAIT, trait(race.getTrait()));
        List<Talent> carried = own ? plugin.getRacialSkillManager().carried(player) : List.of(); Map<Integer, String> slots = new HashMap<>();
        for (RaceData.Skill skill : race.getSkills()) {
            int slot = SKILLS + slots.size(); slots.put(slot, skill.talent().id());
            inventory.setItem(slot, skill(skill, level, own, carried.indexOf(skill.talent()), SkillSheet.of(plugin, player)));
        }
        if (slots.isEmpty()) inventory.setItem(SKILLS + 1, TalentTreeGUI.icon(Material.BOOK, "§7沒有種族技能", List.of("§7至少很誠實。")));
        inventory.setItem(PASSIVES, TalentTreeGUI.icon(Material.BEACON, "§2被動", passiveLore(race)));
        inventory.setItem(WEAPONS, TalentTreeGUI.icon(Material.IRON_SWORD, "§3武器親和", weaponLore(race)));
        inventory.setItem(BACK, TalentTreeGUI.icon(Material.ARROW, "§e看看別的種族", List.of()));
        inventory.setItem(CHOOSE, own ? TalentTreeGUI.icon(Material.LIME_STAINED_GLASS_PANE, "§a這就是你", List.of())
                : races.hasRace(player) ? TalentTreeGUI.icon(Material.RED_STAINED_GLASS_PANE, "§c你已經有種族了", List.of("§7種族只能選一次，想換請找管理員。"))
                : armed ? TalentTreeGUI.icon(Material.LIME_CANDLE, "§a§l確定，我是" + ChatColor.stripColor(race.getDisplayName()), List.of("§c選了就不能改。", "§e再點一次"))
                : TalentTreeGUI.icon(Material.LIME_DYE, "§a我是" + ChatColor.stripColor(race.getDisplayName()), List.of("§7種族只能選一次。", "§e點擊選擇")));
        show(player, new View(inventory, race.getId(), slots, armed && !races.hasRace(player)));
    }
    private void show(Player player, View view) { views.put(player.getUniqueId(), view); player.openInventory(view.inventory); }
    private static Inventory page(int size, String title, Material background) {
        Inventory inventory = Bukkit.createInventory(null, size, title);
        ItemStack filler = TalentTreeGUI.icon(background, " ", List.of());
        for (int i = 0; i < size; i++) inventory.setItem(i, filler);
        return inventory;
    }
    private int level(Player player) { return Math.clamp(plugin.getPlayerStatsManager().getStats(player).getLevel(), 1, 60); }

    // ---- texts

    private ItemStack overview(Player player, RaceData race) {
        int[] bonus = race.effectiveStats(level(player));
        List<String> lore = new ArrayList<>(List.of("§7" + race.getDescription(), "§8家鄉：" + race.getHome(), ""));
        if (race.getTrait() != null) lore.add("§6天性：" + race.getTrait().name());
        if (!race.getSkills().isEmpty()) lore.add("§d技能：" + race.getSkills().stream().map(skill -> skill.talent().name()).collect(Collectors.joining("、")));
        lore.add("§c力量 +" + bonus[0] + "　§b魔法 +" + bonus[1] + "　§a敏捷 +" + bonus[2]);
        lore.add("§d體力 +" + bonus[3] + "　§9防禦 +" + bonus[4] + "　§5精神 +" + bonus[5]);
        lore.add(""); lore.add("§e點擊看詳情");
        boolean own = race.getId().equals(races.getPlayerRaceId(player));
        ItemStack item = TalentTreeGUI.icon(TalentTreeGUI.material(race.getIcon()), race.getDisplayName() + (own ? " §a這是你" : ""), lore);
        var meta = item.getItemMeta();
        if (own && meta != null) { meta.setEnchantmentGlintOverride(true); item.setItemMeta(meta); }
        return item;
    }
    private static ItemStack trait(Talent trait) {
        if (trait == null) return TalentTreeGUI.icon(Material.BOOK, "§7沒有天性", List.of("§7後天努力就好。"));
        List<String> lore = new ArrayList<>(List.of("§6天性§7，一直有效"));
        lore.addAll(TalentLore.text(trait));
        return TalentTreeGUI.icon(TalentTreeGUI.material(trait.icon()), "§6§l" + trait.name(), lore);
    }
    /** @param key where the player carries it, or -1 */
    private static ItemStack skill(RaceData.Skill skill, int level, boolean own, int key, SkillSheet reader) {
        Talent talent = skill.talent(); boolean locked = skill.level() > level;
        List<String> lore = new ArrayList<>(TalentLore.describe(talent, 1, !own ? "§8" + skill.level() + " 級學會。學會的技能裡挑兩招帶著" : locked ? "§c" + skill.level() + " 級學會"
                : key >= 0 ? "§a放在" + RacialSkillManager.KEY_NAMES.get(key) : "§8沒有帶著", reader));
        if (own && !locked) lore.add("§7左鍵放到 5，右鍵放到 Shift＋5");
        lore.add("§7按 Q 看動畫");
        ItemStack item = TalentTreeGUI.icon(own && locked ? Material.GRAY_DYE : TalentTreeGUI.material(talent.icon()), (own && locked ? "§7§l" : "§d§l") + talent.name(), lore);
        var meta = item.getItemMeta();
        if (key >= 0 && meta != null) { meta.setEnchantmentGlintOverride(true); item.setItemMeta(meta); }
        return item;
    }
    static List<String> attributeLore(RaceData race, int level) {
        level = Math.clamp(level, 1, 60);
        int[] bonus = race.effectiveStats(level);
        List<String> lore = new ArrayList<>(List.of("§7依你目前的等級 Lv." + level + " 計算", "§7以下是種族額外加成，會加到角色屬性", ""));
        String[] labels = {"§c力量", "§b魔法", "§a敏捷", "§d體力", "§9防禦", "§5精神"};
        for (int i = 0; i < bonus.length; i++) lore.add(labels[i] + ": §f+" + bonus[i]);
        if (race.calculateManaBonus(level) > 0) lore.add("§3最大魔力: §f+" + TalentLore.number(race.calculateManaBonus(level)));
        if (race.calculateManaRegenBonus(level) > 0) lore.add("§3每秒回魔: §f+" + TalentLore.number(race.calculateManaRegenBonus(level)));
        lore.add("§7六屬性合計: §f+" + IntStream.of(bonus).sum());
        return lore;
    }
    static List<String> growthLore(RaceData race) {
        List<String> lore = new ArrayList<>(List.of("§7升級時逐步增加，不會扣回"));
        for (int level : new int[]{1, 30, 60}) {
            int[] bonus = race.effectiveStats(level);
            lore.add("");
            lore.add("§eLv." + level + " §7種族額外加成（合計 +" + IntStream.of(bonus).sum() + "）");
            lore.add("§c力量 +" + bonus[0] + " §b魔法 +" + bonus[1] + " §a敏捷 +" + bonus[2]);
            lore.add("§d體力 +" + bonus[3] + " §9防禦 +" + bonus[4] + " §5精神 +" + bonus[5]);
        }
        return lore;
    }
    private static List<String> passiveLore(RaceData race) {
        List<String> lore = new ArrayList<>();
        if (race.getBonusCritChance() > 0) lore.add("§7暴擊率 §a+" + TalentLore.number(race.getBonusCritChance()) + "%");
        if (race.getBonusCritDamage() > 0) lore.add("§7暴擊傷害 §a+" + TalentLore.percent(race.getBonusCritDamage()));
        if (race.getBonusMoveSpeed() != 0) lore.add("§7移動速度 " + (race.getBonusMoveSpeed() > 0 ? "§a+" : "§c") + TalentLore.percent(race.getBonusMoveSpeed()));
        if (race.getBonusHealthRegen() != 0) lore.add(race.getBonusHealthRegen() > 0 ? "§7脫戰回血 §a比較快" : "§7脫戰回血 §c比較慢");
        if (lore.isEmpty()) lore.add("§7沒有特別的。普通也很好。");
        return lore;
    }
    private static List<String> weaponLore(RaceData race) {
        List<String> lore = new ArrayList<>(List.of("§7手感不同，差別很小。", "§7喜歡什麼就拿什麼。", ""));
        race.getWeaponBonuses().forEach((type, bonus) -> lore.add("§7" + weaponName(type) + " " + affinity(bonus)));
        lore.add("§7其他 " + affinity(race.getDefaultWeaponBonus()));
        return lore;
    }
    private static String affinity(double bonus) { return (bonus > 1 ? "§a" : bonus < 1 ? "§c" : "§f") + TalentLore.percent(bonus); }

    // ---- clicks

    @EventHandler public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        View view = views.get(player.getUniqueId());
        if (view == null || view.inventory != event.getView().getTopInventory()) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (view.race == null) { if (view.slots.containsKey(slot)) openRace(player, view.slots.get(slot)); return; }
        boolean watch = event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP;
        if (slot == BACK) open(player);
        else if (view.slots.containsKey(slot)) {
            if (watch) demonstrate(player, view.race, view.slots.get(slot));
            else if (event.isLeftClick() || event.isRightClick()) carry(player, view.race, view.slots.get(slot), event.isRightClick() ? 1 : 0);
        }
        else if (slot == CHOOSE && event.isLeftClick() && !races.hasRace(player)) { if (view.armed) choose(player, view.race); else race(player, view.race, true); }
    }
    private void carry(Player player, String id, String skill, int key) {
        if (!id.equals(races.getPlayerRaceId(player))) return;
        if (plugin.getRacialSkillManager().carry(player, skill, key)) { race(player, id, false); player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 1f, 1.2f); }
        else player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, .7f, 1f);
    }
    private void demonstrate(Player player, String id, String skill) {
        RaceData race = races.getRaceData(id);
        if (race == null) return;
        for (RaceData.Skill one : race.getSkills()) if (one.talent().id().equals(skill)) {
            int ticks = plugin.getVfxService().preview(player, skill, plugin.getRacialSkillManager().preview(one.talent()));
            if (ticks > 0) plugin.getTalentTreeGUI().demonstrate(player, one.talent().name(), ticks, () -> race(player, id, false));
        }
    }
    private void choose(Player player, String id) {
        RaceData race = races.getRaceData(id);
        player.closeInventory();
        if (race == null || !races.choosePlayerRace(player, id)) {
            player.sendMessage("§c沒有選成，你的資料沒有變。" + races.getLastError());
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        player.sendMessage("§a你是" + race.getDisplayName() + "§a了。§7燈伯說，他早就猜到了。");
        if (race.getTrait() != null) player.sendMessage("§7天性 §6" + race.getTrait().name() + "§7，一直有效。");
        if (!race.getSkills().isEmpty()) {
            Talent first = race.getSkills().getFirst().talent();
            player.sendMessage("§7種族技能 §d" + first.name() + "§7，按" + RacialSkillManager.KEY_NAMES.getFirst() + " 施放。");
            plugin.getVfxService().preview(player, first.id(), plugin.getRacialSkillManager().preview(first));
        }
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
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
