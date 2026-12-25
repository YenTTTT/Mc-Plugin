package com.customrpg.items;

import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;

import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PurseTest {
    final Player player = mock(Player.class); final ItemStack[] bag = TestItems.bag(player);
    private int count(Material type) { return Stream.of(bag).filter(Objects::nonNull).filter(item -> item.getType() == type).mapToInt(ItemStack::getAmount).sum(); }

    @Test void singleEmeraldsGoBeforeBlocks() {
        bag[3] = TestItems.of(Material.EMERALD, 10); bag[5] = TestItems.of(Material.EMERALD, 7); bag[9] = TestItems.of(Material.EMERALD_BLOCK, 2); assertEquals(35, Purse.of(player));
        assertTrue(Purse.pay(player, 12)); assertEquals(5, count(Material.EMERALD)); assertEquals(2, count(Material.EMERALD_BLOCK)); assertNull(bag[3]);
    }
    @Test void aPriceThatCannotBePaidTakesNothing() {
        bag[0] = TestItems.of(Material.EMERALD, 3); bag[1] = TestItems.of(Material.EMERALD_BLOCK, 1); assertFalse(Purse.pay(player, 13)); assertEquals(12, Purse.of(player)); assertTrue(Purse.pay(player, 0));
    }
    @Test void aBlockGivesItsChangeBack() {
        try (var made = mockConstruction(ItemStack.class, (item, context) -> { when(item.getType()).thenReturn((Material) context.arguments().get(0)); when(item.getAmount()).thenReturn((Integer) context.arguments().get(1)); })) {
            bag[0] = TestItems.of(Material.EMERALD, 2); bag[1] = TestItems.of(Material.EMERALD_BLOCK, 3); assertTrue(Purse.pay(player, 13));
            assertEquals(1, count(Material.EMERALD_BLOCK)); assertEquals(7, count(Material.EMERALD)); assertEquals(16, Purse.of(player));
        }
    }
    @Test void namedEmeraldsAreNoMoney() {
        ItemStack relic = TestItems.of(Material.EMERALD, 5); relic.getItemMeta(); bag[0] = relic; assertEquals(0, Purse.of(player)); assertFalse(Purse.pay(player, 1));
    }
}
