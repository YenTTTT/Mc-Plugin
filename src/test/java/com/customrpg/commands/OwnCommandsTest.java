package com.customrpg.commands;

import com.customrpg.CustomRPG;
import org.bukkit.Server;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.*;

import java.util.*;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OwnCommandsTest {
    private final CustomRPG plugin = mock(CustomRPG.class);
    private final Map<String, Command> known = new HashMap<>();
    private final PluginCommand quest = command(plugin), party = command(plugin);
    private final Player online = mock(Player.class);

    private static PluginCommand command(Plugin owner) {
        var command = mock(PluginCommand.class);
        when(command.getPlugin()).thenReturn(owner);
        return command;
    }
    @BeforeEach void ready() {
        var server = mock(Server.class); var map = mock(CommandMap.class); var about = mock(PluginDescriptionFile.class);
        when(plugin.getServer()).thenReturn(server);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("OwnCommandsTest"));
        when(plugin.getDescription()).thenReturn(about);
        when(about.getCommands()).thenReturn(Map.of("quest", Map.of(), "party", Map.of()));
        when(plugin.getCommand("quest")).thenReturn(quest);
        when(plugin.getCommand("party")).thenReturn(party);
        when(server.getCommandMap()).thenReturn(map);
        doReturn(List.of(online)).when(server).getOnlinePlayers();
        when(map.getKnownCommands()).thenReturn(known);
        known.put("quest", quest); known.put("quests", quest); known.put("party", party);
    }
    private void started() { new OwnCommands(plugin).onLoad(mock(ServerLoadEvent.class)); }

    @Test void aNameTakenByAnotherPluginComesBackAndItsOtherNamesStay() {
        var stranger = mock(Plugin.class);
        when(stranger.getName()).thenReturn("BeautyQuests");
        var theirs = command(stranger);
        known.put("quest", theirs); known.put("quests", theirs); known.put("beautyquests:quest", theirs);
        started();
        assertSame(quest, known.get("quest"));
        assertSame(theirs, known.get("quests"), "an alias of ours is their main command");
        assertSame(theirs, known.get("beautyquests:quest"));
        verify(online).updateCommands();
    }
    @Test void nothingHappensWithoutAClash() {
        started();
        assertSame(quest, known.get("quest"));
        verify(online, never()).updateCommands();
    }
    @Test void anAliasOfTheOwnerStays() {
        var alias = mock(FormattedCommandAlias.class);
        known.put("party", alias);
        started();
        assertSame(alias, known.get("party"));
    }
}
