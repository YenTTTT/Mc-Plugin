package com.customrpg.talents.series.chicken;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.talents.runtime.Summons.Summon;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What the flock promises: it hatches, eats, grows, pecks within reason, is thrown at people, and goes home. */
class ChickenSeriesTest {
    private static final double LITTLE = 1e-6;
    private static Arena arena() { return Arena.of(TalentBranch.CHICKEN); }
    /** A beginner: only these talents, each at its first rank. */
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.CHICKEN, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }
    private static ChickenSeries series(Arena arena) { return (ChickenSeries) arena.hub.of(TalentBranch.CHICKEN); }
    private static Flock flock(Arena arena) { return series(arena).flock(arena.player); }
    private static List<Summon> birds(Arena arena, Player player) { return arena.hub.summons().of(player); }
    private static double value(Arena arena, String talent, String key) { return arena.tree.talent(talent).value(key, 3); }
    private static double power(Arena arena, String talent) { return arena.tree.talent(talent).power(3); }
    private static void unharmed(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }
    /** Hits somebody far away until this many chicks are there. */
    private static void raise(Arena arena, int chicks) {
        Fighter dummy = arena.foe(0, 60);
        for (int i = 0; i < chicks * 5 && flock(arena).birds.size() < chicks; i++) { arena.basic(dummy); arena.tick(1); }
        assertEquals(chicks, flock(arena).birds.size());
        dummy.removed = true; dummy.health = 0;
        arena.tick(2);
    }

    @Test void weaponHitsHatchChicksAndAFullCoopRaisesHens() {
        Arena arena = beginner("chicken_egg");
        Fighter dummy = arena.foe(0, 60);
        for (int i = 0; i < 4; i++) { arena.basic(dummy); arena.tick(1); }
        assertTrue(flock(arena).birds.isEmpty());
        arena.basic(dummy); arena.tick(1);
        assertEquals("§e小雞 1", series(arena).gauge(arena.player));
        for (int i = 0; i < 11 * 5; i++) { arena.basic(dummy); arena.tick(1); }
        assertEquals("§e小雞 12", series(arena).gauge(arena.player));
        for (int i = 0; i < 5; i++) { arena.basic(dummy); arena.tick(1); }
        assertEquals("§e小雞 11 §6母雞 1", series(arena).gauge(arena.player), "no room: the oldest grows up instead");
        assertEquals(0, dummy.taken(), LITTLE, "hatching does not hurt anybody");

        Arena stranger = beginner();
        Fighter other = stranger.foe(0, 3);
        for (int i = 0; i < 20; i++) { stranger.basic(other); stranger.tick(1); }
        assertTrue(flock(stranger).birds.isEmpty(), "no talent, no poultry");
        unharmed(arena);
    }

    @Test void everyThirdEggIsAlive() {
        Arena arena = beginner("chicken_egg");
        Fighter foe = arena.foe(0, 8);
        for (int i = 1; i <= 6; i++) {
            arena.lookAt(foe);
            assertTrue(arena.cast("chicken_egg"));
            arena.tick(20);
            assertEquals(i / 3, flock(arena).birds.size(), "after egg " + i);
        }
        // A miss hatches as well.
        arena.look(180, 10);
        for (int i = 0; i < 3; i++) { assertTrue(arena.cast("chicken_egg")); arena.tick(55); }
        assertEquals(3, flock(arena).birds.size());
        unharmed(arena);
    }

    @Test void aFlockPecksTheEggedOneHarderButNeverWithoutLimit() {
        Arena arena = beginner("chicken_egg");
        raise(arena, 12);
        Fighter foe = arena.foe(0, 4);
        arena.tick(60); foe.hits.clear();
        arena.tick(100);
        double plain = foe.taken() / 5;
        assertTrue(plain > .04 && plain <= .1 + LITTLE, "twelve chicks peck for " + plain + " a second");
        arena.lookAt(foe);
        assertTrue(arena.cast("chicken_egg")); arena.tick(14); foe.hits.clear();
        arena.tick(60);
        assertTrue(foe.taken() / 3 > plain * 1.6, "a fried egg on the head is an invitation");

        Arena crowd = arena();
        raise(crowd, 40);
        for (Flock.Bird bird : flock(crowd).birds) bird.hen = true;
        Fighter boss = crowd.foe(0, 4); boss.boss = true; boss.width = 2; boss.height = 3.5;
        crowd.lookAt(boss);
        crowd.cast("chicken_dawn"); crowd.tick(50); crowd.cast("chicken_egg"); crowd.tick(20); boss.hits.clear();
        crowd.tick(60);
        assertTrue(boss.taken() > .5 && boss.taken() / 3 <= .35 + .03, "forty excited hens peck for " + boss.taken() / 3 + " a second");
        unharmed(crowd);
    }

    @Test void grainTurnsChicksIntoHens() {
        Arena arena = arena();
        raise(arena, 6);
        arena.look(0, 20);
        assertTrue(arena.cast("chicken_feed"));
        arena.tick(130);
        assertEquals((int) value(arena, "chicken_feed", "meals"), flock(arena).hens());
        assertEquals(6, flock(arena).birds.size());

        Arena empty = arena();
        empty.look(0, 20);
        assertTrue(empty.cast("chicken_feed"));
        empty.tick(130);
        assertTrue(flock(empty).birds.size() >= 2, "without a flock the smell brings one");
        unharmed(arena);
    }

    @Test void theChargeIsWorthWhatRunsInItAndSpendsIt() {
        Arena alone = arena();
        Fighter foe = alone.foe(0, 6);
        assertTrue(alone.cast("chicken_stampede")); alone.tick(60);
        double power = power(alone, "chicken_stampede");
        assertEquals(power * .4, foe.taken(), .01, "the rooster comes even without troops");

        Arena arena = arena();
        raise(arena, 14);
        Fighter boss = arena.foe(0, 6), friend = arena.friend(.5, 5), behind = arena.foe(0, 11);
        boss.boss = true; boss.width = 2; boss.height = 3.5;
        arena.wall(-5, 8, 5, 9, 4);
        assertTrue(arena.cast("chicken_stampede")); arena.tick(70);
        double talents = boss.taken(DamagePool.TALENT);
        assertTrue(talents >= power - .01 && talents < power * 1.3, "six ranks and nothing much else: " + talents);
        assertEquals(0, friend.taken(), LITTLE);
        assertEquals(0, behind.taken(DamagePool.TALENT), LITTLE, "chickens do not run through walls");
        assertEquals(2, flock(arena).birds.size(), "twelve went home");

        // Hens pay first and come back as chicks.
        Arena hens = arena();
        raise(hens, 8);
        for (Flock.Bird bird : flock(hens).birds) bird.hen = true;
        assertTrue(hens.cast("chicken_stampede")); hens.tick(70);
        assertEquals(0, flock(hens).hens());
        assertEquals(4, flock(hens).birds.size());
        unharmed(arena);
    }

    @Test void theNestPushesOutGuardsAndHoldsAGrudge() {
        Arena arena = arena();
        Fighter close = arena.foe(1, 1), thug = arena.foe(0, 5), friend = arena.friend(-1, 0);
        assertTrue(arena.cast("chicken_nest"));
        arena.tick(ChickenVfx.Brood.LAND + 8);
        assertTrue(Math.hypot(close.at.getX(), close.at.getZ()) > 2.2, "out of the nest");
        thug.at = new Location(arena.world, 0, Arena.FLOOR, 5); close.at = new Location(arena.world, 3.5, Arena.FLOOR, 0);
        close.hits.clear(); thug.hits.clear();
        arena.hurt(thug, 5);
        arena.tick(60);
        assertTrue(thug.taken() > 0, "whoever hit somebody in the nest is pecked");
        assertEquals(0, close.taken(), LITTLE);
        assertEquals(0, friend.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void bothYolksGoToWhoeverNeedsThem() {
        Arena arena = arena();
        arena.hero.health = 50;
        assertTrue(arena.cast("chicken_supply")); arena.tick(45);
        assertEquals(50 + 200 * value(arena, "chicken_supply", "heal"), arena.hero.health, .2);
        assertEquals(200 * value(arena, "chicken_supply", "shell"), arena.hero.absorption, .2);

        Arena pair = arena();
        Fighter friend = pair.friend(3, 0);
        pair.hero.health = friend.health = 50;
        assertTrue(pair.cast("chicken_supply")); pair.tick(45);
        assertEquals(50 + 100 * value(pair, "chicken_supply", "heal"), friend.health, .2);
        assertEquals(pair.hero.health, friend.health, .2);
        unharmed(pair);
    }

    @Test void theDivineHenHurtsTwiceAndLeavesChicks() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 8); boss.boss = true; boss.width = 2; boss.height = 3.5;
        arena.look(0, 11);
        assertTrue(arena.cast("chicken_god"));
        arena.tick(ChickenVfx.Descent.LAND - 2);
        assertEquals(0, boss.taken(), LITTLE, "first only a shadow");
        arena.tick(4);
        assertEquals(power(arena, "chicken_god") * .6, boss.taken(), .01);
        boss.at = new Location(arena.world, 0, Arena.FLOOR, 8); boss.velocity.zero();
        arena.tick(ChickenVfx.Descent.BURST - ChickenVfx.Descent.LAND + 1);
        assertEquals(power(arena, "chicken_god"), boss.taken(), .05);
        assertEquals(8, flock(arena).birds.size());
        unharmed(arena);
    }

    @Test void aFlockCarriesItsFarmerOutOnce() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 1.5);
        assertFalse(saved(arena, foe), "nobody there to carry");
        raise(arena, 3);
        assertTrue(saved(arena, foe));
        assertEquals(100 * value(arena, "chicken_rescue", "health"), arena.hero.health, .01);
        arena.tick(ChickenVfx.Litter.TICKS + 4);
        assertTrue(arena.hero.at.getZ() < -4, "away from the enemy, not to " + arena.hero.at.getZ());
        assertFalse(saved(arena, foe), "the flock needs a rest");
        unharmed(arena);
    }
    private static boolean saved(Arena arena, Fighter attacker) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        when(event.getEntity()).thenReturn(arena.player); when(event.getDamager()).thenReturn(attacker.body);
        when(event.getFinalDamage()).thenReturn(500.0); when(event.getDamage()).thenReturn(500.0);
        when(event.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        return series(arena).lastStand(event, arena.player);
    }

    @Test void chicksLetYouDownSlowly() {
        Arena arena = arena();
        arena.hero.at.setY(Arena.FLOOR + 9);
        arena.crouch(true);
        arena.tick(16);
        assertTrue(arena.hero.at.getY() < Arena.FLOOR + 5, "no flock, no lift");
        raise(arena, 1);
        arena.hero.at.setY(Arena.FLOOR + 9); arena.hero.velocity.zero();
        arena.crouch(true);
        arena.tick(40);
        assertTrue(arena.hero.at.getY() > Arena.FLOOR + 2, "still in the air after two seconds");
        arena.tick(120);
        assertEquals(Arena.FLOOR, arena.hero.at.getY(), .05);
        unharmed(arena);
    }

    @Test void twoFarmersKeepTheirFlocksApartAndNothingStaysBehind() {
        Arena arena = arena();
        Fighter other = arena.friend(6, 0); Player second = (Player) other.body;
        for (var talent : arena.tree.talents().values()) arena.talents.getPlayerTalents(second).setTalentLevel(talent.id(), talent.maxRank());
        Fighter dummy = arena.foe(0, 60);
        for (int i = 0; i < 9; i++) { arena.basic(dummy); if (i < 6) arena.hub.basicHit(second, dummy.body, 20); arena.tick(1); }
        assertEquals(3, birds(arena, arena.player).size()); assertEquals(2, birds(arena, second).size());
        List<Summon> mine = birds(arena, arena.player);
        assertTrue(arena.cast("chicken_nest")); arena.tick(20);
        assertTrue(arena.cast("chicken_stampede")); arena.tick(4);
        PlayerQuitEvent event = mock(PlayerQuitEvent.class); when(event.getPlayer()).thenReturn(arena.player);
        arena.hub.onQuit(event);
        assertTrue(mine.stream().allMatch(Summon::gone));
        assertNull(series(arena).gauge(arena.player));
        Fighter foe = arena.foe(0, 5);
        arena.tick(60);
        assertTrue(foe.hits.stream().allMatch(hit -> hit.k() <= .04), "only the friend's chicks are still at it");
        assertEquals(2, birds(arena, second).size());
        assertEquals(0, arena.hero.taken() + other.taken(), LITTLE, "chickens never peck a friend");
        arena.hub.cancel(second);
        assertTrue(birds(arena, second).isEmpty());
        assertTrue(arena.fighters.stream().noneMatch(f -> f.body instanceof org.bukkit.entity.Chicken && !f.removed));
        unharmed(arena);
    }
}
