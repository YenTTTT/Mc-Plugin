package com.customrpg.talents.series.light;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What light promises: three sigils make an area, the area knows who is in it, and the other skills use its lines. */
class LightSeriesTest {
    private static final double CLOSE = 1e-6;

    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.LIGHT, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 3);
        return arena;
    }
    private static String gauge(Arena arena) { return String.valueOf(arena.hub.of(TalentBranch.LIGHT).gauge(arena.player)); }
    private static double power(Arena arena, String talent) { return arena.tree.talent(talent).power(3); }
    private static void sound(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }
    private static Location at(Arena arena, double x, double y, double z) { return new Location(arena.world, x, y, z); }
    /** Throws a lance into the ground at a place. */
    private static void sigil(Arena arena, double x, double z) {
        double dx = x - arena.hero.at.getX(), dz = z - arena.hero.at.getZ(), far = Math.hypot(dx, dz);
        arena.look(Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(1.62, far)));
        assertTrue(arena.cast("light_lance"), () -> String.valueOf(arena.messages)); arena.tick(16);
    }
    /** A triangle around (0, 8) with the hero outside. */
    private static void triangle(Arena arena) { sigil(arena, -4, 5); sigil(arena, 4, 5); sigil(arena, 0, 12); assertEquals("§e§l聖域 3", gauge(arena)); }
    private static double struck(Arena arena, Player victim, Fighter attacker, double amount) {
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        var damage = new AtomicReference<>(amount);
        when(event.getDamage()).thenAnswer(call -> damage.get());
        doAnswer(call -> { damage.set(call.getArgument(0)); return null; }).when(event).setDamage(anyDouble());
        arena.hub.mitigate(event, victim, attacker.body, amount);
        return damage.get();
    }
    private static boolean falls(Arena arena, Fighter victim) { return !arena.hub.lastStand(mock(EntityDamageEvent.class), (Player) victim.body); }

    @Test void pointsMakeAnAreaOnlyWhenTheyReallySpanOne() {
        Arena arena = beginner();
        Location a = at(arena, 0, 64, 0), b = at(arena, 8, 64, 0), c = at(arena, 0, 67, 8);
        Zone zone = Zone.of(List.of(a, b, c));
        assertNotNull(zone);
        assertTrue(zone.holds(at(arena, 2, 64, 2), 0)); assertTrue(zone.holds(at(arena, 2, 66.5, 2), 0), "corners may stand at different heights");
        assertFalse(zone.holds(at(arena, 6, 64, 6), .3), "beyond the long side"); assertFalse(zone.holds(at(arena, 2, 75, 2), .3), "far above"); assertFalse(zone.holds(at(arena, 2, 58, 2), .3), "a cave below");
        assertTrue(zone.holds(at(arena, -.2, 64, 3), .3)); assertFalse(zone.holds(at(arena, -.2, 64, 3), 0));
        assertEquals(zone.corners().size(), Zone.of(List.of(c, b, a)).corners().size(), "the order does not matter");
        assertNull(Zone.of(List.of(a, b)));
        assertNull(Zone.of(List.of(a, b, at(arena, 4, 64, 0))), "all on one line");
        assertNull(Zone.of(List.of(a, b, at(arena, 4, 64, .3))), "nearly on one line");
        assertNull(Zone.of(List.of(a, a, a))); assertNull(Zone.of(List.of(a, a, b)));
        assertNull(Zone.of(List.of(a, b, at(arena, 0, 64, 25))), "too far away");
        assertNull(Zone.of(List.of(a, b, at(arena, 0, 80, 8))), "too high");
        assertEquals(4, Zone.of(List.of(a, b, c, at(arena, 8, 64, 8))).corners().size());
        assertEquals(3, Zone.of(List.of(a, b, c, at(arena, 2, 64, 2))).corners().size(), "a fourth point inside adds nothing");
        assertEquals(zone.corners(), Zone.of(List.of(at(arena, 40, 64, 0), a, b, c)).corners(), "a point out of reach does not spoil the others");
    }

    @Test void threeLancesIntoALoneBossEncloseIt() {
        Arena arena = beginner("light_lance");
        Fighter boss = arena.foe(0, 8); boss.boss = true; arena.lookAt(boss);
        for (int i = 0; i < 3; i++) {
            assertTrue(boss.taken(DamagePool.DOT) == 0, "nothing burns before the third");
            assertTrue(arena.cast("light_lance")); arena.tick(20);
        }
        assertEquals("§e§l聖域 3", gauge(arena));
        assertEquals(3 * power(arena, "light_lance"), boss.taken() - boss.taken(DamagePool.DOT), CLOSE);
        arena.tick(60);
        assertTrue(boss.taken(DamagePool.DOT) >= .14 * 3, "it burns inside: " + boss.taken(DamagePool.DOT));
        assertTrue(arena.hub.controls().incoming(boss.body) > 1.05, "and light shows its weak spots");
        // Further lances replace the oldest sigil and still keep it inside.
        for (int i = 0; i < 4; i++) { arena.cast("light_lance"); arena.tick(40); assertEquals("§e§l聖域 3", gauge(arena)); }
        double before = boss.taken(DamagePool.DOT); arena.tick(40);
        assertTrue(boss.taken(DamagePool.DOT) > before);
        sound(arena);
    }

    @Test void lightHelpsFriendsAndBurnsEnemiesOnlyInside() {
        Arena arena = beginner("light_lance");
        Fighter friend = arena.friend(0, 8), far = arena.friend(9, 2);
        triangle(arena);
        Fighter inside = arena.foe(1, 7), outside = arena.foe(7, 11);
        friend.health = far.health = 50;
        arena.tick(60);
        assertEquals(3, friend.healed, 1.01); assertEquals(0, far.healed);
        assertTrue(friend.hits.isEmpty() && far.hits.isEmpty());
        assertTrue(inside.taken(DamagePool.DOT) > .4); assertTrue(outside.hits.isEmpty());
        assertEquals(9.2, struck(arena, (Player) friend.body, inside, 10), CLOSE, "a little less damage inside");
        assertEquals(10, struck(arena, (Player) far.body, inside, 10), CLOSE);
        arena.tick(320);
        assertEquals("null", gauge(arena), "sigils burn out");
        inside.hits.clear(); arena.tick(40);
        assertTrue(inside.hits.isEmpty()); assertEquals(0, arena.recorder.models());
        sound(arena);
    }

    @Test void theOldestSigilGivesWayAndThePassiveAllowsAFourth() {
        Arena arena = beginner("light_lance");
        triangle(arena);
        Fighter left = arena.foe(-3, 5.4);
        sigil(arena, 8, 12);
        assertEquals("§e§l聖域 3", gauge(arena));
        left.hits.clear(); arena.tick(40);
        assertTrue(left.hits.isEmpty(), "the left corner was the oldest one");
        Arena grown = beginner("light_lance", "light_fourth");
        triangle(grown);
        Fighter corner = grown.foe(-3, 5.4), added = grown.foe(6, 10);
        grown.tick(40); assertTrue(added.hits.isEmpty());
        sigil(grown, 8, 12); grown.tick(40);
        assertEquals("§e§l聖域 4", gauge(grown));
        assertFalse(corner.hits.isEmpty()); assertFalse(added.hits.isEmpty());
        sound(arena); sound(grown);
    }

    @Test void ordinaryBlowsFillUpButNeverReplace() {
        Arena arena = beginner("light_mend");
        Fighter foe = arena.foe(0, 2);
        arena.basics(foe, 4); assertEquals("null", gauge(arena));
        arena.basics(foe, 1); assertEquals("§f聖印 1/3", gauge(arena));
        arena.basics(foe, 10); assertEquals("§e§l聖域 3", gauge(arena), "even one healing skill is enough to play with sigils");
        arena.basics(foe, 5); assertEquals("§e§l聖域 3", gauge(arena));
        Arena stranger = beginner();
        stranger.basics(stranger.foe(0, 2), 10);
        assertEquals("null", gauge(stranger));
        sound(arena);
    }

    @Test void thePillarCallsTheCornersWhenItFallsInside() {
        Arena arena = beginner("light_lance", "light_pillar");
        triangle(arena);
        Fighter boss = arena.foe(0, 8), corner = arena.foe(4, 5.2);
        arena.lookAt(boss);
        arena.tick(1); boss.hits.clear(); corner.hits.clear();
        assertTrue(arena.cast("light_pillar")); arena.tick(40);
        assertEquals(power(arena, "light_pillar") * 1.35, boss.taken() - boss.taken(DamagePool.DOT), CLOSE);
        assertEquals(power(arena, "light_pillar") * .6, corner.taken() - corner.taken(DamagePool.DOT), CLOSE);
        Arena plain = beginner("light_pillar");
        Fighter foe = plain.foe(0, 8); plain.lookAt(foe); plain.cast("light_pillar"); plain.tick(40);
        assertEquals(power(plain, "light_pillar"), foe.taken(), CLOSE);
        sound(arena);
    }

    @Test void bordersCutAndCrossingLinesHold() {
        Arena arena = beginner("light_lance", "light_edge");
        triangle(arena);
        Fighter crossed = arena.foe(0, 5), border = arena.foe(-2.4, 5), between = arena.foe(1.1, 6.6);
        arena.tick(1); arena.look(0, 5);
        for (Fighter f : arena.fighters) f.hits.clear();
        assertTrue(arena.cast("light_edge")); arena.tick(6);
        double k = power(arena, "light_edge");
        assertEquals(k * 1.4, crossed.taken(DamagePool.TALENT), CLOSE); assertTrue(arena.hub.controls().held(crossed.body));
        assertEquals(k * .6, border.taken(DamagePool.TALENT), CLOSE); assertFalse(arena.hub.controls().held(border.body));
        assertEquals(0, between.taken(DamagePool.TALENT), CLOSE);
        Arena alone = beginner("light_edge");
        alone.look(0, 8); alone.cast("light_edge"); alone.tick(8);
        assertEquals("§f聖印 1/3", gauge(alone), "without an area the line leaves a sigil at its end");
        sound(arena);
    }

    @Test void purgingPullsTheNetShutAndUsesTheSigilsUp() {
        Arena arena = beginner("light_lance", "light_purge");
        Fighter friend = arena.friend(.5, 8);
        triangle(arena);
        Fighter near = arena.foe(0, 8), side = arena.foe(-2.5, 6), outside = arena.foe(6, 9.5);
        arena.tick(1);
        for (Fighter f : arena.fighters) f.hits.clear();
        assertTrue(arena.cast("light_purge")); arena.tick(1);
        assertEquals("null", gauge(arena)); arena.tick(12);
        double most = Math.max(near.taken(DamagePool.TALENT), side.taken(DamagePool.TALENT)), k = power(arena, "light_purge");
        assertTrue(most > k && most <= k * 1.2 + CLOSE, "a small net hurts more: " + most);
        assertEquals(most * .6, Math.min(near.taken(DamagePool.TALENT), side.taken(DamagePool.TALENT)), CLOSE);
        assertTrue(side.at.distance(at(arena, 0, 64, 7.33)) < 2.6, "dragged to the middle: " + side.at);
        assertTrue(outside.hits.isEmpty()); assertTrue(friend.hits.isEmpty());
        arena.messages.clear();
        assertFalse(arena.cast("light_purge"), "nothing left to pull"); assertFalse(arena.messages.isEmpty());
        sound(arena);
    }

    @Test void steppingGoesToTheAimedSigilAndServesEverybodyOnTheWay() {
        Arena arena = beginner("light_lance", "light_step");
        sigil(arena, 0, 12); sigil(arena, 9, 3);
        Fighter friend = arena.friend(.5, 4), foe = arena.foe(-.3, 7);
        friend.health = 50; arena.look(0, 5);
        assertTrue(arena.cast("light_step")); arena.tick(4);
        assertTrue(arena.hero.at.distance(at(arena, 0, 64, 12)) < 1, "arrived at " + arena.hero.at);
        assertEquals(power(arena, "light_step"), foe.taken(), CLOSE);
        assertEquals(6, friend.healed, CLOSE); assertTrue(friend.hits.isEmpty());
        // Sigils behind a wall cannot be reached; a short jump is always possible.
        arena.wall(-30, 8, 30, 8.6, 10); arena.hero.at = at(arena, 0, 64, 2); arena.hero.at.setYaw(90);
        sigil(arena, -9, 2); arena.look(0, 0);
        assertTrue(arena.cast("light_step")); arena.tick(4);
        assertTrue(arena.hero.at.getZ() < 8 && arena.hero.at.distance(at(arena, 0, 64, 2)) > 2, "not through the wall: " + arena.hero.at);
        sound(arena);
    }

    @Test void shieldsDazzleWhoeverStrikesThemThreeTimesAtMost() {
        Arena arena = beginner("light_aegis", "light_mend", "light_overflow");
        Fighter friend = arena.friend(2, 0), foe = arena.foe(2, 2);
        assertTrue(arena.cast("light_aegis"));
        assertEquals(12, friend.absorption, CLOSE); assertEquals(12, arena.hero.absorption, CLOSE);
        for (int i = 0; i < 6; i++) { struck(arena, (Player) friend.body, foe, 5); arena.tick(12); }
        assertEquals(power(arena, "light_aegis"), foe.taken(), CLOSE);
        assertEquals(.84, arena.hub.controls().outgoing(foe.body), CLOSE);
        arena.look(180, 0);
        assertTrue(arena.cast("light_mend")); arena.tick(12);
        assertEquals(22, arena.hero.absorption, CLOSE, "a full player keeps the healing as a shield");
        sound(arena);
    }

    @Test void somebodyFallingInsideIsCaughtOnceAndItCostsASigil() {
        Arena arena = beginner("light_lance", "light_catch");
        Fighter friend = arena.friend(0, 8), far = arena.friend(9, 2);
        triangle(arena);
        assertTrue(falls(arena, far)); assertFalse(falls(arena, friend));
        assertEquals(25, friend.health, CLOSE);
        arena.tick(1); assertEquals("§f聖印 2/3", gauge(arena));
        arena.hub.cancel(arena.player);
        triangle(arena);
        assertTrue(falls(arena, friend), "the long wait survives a cancel");
        arena.tick(2); sound(arena);
    }

    @Test void dawnGivesALoneBossTheWholePowerAndHoldsFriendsUp() {
        Arena arena = beginner("light_lance", "light_sanctuary");
        Fighter friend = arena.friend(1, 5), boss = arena.foe(0, 8);
        sigil(arena, -4, 5); sigil(arena, 4, 5);
        arena.lookAt(boss); arena.tick(1); boss.hits.clear();
        friend.health = 50;
        assertTrue(arena.cast("light_sanctuary")); arena.tick(LightVfx.Dawn.RISE + 1);
        assertEquals(12, friend.absorption, CLOSE); assertEquals("§e§l黎明", gauge(arena));
        assertFalse(falls(arena, friend)); assertTrue(falls(arena, friend), "everybody only once");
        arena.tick(170);
        assertEquals(6, boss.taken(DamagePool.ULTIMATE), .01);
        assertEquals("§e§l聖域 3", gauge(arena), "it leaves a triangle behind");
        assertTrue(friend.hits.isEmpty());
        sound(arena);
    }

    @Test void twoPlayersDrawTheirOwnLinesAndCancellingErasesOnlyOne() {
        Arena arena = beginner("light_lance");
        Fighter other = arena.friend(0, 16); Player second = (Player) other.body;
        arena.talents.getPlayerTalents(second).setTalentLevel("light_lance", 3);
        Fighter foe = arena.foe(0, 8);
        sigil(arena, -4, 5); sigil(arena, 4, 5);
        other.at.setYaw(180); other.at.setPitch(20);
        assertTrue(arena.hub.cast(second, arena.tree.talent("light_lance"), 3)); arena.tick(16);
        assertEquals("§f聖印 2/3", gauge(arena), "the sigils of two players do not join");
        assertEquals("§f聖印 1/3", arena.hub.of(TalentBranch.LIGHT).gauge(second));
        sigil(arena, 0, 12); foe.hits.clear(); arena.tick(40);
        assertFalse(foe.hits.isEmpty());
        arena.hub.cancel(arena.player); foe.hits.clear(); arena.tick(40);
        assertEquals("null", gauge(arena)); assertTrue(foe.hits.isEmpty());
        assertEquals("§f聖印 1/3", arena.hub.of(TalentBranch.LIGHT).gauge(second));
        arena.hub.cancel(second); arena.tick(40);
        assertEquals(0, arena.recorder.models());
        sound(arena);
    }
}
