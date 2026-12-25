package com.customrpg.commands;

import com.customrpg.gui.Desk;
import com.customrpg.gui.StatsGUI;
import com.customrpg.managers.ManaManager;
import com.customrpg.players.Stat;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RpgCommandTest {
    @TempDir Path home;
    Desk desk; Player guest; CommandSender console; StatsGUI screen; RpgCommand rpg;
    @BeforeEach void setup() {
        desk = new Desk(home); screen = mock(StatsGUI.class); rpg = new RpgCommand(desk.plugin, screen);
        guest = desk.player("Guest", false);
        console = desk.listen(mock(CommandSender.class)); when(console.hasPermission(anyString())).thenReturn(true);
        when(desk.talents.resetAllTalents(any())).thenAnswer(call -> { int back = desk.learned.reset(); desk.own().addTalentPoints(back); return back > 0; });
    }
    private String run(CommandSender sender, String line) {
        desk.said.clear();
        rpg.onCommand(sender, mock(Command.class), "rpg", line.isEmpty() ? new String[0] : line.split(" "));
        return String.join("\n", desk.said);
    }
    private Path file() { return home.resolve("data/players/" + desk.player.getUniqueId() + ".yml"); }

    @Test void aPlayerOnlyEverSeesTheirOwnAttributes() {
        for (String line : List.of("", "gui", "help", "addxp Guest 500", "ADDXP Guest 500", "addxp 500", "setlevel Guest 60", "setstat Guest 力量 100", "addpoints Guest 天賦 9", "reload", "reload Guest")) run(guest, line);
        verify(screen, times(11)).open(guest);
        var stats = desk.stats.getStats(guest);
        assertEquals(1, stats.getLevel()); assertEquals(0, stats.getExp() + stats.getStatPoints() + stats.getTalentPoints() + Stat.spent(stats));
        assertTrue(rpg.onTabComplete(guest, mock(Command.class), "rpg", new String[]{""}).isEmpty());
        assertEquals(List.of("addxp", "addpoints"), rpg.onTabComplete(console, mock(Command.class), "rpg", new String[]{"add"}));
    }
    @Test void everyNumberHasItsLimits() {
        for (String line : List.of("addxp Mira 0", "addxp Mira -5", "addxp Mira 2000001", "addxp Mira NaN", "addxp Mira 99999999999999", "setlevel Mira 0", "setlevel Mira 61", "setstat Mira 力量 -1", "setstat Mira 力量 178",
                "addpoints Mira 天賦 0", "addpoints Mira 天賦 101", "addpoints Mira 屬性 178")) assertTrue(run(console, line).contains("之間的整數"), line);
        for (String line : List.of("addxp", "addxp Mira", "setlevel Mira", "setstat Mira 力量", "addpoints Mira 天賦")) assertTrue(run(console, line).startsWith("/rpg "), line);
        assertTrue(run(console, "addxp Nobody 5").contains("找不到")); assertTrue(run(console, "setstat Mira 帥氣 5").contains("精神")); assertTrue(run(console, "addpoints Mira 命 5").contains("還是"));
        assertEquals(1, desk.own().getLevel()); assertEquals(0, desk.own().getStatPoints() + desk.own().getTalentPoints() + desk.own().getExp());
    }
    @Test void experienceRaisesTheUsualWay() {
        run(console, "addxp Mira 350");
        assertEquals(3, desk.own().getLevel()); assertEquals(6, desk.own().getStatPoints()); assertEquals(2, desk.own().getTalentPoints());
    }
    @Test void aLevelUpwardsKeepsWhatWasChosenAndOneDownwardsShrinksIt() {
        run(console, "setlevel Mira 21");
        assertEquals(60, desk.own().getStatPoints()); assertEquals(20, desk.own().getTalentPoints());
        desk.own().setStrength(40); desk.own().setVitality(20); desk.own().setStatPoints(0);
        run(console, "setlevel Mira 31");
        assertEquals(40, desk.own().getStrength()); assertEquals(30, desk.own().getStatPoints());
        run(console, "setlevel Mira 11");
        assertEquals(30, Stat.spent(desk.own())); assertEquals(20, desk.own().getStrength()); assertEquals(0, desk.own().getStatPoints()); assertEquals(10, desk.own().getTalentPoints());
    }
    @Test void talentPointsNeitherMultiplyNorVanishWhenTheLevelGoesDownAndUp() {
        run(console, "setlevel Mira 21");
        desk.own().addTalentPoints(2); // from quests
        for (int i = 0; i < 15; i++) { desk.learned.learn("fire_a"); desk.own().spendTalentPoints(1); }
        assertTrue(run(console, "setlevel Mira 5").contains("退回重點"));
        assertEquals(6, desk.own().getTalentPoints()); assertEquals(0, desk.learned.getTotalPointsSpent());
        run(console, "setlevel Mira 21");
        assertEquals(22, desk.own().getTalentPoints());
    }
    @Test void attributesAndPointsAreSetAndWritten() {
        run(console, "setstat Mira 敏捷 30"); run(console, "addpoints Mira 屬性 7"); run(console, "addpoints Mira talent 3");
        var disk = YamlConfiguration.loadConfiguration(file().toFile());
        assertEquals(30, disk.getInt("stats.agility")); assertEquals(7, disk.getInt("stats.statPoints")); assertEquals(3, disk.getInt("stats.talentPoints"));
    }
    @Test void reloadTakesWhatWasEditedByHandAndNothingElse() throws Exception {
        doReturn(List.of(desk.player)).when(desk.server).getOnlinePlayers();
        desk.own().setStrength(5); desk.stats.saveStats(desk.player); desk.own().setExp(40);
        assertTrue(run(console, "reload").contains("什麼都不用"));
        assertEquals(40, desk.own().getExp());
        Files.writeString(file(), Files.readString(file()).replace("strength: 5", "strength: 9"));
        assertTrue(run(console, "reload Mira").contains("1 個玩家")); assertEquals(9, desk.own().getStrength());
    }
    @Test void othersAttributesAreForAdministrators() {
        var stats = new StatsCommand(desk.plugin, screen);
        stats.onCommand(guest, mock(Command.class), "stats", new String[]{"Mira"});
        verify(screen).open(guest); assertTrue(desk.said.isEmpty());
        desk.own().setStrength(12);
        stats.onCommand(console, mock(Command.class), "stats", new String[]{"Mira"});
        assertTrue(desk.said.stream().anyMatch(line -> line.contains("力量 12")), desk.said.toString());
    }
    @Test void endlessManaIsForAdministratorsAndEndsWithTheSecondWord() {
        var mana = new ManaManager(desk.plugin, desk.stats); var command = new ManaCommand(mana);
        command.onCommand(guest, mock(Command.class), "mana", new String[]{"unlimit"});
        assertFalse(mana.hasMana(guest, 5000));
        command.onCommand(desk.player, mock(Command.class), "mana", new String[0]); assertTrue(mana.consumeMana(desk.player, 5000));
        command.onCommand(desk.player, mock(Command.class), "mana", new String[0]); assertFalse(mana.hasMana(desk.player, 5000));
        assertTrue(mana.consumeMana(desk.player, 80)); assertFalse(mana.hasMana(desk.player, 1));
        mana.restoreMana(desk.player, 500); assertEquals(80, desk.own().getCurrentMana());
    }
    @Test void thePluginFileKnowsTheCommandsAndGuardsThem() {
        var yaml = YamlConfiguration.loadConfiguration(new File("src/main/resources/plugin.yml"));
        assertEquals("customrpg.admin", yaml.getString("commands.mana.permission")); assertEquals("customrpg.admin", yaml.getString("commands.protectarea.permission"));
        assertTrue(yaml.getStringList("commands.stats.aliases").contains("stat")); assertFalse(yaml.contains("commands.stat")); assertFalse(yaml.contains("commands.setmob"));
        for (String word : List.of("rpg", "stats", "menu", "mana", "protectarea", "skillbar")) assertTrue(yaml.contains("commands." + word), word);
    }
    /** The owner reads this file, and /help shows it to the players: every sentence of it is Chinese, and no permission is forgotten. */
    @Test void thePluginFileSpeaksChineseAndDeclaresEveryPermission() throws IOException {
        var yaml = YamlConfiguration.loadConfiguration(new File("src/main/resources/plugin.yml"));
        var declared = new YamlConfiguration(); declared.options().pathSeparator('/');
        try { declared.load(new File("src/main/resources/plugin.yml")); } catch (org.bukkit.configuration.InvalidConfigurationException bad) { fail(bad); }
        var permissions = declared.getConfigurationSection("permissions");
        var chinese = java.util.regex.Pattern.compile("\\p{IsHan}");
        for (String name : yaml.getConfigurationSection("commands").getKeys(false)) {
            var command = yaml.getConfigurationSection("commands." + name);
            assertTrue(chinese.matcher(command.getString("description", "")).find(), name);
            assertTrue(command.getString("usage", "").startsWith("/"), name);
            String needs = command.getString("permission");
            if (needs == null) continue;
            assertTrue(permissions.contains(needs), name + " needs the undeclared " + needs);
            assertTrue(chinese.matcher(command.getString("permission-message", "")).find(), name);
        }
        var all = permissions.getConfigurationSection("customrpg.*/children").getKeys(false);
        for (String permission : permissions.getKeys(false)) {
            assertTrue(chinese.matcher(permissions.getString(permission + "/description", "")).find(), permission);
            if (!permission.endsWith("*")) assertTrue(all.contains(permission), "customrpg.* lacks " + permission);
        }
        try (var sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(file -> file.toString().endsWith(".java")).toList()) {
                var used = java.util.regex.Pattern.compile("\"(customrpg\\.[a-z.]+)\"").matcher(Files.readString(source));
                while (used.find()) assertTrue(permissions.contains(used.group(1)), source + " asks for the undeclared " + used.group(1));
            }
        }
    }
}
