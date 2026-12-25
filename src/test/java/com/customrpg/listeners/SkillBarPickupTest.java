package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.items.ItemRefs;
import com.customrpg.managers.SkillBarManager;
import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** A weapon from the ground has to end up where it can be held. */
class SkillBarPickupTest {
    private final CustomRPG plugin = mock(CustomRPG.class);
    private final Player player = mock(Player.class);
    private final ItemStack[] bag = TestItems.bag(player);
    private final List<Runnable> next = new ArrayList<>();
    private final SkillBarManager keys = new SkillBarManager();
    private final ItemStack sword = TestItems.of(Material.IRON_SWORD, 1);

    @BeforeEach void setup() {
        var server = mock(Server.class);
        var clock = mock(BukkitScheduler.class);
        when(plugin.getServer()).thenReturn(server);
        when(server.getScheduler()).thenReturn(clock);
        when(clock.runTask(eq(plugin), any(Runnable.class))).thenAnswer(call -> { next.add(call.getArgument(1)); return null; });
        when(plugin.getSkillBarManager()).thenReturn(keys);
        var refs = new ItemRefs(plugin);
        when(plugin.getItemRefs()).thenReturn(refs);
        var data = TestItems.container();
        when(player.getPersistentDataContainer()).thenReturn(data);
        when(player.isOnline()).thenReturn(true);
        var inventory = player.getInventory();
        when(inventory.getItem(anyInt())).thenAnswer(call -> bag[call.<Integer>getArgument(0)]);
        doAnswer(call -> { bag[call.<Integer>getArgument(0)] = call.getArgument(1); return null; }).when(inventory).setItem(anyInt(), any());
        sword.editMeta(meta -> meta.setMaxStackSize(1));
    }
    /** The server puts it into the first free place after the event. */
    private void pick() {
        var lying = mock(Item.class);
        when(lying.getItemStack()).thenReturn(sword);
        new SkillBarListener(plugin, keys).onPickup(new EntityPickupItemEvent(player, lying, 0));
        bag[0] = sword;
        next.forEach(Runnable::run);
    }
    @Test void itMovesOffTheKeys() {
        pick();
        assertNull(bag[0]);
        assertSame(sword, bag[5]);
    }
    @Test void itStaysForThoseWhoHaveTheKeysOff() {
        keys.disable(player);
        pick();
        assertSame(sword, bag[0]);
        assertTrue(next.isEmpty());
    }
}
