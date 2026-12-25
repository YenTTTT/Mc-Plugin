package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.gui.ActionBar;
import com.customrpg.items.weapon.WeaponService;
import com.customrpg.items.weapon.art.WeaponArts;
import com.customrpg.players.PlayerStats;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Server;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The line above the hotbar: health, mana and the weapon, words of others in between, and a second press before everything else. */
class ManaDisplayManagerTest {
    private final CustomRPG plugin = mock(CustomRPG.class);
    private final PlayerStatsManager stats = mock(PlayerStatsManager.class);
    private final Player player = mock(Player.class);
    private final WeaponArts arts = mock(WeaponArts.class);
    private final List<String> shown = new ArrayList<>();
    private Runnable task;

    @BeforeEach void setUp() {
        var service = mock(WeaponService.class); when(service.arts()).thenReturn(arts); when(plugin.getWeaponService()).thenReturn(service);
        Server server = mock(Server.class); var scheduler = mock(org.bukkit.scheduler.BukkitScheduler.class); when(plugin.getServer()).thenReturn(server); when(server.getScheduler()).thenReturn(scheduler);
        when(scheduler.runTaskTimer(any(), any(Runnable.class), anyLong(), anyLong())).thenAnswer(call -> { task = call.getArgument(1); return null; });
        doReturn(List.of(player)).when(server).getOnlinePlayers();
        when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.getHealth()).thenReturn(80.0);
        var most = mock(AttributeInstance.class); when(most.getValue()).thenReturn(100.0); when(player.getAttribute(Attribute.MAX_HEALTH)).thenReturn(most);
        when(stats.getStats(player)).thenReturn(new PlayerStats());
        doAnswer(call -> shown.add(PlainTextComponentSerializer.plainText().serialize(call.getArgument(0)))).when(player).sendActionBar(any(Component.class));
        when(arts.line(player)).thenReturn(Component.text("右鍵　回音"));
    }
    private ManaDisplayManager open() { return new ManaDisplayManager(plugin, stats); }

    @Test void writesTwiceASecondAndAtOnceWhenASecondPressComesOrGoes() {
        open(); for (int i = 0; i < 10; i++) task.run();
        assertEquals(2, shown.size()); assertTrue(shown.getFirst().contains("❤ 80／100") && shown.getFirst().contains("右鍵　回音"), shown.getFirst());
        when(arts.offering(player)).thenReturn(true); task.run(); assertEquals(3, shown.size()); task.run(); assertEquals(3, shown.size());
        when(arts.offering(player)).thenReturn(false); task.run(); assertEquals(4, shown.size());
    }
    @Test void otherWordsStayUntilASecondPressIsOffered() {
        open(); ActionBar.say(player, Component.text("歡迎來到拾星村")); shown.clear(); for (int i = 0; i < 10; i++) task.run(); assertEquals(List.of(), shown);
        when(arts.offering(player)).thenReturn(true); task.run(); assertEquals(1, shown.size());
    }
    @Test void somebodyWithoutAWeaponSeesHealthAndMana() {
        when(arts.line(player)).thenReturn(null); open(); for (int i = 0; i < 5; i++) task.run(); assertEquals(1, shown.size()); assertFalse(shown.getFirst().contains("右鍵"));
    }
    @Test void whoLeavesIsForgotten() {
        var display = open(); ActionBar.say(player, Component.text("再見")); assertTrue(ActionBar.busy(player));
        var left = mock(PlayerQuitEvent.class); when(left.getPlayer()).thenReturn(player); display.onQuit(left); assertFalse(ActionBar.busy(player));
    }
}
