package com.customrpg.players;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.crown.travel.HallSheets;
import com.customrpg.managers.PlayerStatsManager;
import com.customrpg.races.*;
import com.customrpg.talents.Talent;
import com.customrpg.testing.VanillaNames;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LevelUpTest {
    final CustomRPG plugin = mock(CustomRPG.class);
    final CombatBalance balance = mock(CombatBalance.class);
    final BukkitVfxService stage = mock(BukkitVfxService.class);
    final PlayerStatsManager manager = mock(PlayerStatsManager.class);
    final Player player = mock(Player.class);
    final PlayerStats stats = new PlayerStats();

    @BeforeEach void setup() {
        when(plugin.getCombatBalance()).thenReturn(balance); when(plugin.getVfxService()).thenReturn(stage); when(plugin.getPlayerStatsManager()).thenReturn(manager);
        when(manager.getStats(player)).thenReturn(stats);
        when(player.getLocation()).thenReturn(new Location(mock(World.class), 0, 64, 0)); when(player.isValid()).thenReturn(true);
    }
    private static String plain(Component text) { return PlainTextComponentSerializer.plainText().serialize(text); }
    private String rise(int from, int to) {
        clearInvocations(player, stage);
        stats.setStatPoints(3 * (to - from)); stats.setTalentPoints(to - from);
        new LevelUp(plugin).risen(player, from, to);
        var line = ArgumentCaptor.forClass(Component.class);
        verify(player, times(1)).sendMessage(line.capture());
        verify(stage, times(1)).show(any(UUID.class), any(), any(), any(), any(), anyInt(), anyInt());
        return plain(line.getValue());
    }
    private Title title() { var title = ArgumentCaptor.forClass(Title.class); verify(player).showTitle(title.capture()); return title.getValue(); }

    @Test void howeverManyLevelsItIsOneSceneAndOneLine() {
        String line = rise(3, 19);
        assertTrue(line.contains("19 級") && line.contains("第三階裝備") && !line.contains("第二階") && line.contains("[分配屬性]") && line.contains("[看天賦]"), line);
        assertFalse(line.contains("\n"));
        assertEquals("19 級", plain(title().title()));
    }
    @Test void aNewRacialSkillIsNews() {
        var races = mock(RaceManager.class); var skills = mock(RacialSkillManager.class); when(plugin.getRaceManager()).thenReturn(races); when(plugin.getRacialSkillManager()).thenReturn(skills);
        Talent first = RaceStage.skill("human_resolve"), second = RaceStage.skill("elf_wind"), third = RaceStage.skill("orc_roar");
        when(races.getPlayerRaceData(player)).thenReturn(new RaceData.Builder("mixed").skills(List.of(new RaceData.Skill(first, 1), new RaceData.Skill(second, 10), new RaceData.Skill(third, 25))).build()); when(skills.carried(player)).thenReturn(List.of(first, second));
        String line = rise(9, 10); assertTrue(line.contains("疾風祝福") && line.contains("⇧5") && !line.contains("不屈戰意"), line);
        line = rise(24, 25); assertTrue(line.contains("狂戰怒吼") && line.contains("/race"), line); assertFalse(rise(11, 12).contains("種族技能"));
    }
    @Test void anOrdinaryLevelHasNoNews() { assertFalse(rise(11, 12).contains("裝備")); assertEquals(5, LevelUp.points(11, 12)); }
    @Test void aFightKeepsTheMiddleOfTheScreen() {
        when(balance.inCombat(player)).thenReturn(true);
        rise(4, 5);
        assertEquals(Component.empty(), title().title()); assertEquals("5 級", plain(title().subtitle()));
    }
    @Test void everyTierIsAnnouncedOnce() {
        List<Integer> levels = new ArrayList<>();
        for (int level = 1; level < 60; level++) if (LevelUp.milestones(level, level + 1).stream().anyMatch(one -> one.contains("階裝備"))) levels.add(level + 1);
        assertEquals(List.of(8, 18, 28, 38, 48, 58), levels);
        assertEquals(1, LevelUp.tier(7)); assertEquals(7, LevelUp.tier(60));
    }
    @Test void theTensAreBiggerAndTheEndHasThirteen() { assertEquals(6, LevelUp.points(9, 10)); assertEquals(8, LevelUp.points(25, 31)); assertEquals(13, LevelUp.points(59, 60)); }
    @Test void itsSoundsExist() {
        for (String sound : List.of("entity.firework_rocket.launch", "block.amethyst_block.break", "block.amethyst_block.chime", "block.amethyst_block.hit")) assertTrue(VanillaNames.sounds().contains(sound), sound);
    }

    @Test void everyStarFindsRoomOnStageAndLeavesNothingBehind() {
        for (int points = 5; points <= 13; points++) {
            var recorder = new VfxSheet.Recorder();
            var runtime = new VfxRuntime(recorder, Limits.defaults(), () -> 0);
            assertNotNull(runtime.play("star", new Pose(UUID.randomUUID(), UUID.randomUUID(), new V(0, 64, 0), V.FORWARD, 0, null, true), Mode.COMBAT, new FallingStar(player, player.getLocation(), points), 1, false, 0, 2));
            int most = 0;
            for (int i = 0; i < 60; i++) { runtime.tick(); most = Math.max(most, recorder.models()); assertEquals(0, runtime.stats().rejectedModels(), points + " at " + i); }
            assertTrue(most > points * 2); assertEquals(0, recorder.models()); assertTrue(recorder.failures.isEmpty() && recorder.unknown.isEmpty(), recorder.failures + " " + recorder.unknown);
        }
    }

    @EnabledIfSystemProperty(named = "vfx.sheets", matches = "character")
    @Test void pictures() throws Exception {
        for (int points : new int[]{5, 9, 13}) for (String view : List.of("", "front")) {
            var star = new FallingStar(player, player.getLocation(), points);
            HallSheets.sheet("character", "level" + points + view, view, star, person(star.duration()), view.isEmpty() ? new int[]{4, 9, 13, 17} : points == 5 ? new int[]{15, 19, 23, 29} : new int[]{15, 23, 29, 40});
        }
    }
    private static Effect person(int ticks) {
        return new Effect() {
            @Override public int duration() { return ticks; }
            @Override public void frame(int age, Canvas canvas) { canvas.model(0, Look.block("white_wool").shaded(), new V(0, .9, 0), new V(.5, 1.8, .3), Quat.IDENTITY); }
        };
    }
}
