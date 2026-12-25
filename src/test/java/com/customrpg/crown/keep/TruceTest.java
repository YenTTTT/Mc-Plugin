package com.customrpg.crown.keep;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.managers.WorldZoneManager;
import com.customrpg.party.PartyService;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.*;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TruceTest {
    private final CustomRPG plugin = mock(CustomRPG.class, RETURNS_DEEP_STUBS);
    private final CrownModule crown = mock(CrownModule.class);
    private final CrownWorld story = mock(CrownWorld.class);
    private final World world = mock(World.class), elsewhere = mock(World.class);
    private final WorldZoneManager zones = mock(WorldZoneManager.class);
    private final PartyService parties = mock(PartyService.class);
    private final PluginManager events = mock(PluginManager.class);
    private final Truce truce = new Truce(plugin, crown);

    @BeforeEach void stage() {
        when(plugin.getServer().getPluginManager()).thenReturn(events);
        when(plugin.getWorldZoneManager()).thenReturn(zones);
        when(plugin.getParties()).thenReturn(parties);
        when(crown.world()).thenReturn(story);
        when(story.world()).thenReturn(world);
        when(story.is(world)).thenReturn(true);
        when(zones.isSafeZone(any())).thenAnswer(call -> call.<Location>getArgument(0).getX() < 100);
    }
    private Player player(World where, double x) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(where);
        when(player.getLocation()).thenReturn(new Location(where, x, 70, 0));
        return player;
    }
    private boolean refused(Entity by, Entity victim) {
        var event = mock(EntityDamageByEntityEvent.class);
        when(event.getDamager()).thenReturn(by);
        when(event.getEntity()).thenReturn(victim);
        truce.onHit(event);
        return mockingDetails(event).getInvocations().stream().anyMatch(call -> call.getMethod().getName().equals("setCancelled"));
    }

    @SuppressWarnings("deprecation")
    @Test void theStoryWorldIsPeacefulUntilItsOwnerSaysOtherwise() {
        truce.start();
        verify(world).setPVP(false);
        verify(events, never()).registerEvents(any(), any());
        when(story.enabled("pvp", false)).thenReturn(true);
        truce.start();
        verify(world).setPVP(true);
        verify(events).registerEvents(truce, plugin);
    }
    @Test void aTownProtectsWhoeverStandsInItAndWhoeverIsShotAtFromIt() {
        Player resident = player(world, 10), wanderer = player(world, 500), robber = player(world, 510);
        assertTrue(refused(robber, resident), "somebody in a town was hit");
        assertTrue(refused(resident, wanderer), "somebody shot out of a town");
        assertFalse(refused(robber, wanderer), "two in the wild");
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(robber);
        assertTrue(refused(arrow, resident), "an arrow into a town");
        assertFalse(refused(mock(Zombie.class), resident), "monsters are not bound by it");
    }
    @Test void aPartyDoesNotHurtItself() {
        Player one = player(world, 500), two = player(world, 505);
        when(parties.together(one, two)).thenReturn(true);
        assertTrue(refused(one, two));
        assertFalse(refused(one, one), "one's own arrow still falls back on one");
    }
    @Test void otherWorldsKeepTheirOwnRules() {
        assertFalse(refused(player(elsewhere, 10), player(elsewhere, 12)));
    }
}
