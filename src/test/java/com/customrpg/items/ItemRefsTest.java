package com.customrpg.items;

import com.customrpg.CustomRPG;
import com.customrpg.managers.SkillBarManager;
import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;

import java.util.Arrays;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The skill keys take the first five places of the bar, so nothing one needs in the hand may stay there. */
class ItemRefsTest {
    private final Player player = mock(Player.class);
    private final ItemStack[] bag = TestItems.bag(player);
    private final PersistentDataContainer data = mock(PersistentDataContainer.class);
    private ItemRefs items;

    @BeforeEach void setup() {
        var plugin = mock(CustomRPG.class);
        when(plugin.getSkillBarManager()).thenReturn(new SkillBarManager());
        when(player.getPersistentDataContainer()).thenReturn(data);
        var inventory = player.getInventory();
        when(inventory.getItem(anyInt())).thenAnswer(call -> bag[call.<Integer>getArgument(0)]);
        doAnswer(call -> { bag[call.<Integer>getArgument(0)] = call.getArgument(1); return null; }).when(inventory).setItem(anyInt(), any());
        items = new ItemRefs(plugin);
    }
    private static ItemStack sword() {
        ItemStack item = TestItems.of(Material.IRON_SWORD, 1);
        item.editMeta(meta -> meta.setMaxStackSize(1));
        return item;
    }
    @Test void theFirstWeaponLandsWhereItCanBeHeld() {
        items.give(player, sword());
        assertNull(bag[0]);
        assertEquals(Material.IRON_SWORD, bag[5].getType());
    }
    @Test void nothingIsPushedAsideWhenTheBarIsFull() {
        for (int slot = 5; slot < 9; slot++) bag[slot] = sword();
        ItemStack fresh = sword();
        items.give(player, fresh);
        assertSame(fresh, bag[0]);
    }
    @Test void whoHasTheKeysOffKeepsTheVanillaBar() {
        when(data.get(any(NamespacedKey.class), any())).thenReturn((byte) 0);
        items.give(player, sword());
        assertEquals(Material.IRON_SWORD, bag[0].getType());
    }
    /** Somebody who falls in the last moment of a fight is paid like the others. Their bag is emptied when they stand up. */
    @Test void theDeadFindTheirShareWhereTheyFellUnlessTheyKeepTheirBag() {
        var world = mock(World.class);
        when(player.getWorld()).thenReturn(world);
        when(player.isDead()).thenReturn(true);
        var lying = mock(Item.class);
        when(world.dropItem(any(), any())).thenReturn(lying);
        new ItemRefs(mock(CustomRPG.class), any -> false).give(player, TestItems.of(Material.EMERALD, 3));
        assertTrue(Arrays.stream(bag).allMatch(Objects::isNull));
        verify(lying).setOwner(player.getUniqueId());
        new ItemRefs(mock(CustomRPG.class), any -> true).give(player, TestItems.of(Material.EMERALD, 3));
        assertEquals(1, Arrays.stream(bag).filter(Objects::nonNull).count());
        verify(world, times(1)).dropItem(any(), any());
    }
}
