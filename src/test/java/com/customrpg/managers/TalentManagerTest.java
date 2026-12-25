package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.players.*;
import com.customrpg.talents.*;
import com.customrpg.items.Purse;
import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What players learn, and that no point is ever lost or paid twice. Every branch gets the same tiny tree here. */
class TalentManagerTest {
    @TempDir Path home;
    final UUID id = UUID.randomUUID();
    final List<String> messages = new ArrayList<>();
    CustomRPG plugin; CombatBalance balance; PlayerStatsManager stats; TalentManager talents; Player player;
    final PersistentDataContainer marks = TestItems.container();
    org.bukkit.inventory.ItemStack[] bag;
    int release = 1;
    /** Without this branch's talent "extra" in later releases. */
    boolean extra = true;

    private String tree(String path) {
        String branch = path.replaceAll(".*/|\\.yml", ""), text = """
                branch: BRANCH
                version: VERSION
                focus: BOOK
                signature: {name: 測試, icon: BOOK, lines: [測試用]}
                talents:
                  b_one: {name: 一, type: ACTIVE, kind: 投射, icon: BOOK, slot: 10, max-rank: 3, cooldown: 5, mana: 5, power: 1, text: [一]}
                  b_two: {name: 二, type: ACTIVE, kind: 投射, icon: BOOK, slot: 11, max-rank: 3, cooldown: 5, mana: 5, power: 1, text: [二], after: ['b_one:2']}
                  b_aura: {name: 氣, type: PASSIVE, icon: BOOK, slot: 12, max-rank: 2, text: [氣]}
                  b_twist: {name: 扭, type: PASSIVE, icon: BOOK, slot: 18, max-rank: 1, changes: b_one, after: ['b_one:3'], text: [扭]}
                  b_last: {name: 終, type: ULTIMATE, kind: 爆發, icon: BOOK, slot: 13, max-rank: 1, points: 3, cooldown: 100, mana: 60, power: 6, text: [終]}
                """ + (extra ? "  b_extra: {name: 多, type: PASSIVE, icon: BOOK, slot: 14, max-rank: 3, text: [多]}\n" : "");
        return text.replace("BRANCH", branch.toUpperCase(Locale.ROOT)).replace("VERSION", String.valueOf(release)).replace("b_", branch + "_");
    }
    @BeforeEach void setup() { start(); }
    /** A server start: new services on the same folder. */
    private void start() {
        plugin = mock(CustomRPG.class); balance = mock(CombatBalance.class);
        when(plugin.getDataFolder()).thenReturn(home.toFile()); when(plugin.getLogger()).thenReturn(Logger.getLogger("talents"));
        when(plugin.getResource(anyString())).thenAnswer(call -> new ByteArrayInputStream(tree(call.getArgument(0)).getBytes(StandardCharsets.UTF_8)));
        doAnswer(call -> {
            Path file = home.resolve(call.<String>getArgument(0));
            if (Files.exists(file) && !call.<Boolean>getArgument(1)) return null;
            Files.createDirectories(file.getParent()); Files.writeString(file, tree(call.getArgument(0)));
            return null;
        }).when(plugin).saveResource(anyString(), anyBoolean());
        when(plugin.getCombatBalance()).thenReturn(balance);
        stats = new PlayerStatsManager(plugin); when(plugin.getPlayerStatsManager()).thenReturn(stats);
        talents = new TalentManager(plugin); when(plugin.getTalentManager()).thenReturn(talents);
        assertTrue(talents.reloadConfigurations());
        player = mock(Player.class); when(player.getUniqueId()).thenReturn(id); when(player.getPersistentDataContainer()).thenReturn(marks); bag = TestItems.bag(player);
        doAnswer(call -> messages.add(call.getArgument(0))).when(player).sendMessage(anyString());
    }
    private int points() { return stats.getStats(id).getTalentPoints(); }
    private void give(int points) { stats.getStats(id).addTalentPoints(points); stats.saveStats(id); }
    private Path file() { return home.resolve("data/talents/" + id + ".yml"); }
    private void write(String yaml) throws IOException { Files.createDirectories(file().getParent()); Files.writeString(file(), yaml); }
    private long backups(String folder) throws IOException {
        Path directory = home.resolve(folder);
        if (!Files.isDirectory(directory)) return 0;
        try (Stream<Path> files = Files.list(directory)) { return files.count(); }
    }
    private void learn(String talent, int times) { for (int i = 0; i < times; i++) assertTrue(talents.upgradeTalent(player, talent), talent + ": " + messages); }

    @Test void pointsOfTheOldTreesComeBackOnceAndInFull() throws IOException {
        write("loadout-version: 3\ntotal-points-spent: 40\ntalents: {old_fireball: 5, old_rage: 37}\nselected-skills: [old_fireball, null, null, null, null]\n");
        PlayerTalents own = talents.getPlayerTalents(player);
        assertEquals(42, points(), "the larger of the two counts"); assertEquals(42, own.getAvailablePoints());
        assertTrue(own.getTalentLevels().isEmpty()); assertTrue(own.equippedSkills().isEmpty()); assertEquals(1, backups("data/talent-backups/v4"));
        talents.announceRefund(player); assertTrue(messages.getLast().contains("42")); int told = messages.size();
        talents.announceRefund(player); assertEquals(told, messages.size());
        talents.unloadPlayer(id); talents.getPlayerTalents(player); start(); talents.getPlayerTalents(player);
        assertEquals(42, points(), "a second look pays nothing");
    }
    @Test void aFreshSkillGoesIntoTheFirstFreeSlot() {
        give(10); learn("fire_one", 2); learn("dark_one", 1);
        PlayerTalents own = talents.getPlayerTalents(player);
        assertArrayEquals(new String[]{"fire_one", "dark_one", null, null, null}, own.getSelectedSkills());
        learn("fire_two", 1); learn("fire_last", 1);
        assertEquals("fire_last", own.getUltimateSkill()); assertEquals(5, points());
        start();
        own = talents.getPlayerTalents(player);
        assertEquals(Map.of("fire_one", 2, "dark_one", 1, "fire_two", 1, "fire_last", 1), own.getTalentLevels());
        assertEquals("fire_last", own.getUltimateSkill()); assertEquals(5, own.getTotalPointsSpent()); assertEquals(5, own.getAvailablePoints());
    }
    @Test void aSkillAtItsHighestRankNamesItsVariant() {
        give(10); learn("fire_one", 2); learn("fire_two", 3);
        assertTrue(messages.stream().noneMatch(line -> line.contains("變招")), "not yet, and not for a skill without one: " + messages);
        assertFalse(talents.upgradeTalent(player, "fire_twist"), "its skill comes first");
        learn("fire_one", 1); assertTrue(messages.getLast().contains("變招") && messages.getLast().contains("扭"), messages.getLast());
        learn("fire_twist", 1); assertEquals(3, points());
    }
    @Test void whatIsLockedCostsNothing() {
        give(4);
        assertFalse(talents.upgradeTalent(player, "fire_two")); assertTrue(messages.getLast().contains("一"), messages.getLast());
        assertFalse(talents.upgradeTalent(player, "fire_last")); assertTrue(messages.getLast().contains("3 點"), messages.getLast());
        assertFalse(talents.upgradeTalent(player, "nothing"));
        learn("fire_one", 3); assertFalse(talents.upgradeTalent(player, "fire_one"), "already at its highest rank"); assertEquals(1, points());
        learn("fire_aura", 1); assertFalse(talents.upgradeTalent(player, "fire_aura"), "no points left");
        assertEquals(Map.of("fire_one", 3, "fire_aura", 1), talents.getPlayerTalents(player).getTalentLevels());
    }
    @Test void aTalentThatLeavesTheGameGivesItsPointsBack() {
        give(5); learn("fire_extra", 3); learn("fire_one", 1); assertEquals(1, points());
        extra = false; release = 2; start();
        assertEquals(Map.of("fire_one", 1), talents.getPlayerTalents(player).getTalentLevels());
        assertEquals(4, points()); assertEquals(1, talents.getPlayerTalents(player).getTotalPointsSpent());
        talents.announceRefund(player);
        assertTrue(messages.getLast().contains("3 點") && !messages.getLast().contains("全部"), "the rest is still there: " + messages.getLast());
        start(); talents.getPlayerTalents(player); assertEquals(4, points());
    }
    @Test void aBranchThatFailsToLoadCostsNobodyTheirPoints() throws IOException {
        give(3); learn("fire_one", 3);
        when(plugin.getResource(contains("fire"))).thenReturn(null);
        Files.writeString(home.resolve("config/talents/fire.yml"), "branch: FIRE\nversion: 1\n");
        assertFalse(talents.reloadConfigurations());
        talents.unloadPlayer(id);
        assertEquals(3, talents.getPlayerTalents(player).getTalentLevel("fire_one")); assertEquals(0, points());
    }
    @Test void anUnreadableFileIsNeverOverwritten() throws IOException {
        write("loadout-version: 99\ntalents: {fire_one: 2}\n"); String original = Files.readString(file()); give(5);
        assertTrue(talents.getPlayerTalents(player).getTalentLevels().isEmpty());
        assertFalse(talents.upgradeTalent(player, "fire_one")); assertFalse(talents.resetAllTalents(player)); assertFalse(talents.bindSkill(player, "fire_one", 0, false));
        talents.shutdown();
        assertEquals(original, Files.readString(file())); assertEquals(5, points());
    }
    @Test void forgettingEverythingReturnsEveryPoint() {
        give(6); learn("fire_one", 3); learn("fire_last", 1); learn("storm_aura", 2); assertEquals(0, points());
        assertTrue(talents.resetAllTalents(player)); assertEquals(6, points());
        PlayerTalents own = talents.getPlayerTalents(player);
        assertTrue(own.getTalentLevels().isEmpty()); assertTrue(own.equippedSkills().isEmpty()); assertEquals(0, own.getTotalPointsSpent());
        assertFalse(talents.resetAllTalents(player)); assertEquals(6, points());
    }
    @Test void startingOverIsFreeOnceAndThenCostsEmeralds() {
        give(5); assertFalse(talents.respec(player), "nothing learned yet"); learn("fire_one", 3); learn("storm_one", 2);
        when(balance.inCombat(player)).thenReturn(true); assertFalse(talents.respec(player)); when(balance.inCombat(player)).thenReturn(false);
        assertEquals(0, talents.respecPrice(player)); assertTrue(talents.respec(player)); assertEquals(5, points());
        learn("fire_one", 3); learn("storm_one", 2); assertEquals(5, talents.respecPrice(player));
        bag[0] = TestItems.of(Material.EMERALD, 4); assertFalse(talents.respec(player)); assertEquals(0, points()); assertEquals(4, Purse.of(player), "a refused reset is not paid");
        bag[8] = TestItems.of(Material.EMERALD, 20); assertTrue(talents.respec(player)); assertEquals(5, points()); assertEquals(19, Purse.of(player));
    }
    @Test void skillsOnlyFitWhereTheyBelongAndNotDuringAFight() {
        give(5); learn("fire_one", 2); learn("fire_two", 1); learn("fire_last", 1); learn("fire_aura", 1);
        PlayerTalents own = talents.getPlayerTalents(player);
        assertTrue(talents.bindSkill(player, "fire_one", 4, false)); assertArrayEquals(new String[]{null, "fire_two", null, null, "fire_one"}, own.getSelectedSkills(), "one skill sits in one slot");
        assertFalse(talents.bindSkill(player, "fire_last", 0, false)); assertFalse(talents.bindSkill(player, "fire_one", -1, true)); assertFalse(talents.bindSkill(player, "fire_one", 5, false));
        assertFalse(talents.bindSkill(player, "fire_aura", 0, false)); assertFalse(talents.bindSkill(player, "dark_one", 0, false));
        when(balance.inCombat(player)).thenReturn(true); assertFalse(talents.bindSkill(player, "fire_one", 0, false));
        assertEquals("fire_one", own.getSelectedSkills()[4]);
    }
    @Test void theServersOwnEditsStayUntilARealUpdateArrives() throws IOException {
        Path fire = home.resolve("config/talents/fire.yml");
        Files.writeString(fire, Files.readString(fire).replace("name: 一", "name: 我改的"));
        assertTrue(talents.reloadConfigurations()); assertEquals("我改的", talents.findTalent("fire_one").name()); assertEquals(0, backups("data/config-backups/talents"));
        release = 2; assertTrue(talents.reloadConfigurations());
        assertEquals("一", talents.findTalent("fire_one").name()); assertEquals(17, backups("data/config-backups/talents"));
        assertEquals(2, YamlConfiguration.loadConfiguration(fire.toFile()).getInt("version"));
    }
    @Test void aTypoInOneFileFallsBackToTheBundledBranch() throws IOException {
        Path fire = home.resolve("config/talents/fire.yml"); String broken = Files.readString(fire).replace("max-rank: 3", "max-rank: viele");
        Files.writeString(fire, broken);
        assertFalse(talents.reloadConfigurations());
        assertNotNull(talents.findTalent("fire_one")); assertNotNull(talents.findTalent("dark_one")); assertEquals(broken, Files.readString(fire), "the owner can still repair it");
    }
}
