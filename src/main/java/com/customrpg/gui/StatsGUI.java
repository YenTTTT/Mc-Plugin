package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceItemRules;
import com.customrpg.balance.BalancePlayerRules;
import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.items.Purse;
import com.customrpg.items.weapon.*;
import com.customrpg.listeners.DamageNumbers;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.players.*;
import com.customrpg.talents.Talent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.function.ToDoubleFunction;

/** The six attributes: what they are worth to this player now, and what one more point would change. */
public final class StatsGUI {
    static final int FACE = 4, WEAPON = 13, POINTS = 22, SUMMARY = 38, ADVICE = 40, RESET = 42, BACK = 36;
    static final Map<Stat, Integer> SLOTS = new EnumMap<>(Map.of(Stat.STRENGTH, 19, Stat.MAGIC, 20, Stat.AGILITY, 21, Stat.VITALITY, 23, Stat.DEFENSE, 24, Stat.SPIRIT, 25));
    private static final int NAMED = 3, BUNDLE = 5, FREE_BELOW = 10, DEAREST = 60, EACH = 2;
    private static final TextColor GOLD = TextColor.color(0xE8B84B);
    /** How often a player has started over. */
    private static final NamespacedKey RESETS = new NamespacedKey("customrpg", "stat_resets");
    private record Row(String label, ToDoubleFunction<CharacterSheet> value, double most, java.util.function.DoubleFunction<String> text) {}
    private static final List<Row> ROWS = List.of(
            new Row("武器一下", CharacterSheet::hit, 0, value -> round(value, 2)),
            new Row("技能 100%", CharacterSheet::skill, 0, value -> round(value, 2)),
            new Row("暴擊率", CharacterSheet::crit, .30, value -> round(value * 100, 1) + "%"),
            new Row("生命", CharacterSheet::health, 0, value -> round(value, 0)),
            new Row("減傷", CharacterSheet::reduction, .60, value -> round(value * 100, 1) + "%"),
            new Row("魔力", CharacterSheet::mana, 0, value -> round(value, 0)),
            new Row("每秒回魔", CharacterSheet::regen, 0, value -> round(value, 2)));

    private final CustomRPG plugin;
    public StatsGUI(CustomRPG plugin) { this.plugin = plugin; }

    public void open(Player player) {
        if (!plugin.getPlayerStatsManager().isDataAvailable(player)) return;
        var window = new Window(plugin, 45, "角色屬性");
        fill(window, player, false);
        window.open(player);
    }
    private PlayerStats stats(Player player) { return plugin.getPlayerStatsManager().getStats(player); }

    /** @param sure the next click on the grindstone is meant seriously */
    private void fill(Window window, Player player, boolean sure) {
        PlayerStats stats = stats(player);
        var now = CharacterSheet.of(plugin, player);
        Stat main = weaponStat(player), next = stats.getStatPoints() > 0 ? PointAdvice.next(stats, main) : null;
        window.put(FACE, face(window, player, stats), null);
        window.put(WEAPON, hand(window, player, now), null);
        SLOTS.forEach((stat, slot) -> {
            ItemStack item = attribute(window, player, stats, stat, now);
            if (stat == next) Window.shine(item);
            window.put(slot, item, click -> { if (click == ClickType.LEFT || click == ClickType.SHIFT_LEFT) raise(window, player, stat, click == ClickType.LEFT ? 1 : BUNDLE); });
        });
        int free = stats.getStatPoints();
        ItemStack points = window.icon(free > 0 ? "nether_star" : "gray_dye", free > 0 ? "還有 " + free + " 點" : "點數用完了", free > 0 ? GOLD : NamedTextColor.GRAY,
                List.of(Window.grey(free > 0 ? "點左右兩邊的屬性" : stats.getLevel() >= InitialBalanceModel.MAX_LEVEL ? "也不會再有了。這樣剛好。" : "升一級給 " + InitialBalanceModel.POINTS_PER_LEVEL + " 點")));
        points.setAmount(Math.clamp(free, 1, 64));
        window.put(POINTS, points, null);
        window.put(SUMMARY, summary(window, player, now), null);
        window.put(ADVICE, advice(window, stats, main, next, player), null);
        window.put(RESET, reset(window, player, stats, sure), click -> { if (click == ClickType.LEFT) askReset(window, player, sure); });
        window.put(BACK, window.icon("arrow", "回到選單", NamedTextColor.YELLOW, List.of()), click -> plugin.getMenuGUI().open(player));
    }

    // ---- items

    private ItemStack face(Window window, Player player, PlayerStats stats) {
        int level = stats.getLevel();
        long need = plugin.getPlayerStatsManager().getRequiredExp(level);
        var race = plugin.getRaceManager() == null ? null : plugin.getRaceManager().getPlayerRaceData(player);
        ItemStack item = window.icon("player_head", player.getName(), NamedTextColor.WHITE, List.of(
                Component.text(level + " 級", GOLD).append(Window.grey(race == null ? "　還沒想起自己是哪一族" : "　" + ChatColor.stripColor(race.getDisplayName()))),
                Window.grey(level >= InitialBalanceModel.MAX_LEVEL ? "再上去沒有了" : "經驗 " + stats.getExp() + "／" + need)));
        Face.paint(item, player);
        return item;
    }
    private ItemStack attribute(Window window, Player player, PlayerStats stats, Stat stat, CharacterSheet now) {
        List<Component> lore = new ArrayList<>(List.of(Component.text(stat.about, NamedTextColor.DARK_GRAY),
                Window.grey("自己 " + stat.own(stats) + "　種族 +" + stat.race(stats) + "　裝備 +" + stat.gear(stats))));
        WeaponData held = plugin.getWeaponManager().held(player);
        if (held != null && held.stats().containsKey(stat)) lore.add(Window.grey("裝備裡的 " + held.stats().get(stat) + " 點來自手上的武器"));
        lore.add(Component.empty());
        var changes = changes(now, CharacterSheet.with(plugin, player, stat, 1));
        if (changes.isEmpty()) lore.add(Window.grey(nothing(stat)));
        else { lore.add(Window.grey("再加 1 點")); lore.addAll(changes); }
        List<String> mixing = mixing(player, stats, held, stat);
        if (!mixing.isEmpty()) lore.add(Window.grey("這些招式會把它算進去：").append(Window.white(String.join("、", mixing.subList(0, Math.min(NAMED, mixing.size()))) + (mixing.size() > NAMED ? " 等 " + mixing.size() + " 招" : ""))));
        lore.add(Component.empty());
        lore.add(stats.getStatPoints() > 0 ? Window.hint("左鍵 +1　Shift＋左鍵 +" + BUNDLE) : Window.grey("沒有點數可以加"));
        ItemStack item = window.icon(stat.icon, stat.label + "　" + stat.total(stats), stat.color, lore);
        return item;
    }
    /** What the player can use that adds this attribute to another one: talents, skills of the race and that of the weapon in hand. */
    private List<String> mixing(Player player, PlayerStats stats, WeaponData held, Stat stat) {
        List<Talent> known = new ArrayList<>();
        var talents = plugin.getTalentManager();
        if (talents != null) for (var one : talents.getPlayerTalents(player).getTalentLevels().entrySet()) if (one.getValue() > 0) known.add(talents.findTalent(one.getKey()));
        var race = plugin.getRaceManager() == null ? null : plugin.getRaceManager().getPlayerRaceData(player);
        if (race != null) for (var skill : race.getSkills()) if (skill.level() <= stats.getLevel()) known.add(skill.talent());
        if (held != null && held.art() != null) known.add(held.art().skill());
        return known.stream().filter(skill -> skill != null && skill.power(1) > 0 && skill.scaling().uses(stat)).map(Talent::name).toList();
    }
    /** What the weapon in hand gives, and what its art really deals. */
    private ItemStack hand(Window window, Player player, CharacterSheet now) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        WeaponData known = plugin.getWeaponManager().weapon(hand), held = plugin.getWeaponManager().held(player);
        if (known == null) return window.icon("stick", "手上的武器", NamedTextColor.GRAY, List.of(Window.grey("空手，或是一把沒有名字的武器。"), Window.grey("有名字的武器拿在手上會加屬性，還有絕招。")));
        List<Component> lore = new ArrayList<>();
        if (held == null) lore.add(Component.text("要到 " + known.getMinLevel() + " 級才揮得動。現在沒有屬性，也沒有絕招。", NamedTextColor.RED));
        else {
            lore.add(Window.grey("拿著的時候　").append(WeaponText.stats(held.stats())));
            lore.add(Window.grey("普攻一下　").append(Window.white(round(now.hit(), 1))).append(Window.grey("　每秒　")).append(Window.white(round(now.perSecond(), 1))));
            if (held.art() != null) {
                SkillSheet sheet = SkillSheet.of(plugin, player);
                Talent art = held.art().skill(), again = held.art().again();
                lore.add(Component.empty());
                lore.add(Component.text("絕招・" + art.name(), GOLD).append(Window.grey("　［" + ArtKey.of(held).text + "］")));
                if (art.power(1) > 0) lore.add(strength(sheet, art));
                if (again != null && again.power(1) > 0) lore.add(Window.grey("接招・" + again.name() + "　").append(strength(sheet, again)));
                if (art.power(1) > 0 || again != null && again.power(1) > 0) lore.add(Window.grey(sheet.feeds(art.scaling())));
            }
        }
        return window.icon(known.getMaterial().getKey().getKey(), known.getDisplayName(), known.getRarity().color, lore);
    }
    private static Component strength(SkillSheet sheet, Talent skill) {
        return Window.grey("全部打中 ").append(Window.white(DamageNumbers.format(sheet.damage(skill.power(1), skill.scaling())))).append(Window.grey(" 傷害"));
    }
    private static String nothing(Stat stat) {
        return switch (stat) {
            case STRENGTH, MAGIC, AGILITY, SPIRIT -> "再加 1 點，現在什麼都不會變。";
            case VITALITY, DEFENSE -> "已經到頂了，再加也沒有用。";
        };
    }
    private static List<Component> changes(CharacterSheet now, CharacterSheet then) {
        List<Component> lines = new ArrayList<>();
        for (Row row : ROWS) {
            double before = row.value.applyAsDouble(now), after = row.value.applyAsDouble(then);
            if (after - before < 1e-6) continue;
            lines.add(Window.grey(row.label + "　").append(Window.white(row.text.apply(before))).append(Window.grey(" → ")).append(Component.text(row.text.apply(after), NamedTextColor.GREEN)));
        }
        return lines;
    }
    private ItemStack summary(Window window, Player player, CharacterSheet now) {
        List<Component> lore = new ArrayList<>();
        for (Row row : ROWS) {
            double value = row.value.applyAsDouble(now);
            lore.add(Window.grey(row.label + "　").append(Window.white(row.text.apply(value))).append(Window.grey(row.most > 0 && value >= row.most - 1e-9 ? "　到頂了" : "")));
        }
        lore.add(1, Window.grey("每秒普攻　").append(Window.white(round(now.perSecond(), 1))).append(Window.grey("　每下都打中的話")));
        lore.add(Component.empty());
        if (BalancePlayerRules.beyondLimit(stats(player)) > 1) lore.add(Component.text("血條只畫得到 " + round(BalancePlayerRules.maxHealth(stats(player)), 0) + "，多的算在少挨打裡", NamedTextColor.DARK_GRAY));
        lore.add(Component.text(weapon(player) == WeaponCategory.UNKNOWN ? "手上沒有武器，照空手算" : "武器是手上這把：" + weapon(player).displayName, NamedTextColor.DARK_GRAY));
        lore.add(Component.text("技能說明會直接寫打多少，技能 100% 是換算用的", NamedTextColor.DARK_GRAY));
        return window.icon("book", "現在的你", NamedTextColor.WHITE, lore);
    }
    private ItemStack advice(Window window, PlayerStats stats, Stat main, Stat next, Player player) {
        List<Component> lore = new ArrayList<>();
        WeaponCategory weapon = weapon(player);
        lore.add(Window.grey(weapon == WeaponCategory.UNKNOWN ? "手上沒有武器，先照" + main.label + "算。" : weapon.displayName + "吃" + main.label + "。"));
        lore.add(Window.grey("點數六成給" + main.label + "，兩成半給體力，剩下給防禦。"));
        Stat gift = PointAdvice.gift(stats);
        if (gift != null && gift != main) lore.add(Window.grey("你的族人比較會用" + gift.label + "。想換武器的話可以想想。"));
        if (next != null) { lore.add(Component.empty()); lore.add(Window.white("下一點：" + next.label)); }
        lore.add(Component.empty());
        lore.add(Component.text("燈伯說的，聽不聽隨你。", NamedTextColor.DARK_GRAY));
        return window.icon("lantern", "不知道怎麼點？", GOLD, lore);
    }
    private WeaponCategory weapon(Player player) { return plugin.getWeaponManager().category(player.getInventory().getItemInMainHand()); }
    /** What the weapon in hand feeds on, or with empty hands the best of what the player has. */
    private Stat weaponStat(Player player) {
        var category = weapon(player);
        if (category != WeaponCategory.UNKNOWN) return BalanceItemRules.main(category);
        PlayerStats stats = stats(player);
        Stat best = Stat.STRENGTH;
        for (Stat stat : List.of(Stat.MAGIC, Stat.AGILITY)) if (stat.total(stats) > best.total(stats)) best = stat;
        return best;
    }

    // ---- clicks

    private void raise(Window window, Player player, Stat stat, int wanted) {
        PlayerStats stats = stats(player);
        int points = Math.min(wanted, stats.getStatPoints());
        if (points <= 0) { refuse(player, "沒有點數了。升級會給。"); return; }
        stats.setStatPoints(stats.getStatPoints() - points);
        stat.set(stats, stat.own(stats) + points);
        settle(player);
        player.playSound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, .7f, 1 + .03f * Math.min(20, stat.own(stats)));
        fill(window, player, false);
    }
    /** The points of the equipment go along with the highest attribute, so they may move as well. */
    private void settle(Player player) {
        plugin.getPlayerStatsManager().refresh(player, false);
        plugin.getPlayerStatsManager().saveStats(player);
    }
    private static void refuse(Player player, String why) {
        player.sendMessage(Component.text(why, NamedTextColor.RED));
        player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, .5f, .7f);
    }
    /** Nothing the first time below level 10, later two emeralds for every point, and never more than sixty. */
    static int price(Player player, PlayerStats stats) {
        boolean first = !player.getPersistentDataContainer().has(RESETS, PersistentDataType.INTEGER);
        return first && stats.getLevel() < FREE_BELOW ? 0 : Math.min(DEAREST, EACH * Stat.spent(stats));
    }
    private ItemStack reset(Window window, Player player, PlayerStats stats, boolean sure) {
        int spent = Stat.spent(stats), price = price(player, stats);
        if (spent == 0) return window.icon("grindstone", "重新分配", NamedTextColor.GRAY, List.of(Window.grey("還沒點過，沒有東西可以退。")));
        List<Component> lore = new ArrayList<>(List.of(Window.grey("退回 " + spent + " 點"),
                price > 0 ? Window.grey("要 " + price + " 顆綠寶石，你有 " + Purse.of(player) + " 顆") : Component.text("這次不用錢", NamedTextColor.GREEN)));
        if (price == 0) lore.add(Window.grey("只有一次，而且要在 " + FREE_BELOW + " 級以前。"));
        lore.add(Component.empty());
        lore.add(sure ? Component.text("再點一次就全部退回來", NamedTextColor.RED) : Window.hint("左鍵"));
        return window.icon(sure ? "lime_candle" : "grindstone", sure ? "確定要重來？" : "重新分配", sure ? NamedTextColor.RED : NamedTextColor.WHITE, lore);
    }
    private void askReset(Window window, Player player, boolean sure) {
        PlayerStats stats = stats(player);
        int spent = Stat.spent(stats), price = price(player, stats);
        if (spent == 0) return;
        if (!sure) { fill(window, player, true); player.playSound(player, Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, .5f, 1); return; }
        if (plugin.getCombatBalance().inCombat(player)) { refuse(player, "打架的時候不要想這個。先脫戰八秒。"); fill(window, player, false); return; }
        if (!Purse.pay(player, price)) { refuse(player, "要 " + price + " 顆綠寶石，你身上只有 " + Purse.of(player) + " 顆。"); fill(window, player, false); return; }
        for (Stat stat : Stat.values()) stat.set(stats, 0);
        stats.setStatPoints(stats.getStatPoints() + spent);
        var data = player.getPersistentDataContainer();
        data.set(RESETS, PersistentDataType.INTEGER, data.getOrDefault(RESETS, PersistentDataType.INTEGER, 0) + 1);
        settle(player);
        player.sendMessage(Component.text(spent + " 點退回來了。這次想清楚。", NamedTextColor.GREEN));
        player.playSound(player, Sound.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, .8f, .9f);
        fill(window, player, false);
    }
    static String round(double value, int digits) {
        return java.math.BigDecimal.valueOf(value).setScale(digits, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
