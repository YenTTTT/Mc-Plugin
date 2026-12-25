package com.customrpg.players;

import com.customrpg.CustomRPG;
import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.managers.PlayerStatsManager;
import com.customrpg.races.*;
import com.customrpg.talents.Talent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.*;

/** What a rise looks and reads like: one star, one title, one line of chat, however many levels it was. */
public final class LevelUp implements PlayerStatsManager.Ascent {
    private static final TextColor GOLD = TextColor.color(0xE8B84B);
    private static final String[] TIERS = {"一", "二", "三", "四", "五", "六", "七"};
    private static final String[] WHISPERS = {"有顆星星掉得很準。", "燈又亮了一點。", "門板還在，你也還在。", "燈伯會說他早就知道。", "這顆沒有砸到人。"};
    private final CustomRPG plugin;
    public LevelUp(CustomRPG plugin) { this.plugin = plugin; }

    @Override public void risen(Player player, int from, int to) {
        boolean fighting = plugin.getCombatBalance() != null && plugin.getCombatBalance().inCombat(player);
        var news = news(player, from, to);
        // In a fight the middle of the screen belongs to the monster.
        Component level = Component.text(to + " 級", GOLD), hint = Component.text(news.isEmpty() ? WHISPERS[to % WHISPERS.length] : news.getFirst(), NamedTextColor.GRAY);
        player.showTitle(Title.title(fighting ? Component.empty() : level, fighting ? level : hint, Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(fighting ? 1000 : 1800), Duration.ofMillis(600))));
        player.sendMessage(line(player, to, news));
        player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, .7f, 1.1f);
        if (milestone(from, to)) player.playSound(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, .6f, 1);
        if (plugin.getVfxService() != null && !player.isDead()) {
            var facing = player.getLocation().getDirection().setY(0);
            if (facing.lengthSquared() < 1e-6) facing.setZ(1);
            plugin.getVfxService().show(UUID.randomUUID(), "level_up", player.getLocation(), facing, new FallingStar(player, player.getLocation(), points(from, to)), 0, com.customrpg.vfx.VisualStage.SKILL);
        }
    }
    private static boolean milestone(int from, int to) { return to / 10 > from / 10; }
    /** Five shards, one more for every ten levels on the levels that count, and thirteen at the end. */
    static int points(int from, int to) { return !milestone(from, to) ? FallingStar.SMALL : to >= InitialBalanceModel.MAX_LEVEL ? 13 : FallingStar.SMALL + to / 10; }

    private Component line(Player player, int level, List<String> news) {
        PlayerStats stats = plugin.getPlayerStatsManager().getStats(player);
        var line = Component.text().append(Component.text("★ ", GOLD)).append(Component.text("你 " + level + " 級了。", NamedTextColor.WHITE));
        for (String one : news) line.append(Component.text(one, GOLD));
        line.append(Component.space());
        if (stats.getStatPoints() > 0) line.append(button("[分配屬性]", NamedTextColor.GREEN, "還有 " + stats.getStatPoints() + " 點沒用", "/stats")).append(Component.space());
        return line.append(button("[看天賦]", NamedTextColor.AQUA, "還有 " + stats.getTalentPoints() + " 點沒用", "/talent")).build();
    }
    private static Component button(String word, TextColor color, String hint, String command) {
        return Component.text(word, color).hoverEvent(HoverEvent.showText(Component.text(hint, NamedTextColor.GRAY))).clickEvent(ClickEvent.runCommand(command));
    }

    // ---- what is new

    private List<String> news(Player player, int from, int to) {
        List<String> news = new ArrayList<>(milestones(from, to));
        RaceData race = plugin.getRaceManager() == null ? null : plugin.getRaceManager().getPlayerRaceData(player);
        if (race != null) for (RaceData.Skill skill : race.getSkills()) if (skill.level() > from && skill.level() <= to) {
            int key = plugin.getRacialSkillManager().carried(player).indexOf(skill.talent());
            news.add("學會種族技能「" + skill.talent().name() + "」，" + (key < 0 ? "到 /race 換上。" : "按 " + RacialSkillManager.KEYS.get(key) + "。"));
        }
        var talents = plugin.getTalentManager();
        if (talents == null) return news;
        int need = talents.getAllTalentTrees().values().stream().flatMap(tree -> tree.talents().values().stream()).filter(Talent::ultimate).mapToInt(Talent::needPoints).min().orElse(0);
        int now = plugin.getPlayerStatsManager().getStats(player).getTalentPoints() + talents.getPlayerTalents(player).getTotalPointsSpent();
        if (need > 0 && now >= need && now - (to - from) < need) news.add("天賦點夠學第一個大絕了。");
        return news;
    }
    static List<String> milestones(int from, int to) {
        List<String> news = new ArrayList<>();
        if (to >= InitialBalanceModel.MAX_LEVEL) news.add("上面沒有了。");
        int gear = InitialBalanceModel.availableCraftingLevel(to);
        if (gear > from) news.add("第" + TIERS[tier(gear) - 1] + "階裝備穿得動了。");
        return news;
    }
    /** 1 to 7, for the best gear somebody of this level can wear. */
    public static int tier(int level) {
        int tier = 1;
        for (int above = 2; above <= Math.min(level, InitialBalanceModel.MAX_LEVEL); above++) if (InitialBalanceModel.availableCraftingLevel(above) == above) tier++;
        return tier;
    }
}
