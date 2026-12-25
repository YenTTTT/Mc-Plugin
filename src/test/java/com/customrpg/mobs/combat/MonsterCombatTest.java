package com.customrpg.mobs.combat;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MonsterCombatTest {
    private static final V CENTER = new V(0, Arena.FLOOR, 0);
    private final Arena arena = Arena.of(TalentBranch.FIRE);
    private final MonsterCombat combat = arena.combat;
    private Arena.Fighter monster(double x, double z) { return arena.monster(Husk.class, EntityType.HUSK, x, z); }

    @Test void shapesCoverWhatTheyDraw() {
        var circle = new Shape.Circle(CENTER, 3);
        assertTrue(circle.covers(2.9, 0)); assertFalse(circle.covers(2.5, 2.5));
        var ring = new Shape.Ring(CENTER, 2, 5);
        assertFalse(ring.covers(1, 0)); assertTrue(ring.covers(0, -4)); assertFalse(ring.covers(6, 0));
        var cone = new Shape.Cone(CENTER, new V(1, 0, 0), 6, 90);
        assertTrue(cone.covers(4.5, 3.5)); assertFalse(cone.covers(0, 5)); assertFalse(cone.covers(-3, 0));
        assertTrue(cone.covers(-.5, 0), "standing inside the monster is no escape");
        var lane = new Shape.Lane(CENTER, new V(0, 0, 2), 10, 2);
        assertTrue(lane.covers(.9, 9)); assertFalse(lane.covers(1.2, 5)); assertFalse(lane.covers(0, 10.5)); assertFalse(lane.covers(0, -1));
        for (Shape shape : List.of(circle, ring, cone, lane)) for (List<V> border : shape.borders()) for (V point : border)
            assertTrue(Math.hypot(point.x(), point.z()) <= shape.reach() + 1e-6);
        assertThrows(IllegalArgumentException.class, () -> new Shape.Cone(CENTER, V.UP, 5, 60));
        assertThrows(IllegalArgumentException.class, () -> new Shape.Ring(CENTER, 5, 4));
    }
    @Test void aWarningIsFollowedByTheHit() {
        var mob = monster(0, 4);
        var shape = new Shape.Cone(new V(0, Arena.FLOOR, 4), new V(0, 0, -1), 6, 80);
        combat.warn(mob.body, shape, 15, Theme.PLAIN);
        combat.act(mob.body).later(15, () -> combat.strikeAll(mob.body, shape, 1.5, hit -> {}));
        arena.tick(14);
        assertTrue(arena.hero.hits.isEmpty());
        assertTrue(arena.worstModels > 10, "the border is visible");
        arena.tick(1);
        assertEquals(1.5, arena.hero.taken(), 1e-6);
        arena.tick(10);
        assertEquals(0, arena.vfx.stats().active());
    }
    @Test void aStunBreaksTheWindUpOff() {
        var mob = monster(0, 4);
        List<Boolean> ends = new ArrayList<>();
        combat.act(mob.body).later(15, () -> combat.strike(mob.body, arena.player, 1)).onEnd(ends::add);
        arena.tick(5);
        arena.hub.controls().stun(arena.player, mob.body, 20);
        arena.tick(30);
        assertEquals(List.of(false), ends);
        assertTrue(arena.hero.hits.isEmpty());
        combat.act(mob.body).steadfast().later(5, () -> combat.strike(mob.body, arena.player, 1));
        arena.hub.controls().stun(arena.player, mob.body, 20);
        arena.tick(6);
        assertEquals(1, arena.hero.hits.size());
    }
    @Test void nothingHitsAfterDeath() {
        var mob = monster(0, 4);
        combat.act(mob.body).later(15, () -> combat.strike(mob.body, arena.player, 1));
        combat.wound(mob.body, arena.player, "poison", 2, 100);
        arena.tick(5);
        arena.kill(mob);
        arena.tick(60);
        assertTrue(arena.hero.hits.isEmpty());
    }
    @Test void woundsStartOverInsteadOfAddingUp() {
        var mob = monster(0, 4);
        combat.wound(mob.body, arena.player, "poison", 1, 100);
        arena.tick(20);
        combat.wound(mob.body, arena.player, "poison", 1, 100);
        arena.tick(200);
        assertEquals(1.2, arena.hero.taken(), 1e-6);
    }
    @Test void aChargeReportsEverybodyOnceAndStopsAtWalls() {
        var mob = monster(0, 6);
        List<Player> met = new ArrayList<>();
        boolean[] arrived = {false};
        combat.charge(mob.body, new Vector(0, 0, -1), 8, 10, 1, met::add, () -> arrived[0] = true);
        arena.tick(14);
        assertEquals(List.of(arena.player), met);
        assertTrue(arrived[0]);
        var blocked = monster(10, 6);
        arena.wall(8, 2, 12, 3, 3);
        combat.charge(blocked.body, new Vector(0, 0, -1), 8, 10, 1, met::add, () -> {});
        arena.tick(14);
        assertTrue(blocked.at.getZ() > 3, "stopped in front of the wall, was " + blocked.at.getZ());
    }
    @Test void aLeapLandsWhereItWasAimed() {
        var mob = monster(0, 8);
        boolean[] landed = {false};
        combat.leap(mob.body, new Location(arena.world, 0, Arena.FLOOR, 2), 16, () -> landed[0] = true);
        arena.tick(20);
        assertTrue(landed[0]);
        assertEquals(2, mob.at.getZ(), 1);
    }
    @Test void missilesHitOnceAndCanBeDodged() {
        var mob = monster(0, 10);
        int[] hits = {0}, walls = {0};
        combat.launch(new Location(arena.world, 0, Arena.FLOOR + 1.2, 9), new Vector(0, 0, -.6)).onHit((m, p) -> { hits[0]++; return false; }).life(40);
        arena.tick(30);
        assertEquals(1, hits[0]);
        combat.launch(new Location(arena.world, 2.5, Arena.FLOOR + 1.2, 9), new Vector(0, 0, -.6)).onHit((m, p) -> { hits[0]++; return true; }).life(40);
        arena.tick(30);
        assertEquals(1, hits[0]);
        arena.wall(-2, 4, 2, 5, 3);
        combat.launch(new Location(arena.world, 0, Arena.FLOOR + 1.2, 9), new Vector(0, 0, -2.2)).onHit((m, p) -> { hits[0]++; return true; }).onWall(at -> walls[0]++);
        arena.tick(10);
        assertEquals(1, hits[0]); assertEquals(1, walls[0]);
        assertFalse(mob.dead());
    }
    @Test void whoIsLeftAloneIsNeitherPickedNorHurt() {
        var mob = monster(0, 4);
        assertEquals(arena.player, combat.target(mob.body, 10));
        combat.wound(mob.body, arena.player, "poison", 2, 100);
        combat.spare(arena.player::equals);
        assertFalse(combat.fair(arena.player));
        assertNull(combat.target(mob.body, 10));
        combat.strike(mob.body, arena.player, 1);
        combat.strikeAll(mob.body, new Shape.Circle(CENTER, 5), 1, hit -> fail("nobody is struck"));
        assertFalse(combat.stun(arena.player, 20));
        arena.tick(60);
        assertTrue(arena.hero.hits.isEmpty(), "The poison of before stops as well");
        assertTrue(bite(mob.body).isCancelled());
        var arrow = org.mockito.Mockito.mock(Arrow.class);
        org.mockito.Mockito.when(arrow.getShooter()).thenReturn((Mob) mob.body);
        assertTrue(bite(arrow).isCancelled());
        assertFalse(bite(org.mockito.Mockito.mock(Player.class)).isCancelled(), "What players settle among themselves is their own affair");
        combat.spare(player -> false);
        assertFalse(bite(mob.body).isCancelled());
        combat.strike(mob.body, arena.player, 1);
        assertEquals(1, arena.hero.hits.size());
    }
    private org.bukkit.event.entity.EntityDamageByEntityEvent bite(Entity by) {
        var event = new org.bukkit.event.entity.EntityDamageByEntityEvent(by, arena.player, org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK, org.mockito.Mockito.mock(org.bukkit.damage.DamageSource.class), 1);
        combat.onBite(event);
        return event;
    }
    @Test void whoIsHiddenByASkillIsNotPickedButAnOldPreyStaysOne() {
        var mob = arena.foe(0, 4); var night = org.mockito.Mockito.mock(com.customrpg.talents.runtime.TalentRuntime.class); arena.hub.add(night);
        org.mockito.Mockito.when(night.overlooked(mob.body, arena.player)).thenReturn(true);
        assertNull(combat.target(mob.body, 10), "looks past the player");
        ((org.bukkit.entity.Mob) mob.body).setTarget(arena.player); assertSame(arena.player, combat.target(mob.body, 10));
    }
    @Test void townsShelterPlayers() {
        var mob = monster(0, 4);
        assertSame(arena.player, combat.target(mob.body, 10));
        assertNull(combat.target(mob.body, 2), "too far away");
        var zones = org.mockito.Mockito.mock(com.customrpg.managers.WorldZoneManager.class);
        org.mockito.Mockito.when(zones.isSafeZone(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(arena.plugin.getWorldZoneManager()).thenReturn(zones);
        assertNull(combat.target(mob.body, 10));
        assertTrue(combat.standing(arena.world, new Shape.Circle(CENTER, 3)).isEmpty());
        combat.strike(mob.body, arena.player, 1);
        assertFalse(combat.stun(arena.player, 20));
        assertTrue(arena.hero.hits.isEmpty());
    }
    /** -Dvfx.sheets=danger draws the warnings as pictures. */
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "vfx.sheets", matches = "danger")
    void sheets() {
        var theme = new Theme(0x7C8CFF, 0xE8ECFF, "deepslate");
        Map<String, Shape> shapes = Map.of("circle", new Shape.Circle(CENTER, 4), "ring", new Shape.Ring(CENTER, 2.5, 6),
                "cone", new Shape.Cone(CENTER, new V(0, 0, 1), 7, 80), "lane", new Shape.Lane(CENTER, new V(1, 0, 1), 10, 2.4));
        shapes.forEach((name, shape) -> {
            Arena stage = Arena.of(TalentBranch.FIRE);
            var mob = stage.monster(Husk.class, EntityType.HUSK, 0, 0);
            stage.hero.at.setX(3);
            stage.keepFrames = true;
            stage.combat.warn(mob.body, shape, 20, theme);
            stage.tick(26);
            stage.picture("danger", name, "", 2, 8, 14, 19, 21, 23);
            stage.picture("danger", name, "top", 2, 8, 14, 19, 21, 23);
        });
    }
}
