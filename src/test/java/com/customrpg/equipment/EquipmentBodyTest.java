package com.customrpg.equipment;

import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.managers.*;
import org.bukkit.Server;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What is worn changes the body itself: how much health there is, and how quickly mana comes back. */
class EquipmentBodyTest {
    @TempDir Path home;
    private Dresser d;
    private ManaManager mana;
    private Runnable second;
    private final double[] most = {20};

    @BeforeEach void start() throws Exception {
        d = new Dresser(home, 60);
        Server server = mock(Server.class); BukkitScheduler clock = mock(BukkitScheduler.class);
        when(d.plugin.getServer()).thenReturn(server); when(server.getScheduler()).thenReturn(clock);
        doReturn(List.of(d.player)).when(server).getOnlinePlayers();
        when(clock.runTaskTimer(any(), any(Runnable.class), eq(20L), eq(20L))).thenAnswer(call -> { second = call.getArgument(1); return null; });
        var real = spy(new PlayerStatsManager(d.plugin)); doReturn(d.stats).when(real).getStats(any(Player.class));
        when(d.plugin.getPlayerStatsManager()).thenReturn(real);
        var health = mock(AttributeInstance.class); when(health.getValue()).thenAnswer(call -> most[0]);
        doAnswer(call -> { most[0] = call.getArgument(0); return null; }).when(health).setBaseValue(anyDouble());
        when(d.player.getAttribute(Attribute.MAX_HEALTH)).thenReturn(health);
        mana = new ManaManager(d.plugin, real);
        d.equipment.changed(d.player);
    }
    @AfterEach void end() { EquipmentItems.blank = ItemStack::new; }

    private double aSecond() { d.stats.setCurrentMana(0); second.run(); return d.stats.getCurrentMana(); }

    @Test void theCharmBringsManaBackFaster() {
        double before = aSecond(), more = d.equipment.createEquipment("roadside_charm").getPassive().value("mana");
        // It also adds some spirit, and that brings mana back as well.
        d.dress("roadside_charm"); int spirit = d.stats.getEquipmentSpirit(); assertTrue(spirit > 0);
        assertEquals(before + more + InitialBalanceModel.manaRegen(60, spirit) - InitialBalanceModel.manaRegen(60, 0), aSecond(), 1e-9);
        d.equipment.unequip(d.player, EquipmentSlot.BRACELET); assertEquals(before, aSecond(), 1e-9);
    }
    @Test void twoPiecesOfTheGuardGiveHealth() {
        var pieces = d.equipment.sets().get("crypt").members();
        d.dress(pieces.get(0)); assertEquals(own(), most[0], 1e-9);
        d.dress(pieces.get(1)); assertEquals(own() * 1.03, most[0], 1e-9);
        d.equipment.unequip(d.player, EquipmentSlot.HELMET); assertEquals(own(), most[0], 1e-9);
    }
    private double own() { return InitialBalanceModel.playerHealth(60, d.stats.getTotalVitality(), 0); }
}
