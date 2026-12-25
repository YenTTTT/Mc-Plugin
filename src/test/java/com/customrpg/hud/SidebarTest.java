package com.customrpg.hud;

import com.customrpg.crown.StoryStage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.scoreboard.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import org.mockito.ArgumentMatchers;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SidebarTest {
    @TempDir Path folder;
    private StoryStage stage;
    private StoryStage.Hero hero;
    private final List<Component> main = new ArrayList<>(), party = new ArrayList<>();
    @BeforeEach void setup() {
        // Only the panel, without the story behind it.
        stage = new StoryStage(folder);
        stage.sidebar.start();
        hero = stage.join("阿拾");
        stage.sidebar.section("party", 30, player -> party);
        stage.sidebar.section("main", 10, player -> main);
    }
    private static Component line(String text) { return Component.text(text); }
    private List<String> lines() { return stage.board(hero).lines(); }

    @Test void sectionsStandInOrderAndOnlyChangesAreSent() {
        stage.tick(20);
        assertNull(hero.memory.get("Scoreboard"), "Nothing to show, nothing changes");
        main.addAll(List.of(line("序章"), line("走")));
        party.add(line("阿南"));
        stage.tick(20);
        assertEquals(List.of("序章", "走", "", "阿南"), lines());
        assertTrue(stage.board(hero).visible);
        int before = stage.board(hero).changes;
        stage.tick(60);
        assertEquals(before, stage.board(hero).changes, "The same text is not sent again");
        main.set(1, line("跑"));
        stage.tick(20);
        assertEquals(before + 1, stage.board(hero).changes);
        assertEquals(List.of("序章", "跑", "", "阿南"), lines());
        party.clear();
        stage.tick(20);
        assertEquals(List.of("序章", "跑"), lines());
    }
    @Test void fifteenLinesAreTheEnd() {
        for (int i = 0; i < 12; i++) main.add(line("主" + i));
        for (int i = 0; i < 8; i++) party.add(line("隊" + i));
        stage.tick(20);
        assertEquals(15, lines().size());
        assertEquals("主0", lines().getFirst());
        assertEquals("隊1", lines().getLast());
    }
    @Test void thePanelCanBeHiddenAndComesBack() {
        main.add(line("走"));
        stage.tick(20);
        Scoreboard mine = hero.player.getScoreboard(), common = stage.server.getScoreboardManager().getMainScoreboard();
        assertNotSame(common, mine);
        stage.sidebar.hide(hero.player, true);
        assertTrue(stage.sidebar.hidden(hero.player));
        assertSame(common, hero.player.getScoreboard());
        stage.tick(40);
        assertSame(common, hero.player.getScoreboard());
        stage.sidebar.hide(hero.player, false);
        assertEquals(List.of("走"), lines());
        main.clear();
        stage.tick(20);
        assertSame(common, hero.player.getScoreboard(), "An empty panel gives the screen back");
    }
    @Test void anotherPluginKeepsItsScoreboard() {
        Scoreboard foreign = mock(Scoreboard.class);
        main.add(line("走"));
        stage.tick(20);
        hero.player.setScoreboard(foreign);
        stage.tick(60);
        assertSame(foreign, hero.player.getScoreboard());
        stage.stop();
        assertSame(foreign, hero.player.getScoreboard());
    }
    @Test void aSectionThatFailsForOnePlayerStaysForTheOthers() {
        StoryStage.Hero second = stage.join("阿南");
        main.add(line("走"));
        stage.sidebar.section("broken", 5, player -> { if (player == hero.player) throw new IllegalStateException("壞了"); return List.of(line("跑")); });
        assertThrows(AssertionError.class, () -> stage.tick(20), "It is reported");
        stage.tick(100);
        assertEquals(List.of("走"), lines(), "Reported once, and then only missing for this player");
        assertEquals(List.of("跑", "", "走"), stage.board(second).lines());
    }
    @Test void aBrokenSectionDoesNotTakeTheOthersAlong() {
        // Two lines of log, one of them with the error itself, which the stage would turn into a failure.
        main.add(line("走"));
        stage.sidebar.section("broken", 5, player -> { throw new IllegalStateException("壞了"); });
        assertThrows(AssertionError.class, () -> stage.tick(20), "It is reported");
        stage.sidebar.remove("broken");
        stage.tick(20);
        assertEquals(List.of("走"), lines());
    }
    @Test void teamsOfTheMainScoreboardHoldOnEveryPanel() {
        Set<Team> teams = new LinkedHashSet<>();
        Scoreboard common = stage.server.getScoreboardManager().getMainScoreboard();
        Scoreboard board = mock(Scoreboard.class), talking = mock(Scoreboard.class);
        ScoreboardManager manager = mock(ScoreboardManager.class);
        when(manager.getMainScoreboard()).thenReturn(talking);
        when(manager.getNewScoreboard()).thenReturn(board);
        when(stage.server.getScoreboardManager()).thenReturn(manager);
        when(talking.getTeams()).thenReturn(teams);
        Objective objective = mock(Objective.class);
        when(board.registerNewObjective(anyString(), ArgumentMatchers.<Criteria>any(), any(Component.class))).thenReturn(objective);
        when(objective.getScore(anyString())).thenReturn(mock(Score.class));
        Map<String, Team> copies = new HashMap<>();
        when(board.registerNewTeam(anyString())).thenAnswer(call -> { Team copy = team(call.getArgument(0)); copies.put(call.getArgument(0), copy); return copy; });
        when(board.getTeam(anyString())).thenAnswer(call -> copies.get(call.<String>getArgument(0)));
        hero.player.setScoreboard(talking);
        assertNotNull(common);

        Team friends = team("friends");
        friends.color(NamedTextColor.AQUA);
        friends.addEntry("阿拾"); friends.addEntry("阿南");
        teams.add(friends);
        main.add(line("走"));
        stage.tick(20);
        assertSame(board, hero.player.getScoreboard());
        assertEquals(Set.of("阿拾", "阿南"), copies.get("friends").getEntries());
        assertEquals(NamedTextColor.AQUA, copies.get("friends").color());
        friends.removeEntry("阿南");
        stage.tick(20);
        assertEquals(Set.of("阿拾"), copies.get("friends").getEntries());
        teams.clear();
        stage.tick(20);
        verify(copies.get("friends")).unregister();
        for (int i = 0; i < 19; i++) stage.join("玩家" + i).player.setScoreboard(talking);
        clearInvocations(talking);
        stage.tick(20);
        verify(talking, times(1)).getTeams();
    }
    private static Team team(String name) {
        Set<String> members = new LinkedHashSet<>();
        NamedTextColor[] color = {null};
        Team team = mock(Team.class);
        when(team.getName()).thenReturn(name);
        when(team.displayName()).thenReturn(Component.text(name)); when(team.prefix()).thenReturn(Component.empty()); when(team.suffix()).thenReturn(Component.empty());
        when(team.getEntries()).thenAnswer(call -> Set.copyOf(members));
        when(team.hasEntry(anyString())).thenAnswer(call -> members.contains(call.<String>getArgument(0)));
        doAnswer(call -> { members.add(call.getArgument(0)); return null; }).when(team).addEntry(anyString());
        when(team.removeEntry(anyString())).thenAnswer(call -> members.remove(call.<String>getArgument(0)));
        when(team.hasColor()).thenAnswer(call -> color[0] != null);
        when(team.color()).thenAnswer(call -> color[0]);
        doAnswer(call -> { color[0] = call.getArgument(0); return null; }).when(team).color(any());
        return team;
    }
}
