package com.customrpg.talents.series.earth;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What earth promises: blows load it, loaded skills are bigger, stones stay and are broken, friends are covered, and nothing is left when its owner goes. */
class EarthSeriesTest {
    private static Arena arena() { return Arena.of(TalentBranch.EARTH); }
    /** Knows only these talents, at their first rank. */
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.EARTH, 0);
        learn(arena, arena.player, known);
        return arena;
    }
    private static void learn(Arena arena, Player player, String... known) { for (String id : known) arena.talents.getPlayerTalents(player).setTalentLevel(id, 1); }
    private static String gauge(Arena arena, Player player) { return String.valueOf(arena.hub.of(TalentBranch.EARTH).gauge(player)); }
    private static int pressure(Arena arena) { return pressure(arena, arena.player); }
    private static int pressure(Arena arena, Player player) {
        String text = gauge(arena, player);
        return text.equals("null") ? 0 : text.contains("全滿") ? 100 : Integer.parseInt(text.replaceAll("§.", "").replaceAll("\\D", ""));
    }
    private static void fill(Arena arena, Fighter foe) { for (int i = 0; i < 8; i++) { arena.hurt(foe, 20); arena.tick(1); } arena.hero.health = 100; assertEquals(100, pressure(arena)); }
    private static void clean(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }
    /** A blow on a player as the server would report it; returns what is left of it. */
    private static double struck(Arena arena, Player victim, Fighter attacker, double amount) {
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        var damage = new AtomicReference<>(amount);
        when(event.getDamage()).thenAnswer(call -> damage.get()); when(event.getFinalDamage()).thenAnswer(call -> damage.get());
        doAnswer(call -> { damage.set(call.getArgument(0)); return null; }).when(event).setDamage(anyDouble());
        arena.hub.mitigate(event, victim, attacker.body, amount);
        arena.hub.share(event, victim, attacker.body);
        return damage.get();
    }
    private static double dealt(Arena arena, String skill, Fighter foe, int ticks) { foe.hits.clear(); assertTrue(arena.cast(skill), () -> skill + arena.messages); arena.tick(ticks); return foe.taken(); }

    @Test void blowsLoadPressureAndOneSkillSpendsThirtyOfIt() {
        Arena arena = beginner("earth_shockwave");
        Fighter foe = arena.foe(0, 3.5);
        arena.hurt(foe, 10); arena.tick(1);
        assertEquals(20, pressure(arena), "a tenth of the health is worth twenty");
        arena.hurt(foe, 60); arena.tick(1);
        assertEquals(55, pressure(arena), "one blow cannot fill everything");
        arena.basic(foe); arena.basic(foe); arena.tick(1);
        assertEquals(58, pressure(arena), "fast weapons do not fill faster");
        double loaded = dealt(arena, "earth_shockwave", foe, 1);
        assertEquals(28, pressure(arena));
        arena.tick(40); loaded = foe.taken();
        Arena plain = beginner("earth_shockwave");
        double weak = dealt(plain, "earth_shockwave", plain.foe(0, 3.5), 40);
        assertEquals(1.2 / .85, loaded / weak, .02, "pressure makes the same skill stronger");
        arena.tick(600);
        assertEquals("null", gauge(arena, arena.player), "it drains when nobody fights");
        clean(arena);
    }

    @Test void theWallTakesPartOfTheDamageForEverybodyBehindItAndOnlyThere() {
        Arena arena = beginner("earth_guard");
        Fighter foe = arena.foe(0, 6), behind = arena.foe(0, -5), friend = arena.friend(.8, -1);
        assertTrue(arena.cast("earth_guard")); arena.tick(10);
        assertEquals(7.5, struck(arena, arena.player, foe, 10), 1e-6);
        assertEquals(5, pressure(arena), "what it took is pressure now");
        assertEquals(7.5, struck(arena, (Player) friend.body, foe, 10), 1e-6);
        assertEquals(10, struck(arena, arena.player, behind, 10), 1e-6, "nothing stands between them");
        assertEquals(10, pressure(arena));
        arena.tick(100);
        // Only the stump is left, and it covers less.
        assertEquals(8.5, struck(arena, arena.player, foe, 10), 1e-6);
        clean(arena);
    }

    @Test void aSecondPressDropsTheWallOnWhoeverStandsInFrontOfIt() {
        Arena arena = arena();
        Fighter near = arena.foe(0, 3.5), beside = arena.foe(5.5, 3), friend = arena.friend(.5, 3.5);
        assertTrue(arena.cast("earth_guard")); arena.tick(12);
        assertEquals(0, near.taken());
        assertTrue(arena.again("earth_guard")); arena.tick(EarthVfx.Rampart.FALL + 1);
        assertEquals(.8 * .85, near.taken(), .01);
        assertEquals(0, beside.taken()); assertTrue(friend.hits.isEmpty());
        arena.tick(150);
        assertEquals(1, near.hits.size(), "it falls only once");
        assertFalse(arena.again("earth_guard"));
        clean(arena);
    }

    @Test void stonesStayAndOtherSkillsBreakThem() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 5);
        double power = arena.tree.talent("earth_bastion").power(3);
        double alone = dealt(arena, "earth_bastion", foe, 140);
        arena.look(0, 0); assertTrue(arena.cast("earth_guard")); arena.tick(6); assertTrue(arena.again("earth_guard")); arena.tick(30);
        arena.lookAt(foe);
        double broken = dealt(arena, "earth_bastion", foe, 140);
        assertEquals(power * .12, broken - alone, .01, "the stump within reach throws its stones");
        assertEquals(alone, dealt(arena, "earth_bastion", foe, 140), .01, "and is gone");
        clean(arena);
    }

    @Test void reprisalSpendsEverythingAndIsWorthWhatWasStored() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 2.5), far = arena.foe(0, 5.5), friend = arena.friend(1, 1);
        assertFalse(arena.cast("earth_reprisal"), "nothing stored, nothing standing");
        double power = arena.tree.talent("earth_reprisal").power(3);
        fill(arena, foe);
        double full = dealt(arena, "earth_reprisal", foe, 40);
        assertEquals(0, pressure(arena));
        assertEquals(power, full, .01); assertEquals(power * .6, far.taken(), .01, "full pressure reaches six blocks");
        assertTrue(friend.hits.isEmpty());
        far.hits.clear(); foe.at.setZ(2.5); foe.at.setX(0);
        arena.basics(foe, 3);
        double little = dealt(arena, "earth_reprisal", foe, 40);
        assertTrue(little > power * .35 && little < power * .5, "little pressure, little effect: " + little);
        assertEquals(0, far.taken());
        clean(arena);
    }

    @Test void aLoneBossTakesAlmostFullValueFromTheWholeChain() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 3); boss.boss = true;
        boss.width = 1.6; boss.height = 3;
        fill(arena, boss);
        arena.lookAt(boss);
        assertTrue(arena.cast("earth_grasp")); arena.tick(34);
        arena.lookAt(boss);
        assertTrue(arena.cast("earth_shockwave")); arena.tick(34);
        fill(arena, boss); boss.hits.clear();
        assertTrue(arena.cast("earth_reprisal")); arena.tick(40);
        double power = arena.tree.talent("earth_reprisal").power(3);
        assertTrue(boss.taken() >= power * 1.1 - .01 && boss.taken() <= power * 1.6, "with stones around it: " + boss.taken());
        clean(arena);
    }

    @Test void shieldsFeedTheirGiverOnlyWhenTheyAreHit() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 12), friend = arena.friend(1.5, 6);
        assertTrue(arena.cast("earth_rush")); arena.tick(16);
        assertEquals(8, friend.absorption, 1e-6); assertEquals(8, arena.hero.absorption, 1e-6);
        assertEquals(0, pressure(arena));
        friend.absorption -= 5; arena.tick(2);
        assertEquals(Math.round(5 * 2 * 1.45), pressure(arena), 1);
        int before = pressure(arena);
        arena.tick(120);
        assertEquals(0, friend.absorption, 1e-6);
        assertEquals(before, pressure(arena), "running out is not damage");
        clean(arena);
    }

    @Test void anOathSharesTheDamageOfAFriendAndNeverKills() {
        Arena arena = arena();
        Fighter foe = arena.foe(4, 4), friend = arena.friend(0, 6);
        Player other = (Player) friend.body;
        arena.lookAt(friend);
        assertTrue(arena.cast("earth_oath")); arena.tick(2);
        assertEquals(26, struck(arena, other, foe, 40), 1e-6);
        assertEquals(93, arena.hero.health, 1e-6, "half of what was taken over hurts");
        assertTrue(pressure(arena) > 20, gauge(arena, arena.player));
        arena.hero.health = 6;
        assertEquals(40, struck(arena, other, foe, 40), 1e-6, "more than the guardian can carry");
        assertEquals(6, arena.hero.health, 1e-6);
        arena.hero.health = 100; friend.at.setZ(40); arena.tick(2);
        assertEquals(40, struck(arena, other, foe, 40), 1e-6, "too far away");
        clean(arena);
    }

    @Test void withoutAFriendTheOathRaisesAStoneThatCarriesSome() {
        Arena arena = beginner("earth_oath");
        Fighter foe = arena.foe(0, -4);
        assertTrue(arena.cast("earth_oath")); arena.tick(5);
        assertEquals(88, struck(arena, arena.player, foe, 100), 1e-6);
        assertTrue(pressure(arena) > 0);
        arena.hero.at.setZ(-12);
        assertEquals(100, struck(arena, arena.player, foe, 100), 1e-6, "out of its reach");
        arena.tick(220);
        arena.hero.at.setZ(0);
        assertEquals(100, struck(arena, arena.player, foe, 100), 1e-6, "its time is over");
        clean(arena);
    }

    @Test void standingStillHardensAndOneStepEndsIt() {
        Arena arena = beginner("earth_root");
        Fighter foe = arena.foe(0, 3);
        struck(arena, arena.player, foe, 1); arena.tick(30);
        assertEquals(9.4, struck(arena, arena.player, foe, 10), 1e-6);
        arena.hero.at.setX(1); arena.tick(6);
        assertEquals(10, struck(arena, arena.player, foe, 10), 1e-6);
        clean(arena);
    }

    @Test void theTitanLeavesFourStonesAndFullPressure() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 4), friend = arena.friend(1, 5);
        double all = dealt(arena, "earth_titan", foe, EarthVfx.Titan.BLOWS[2] + 2);
        assertEquals(6, all, .05); assertEquals(3, foe.hits.size());
        assertEquals(100, pressure(arena)); assertTrue(friend.hits.isEmpty());
        foe.hits.clear();
        assertTrue(arena.cast("earth_reprisal")); arena.tick(40);
        double power = arena.tree.talent("earth_reprisal").power(3);
        assertTrue(foe.taken() > power * 1.05, "the mountains burst too: " + foe.taken());
        clean(arena);
    }

    @Test void twoGuardiansKeepTheirPressureApartAndNothingOutlivesThem() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 5), friend = arena.friend(3, 0);
        Player other = (Player) friend.body;
        learn(arena, other, "earth_shockwave");
        arena.hub.hurt(other, foe.body, 10); arena.tick(1);
        assertEquals(20, pressure(arena, other)); assertEquals(0, pressure(arena));
        fill(arena, foe);
        assertTrue(arena.cast("earth_guard")); assertTrue(arena.cast("earth_oath")); arena.tick(10);
        arena.hub.cancel(arena.player);
        assertEquals(10, struck(arena, arena.player, foe, 10), 1e-6, "wall and stone are gone at once");
        assertEquals(0, pressure(arena)); assertEquals(20, pressure(arena, other), "the other one keeps theirs");
        arena.tick(120);
        assertTrue(foe.hits.isEmpty(), "a cancelled wall does not fall on anybody");
        clean(arena);
    }
}
