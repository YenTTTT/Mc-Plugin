package com.customrpg.vfx;

import com.customrpg.CustomRPG;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.*;
import com.customrpg.vfx.VfxRuntime.Effect;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.player.*;
import org.bukkit.scheduler.*;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BukkitVfxServiceTest {
    CustomRPG plugin; Server server; World world; Player player; BukkitVfxService service;
    @BeforeEach void setup() {
        plugin = mock(CustomRPG.class); server = mock(Server.class); world = mock(World.class); player = mock(Player.class);
        UUID owner = UUID.randomUUID(), worldId = UUID.randomUUID();
        when(plugin.getServer()).thenReturn(server); when(server.getPlayer(owner)).thenReturn(player); when(server.getWorld(worldId)).thenReturn(world);
        when(world.getUID()).thenReturn(worldId); when(player.getUniqueId()).thenReturn(owner); when(player.getWorld()).thenReturn(world);
        when(player.isOnline()).thenReturn(true); when(player.getGameMode()).thenReturn(GameMode.SURVIVAL); when(player.canSee(player)).thenReturn(true);
        when(player.getLocation()).thenAnswer(call -> new Location(world, 0, 64, 0)); when(player.getEyeLocation()).thenAnswer(call -> new Location(world, 0, 65.6, 0));
        var data = com.customrpg.testing.TestItems.container(); when(player.getPersistentDataContainer()).thenReturn(data);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true); when(world.getMinHeight()).thenReturn(-64); when(world.getMaxHeight()).thenReturn(320);
        var scheduler = mock(BukkitScheduler.class); when(server.getScheduler()).thenReturn(scheduler);
        when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), eq(1L), eq(1L))).thenReturn(mock(BukkitTask.class));
        when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        service = new BukkitVfxService(plugin); service.start(); service.quality(player, VfxRuntime.Quality.HIGH);
    }
    private static Effect points(Paint... paints) {
        return new Effect() {
            public int duration() { return 30; }
            public void frame(int age, VfxRuntime.Canvas canvas) { for (Paint paint : paints) canvas.point(Layer.OUTLINE, paint, V.ZERO); }
        };
    }
    private UUID show(Effect effect, Mode mode) { return service.show(player, "test", player.getLocation(), new Vector(0, 0, 1), effect, mode, null, 0, VisualStage.SKILL); }

    @Test void particlesCarryTheRightDataAndPreviewsReachOnlyTheirOwner() {
        assertNotNull(show(points(Paint.dust(0xFF0000, 1), Paint.fade(1, 2, 1), Paint.spark(V.UP), Paint.moving(ParticleKind.FLAME, V.UP, .2)), Mode.PREVIEW));
        service.runtime().tick();
        verify(player).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d), eq(0d), eq(0d), isA(Particle.DustOptions.class));
        verify(player).spawnParticle(eq(Particle.DUST_COLOR_TRANSITION), any(Location.class), eq(1), eq(0d), eq(0d), eq(0d), eq(0d), isA(Particle.DustTransition.class));
        verify(player).spawnParticle(eq(Particle.CRIT), any(Location.class), eq(0), anyDouble(), anyDouble(), anyDouble(), eq(.12));
        verify(world, never()).getNearbyPlayers(any(Location.class), anyDouble());
    }
    @Test void aLivingBodyIsOnlyALookAndOnlyForItsViewer() {
        Zombie body = mock(Zombie.class); var data = com.customrpg.testing.TestItems.container(); List<Boolean> tagged = new ArrayList<>();
        when(body.getPersistentDataContainer()).thenReturn(data); when(body.isValid()).thenReturn(true); when(body.getWorld()).thenReturn(world);
        when(world.spawn(any(Location.class), eq(Zombie.class), eq(org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM), eq(false), any())).thenAnswer(call -> {
            call.<java.util.function.Consumer<Zombie>>getArgument(4).accept(body); tagged.add(com.customrpg.utils.ControlledSummons.is(body) && DisplayModels.tagged(body)); return body;
        });
        assertNotNull(show(new Effect() {
            public int duration() { return 5; }
            public void frame(int age, VfxRuntime.Canvas canvas) { canvas.model(0, Look.actor("zombie", age > 1, age > 1 ? 1 : 0), new V(0, 0, 2), 1); }
        }, Mode.PREVIEW));
        service.runtime().tick();
        assertEquals(List.of(true), tagged, "marked before anybody hears of it");
        verify(body).setAI(false); verify(body).setGravity(false); verify(body).setCollidable(false); verify(body).setInvulnerable(true); verify(body).setSilent(true); verify(body).setPersistent(false);
        verify(body).setShouldBurnInDay(false); verify(body).setVisibleByDefault(false); verify(player).showEntity(plugin, body);
        for (int i = 0; i < 3; i++) service.runtime().tick();
        verify(body).swingMainHand(); verify(body).setAggressive(true); verify(body, atLeastOnce()).teleport(any(Location.class));
        for (int i = 0; i < 3; i++) service.runtime().tick();
        verify(body).remove();
        assertTrue(Arrays.stream(Costume.values()).allMatch(one -> Costume.of(one.id) == one));
    }
    @Test void everyParticleKindCanBeSent() {
        var data = mock(org.bukkit.block.data.BlockData.class);
        List<Paint> paints = new ArrayList<>();
        for (ParticleKind kind : ParticleKind.values()) paints.add(kind == ParticleKind.TRAIL ? Paint.trail(0xFFFFFF, V.UP, 10) : kind.textured() ? Paint.textured(kind, "stone") : Paint.of(kind, 0x336699));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.createBlockData(anyString())).thenReturn(data); bukkit.when(() -> Bukkit.createBlockData(any(Material.class))).thenReturn(data);
            assertNotNull(show(points(paints.toArray(Paint[]::new)), Mode.PREVIEW));
            service.runtime().tick();
        }
        assertEquals(ParticleKind.values().length, service.runtime().stats().sent());
    }
    @Test void leavingOrTeleportingEndsEverythingOfThePlayer() {
        show(points(Paint.dust(1, 1)), Mode.PREVIEW); show(points(Paint.dust(1, 1)), Mode.COMBAT); assertEquals(2, service.runtime().stats().active());
        var teleport = mock(PlayerTeleportEvent.class); when(teleport.getPlayer()).thenReturn(player); service.teleport(teleport); assertEquals(0, service.runtime().stats().active());
        show(points(Paint.dust(1, 1)), Mode.PREVIEW); var quit = mock(PlayerQuitEvent.class); when(quit.getPlayer()).thenReturn(player); service.quit(quit);
        assertEquals(0, service.runtime().stats().active()); service.quality(player, VfxRuntime.Quality.LOW); service.quit(quit); assertEquals(VfxRuntime.Quality.LOW, service.quality(player), "the choice survives leaving");
    }
    @Test void aSkillThatMovesItsCasterKeepsItsEffects() {
        var talents = mock(com.customrpg.talents.runtime.TalentRuntimes.class); when(plugin.getTalentRuntimes()).thenReturn(talents); when(talents.moving(player)).thenReturn(true);
        show(points(Paint.dust(1, 1)), Mode.COMBAT);
        var teleport = mock(PlayerTeleportEvent.class); when(teleport.getPlayer()).thenReturn(player); service.teleport(teleport);
        assertEquals(1, service.runtime().stats().active());
    }
    @Test void otherWorldsAndUnloadedChunksShowNothingAndLoadNothing() {
        show(points(Paint.dust(1, 1)), Mode.PREVIEW);
        var other = mock(World.class); when(other.getUID()).thenReturn(UUID.randomUUID()); when(player.getWorld()).thenReturn(other);
        service.runtime().tick(); assertEquals(0, service.runtime().stats().active());
        when(player.getWorld()).thenReturn(world); when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);
        assertNull(show(points(Paint.dust(1, 1)), Mode.PREVIEW)); verify(world, never()).getChunkAt(anyInt(), anyInt());
    }
    @Test void previewsComeFromTheTalentItself() {
        var manager = mock(com.customrpg.managers.TalentManager.class); var hub = mock(com.customrpg.talents.runtime.TalentRuntimes.class); var talent = com.customrpg.talents.runtime.Arena.bundled(com.customrpg.talents.TalentBranch.FIRE).talent("fire_wave");
        when(plugin.getTalentManager()).thenReturn(manager); when(plugin.getTalentRuntimes()).thenReturn(hub); when(manager.findTalent("fire_wave")).thenReturn(talent);
        assertEquals(0, service.preview(player, "unknown")); assertEquals(0, service.preview(player, "fire_wave"));
        when(hub.preview(any(), eq("fire_wave"), anyLong())).thenReturn(new com.customrpg.talents.runtime.TalentRuntime.Preview(points(Paint.dust(1, 1)), com.customrpg.talents.runtime.TalentRuntime.Stand.AHEAD));
        assertEquals(30, service.preview(player, "fire_wave")); assertEquals(30, service.preview(player, "fire_wave")); assertEquals(1, service.runtime().stats().active()); service.stopPreview(player); assertEquals(0, service.runtime().stats().active());
    }
}
