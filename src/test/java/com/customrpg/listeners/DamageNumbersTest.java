package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.testing.TestItems;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.*;

import java.util.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DamageNumbersTest {
    final List<TextDisplay> shown = new ArrayList<>();
    CustomRPG plugin; DamageNumbers numbers; Player source; World world;

    @BeforeEach @SuppressWarnings("unchecked") void setup() {
        plugin = mock(CustomRPG.class); Server server = mock(Server.class); CombatBalance balance = mock(CombatBalance.class); world = mock(World.class); source = mock(Player.class);
        when(plugin.getServer()).thenReturn(server); when(plugin.getCombatBalance()).thenReturn(balance); when(balance.swingSecond(any())).thenReturn(100.0);
        BukkitScheduler scheduler = mock(BukkitScheduler.class); when(server.getScheduler()).thenReturn(scheduler);
        var data = TestItems.container(); when(source.getPersistentDataContainer()).thenReturn(data);
        when(source.getUniqueId()).thenReturn(UUID.randomUUID()); when(source.isOnline()).thenReturn(true); when(source.getWorld()).thenReturn(world);
        when(world.spawn(any(Location.class), eq(TextDisplay.class), any(Consumer.class))).thenAnswer(call -> {
            TextDisplay body = mock(TextDisplay.class); var tags = TestItems.container(); when(body.getPersistentDataContainer()).thenReturn(tags);
            call.<Consumer<TextDisplay>>getArgument(2).accept(body); shown.add(body);
            return body;
        });
        numbers = new DamageNumbers(plugin);
    }
    private Zombie zombie() {
        Zombie zombie = mock(Zombie.class); when(zombie.getUniqueId()).thenReturn(UUID.randomUUID()); when(zombie.getWorld()).thenReturn(world);
        when(zombie.getLocation()).thenAnswer(call -> new Location(world, 0, 64, 0)); when(zombie.getHeight()).thenReturn(1.9);
        var data = TestItems.container(); when(zombie.getPersistentDataContainer()).thenReturn(data);
        return zombie;
    }
    private void hit(LivingEntity target, double damage) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        when(event.getDamager()).thenReturn(source); when(event.getEntity()).thenReturn(target); when(event.getFinalDamage()).thenReturn(damage); when(event.getDamage()).thenReturn(damage);
        numbers.onHit(event);
    }
    private void ticks(int count) { for (int i = 0; i < count; i++) numbers.tick(); }

    @Test void hitsOfOneMomentBecomeOneNumberPerTarget() {
        Zombie one = zombie(), two = zombie(); hit(one, 10); hit(one, 15); hit(two, 7); ticks(1); hit(one, 5); assertTrue(shown.isEmpty());
        ticks(5); assertEquals(2, shown.size()); verify(source, times(2)).showEntity(eq(plugin), any()); shown.forEach(body -> verify(body).setVisibleByDefault(false));
        ticks(30); shown.forEach(body -> verify(body).remove());
    }
    @Test void whoDoesNotWantNumbersSeesNone() {
        assertFalse(numbers.toggle(source)); hit(zombie(), 10); ticks(6); assertTrue(shown.isEmpty());
        assertTrue(numbers.toggle(source)); hit(zombie(), 10); ticks(6); assertEquals(1, shown.size());
    }
    @Test void aCrowdDoesNotFloodTheScreen() { for (int i = 0; i < 40; i++) hit(zombie(), 5); ticks(6); assertEquals(16, shown.size()); }
    @Test void stoppingRemovesEverything() { hit(zombie(), 5); ticks(6); numbers.shutdown(); verify(shown.getFirst()).remove(); }
    @Test void numbersAreShort() {
        assertEquals("3.5", DamageNumbers.format(3.46)); assertEquals("12", DamageNumbers.format(12.4)); assertEquals("9999", DamageNumbers.format(9999)); assertEquals("1.2萬", DamageNumbers.format(12_345));
    }
}
