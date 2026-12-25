package com.customrpg.balance;

import com.customrpg.CustomRPG;
import com.customrpg.equipment.EquipmentManager;
import com.customrpg.managers.*;
import com.customrpg.players.PlayerStats;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * The server counts what a new item in the hand does to the pace of swings in the next tick of the player, and tasks of
 * plugins run before that. Whoever asks too early sets the pace of a sword on top of that of an empty hand.
 */
class BalanceItemRefreshTest {
    private final CustomRPG plugin = mock(CustomRPG.class);
    private final Server server = mock(Server.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final EquipmentManager equipment = mock(EquipmentManager.class);
    private final Player player = mock(Player.class);
    private final EntityPickupItemEvent pickup = mock(EntityPickupItemEvent.class);
    private final BalanceItemRefresh refresh = new BalanceItemRefresh(plugin);
    private final TreeMap<Integer, List<Runnable>> later = new TreeMap<>();
    private int tick;

    @BeforeEach void setup() {
        PlayerStatsManager stats = mock(PlayerStatsManager.class);
        when(plugin.getServer()).thenReturn(server); when(server.getScheduler()).thenReturn(scheduler); when(server.getCurrentTick()).thenAnswer(call -> tick);
        when(scheduler.runTaskLater(any(), any(Runnable.class), anyLong())).thenAnswer(call -> { later.computeIfAbsent(tick + call.<Long>getArgument(2).intValue(), at -> new ArrayList<>()).add(call.getArgument(1)); return null; });
        when(plugin.getPlayerStatsManager()).thenReturn(stats); when(stats.getStats(player)).thenReturn(mock(PlayerStats.class)); when(stats.isDataAvailable(player)).thenReturn(true);
        when(plugin.getEquipmentManager()).thenReturn(equipment); when(plugin.getWeaponManager()).thenReturn(mock(WeaponManager.class));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.isOnline()).thenReturn(true);
        when(pickup.getEntity()).thenReturn(player);
    }
    private void next() { tick++; List<Runnable> due = later.remove(tick); if (due != null) due.forEach(Runnable::run); }
    private void looked(int times) { verify(equipment, times(times)).changed(player); }

    @Test void aWeaponFromTheGroundIsCountedByTheServerFirst() { refresh.pickup(pickup); next(); looked(0); next(); looked(1); }
    @Test void aWeaponInTheHandOfSomebodyWhoJoinsToo() {
        var event = mock(PlayerJoinEvent.class); when(event.getPlayer()).thenReturn(player);
        refresh.join(event); next(); looked(0); next(); looked(1);
    }
    @Test void anotherSlotCountsAtOnce() {
        var event = mock(PlayerItemHeldEvent.class); when(event.getPlayer()).thenReturn(player);
        refresh.held(event); var then = org.mockito.ArgumentCaptor.forClass(Runnable.class); verify(scheduler).runTask(eq(plugin), then.capture());
        verify(equipment, never()).lookAtHand(any()); then.getValue().run(); verify(equipment).lookAtHand(player);
    }
    /** Thrown away, given by a quest, taken by a command: twice a second somebody looks. */
    @Test void whateverElseEmptiesTheHandIsSeenSoon() {
        refresh.start(); var look = org.mockito.ArgumentCaptor.forClass(Runnable.class); verify(scheduler).runTaskTimer(eq(plugin), look.capture(), eq(10L), eq(10L));
        doReturn(List.of(player)).when(server).getOnlinePlayers(); look.getValue().run(); verify(equipment).lookAtHand(player);
        when(player.isDead()).thenReturn(true); look.getValue().run(); when(player.isDead()).thenReturn(false); when(plugin.getPlayerStatsManager().isDataAvailable(player)).thenReturn(false); look.getValue().run();
        verify(equipment, times(1)).lookAtHand(player);
    }
    @Test void aWholeChestPickedUpInOneTickIsReadOnce() {
        for (int i = 0; i < 27; i++) refresh.pickup(pickup);
        next(); next(); looked(1);
        refresh.pickup(pickup); next(); next(); looked(2);
    }
    /** The last thing that came into the hand has to be counted by the server as well. */
    @Test void whatFollowsATickLaterIsLookedAtAgain() {
        refresh.pickup(pickup); next(); refresh.pickup(pickup);
        next(); looked(1); next(); looked(2); next(); next(); looked(2);
    }
    @Test void whoeverLeftAndCameBackIsNotForgotten() {
        refresh.pickup(pickup); when(player.isOnline()).thenReturn(false); next(); next(); looked(0);
        when(player.isOnline()).thenReturn(true); refresh.pickup(pickup); next(); next(); looked(1);
    }
}
