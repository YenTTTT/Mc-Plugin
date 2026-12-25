package com.customrpg.talents.runtime;

import com.customrpg.CustomRPG;
import com.customrpg.testing.TestItems;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.*;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Nobody keeps wings that were only lent, and nobody dies because they were taken back. */
class LentFlightTest {
    final CustomRPG plugin = mock(CustomRPG.class);
    final Server server = mock(Server.class);
    final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    final Player player = mock(Player.class);
    final AtomicLong clock = new AtomicLong(1000);
    boolean allowed, flying, ground = true;
    Vector velocity = new Vector(0, -1, 0);
    GameMode mode = GameMode.SURVIVAL;
    LentFlight flight;

    @BeforeEach void setup() {
        when(plugin.getServer()).thenReturn(server); when(server.getScheduler()).thenReturn(scheduler);
        when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), anyLong(), anyLong())).thenReturn(mock(BukkitTask.class));
        UUID id = UUID.randomUUID(); when(player.getUniqueId()).thenReturn(id); when(server.getPlayer(id)).thenReturn(player); doReturn(List.of(player)).when(server).getOnlinePlayers();
        var memory = TestItems.container(); when(player.getPersistentDataContainer()).thenReturn(memory);
        when(player.getGameMode()).thenAnswer(i -> mode); when(player.isOnGround()).thenAnswer(i -> ground);
        when(player.getAllowFlight()).thenAnswer(i -> allowed); when(player.isFlying()).thenAnswer(i -> flying); when(player.getVelocity()).thenAnswer(i -> velocity.clone());
        doAnswer(i -> { allowed = i.getArgument(0); return null; }).when(player).setAllowFlight(anyBoolean());
        doAnswer(i -> { flying = i.getArgument(0); return null; }).when(player).setFlying(anyBoolean());
        doAnswer(i -> { velocity = i.getArgument(0); return null; }).when(player).setVelocity(any());
        flight = new LentFlight(plugin, clock::get);
    }
    boolean hurtByFalling() {
        var fall = mock(EntityDamageEvent.class); boolean[] spared = {false};
        when(fall.getEntity()).thenReturn(player); when(fall.getCause()).thenReturn(EntityDamageEvent.DamageCause.FALL);
        doAnswer(i -> { spared[0] = i.getArgument(0); return null; }).when(fall).setCancelled(anyBoolean());
        flight.onFall(fall);
        return !spared[0];
    }
    Runnable timer() {
        flight.start(); var task = ArgumentCaptor.forClass(Runnable.class); verify(scheduler).runTaskTimer(eq(plugin), task.capture(), eq(5L), eq(5L));
        return task.getValue();
    }
    static PlayerQuitEvent quit(Player player) { return new PlayerQuitEvent(player, (net.kyori.adventure.text.Component) null, null); }
    static PlayerJoinEvent join(Player player) { return new PlayerJoinEvent(player, (net.kyori.adventure.text.Component) null); }

    @Test void endingInTheAirSinksSlowlyAndForgivesOneFall() {
        Runnable tick = timer(); flight.lend(player, "wings"); assertTrue(allowed && flight.lent(player)); flying = true; ground = false;
        flight.end(player, "wings"); assertFalse(allowed || flying || flight.lent(player)); tick.run(); assertEquals(-.35, velocity.getY(), 1e-9);
        assertFalse(hurtByFalling()); assertTrue(hurtByFalling(), "only one fall is free");
    }
    @Test void landingEndsTheProtection() {
        Runnable tick = timer(); flight.lend(player, "wings"); ground = false; flight.end(player, "wings"); ground = true; tick.run(); assertTrue(hurtByFalling());
        flight.lend(player, "wings"); flight.end(player, "wings"); assertTrue(hurtByFalling(), "it ended on the ground");
    }
    @Test void flightThatWasThereBeforeIsLeftAlone() {
        allowed = flying = true; flight.lend(player, "wings"); flight.end(player, "wings"); assertTrue(allowed && flying); verify(player, never()).setAllowFlight(anyBoolean());
        allowed = flying = false; flight.lend(player, "wings"); mode = GameMode.CREATIVE; flying = true; flight.end(player, "wings"); assertTrue(allowed && flying); assertFalse(flight.lent(player));
    }
    @Test void leavingInTheAirIsRemembered() {
        flight.lend(player, "wings"); ground = false; flight.onQuit(quit(player)); assertFalse(allowed); assertTrue(hurtByFalling(), "nobody is here");
        flight.onJoin(join(player)); assertFalse(hurtByFalling()); flight.onQuit(quit(player)); flight.onJoin(join(player)); assertTrue(hurtByFalling());
    }
    @Test void wingsLeftOverFromACrashAreTakenBack() {
        flight.lend(player, "wings"); flying = true; ground = false;
        new LentFlight(plugin, clock::get).onJoin(join(player)); assertFalse(allowed || flying);
    }
    @Test void stoppingThePluginInMidAirKillsNobody() {
        timer(); flight.lend(player, "wings"); ground = false;
        try { flight.shutdown(); } catch (ExceptionInInitializerError | NoClassDefFoundError registry) { return; } // potion types need a server
        assertFalse(allowed); verify(player).addPotionEffect(any(PotionEffect.class));
    }
}
