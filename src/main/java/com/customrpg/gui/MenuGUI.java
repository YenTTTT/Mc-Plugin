package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.items.Purse;
import com.customrpg.listeners.DamageNumbers;
import com.customrpg.party.PartyService;
import com.customrpg.players.LevelUp;
import com.customrpg.players.PlayerStats;
import com.customrpg.vfx.VfxRuntime.Quality;
import com.customrpg.worldevent.Wallets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** The one door to everything. Every entry says how things stand with it, and entries without a command behind them stay away. */
public final class MenuGUI {
    static final int FACE = 4, STATS = 19, TALENT = 20, RACE = 21, EQUIPMENT = 22, QUEST = 23, PARTY = 24, CRAFTING = 25, EVENTS = 31, HELP = 36, SETTINGS = 40, ADMIN = 44;
    static final int QUALITY = 10, NUMBERS = 11, SKILLBAR = 12, PANEL = 13, TRACK = 14, MUSIC = 15, COMPASS = 16, BACK = 18;
    private static final TextColor GOLD = TextColor.color(0xE8B84B), SOUL = TextColor.color(0x5FD3D3);
    private static final String ADMINISTRATOR = "customrpg.admin";
    private static final Map<Quality, String> QUALITIES = Map.of(Quality.LOW, "低", Quality.MEDIUM, "中", Quality.HIGH, "高");
    /** @param run what a click does; it answers in the chat and tells how to go on */
    private record Tool(String icon, String name, String command, String run, String about) {}
    private static final List<Tool> TOOLS = List.of(
            new Tool("golden_pickaxe", "角色", "rpg", "rpg help", "經驗、等級、點數、存檔"),
            new Tool("bell", "世界事件", "mmorpg", "mmorpg event list", "開始、停止、看有哪些"),
            new Tool("gold_ingot", "碎冠紀元", "crown", "crown status", "進度、首領、傳送"),
            new Tool("zombie_head", "怪物", "custommob", "custommob list", "放置、清除、重讀"),
            new Tool("diamond_sword", "武器", "weapon", "weapon list", "找武器、拿武器"),
            new Tool("wooden_hoe", "保護區域", "protectarea", "protectarea tool", "拿選取工具，圈起來就不生怪"),
            new Tool("lapis_lazuli", "無限魔力", "mana", "mana", "開或關，只對自己"),
            new Tool("firework_star", "特效負擔", "rpgvfx", "rpgvfx stats", "現在有多少特效在跑"));

    private final CustomRPG plugin;
    public MenuGUI(CustomRPG plugin) { this.plugin = plugin; }

    /** Whether somebody answers this command and the player may use it. */
    private boolean ready(Player player, String name) {
        var command = plugin.getCommand(name);
        return command != null && command.getExecutor() != null && command.getExecutor() != plugin && command.testPermissionSilent(player);
    }
    private static void sound(Player player) { player.playSound(player, Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, .5f, 1.1f); }

    // ---- the first page

    public void open(Player player) {
        var window = new Window(plugin, 45, "選單");
        PlayerStats stats = plugin.getPlayerStatsManager().getStats(player);
        window.put(FACE, face(window, player, stats), null);
        entry(window, player, STATS, "stats", "iron_sword", "角色屬性", stats(stats));
        entry(window, player, TALENT, "talent", "nether_star", "天賦", talents(player, stats));
        entry(window, player, RACE, "race", "white_banner", "種族", race(player));
        entry(window, player, EQUIPMENT, "equipment", "iron_chestplate", "裝備", equipment(player, stats));
        entry(window, player, QUEST, "quest", "writable_book", "任務日誌", quest(player));
        entry(window, player, PARTY, "party", "campfire", "隊伍", party(player));
        entry(window, player, CRAFTING, "rpgcraft", "crafting_table", "製作與配方", crafting(player, stats));
        entry(window, player, EVENTS, "events", "clock", "世界事件", events(player));
        window.put(SETTINGS, window.icon("comparator", "設定", NamedTextColor.WHITE, List.of(Window.grey("特效" + QUALITIES.get(plugin.getVfxService().quality(player))
                + "　傷害數字" + on(!DamageNumbers.hidden(player)) + "　快捷技能" + on(plugin.getSkillBarManager().isEnabled(player))))), click -> { sound(player); settings(player); });
        var crown = plugin.getCrownModule();
        if (crown != null && crown.running() && crown.world().is(player.getWorld()) && ready(player, "quest"))
            window.put(HELP, window.icon("book", "操作說明", NamedTextColor.WHITE, List.of(Window.grey("按鍵，和路上學到的事"))), click -> { sound(player); player.closeInventory(); player.performCommand("quest help"); });
        if (player.hasPermission(ADMINISTRATOR))
            window.put(ADMIN, window.icon("command_block", "管理員", NamedTextColor.RED, List.of(Window.grey("玩家看不到這一格"))), click -> { sound(player); tools(player); });
        window.open(player);
    }
    private void entry(Window window, Player player, int slot, String command, String icon, String name, List<Component> now) {
        if (!ready(player, command)) return;
        window.put(slot, window.icon(icon, name, GOLD, now), click -> {
            sound(player);
            // Attributes, talents and races open over this window. The others may answer in the chat or with a book.
            if (slot > RACE) player.closeInventory();
            player.performCommand(slot == EVENTS && click.isRightClick() ? "events shop" : command);
        });
    }
    private static String on(boolean value) { return value ? "開" : "關"; }

    // ---- how things stand

    private ItemStack face(Window window, Player player, PlayerStats stats) {
        int level = stats.getLevel();
        long need = plugin.getPlayerStatsManager().getRequiredExp(level);
        boolean top = level >= InitialBalanceModel.MAX_LEVEL;
        int filled = top ? 20 : (int) Math.clamp(stats.getExp() * 20 / Math.max(1, need), 0, 20);
        ItemStack item = window.icon("player_head", player.getName(), NamedTextColor.WHITE, List.of(Component.text(level + " 級", GOLD),
                Component.text("|".repeat(filled), NamedTextColor.GREEN).append(Component.text("|".repeat(20 - filled), NamedTextColor.DARK_GRAY)),
                Window.grey(top ? "到頂了" : "還差 " + (need - stats.getExp()) + " 經驗")));
        Face.paint(item, player);
        return item;
    }
    private static List<Component> stats(PlayerStats stats) {
        int free = stats.getStatPoints();
        return List.of(free > 0 ? Component.text(free + " 點沒分配", NamedTextColor.GREEN) : Window.grey("點數都用了"));
    }
    private List<Component> talents(Player player, PlayerStats stats) {
        var own = plugin.getTalentManager().getPlayerTalents(player);
        var ultimate = plugin.getTalentManager().findTalent(own.getUltimateSkill());
        long carried = Arrays.stream(own.getSelectedSkills()).filter(Objects::nonNull).count();
        return List.of(stats.getTalentPoints() > 0 ? Component.text(stats.getTalentPoints() + " 點沒用", NamedTextColor.GREEN) : Window.grey("已經用了 " + own.getTotalPointsSpent() + " 點"),
                Window.grey("帶著 " + carried + "／5 招，大絕：" + (ultimate == null ? "還沒有" : ultimate.name())));
    }
    private List<Component> race(Player player) {
        var race = plugin.getRaceManager().getPlayerRaceData(player);
        if (race == null) return List.of(Component.text("還沒選", NamedTextColor.GREEN), Window.grey("燈伯沒有催你。"));
        return List.of(Window.white(ChatColor.stripColor(race.getDisplayName())), Window.grey(race.getHome()));
    }
    private static List<Component> equipment(Player player, PlayerStats stats) {
        long worn = Arrays.stream(player.getInventory().getArmorContents()).filter(item -> item != null && !item.getType().isAir()).count();
        return List.of(Window.grey("身上 " + worn + "／4 件護甲"), Window.grey("穿得動第 " + LevelUp.tier(stats.getLevel()) + " 階" + next(stats.getLevel())));
    }
    private static String next(int level) {
        for (int later = level + 1; later <= InitialBalanceModel.MAX_LEVEL; later++) if (InitialBalanceModel.availableCraftingLevel(later) == later) return "，下一階要 " + later + " 級";
        return "";
    }
    private List<Component> quest(Player player) {
        var crown = plugin.getCrownModule();
        if (crown == null || !crown.running() || !crown.world().is(player.getWorld())) return List.of(Window.grey("這個世界沒有故事"));
        var step = crown.quests().step(player);
        if (step == null) return List.of(Window.white("主線走完了"), Window.grey("路上還有人需要幫忙"));
        List<Component> lore = new ArrayList<>(List.of(Window.white(step.title()), Window.grey(crown.quests().objective(player)), Window.grey("主線 " + step.number() + "／" + crown.data().lastStep())));
        if (crown.quests().owing(player) > 0) lore.add(Component.text("有一件禮物還沒挑", NamedTextColor.GREEN));
        return lore;
    }
    private List<Component> party(Player player) {
        var party = plugin.getParties().of(player.getUniqueId());
        if (party != null) return List.of(Window.white(party.members().size() + "／" + PartyService.MAX_MEMBERS + " 人"), Window.grey("隊長 " + party.name(party.leader())));
        int asked = plugin.getParties().inviters(player.getUniqueId()).size();
        return List.of(asked > 0 ? Component.text(asked + " 個人在等你回答", NamedTextColor.GREEN) : Window.grey("自己一個人"));
    }
    private static List<Component> crafting(Player player, PlayerStats stats) {
        return List.of(Window.grey("你現在用得上到第 " + LevelUp.tier(stats.getLevel()) + " 階"), Window.grey("身上有 " + Purse.of(player) + " 顆綠寶石"));
    }
    private List<Component> events(Player player) {
        var events = plugin.getWorldEventManager();
        List<Component> lore = new ArrayList<>();
        events.running().stream().filter(event -> event.site().world().equals(player.getWorld())).forEach(event -> lore.add(Component.text(event.spec().name() + "，正在發生", event.spec().color())));
        if (lore.isEmpty()) lore.add(Window.grey("現在很平靜"));
        events.balance(player).forEach((key, amount) -> lore.add(Window.white(Wallets.NAMES.get(key) + " ×" + amount)));
        lore.add(Component.empty());
        lore.add(Window.hint("左鍵看地點　右鍵去換東西"));
        return lore;
    }

    // ---- settings

    private void settings(Player player) {
        var window = new Window(plugin, 27, "設定");
        fill(window, player);
        window.open(player);
    }
    private void fill(Window window, Player player) {
        Quality quality = plugin.getVfxService().quality(player);
        window.put(QUALITY, window.icon("firework_star", "特效：" + QUALITIES.get(quality), SOUL, List.of(Window.grey("電腦吃力就調低。只影響你自己看到的。"))),
                click -> { plugin.getVfxService().quality(player, Quality.values()[(quality.ordinal() + 1) % Quality.values().length]); again(window, player); });
        window.put(NUMBERS, window.icon("name_tag", "傷害數字：" + on(!DamageNumbers.hidden(player)), SOUL, List.of(Window.grey("打中的時候跳出來的那個"))),
                click -> { plugin.getDamageNumbers().toggle(player); again(window, player); });
        if (ready(player, "skillbar")) window.put(SKILLBAR, window.icon("blaze_powder", "快捷技能：" + on(plugin.getSkillBarManager().isEnabled(player)), SOUL,
                List.of(Window.grey("開：1～4、F 放天賦，5、⇧5 放種族技能"), Window.grey("關：1～9 就是物品欄"))), click -> { player.performCommand("skillbar"); again(window, player); });
        window.put(PANEL, window.icon("painting", "右邊的面板：" + on(!plugin.getSidebar().hidden(player)), SOUL, List.of(Window.grey("任務、隊伍、事件"))),
                click -> { plugin.getSidebar().hide(player, !plugin.getSidebar().hidden(player)); again(window, player); });
        var crown = plugin.getCrownModule();
        if (crown != null && crown.running() && crown.world().is(player.getWorld())) {
            var guide = crown.quests().guide();
            window.put(TRACK, window.icon("spectral_arrow", "帶路：" + on(guide.tracking(player)), SOUL, List.of(Window.grey("羅盤、箭頭和光柱"))),
                    click -> { guide.track(player, !guide.tracking(player)); again(window, player); });
            if (ready(player, "music")) window.put(MUSIC, window.icon("jukebox", "配樂：" + on(crown.music().on(player)), SOUL,
                    List.of(Window.grey("首領、戰場、各地的曲子。關掉就換回原版的"), Window.grey("音量看「唱片機/音符盒」那一條"))),
                    click -> { crown.music().on(player, !crown.music().on(player)); again(window, player); });
        }
        window.put(COMPASS, window.icon("compass", "把選單帶在身上", SOUL, List.of(Window.grey("拿一個指南針，右鍵就打開選單"))), click -> { player.closeInventory(); player.performCommand("menu item"); });
        back(window, player);
    }
    private void again(Window window, Player player) { sound(player); fill(window, player); }
    private void back(Window window, Player player) {
        window.put(BACK, window.icon("arrow", "回到選單", NamedTextColor.YELLOW, List.of()), click -> { sound(player); open(player); });
    }

    // ---- tools of administrators

    private void tools(Player player) {
        if (!player.hasPermission(ADMINISTRATOR)) return;
        var window = new Window(plugin, 27, "管理員");
        int slot = 9;
        for (Tool tool : TOOLS) if (ready(player, tool.command))
            window.put(slot++, window.icon(tool.icon, tool.name, NamedTextColor.RED, List.of(Window.grey(tool.about), Component.text("/" + tool.run, NamedTextColor.DARK_GRAY))),
                    click -> { player.closeInventory(); player.performCommand(tool.run); });
        back(window, player);
        window.open(player);
    }
}
