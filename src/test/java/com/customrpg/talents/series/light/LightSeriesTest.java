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

    private static final int SAFE = 50, LIGHT = 160;
    private static Arena sunrise(String... more) {
        List<String> known = new ArrayList<>(List.of("light_daybreak")); known.addAll(List.of(more));
        return beginner(known.toArray(String[]::new));
    }
    private static void swings(Arena arena, Fighter who, Fighter foe, int times, int pause) { for (int i = 0; i < times; i++) { arena.hub.basicHit((Player) who.body, foe.body, 20); arena.tick(pause); } }

    @Test void whoFellStandsUpBesideTheCasterAndIsSafeForAMoment() {
        Arena arena = sunrise();
        Fighter one = arena.friend(6, 0), two = arena.friend(-3, 9), far = arena.friend(40, 0), foe = arena.foe(0, 3);
        for (Fighter friend : List.of(one, two, far)) arena.fall(friend);
        assertTrue(arena.cast("light_daybreak")); arena.tick(LightVfx.Sunrise.RISE + 6);
        for (Fighter friend : List.of(one, two)) {
            assertFalse(friend.dead()); assertEquals(40, friend.health, CLOSE);
            assertTrue(friend.at.distance(arena.hero.at) < 4, "beside the caster: " + friend.at);
            assertEquals(0, struck(arena, (Player) friend.body, foe, 30), CLOSE);
        }
        assertTrue(one.at.distance(two.at) > 1, "everybody has a place of their own");
        assertTrue(far.dead());
        arena.tick(SAFE);
        assertEquals(30, struck(arena, (Player) one.body, foe, 30), CLOSE);
        assertEquals("§e光刃 6", arena.hub.of(TalentBranch.LIGHT).gauge((Player) one.body), "the raised carry light as well");
        sound(arena);
    }

    @Test void whoIsAtAWaystoneAlreadyComesByCrouchingAndIsSafeFromThen() {
        Arena arena = sunrise();
        Fighter friend = arena.friend(6, 0), foe = arena.foe(0, 3); Player body = (Player) friend.body;
        arena.fall(friend); body.spigot().respawn();
        assertTrue(arena.cast("light_daybreak")); arena.tick(90);
        assertTrue(friend.at.distance(arena.hero.at) > 100, "nobody is dragged back");
        assertEquals(30, struck(arena, body, foe, 30), CLOSE);
        var crouch = mock(org.bukkit.event.player.PlayerToggleSneakEvent.class);
        when(crouch.isSneaking()).thenReturn(true); when(crouch.getPlayer()).thenReturn(body);
        arena.hub.onCrouch(crouch); arena.tick(1);
        assertTrue(friend.at.distance(arena.hero.at) < 4);
        assertEquals(0, struck(arena, body, foe, 30), CLOSE);
        // Even after the light itself has gone out, the promise is kept to its end.
        arena.tick(SAFE + 1); assertEquals(30, struck(arena, body, foe, 30), CLOSE);
        sound(arena);
    }

    @Test void everybodyIsMendedCleanedAndUntouchableAtOnce() {
        Arena arena = sunrise("light_overflow");
        Fighter friend = arena.friend(3, 3), far = arena.friend(30, 0), foe = arena.foe(0, 3);
        // The healing a fight allows is used up already; this one does not ask for it.
        doReturn(0.0).when(arena.balance).heal(any(), anyDouble());
        var bad = mock(org.bukkit.potion.PotionEffectType.class); when(bad.getEffectCategory()).thenReturn(org.bukkit.potion.PotionEffectType.Category.HARMFUL);
        var good = mock(org.bukkit.potion.PotionEffectType.class); when(good.getEffectCategory()).thenReturn(org.bukkit.potion.PotionEffectType.Category.BENEFICIAL);
        var poison = mock(org.bukkit.potion.PotionEffect.class); when(poison.getType()).thenReturn(bad);
        var speed = mock(org.bukkit.potion.PotionEffect.class); when(speed.getType()).thenReturn(good);
        friend.memory.put("ActivePotionEffects", List.of(poison, speed)); friend.potions.put(bad, 999L); friend.potions.put(good, 999L);
        arena.hub.controls().slow(null, friend.body, .4, 200);
        friend.health = 30; far.health = 30; arena.hero.health = 80;
        assertTrue(arena.cast("light_daybreak"));
        assertEquals(70, friend.health, CLOSE); assertEquals(100, arena.hero.health, CLOSE); assertEquals(30, far.health, CLOSE);
        assertEquals(20, arena.hero.absorption, CLOSE, "what was too much stays as a shield"); assertEquals(0, friend.absorption, CLOSE);
        assertFalse(friend.potions.containsKey(bad)); assertTrue(friend.potions.containsKey(good));
        assertEquals(0, arena.hub.controls().slowed(friend.body), CLOSE);
        arena.tick(SAFE - 1);
        for (Fighter each : List.of(arena.hero, friend)) assertEquals(0, struck(arena, (Player) each.body, foe, 500), CLOSE);
        assertEquals(500, struck(arena, (Player) far.body, foe, 500), CLOSE);
        arena.tick(2);
        assertEquals(500, struck(arena, (Player) friend.body, foe, 500), CLOSE);
        sound(arena);
    }

    @Test void aLonePlayerCutsABossWithLightWhateverTheWeapon() {
        for (int pause : new int[]{8, 12, 20}) {
            Arena arena = sunrise();
            Fighter boss = arena.foe(0, 3); boss.boss = true;
            assertTrue(arena.cast("light_daybreak")); arena.tick(4);
            assertEquals(0, boss.taken(), CLOSE, "the sunrise itself burns nobody");
            swings(arena, arena.hero, boss, 200 / pause, pause);
            double light = boss.taken(DamagePool.ULTIMATE);
            assertTrue(light > 2.7 && light <= 3 + CLOSE, "every " + pause + " ticks a blow: " + light);
            sound(arena);
        }
    }

    @Test void friendsCutAsWellButTheCasterPaysForAll() {
        Arena arena = sunrise();
        Fighter friend = arena.friend(2, 1), stranger = arena.friend(40, 1), boss = arena.foe(0, 3), other = arena.foe(1.5, 3);
        assertTrue(arena.cast("light_daybreak")); arena.tick(12);
        swings(arena, stranger, other, 3, 2); assertEquals(0, other.taken(DamagePool.ULTIMATE), CLOSE);
        swings(arena, friend, other, 1, 2); assertEquals(.44, other.taken(DamagePool.ULTIMATE), CLOSE, "a first blow is a heavy one");
        for (int i = 0; i < 14; i++) { arena.hub.basicHit(arena.player, boss.body, 20); arena.hub.basicHit((Player) friend.body, boss.body, 20); arena.tick(10); }
        assertEquals(3, boss.taken(DamagePool.ULTIMATE), CLOSE, "one sunrise, one budget for each enemy");
        assertTrue(friend.hits.isEmpty());
        sound(arena);
    }

    @Test void itsEndSetsTheSigilsAroundTheFight() {
        Arena arena = sunrise("light_lance");
        sigil(arena, 0, 24);
        Fighter boss = arena.foe(0, 3);
        assertTrue(arena.cast("light_daybreak")); arena.tick(4);
        assertEquals("§e§l拂曉 9", gauge(arena));
        // The blows light sigils of their own; this one is about those that are missing at the end.
        arena.tick(LIGHT - 20); arena.basic(boss); arena.tick(40);
        assertEquals("§e§l聖域 3", gauge(arena), "the far sigil gave way to three that enclose something");
        boss.hits.clear(); arena.tick(60);
        assertTrue(boss.taken(DamagePool.DOT) > 0, "and the boss stands inside");
        boss.hits.clear(); arena.basic(boss); arena.tick(2); assertEquals(0, boss.taken(DamagePool.ULTIMATE), CLOSE);
        Arena grown = sunrise("light_fourth");
        assertTrue(grown.cast("light_daybreak")); grown.tick(LIGHT + 40); assertEquals("§e§l聖域 4", gauge(grown), "whoever may light four gets four");
        sound(arena); sound(grown);
    }

    @Test void pressingAgainEndsItEarlyAndRaisesWhoFellMeanwhile() {
        Arena arena = sunrise();
        Fighter friend = arena.friend(3, 3), boss = arena.foe(0, 9); friend.health = 90;
        assertTrue(arena.cast("light_daybreak")); arena.tick(70);
        arena.fall(friend); arena.tick(10); assertTrue(friend.dead());
        arena.lookAt(boss);
        assertTrue(arena.open("light_daybreak")); assertTrue(arena.again("light_daybreak"));
        arena.tick(6); assertEquals(40, friend.health, CLOSE); assertEquals(0, struck(arena, (Player) friend.body, boss, 30), CLOSE);
        assertFalse(arena.open("light_daybreak")); arena.tick(24);
        assertEquals("§e§l聖域 3", gauge(arena));
        boss.hits.clear(); arena.tick(30); assertTrue(boss.taken(DamagePool.DOT) > 0, "the sigils stand where the caster looked");
        arena.basic(boss); arena.tick(2); assertEquals(0, boss.taken(DamagePool.ULTIMATE), CLOSE, "the light is spent");
        arena.tick(40); assertEquals(30, struck(arena, (Player) friend.body, arena.foe(20, 20), 30), CLOSE);
        sound(arena);
    }

    @Test void aSunriseInACaveOrCutOffLeavesNothing() {
        Arena arena = sunrise();
        arena.wall(-30, -3, 30, -2, 10);
        Fighter friend = arena.friend(2, 1), foe = arena.foe(0, 3);
        assertTrue(arena.cast("light_daybreak")); arena.tick(20);
        arena.hub.cancel(arena.player);
        assertEquals(30, struck(arena, (Player) friend.body, foe, 30), CLOSE);
        swings(arena, friend, foe, 2, 5); arena.tick(LIGHT + 40);
        assertEquals(0, foe.taken(), CLOSE); assertEquals("null", gauge(arena)); assertEquals(0, arena.recorder.models());
        sound(arena);
    }

    @Test void twoSunsShineSideBySide() {
        Arena arena = sunrise();
        Fighter other = arena.friend(2, 0), boss = arena.foe(0, 3); Player second = (Player) other.body;
        arena.talents.getPlayerTalents(second).setTalentLevel("light_daybreak", 1);
        assertTrue(arena.cast("light_daybreak")); assertTrue(arena.hub.cast(second, arena.tree.talent("light_daybreak"), 1)); arena.tick(12);
        arena.basic(boss); arena.tick(2);
        assertEquals(.88, boss.taken(DamagePool.ULTIMATE), CLOSE, "one blade from each");
        arena.hub.cancel(arena.player);
        assertEquals(0, struck(arena, second, boss, 30), CLOSE, "the other sun still protects its own caster");
        boss.hits.clear(); arena.basic(boss); arena.tick(2);
        assertEquals(0, boss.taken(DamagePool.ULTIMATE), CLOSE, "but who cancelled everything carries no light");
        arena.tick(LIGHT + 60); assertEquals("null", gauge(arena));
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

    // ---- the ribbon, the sundial and the bounty

    /** Only these talents, but the variants among them with their one rank. */
    private static Arena with(String... known) {
        Arena arena = beginner(known);
        for (String id : known) if (arena.tree.talent(id).variant()) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }

    @Test void theRibbonHaulsAnEnemyIntoTheSanctuaryOrToTheNearestSigilOrCloser() {
        Arena arena = beginner("light_lance", "light_tether");
        triangle(arena);
        Fighter foe = arena.foe(0, 15);
        arena.lookAt(foe); assertTrue(arena.cast("light_tether")); arena.tick(24);
        assertTrue(foe.at.distance(at(arena, 0, 64, 7.33)) < 1.2, "in the middle: " + foe.at);
        assertEquals(power(arena, "light_tether"), foe.taken(DamagePool.TALENT), CLOSE);
        assertEquals("§e§l聖域 3", gauge(arena));

        Arena one = beginner("light_lance", "light_tether");
        sigil(one, 6, 9);
        Fighter lone = one.foe(0, 10); one.lookAt(lone); assertTrue(one.cast("light_tether")); one.tick(24);
        assertTrue(lone.at.distance(at(one, 6, 64, 9)) < 1.2, "at the sigil: " + lone.at);
        assertEquals("§f聖印 2/3", gauge(one), "and another one is lit behind him");

        Arena none = beginner("light_tether");
        Fighter far = none.foe(0, 12); none.lookAt(far); assertTrue(none.cast("light_tether")); none.tick(24);
        assertEquals(7, far.at.getZ(), .6); assertEquals("§f聖印 1/3", gauge(none));
        sound(arena); sound(one); sound(none);
    }

    @Test void aBossGivesWayByOneBlockAndWallsStopTheRibbon() {
        Arena arena = beginner("light_tether");
        Fighter boss = arena.foe(0, 10); boss.boss = true; arena.lookAt(boss);
        assertTrue(arena.cast("light_tether")); arena.tick(30);
        assertEquals(9, boss.at.getZ(), .35); assertEquals(power(arena, "light_tether"), boss.taken(), CLOSE);
        arena.wall(-9, 5, 9, 5.5, 6); arena.messages.clear();
        assertFalse(arena.cast("light_tether")); assertFalse(arena.messages.isEmpty(), "it says why nothing happened");
        sound(arena);
    }

    @Test void aFriendFliesToTheCasterShieldedAndLandsSoftly() {
        Arena arena = beginner("light_tether");
        Fighter friend = arena.friend(0, 20), foe = arena.foe(0, 23);
        arena.lookAt(friend); assertTrue(arena.cast("light_tether"));
        assertEquals(8, friend.absorption, CLOSE);
        boolean soft = false, high = false;
        for (int i = 0; i < 30; i++) { friend.memory.put("FallDistance", 9f); arena.tick(1); soft |= Float.valueOf(0).equals(friend.memory.get("FallDistance")); high |= friend.at.getY() > 64.5; }
        assertTrue(soft && high, "over the ground, and falling does not count");
        assertTrue(friend.at.distance(arena.hero.at) < 2.6, "beside the caster: " + friend.at); assertTrue(friend.at.distance(arena.hero.at) > 1);
        assertTrue(foe.hits.isEmpty() && friend.hits.isEmpty()); assertEquals("§f聖印 1/3", gauge(arena), "a sigil shines where the friend stood");
        arena.tick(100); assertEquals(0, friend.absorption, CLOSE);
        friend.memory.put("FallDistance", 9f); arena.tick(1); assertEquals(9f, friend.memory.get("FallDistance"), "only this one fall is free");
        sound(arena);
    }

    @Test void nobodyIsPulledWhoCrouchesOrHasNoWay() {
        Arena arena = beginner("light_tether");
        Fighter friend = arena.friend(0, 10); friend.memory.put("sneaking", true);
        arena.lookAt(friend); assertFalse(arena.cast("light_tether")); arena.tick(10);
        assertEquals(10, friend.at.getZ(), CLOSE); assertEquals(0, friend.absorption, CLOSE);
        // Crouching in the air lets go of the ribbon.
        friend.memory.put("sneaking", false); assertTrue(arena.cast("light_tether")); arena.tick(LightCraft.Ribbon.THROW + 1);
        friend.memory.put("sneaking", true); arena.tick(20);
        assertTrue(friend.at.distance(arena.hero.at) > 4, "let go on the way: " + friend.at);
        // A beam at head height leaves the view free but not the flight.
        Arena low = beginner("light_tether");
        Fighter behind = low.friend(0, 10); low.walls.add(new org.bukkit.util.BoundingBox(-9, 65.95, 4, 9, 70, 5)); low.look(0, 3);
        assertFalse(low.cast("light_tether"), "no room to fly: " + behind.at); assertFalse(low.messages.isEmpty()); low.tick(10); assertEquals(10, behind.at.getZ(), CLOSE);
        sound(arena); sound(low);
    }

    @Test void theFlightOfAFriendStaysSoftWhenTheCasterIsGone() {
        Arena arena = beginner("light_tether");
        Fighter friend = arena.friend(0, 20); arena.lookAt(friend);
        assertTrue(arena.cast("light_tether")); arena.tick(LightCraft.Ribbon.THROW + 5);
        arena.hub.cancel(arena.player); friend.memory.put("FallDistance", 9f); arena.tick(1);
        assertEquals(0f, friend.memory.get("FallDistance"));
        arena.tick(20); assertTrue(friend.at.distance(arena.hero.at) > 5); assertEquals(0, arena.recorder.models());
        sound(arena);
    }

    @Test void theSundialBringsBackPlaceAndHealthButNeverTakesAny() {
        Arena arena = beginner("light_lance", "light_rewind");
        sigil(arena, 0, 9); arena.tick(200);
        arena.hero.health = 80;
        assertTrue(arena.cast("light_rewind")); arena.tick(40);
        arena.hero.at = at(arena, 9, 64, 9); arena.hero.health = 40;
        arena.hub.controls().slow(null, arena.player, .4, 200);
        assertTrue(gauge(arena).contains("日晷 4"), gauge(arena));
        assertTrue(arena.again("light_rewind")); assertFalse(arena.open("light_rewind"));
        assertTrue(arena.hero.at.distance(at(arena, 0, 64, 0)) < .2, "back at " + arena.hero.at);
        assertEquals(65, arena.hero.health, CLOSE, "a quarter at most"); assertEquals(0, arena.hub.controls().slowed(arena.player), CLOSE);
        arena.tick(200); assertEquals("§f聖印 1/3", gauge(arena), "the sigil began its time anew");
        arena.hero.health = 50; assertTrue(arena.cast("light_rewind")); arena.tick(5); arena.hero.health = 90; assertTrue(arena.again("light_rewind"));
        assertEquals(90, arena.hero.health, CLOSE);
        arena.tick(40); sound(arena);
    }

    @Test void theSundialOnlyHealsWhenThePlaceIsFarOrTaken() {
        for (boolean taken : new boolean[]{true, false}) {
            Arena arena = beginner("light_rewind");
            assertTrue(arena.cast("light_rewind")); arena.tick(10);
            Location now = at(arena, 0, 64, taken ? 12 : 45);
            arena.hero.at = now.clone(); arena.hero.health = 90;
            if (taken) arena.wall(-3, -3, 3, 3, 9);
            assertTrue(arena.again("light_rewind")); arena.tick(3);
            assertEquals(0, arena.hero.at.distance(now), CLOSE); assertEquals(100, arena.hero.health, CLOSE);
            arena.tick(40); sound(arena); assertEquals(0, arena.recorder.models());
        }
    }

    @Test void anUnusedSundialGivesHalfTheCooldownBack() {
        Arena arena = beginner("light_rewind");
        var cooldowns = mock(com.customrpg.managers.TalentSkillManager.class);
        when(arena.plugin.getTalentSkillManager()).thenReturn(cooldowns);
        assertTrue(arena.cast("light_rewind")); arena.tick(125);
        verify(cooldowns).reduceCooldown(arena.player, "light_rewind", 11); assertFalse(arena.open("light_rewind"));
        assertTrue(arena.cast("light_rewind")); arena.tick(20); assertTrue(arena.again("light_rewind")); arena.tick(140);
        verify(cooldowns, times(1)).reduceCooldown(any(), any(), anyDouble());
        sound(arena);
    }

    @Test void aBountyPaysWhoeverStrikesButOnlySoMuch() {
        Arena arena = beginner("light_bounty");
        Fighter friend = arena.friend(2, 2), boss = arena.foe(0, 4), other = arena.foe(3, 4); boss.boss = true;
        arena.hero.health = friend.health = 50;
        arena.lookAt(boss); assertTrue(arena.cast("light_bounty")); arena.tick(1);
        assertEquals(0, boss.taken(), CLOSE);
        arena.basic(friend, boss); arena.basic(friend, boss); arena.basic(friend, other); arena.tick(2);
        assertEquals(power(arena, "light_bounty") / 10, boss.taken(), CLOSE, "once in half a second"); assertTrue(other.hits.isEmpty());
        assertEquals(.8, friend.healed, CLOSE); assertEquals(0, arena.hero.healed, CLOSE);
        for (int i = 0; i < 14; i++) { arena.tick(10); arena.basic(boss); arena.basic(friend, boss); }
        arena.tick(2);
        assertEquals(power(arena, "light_bounty"), boss.taken(DamagePool.TALENT), CLOSE); assertEquals(8, friend.healed, CLOSE); assertEquals(8, arena.hero.healed, CLOSE);
        arena.tick(30); double before = boss.taken(DamagePool.TALENT);
        arena.basic(boss); arena.tick(2); assertEquals(before, boss.taken(DamagePool.TALENT), CLOSE, "the time is over");
        sound(arena);
    }

    @Test void aFallenHeadPaysEverybodyNearAndLeavesASigil() {
        Arena arena = beginner("light_bounty");
        Fighter near = arena.friend(3, 6), far = arena.friend(20, 6), foe = arena.foe(0, 6);
        near.health = far.health = arena.hero.health = 50;
        arena.lookAt(foe); assertTrue(arena.cast("light_bounty")); arena.tick(10);
        assertEquals("§6懸賞 8", gauge(arena));
        arena.kill(foe); arena.tick(20);
        assertEquals(54, near.health, CLOSE); assertEquals(54, arena.hero.health, CLOSE); assertEquals(50, far.health, CLOSE);
        assertEquals("§f聖印 1/3", gauge(arena));
        // Neither a cancelled bounty nor a creature that is only unloaded pays.
        Fighter second = arena.foe(0, 5); arena.lookAt(second); assertTrue(arena.cast("light_bounty")); arena.tick(5);
        arena.hub.of(TalentBranch.LIGHT).forget(second.body); arena.tick(20);
        assertEquals(54, near.health, CLOSE); assertFalse(gauge(arena).contains("懸賞"));
        assertTrue(arena.cast("light_bounty")); arena.tick(5); arena.hub.cancel(arena.player); arena.kill(second); arena.tick(20);
        assertEquals(54, near.health, CLOSE); assertEquals(0, arena.recorder.models());
        sound(arena);
    }

    @Test void twoBountiesOnOneHeadArePaidByTheirOwnCasters() {
        Arena arena = beginner("light_bounty");
        Fighter other = arena.friend(1, 0), foe = arena.foe(0, 5); Player second = (Player) other.body;
        arena.talents.getPlayerTalents(second).setTalentLevel("light_bounty", 3);
        arena.lookAt(foe); other.at.setYaw(10);
        assertTrue(arena.cast("light_bounty")); assertTrue(arena.hub.cast(second, arena.tree.talent("light_bounty"), 3)); arena.tick(4);
        arena.basic(foe); arena.tick(2);
        assertEquals(power(arena, "light_bounty") / 10 * 2, foe.taken(), CLOSE);
        arena.hub.cancel(arena.player); foe.hits.clear(); arena.tick(10); arena.basic(other, foe); arena.tick(2);
        assertEquals(power(arena, "light_bounty") / 10, foe.taken(), CLOSE);
        sound(arena);
    }

    // ---- variants

    @Test void theHealingLeapsToTheTwoWorstWoundsOrComesHome() {
        Arena arena = with("light_mend", "light_mend_chain");
        Fighter first = arena.friend(0, 6), worst = arena.friend(3, 8), bad = arena.friend(-3, 8), fine = arena.friend(2, 5), slight = arena.friend(-2, 5);
        first.health = 50; worst.health = 20; bad.health = 40; slight.health = 90;
        arena.lookAt(first); assertTrue(arena.cast("light_mend")); arena.tick(40);
        assertEquals(10, first.healed, CLOSE); assertEquals(6, worst.healed, CLOSE); assertEquals(4, bad.healed, CLOSE);
        assertEquals(0, fine.healed + slight.healed, CLOSE);
        Arena alone = with("light_mend", "light_mend_chain");
        alone.hero.health = 50; assertTrue(alone.cast("light_mend"));
        alone.tick(LightVfx.Mend.TOUCH + 1); assertEquals(10, alone.hero.healed, CLOSE);
        alone.tick(30); assertEquals(10, alone.hero.healed, CLOSE); alone.tick(12); assertEquals(14, alone.hero.healed, CLOSE);
        alone.tick(30); sound(arena); sound(alone);
    }

    @Test void thePillarWalksAfterTheCrosshairAndStaysWithinItsLimit() {
        Arena arena = with("light_pillar", "light_pillar_sweep");
        Fighter first = arena.foe(0, 8), late = arena.foe(5, 8);
        arena.lookAt(first); assertTrue(arena.cast("light_pillar")); arena.tick(LightVfx.Judgement.FALL + 1);
        assertEquals(0, late.taken(), CLOSE);
        arena.lookAt(late); arena.tick(40);
        double k = power(arena, "light_pillar");
        assertTrue(late.taken() >= k * .6 && late.taken() < k, "met on the way: " + late.taken()); assertTrue(first.taken() < k * 1.2, "left behind: " + first.taken());
        Arena still = with("light_pillar", "light_pillar_sweep");
        Fighter boss = still.foe(0, 8); boss.boss = true; still.lookAt(boss); still.cast("light_pillar"); still.tick(60);
        assertEquals(k * 1.25, boss.taken(), CLOSE);
        Arena inside = with("light_lance", "light_pillar", "light_pillar_sweep");
        triangle(inside); Fighter held = inside.foe(0, 8); inside.lookAt(held); inside.tick(1); held.hits.clear();
        inside.cast("light_pillar"); inside.tick(60);
        assertEquals(k * 1.5, held.taken(DamagePool.TALENT), CLOSE);
        sound(arena); sound(still); sound(inside);
    }

    @Test void aLightShieldFlashesWhenItBreaksOrEnds() {
        Arena arena = with("light_aegis", "light_aegis_flash");
        Fighter friend = arena.friend(6, 0), foe = arena.foe(6, 2), far = arena.foe(0, 9);
        friend.health = arena.hero.health = 50;
        assertTrue(arena.cast("light_aegis")); arena.tick(10);
        struck(arena, (Player) friend.body, foe, 5); friend.absorption = 2; arena.tick(2);
        assertEquals(0, friend.healed, CLOSE, "it still holds");
        struck(arena, (Player) friend.body, foe, 5); friend.absorption = 0; arena.tick(2);
        assertEquals(3, friend.healed, CLOSE); assertEquals(0, arena.hero.healed, CLOSE);
        arena.tick(8); assertTrue(foe.at.getZ() > 2.8, "staggers back: " + foe.at); assertEquals(.84, arena.hub.controls().outgoing(foe.body), CLOSE);
        assertEquals(1, arena.hub.controls().outgoing(far.body), CLOSE);
        arena.tick(120);
        assertEquals(3, friend.healed, CLOSE, "once for each shield"); assertEquals(3, arena.hero.healed, CLOSE, "the caster's own ran out");
        sound(arena);
        Arena gone = with("light_aegis", "light_aegis_flash");
        gone.hero.health = 50; assertTrue(gone.cast("light_aegis")); gone.tick(10); gone.hub.cancel(gone.player); gone.tick(140);
        assertEquals(0, gone.hero.healed, CLOSE); sound(gone);
    }
    // ---- what a review found

    /** A waystone, a dungeon door or a skill of his own took the friend away while the ribbon still pulled. */
    @Test void theRibbonLetsGoOfAFriendWhoIsSuddenlyElsewhere() {
        Arena arena = beginner("light_tether");
        Fighter friend = arena.friend(0, 20); arena.lookAt(friend);
        assertTrue(arena.cast("light_tether")); arena.tick(LightCraft.Ribbon.THROW + 3);
        friend.at = at(arena, 60, 64, 60); friend.velocity.zero(); arena.tick(20);
        assertEquals(0, friend.at.distance(at(arena, 60, 64, 60)), .5, "nobody drags him about there");
        sound(arena);
    }
}
