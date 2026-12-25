package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.hud.TextWrap;
import com.customrpg.managers.*;
import com.customrpg.players.PlayerTalents;
import com.customrpg.races.*;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import org.bukkit.*;
import org.bukkit.boss.*;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The line of keys at the top of the screen. */
class SkillBarHudTest {
    /** What is left of a narrow screen (480) for the keys when a branch shows its own gauge as well. */
    private static final int ROOM = 420;
    final CustomRPG plugin = mock(CustomRPG.class, RETURNS_DEEP_STUBS); final Player player = mock(Player.class); final BossBar bar = mock(BossBar.class);
    final RacialSkillManager racial = mock(RacialSkillManager.class); final TalentSkillManager cooling = mock(TalentSkillManager.class); final TalentRuntimes hub = mock(TalentRuntimes.class); final TalentManager talents = mock(TalentManager.class);
    final PlayerTalents own = mock(PlayerTalents.class); final SkillBarManager keys = mock(SkillBarManager.class);
    Runnable clock; String line;

    @BeforeEach void setup() {
        var server = mock(Server.class); var scheduler = mock(BukkitScheduler.class);
        when(plugin.getServer()).thenReturn(server); when(server.getScheduler()).thenReturn(scheduler); when(server.createBossBar(any(), any(), any())).thenAnswer(i -> { line = i.getArgument(0); return bar; });
        when(scheduler.runTaskTimer(any(), any(Runnable.class), anyLong(), anyLong())).thenAnswer(i -> { clock = i.getArgument(1); return mock(BukkitTask.class); }); doAnswer(i -> { line = i.getArgument(0); return null; }).when(bar).setTitle(any());
        when(plugin.getRacialSkillManager()).thenReturn(racial); when(plugin.getTalentSkillManager()).thenReturn(cooling); when(plugin.getTalentRuntimes()).thenReturn(hub); when(plugin.getTalentManager()).thenReturn(talents);
        when(talents.getPlayerTalents(player)).thenReturn(own); when(keys.isEnabled(player)).thenReturn(true); when(player.isOnline()).thenReturn(true); when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(hub.keys(player)).thenReturn(null); when(hub.gauges(player)).thenReturn(List.of());
    }
    private void learn(TalentBranch branch) {
        var tree = Arena.bundled(branch); when(talents.findTalent(any())).thenAnswer(i -> i.getArgument(0) == null ? null : tree.talent(i.getArgument(0)));
        Comparator<Talent> longest = Comparator.comparingInt(talent -> -TextWrap.width(talent.name()));
        when(own.getSelectedSkills()).thenReturn(tree.talents().values().stream().filter(talent -> talent.type() == TalentType.ACTIVE).sorted(longest).limit(5).map(Talent::id).toArray(String[]::new));
        when(own.getUltimateSkill()).thenReturn(tree.talents().values().stream().filter(Talent::ultimate).sorted(longest).findFirst().orElseThrow().id());
        var gifts = RaceStage.RACES.values().stream().map(race -> race.getSkills().stream().map(RaceData.Skill::talent).sorted(longest).limit(2).toList()).max(Comparator.comparingInt(two -> two.stream().mapToInt(skill -> TextWrap.width(skill.name())).sum())).orElseThrow();
        when(racial.carried(player)).thenReturn(gifts);
    }
    private String show() { if (clock == null) new SkillBarListener(plugin, keys).showSkillBarHud(player, -1); else clock.run(); return line; }
    private static int width(String line) { return TextWrap.width(ChatColor.stripColor(line)); }

    @ParameterizedTest @EnumSource(TalentBranch.class) void theLongestNamesFitTheScreen(TalentBranch branch) {
        learn(branch); int ready = width(show()); assertTrue(ready <= ROOM, ready + " pixels: " + line);
        when(cooling.remaining(eq(player), any())).thenReturn(88_000L); when(racial.remainingSeconds(any(), any())).thenReturn(120L); int busy = width(show()); assertTrue(busy <= ROOM, busy + " pixels: " + line);
    }
    @Test void aKeySaysWhatItWouldDo() {
        assertEquals("§71§f連珠火球", SkillBarListener.entry("1", "連珠火球", "§f", false, 0, 0)); assertEquals("§81§8連珠 12", SkillBarListener.entry("1", "連珠火球", "§f", false, 0, 12));
        assertEquals("§7⇧5§a▶吵架", SkillBarListener.entry("⇧5", "吵架", "§d", true, 3, 12)); assertEquals("§75§a不屈 8", SkillBarListener.entry("5", "不屈戰意", "§d", false, 8, 43));
    }
    @Test void itIsSentOnlyWhenItSaysSomethingNew() {
        learn(TalentBranch.FIRE); show(); show(); show(); verify(bar, atMostOnce()).setTitle(any());
        when(racial.remainingSeconds(any(), any())).thenReturn(7L); show(); show(); verify(bar, atMost(2)).setTitle(any()); assertTrue(line.contains(" 7"), line);
    }
}
