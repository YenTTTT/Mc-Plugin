package com.customrpg.crafting;

import com.customrpg.balance.CombatBalance;
import org.bukkit.inventory.*;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PotionTest {
    @TempDir Path folder;
    private CraftStage stage;
    private final AtomicLong clock = new AtomicLong(1_000_000);
    private PotionManager potions;
    private CombatBalance balance;
    private double health = 10;

    @BeforeEach void build() {
        stage = new CraftStage(folder);
        potions = new PotionManager(stage.plugin, stage.module.potions().catalog(), stage.module.items(), stage.module.potions().items(), clock::get);
        balance = mock(CombatBalance.class);
        when(balance.healPotion(any(), anyDouble())).thenAnswer(call -> { double healed = Math.min(call.<Double>getArgument(1), 100 - health); health += healed; return healed; });
        when(stage.plugin.getCombatBalance()).thenReturn(balance);
        when(stage.player.getHealth()).thenAnswer(call -> health);
        when(stage.player.getMaxHealth()).thenReturn(100.0);
        stage.stats.setCurrentMana(0);
    }
    private PlayerItemConsumeEvent drink(String id) {
        var event = new PlayerItemConsumeEvent(stage.player, stage.module.potions().items().create(id, 3), EquipmentSlot.HAND);
        potions.beforeDrink(event);
        potions.afterDrink(event);
        return event;
    }
    @Test void healthAndManaShareOneCooldown() {
        assertFalse(drink("health_crude").isCancelled());
        assertEquals(50, health);
        assertTrue(drink("mana_crude").isCancelled());
        assertEquals(0, stage.stats.getCurrentMana());
        clock.addAndGet(15_000);
        assertFalse(drink("mana_crude").isCancelled());
        assertEquals(30, stage.stats.getCurrentMana(), 1e-9);
    }
    @Test void theBottleOfBogMistAlsoStrengthensMana() {
        var gear = mock(com.customrpg.equipment.effect.GearEffects.class); when(gear.draught(stage.player)).thenReturn(1.15); when(stage.plugin.getGearEffects()).thenReturn(gear);
        drink("mana_crude"); assertEquals(34.5, stage.stats.getCurrentMana(), 1e-9);
    }
    @Test void aFullBodyKeepsItsBottle() {
        health = 100;
        assertTrue(drink("health_elixir").isCancelled());
        health = 10;
        assertFalse(drink("health_elixir").isCancelled(), "A refusal starts no cooldown");
    }
    @Test void whatAnotherPluginForbidsChangesNothing() {
        var event = new PlayerItemConsumeEvent(stage.player, stage.module.potions().items().create("health_crude", 1), EquipmentSlot.HAND);
        potions.beforeDrink(event);
        event.setCancelled(true);
        potions.afterDrink(event);
        assertEquals(10, health);
        assertFalse(drink("health_crude").isCancelled());
    }
    @Test void aClockThatWasSetBackLocksNobodyOut() {
        drink("health_crude");
        clock.addAndGet(-900_000);
        assertFalse(drink("health_crude").isCancelled());
    }
    @Test void drinksGiveTheirStates() {
        assertFalse(drink("bell_water").isCancelled());
        verify(stage.player, times(2)).addPotionEffect(any());
        assertTrue(drink("martha_ale").isCancelled(), "They share the cooldown");
    }
    @Test void missingDataAndPlainWaterAreLeftAlone() {
        when(stage.plugin.getPlayerStatsManager().isDataAvailable(stage.player)).thenReturn(false);
        assertTrue(drink("health_crude").isCancelled());
        var water = new PlayerItemConsumeEvent(stage.player, com.customrpg.testing.TestItems.of(org.bukkit.Material.POTION, 1), EquipmentSlot.HAND);
        potions.beforeDrink(water);
        assertFalse(water.isCancelled());
    }
}
