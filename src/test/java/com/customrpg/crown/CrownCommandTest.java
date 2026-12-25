package com.customrpg.crown;

import com.customrpg.CustomRPG;
import org.bukkit.World;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CrownCommandTest {
    final CrownData data = CrownFiles.data(); final List<String> messages = new ArrayList<>();
    CrownModule crown; CrownWorld world; CrownCommand command; Player admin;

    @BeforeEach void setup() {
        crown = mock(CrownModule.class); world = mock(CrownWorld.class); admin = mock(Player.class);
        when(crown.data()).thenReturn(data); when(crown.world()).thenReturn(world); when(admin.hasPermission("customrpg.admin")).thenReturn(true);
        doAnswer(call -> messages.add(call.getArgument(0))).when(admin).sendMessage(anyString());
        command = new CrownCommand(mock(CustomRPG.class), crown);
    }
    private void run(CommandSender sender, String... words) { command.onCommand(sender, mock(Command.class), "crown", words); }
    private List<String> tab(String... words) { return command.onTabComplete(admin, mock(Command.class), "crown", words); }

    @Test void onlyAdministratorsGetThrough() {
        Player guest = mock(Player.class); run(guest, "reload"); verify(crown, never()).reload();
        assertTrue(command.onTabComplete(guest, mock(Command.class), "crown", new String[]{""}).isEmpty());
        run(admin, "reload"); verify(crown).reload();
    }
    @Test void brokenDataIsReportedAndTheOldStays() {
        doThrow(new IllegalArgumentException("story.yml: levels.mill")).when(crown).reload(); run(admin, "reload"); assertTrue(messages.getLast().contains("levels.mill"));
    }
    @Test void travelNeedsAKnownPlaceAndTheWorld() {
        run(admin, "tp", "mill"); verify(admin, never()).teleport(any(org.bukkit.Location.class));
        World map = mock(World.class); when(world.active()).thenReturn(true); when(world.world()).thenReturn(map);
        run(admin, "tp", "nowhere"); run(admin, "tp"); verify(admin, never()).teleport(any(org.bukkit.Location.class));
        run(admin, "tp", "mill"); verify(admin).teleport(argThat((org.bukkit.Location at) -> at.getWorld() == map));
    }
    @Test void featuresAddTheirOwnWords() {
        List<List<String>> seen = new ArrayList<>(); command.add("boss", "boss <id>", (sender, words) -> seen.add(words), words -> List.of("mill", "mine", "tree"));
        run(admin, "boss", "mill", "start"); assertEquals(List.of(List.of("mill", "start")), seen);
        assertEquals(List.of("boss"), tab("b")); assertEquals(List.of("mill", "mine"), tab("boss", "mi")); assertTrue(tab("what", "x").isEmpty());
        run(admin); assertTrue(messages.stream().anyMatch(line -> line.contains("boss <id>")));
    }
}
