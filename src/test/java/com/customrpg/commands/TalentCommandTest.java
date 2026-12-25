package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.gui.*;
import com.customrpg.managers.*;
import com.customrpg.players.PlayerTalents;
import com.customrpg.talents.*;
import org.bukkit.Server;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TalentCommandTest {
    final CustomRPG plugin = mock(CustomRPG.class); final TalentManager talents = mock(TalentManager.class);
    final TalentMainMenuGUI menu = mock(TalentMainMenuGUI.class); final TalentTreeGUI trees = mock(TalentTreeGUI.class);
    final Server server = mock(Server.class); final Player player = mock(Player.class), admin = mock(Player.class); final List<String> messages = new ArrayList<>();
    TalentCommand command;

    @BeforeEach void setup() {
        when(plugin.getServer()).thenReturn(server); when(plugin.getTalentTreeGUI()).thenReturn(trees); when(admin.hasPermission("customrpg.talent.admin")).thenReturn(true);
        when(admin.getName()).thenReturn("Admin"); when(player.getName()).thenReturn("Yen"); when(server.getPlayerExact("Yen")).thenReturn(player);
        when(talents.getPlayerTalents(any(Player.class))).thenReturn(new PlayerTalents()); when(talents.getTalentTree(any())).thenAnswer(call -> TalentTree.empty(call.getArgument(0)));
        doReturn(List.of(player, admin)).when(server).getOnlinePlayers();
        for (Player who : List.of(player, admin)) doAnswer(call -> messages.add(call.getArgument(0))).when(who).sendMessage(anyString());
        command = new TalentCommand(plugin, talents, menu);
    }
    private void run(CommandSender sender, String... words) { assertTrue(command.onCommand(sender, mock(Command.class), "talent", words)); }
    private List<String> tab(CommandSender sender, String... words) { return command.onTabComplete(sender, mock(Command.class), "talent", words); }

    @Test void playersOpenTheMenuOrOneBranch() {
        run(player); verify(menu).open(player); run(player, "Fire"); verify(trees).open(player, TalentBranch.FIRE);
        ConsoleCommandSender console = mock(ConsoleCommandSender.class); run(console); run(console, "fire"); verify(console, times(2)).sendMessage(anyString());
    }
    @Test void playersCannotUseAdministratorWords() {
        TalentSkillManager skills = mock(TalentSkillManager.class); when(plugin.getTalentSkillManager()).thenReturn(skills);
        for (String word : List.of("give", "reset", "info", "ready", "reload")) run(player, word, "Yen", "5");
        verifyNoInteractions(skills);
        verify(talents, never()).givePoints(any(), anyInt()); verify(talents, never()).resetAllTalents(any()); verify(talents, never()).reloadConfigurations();
        verify(menu).open(player); assertFalse(tab(player, "").contains("give")); assertTrue(tab(player, "give", "").isEmpty());
    }
    @Test void givingNeedsAPlayerAndASensibleNumber() {
        for (String[] wrong : new String[][]{{"give"}, {"give", "Yen"}, {"give", "Yen", "x"}, {"give", "Yen", "-3"}, {"give", "Yen", "0"}, {"give", "Yen", "99999999"}, {"give", "Nobody", "3"}}) run(admin, wrong);
        verify(talents, never()).givePoints(any(), anyInt()); run(admin, "give", "Yen", "3"); verify(talents).givePoints(player, 3);
    }
    @Test void administratorsResetLookAndReload() {
        when(talents.resetAllTalents(player)).thenReturn(true); run(admin, "reset", "Yen"); verify(talents).resetAllTalents(player); assertTrue(messages.getLast().contains("管理員"));
        run(admin, "info", "Yen"); assertTrue(messages.getLast().contains("Yen"));
        when(talents.reloadConfigurations()).thenReturn(false); run(admin, "reload"); verify(menu).cleanup(); verify(trees).cleanup(); assertTrue(messages.getLast().contains("錯誤"));
    }
    @Test void whoTriesSkillsNeedNotWaitForThem() {
        TalentSkillManager skills = mock(TalentSkillManager.class); when(plugin.getTalentSkillManager()).thenReturn(skills);
        var gifts = mock(com.customrpg.races.RacialSkillManager.class); when(plugin.getRacialSkillManager()).thenReturn(gifts);
        var arts = mock(com.customrpg.items.weapon.art.WeaponArts.class); var weapons = mock(com.customrpg.items.weapon.WeaponService.class); when(weapons.arts()).thenReturn(arts); when(plugin.getWeaponService()).thenReturn(weapons);
        run(admin, "ready", "Yen"); verify(skills).resetCooldowns(player); verify(gifts).resetCooldowns(player); verify(arts).resetCooldowns(player);
        run(admin, "ready"); verify(skills).resetCooldowns(admin); verify(gifts).resetCooldowns(admin); verify(arts).resetCooldowns(admin); run(admin, "ready", "Nobody"); verifyNoMoreInteractions(skills, gifts, arts);
    }
    @Test void wordsAreCompletedStepByStep() {
        assertEquals(List.of("fire"), tab(admin, "fi")); assertEquals(List.of("Yen"), tab(admin, "give", "y")); assertEquals(List.of("1", "10"), tab(admin, "give", "Yen", "1"));
        assertTrue(tab(admin, "reload", "").isEmpty()); run(admin, "what"); assertTrue(messages.stream().anyMatch(line -> line.contains("/talent give")));
    }
}
