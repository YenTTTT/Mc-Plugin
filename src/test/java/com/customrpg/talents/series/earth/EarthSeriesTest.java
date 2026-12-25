package com.customrpg.talents.series.earth;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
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
        return text.equals("null") ? 0 : text.contains("全滿") ? 100 : Integer.parseInt(text.substring(text.indexOf("地壓") + 2).replaceAll("§.", "").strip());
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
        Arena plain = arena(), arena = arena();
        double power = arena.tree.talent("earth_shockwave").power(3), alone = dealt(plain, "earth_shockwave", plain.foe(0, 5), 60);
        assertTrue(arena.cast("earth_guard")); arena.tick(6); assertTrue(arena.again("earth_guard")); arena.tick(30);
        double broken = dealt(arena, "earth_shockwave", arena.foe(0, 5), 60);
        assertEquals(power * .12, broken - alone, .01, "the stump on the way throws its stones");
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

    // ---- the stomp

    @Test void theStompCallsMonstersAndHardensWithEveryOneThatComes() {
        Arena arena = arena();
        Fighter friend = arena.friend(0, -2), near = arena.monster(Zombie.class, EntityType.ZOMBIE, 0, 4), boss = arena.monster(Warden.class, EntityType.WARDEN, 5, 5), far = arena.monster(Zombie.class, EntityType.ZOMBIE, 0, 14);
        for (Fighter foe : new Fighter[]{near, boss, far}) foe.memory.put("Target", friend.body);
        assertTrue(arena.cast("earth_taunt")); arena.tick(EarthVfx.Stomp.HIT + 1);
        assertSame(arena.player, target(near)); assertSame(arena.player, target(boss)); assertSame(friend.body, target(far), "out of earshot");
        assertEquals(16, pressure(arena), "eight for each of the two"); assertEquals(3 + 2 * 2, arena.hero.absorption, 1e-6);
        arena.tick(20);
        double power = arena.tree.talent("earth_taunt").power(3);
        assertEquals(power, near.taken(), .01); assertEquals(power * .6, boss.taken(), .01); assertEquals(0, far.taken()); assertTrue(friend.hits.isEmpty());
        near.memory.put("Target", friend.body); arena.tick(2);
        assertSame(arena.player, target(near), "a friend's blow does not turn it away");
        arena.tick(20);
        assertNull(bait(arena, boss), "a boss is over it after two seconds"); assertSame(arena.player, bait(arena, near));
        arena.tick(40);
        assertNull(bait(arena, near));
        clean(arena);
    }

    @Test void aCrowdCountsAsFiveAndAnEmptyFieldAsNothing() {
        Arena arena = arena();
        assertFalse(arena.cast("earth_taunt"), "nobody to shout at");
        for (int i = 0; i < 9; i++) arena.foe(-4 + i, 4);
        assertTrue(arena.cast("earth_taunt")); arena.tick(EarthVfx.Stomp.HIT + 1);
        assertEquals(40, pressure(arena)); assertEquals(13, arena.hero.absorption, 1e-6);
        clean(arena);
    }

    @Test void aStandingStonePassesTheShoutOn() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 11);
        assertFalse(arena.cast("earth_taunt"));
        assertTrue(arena.cast("earth_shockwave")); arena.tick(40);
        assertTrue(arena.cast("earth_taunt")); foe.hits.clear(); arena.tick(30);
        assertSame(arena.player, target(foe)); assertEquals(0, foe.taken(), "it hears the shout, the blow does not reach it");
        clean(arena);
    }

    // ---- the titan

    private static Object target(Fighter monster) { return ((Mob) monster.body).getTarget(); }
    /** Whom a monster has to attack because it was called. */
    private static Object bait(Arena arena, Fighter monster) { return arena.hub.taunts().bait(monster.body); }
    private static Arena titan() { Arena arena = arena(); assertTrue(arena.cast("earth_avatar"), () -> String.valueOf(arena.messages)); return arena; }
    private static double power(Arena arena) { return arena.tree.talent("earth_avatar").power(1); }
    private static double attribute(Arena arena, Attribute which) { return arena.player.getAttribute(which).getValue(); }

    @Test void theTitanGrowsStepByStepCrouchesSmallAndGivesTheBodyBack() {
        Arena arena = arena();
        double reach = attribute(arena, Attribute.ENTITY_INTERACTION_RANGE), step = attribute(arena, Attribute.STEP_HEIGHT);
        assertTrue(arena.cast("earth_avatar"));
        double last = 1; int steps = 0;
        for (int i = 0; i < 30; i++) { arena.tick(1); if (arena.scale() > last) { assertEquals(.25, arena.scale() - last, 1e-9); steps++; } last = arena.scale(); }
        assertEquals(3, steps); assertEquals(1.75, arena.scale(), 1e-9);
        assertEquals(reach + 1.5, attribute(arena, Attribute.ENTITY_INTERACTION_RANGE), 1e-9); assertEquals(1, attribute(arena, Attribute.KNOCKBACK_RESISTANCE), 1e-9);
        arena.crouch(true); arena.tick(3); assertEquals(1, arena.scale(), 1e-9, "small enough for a door");
        arena.crouch(false); arena.tick(30); assertEquals(1.75, arena.scale(), 1e-9);
        assertTrue(gauge(arena, arena.player).contains("泰坦"));
        arena.tick(200);
        assertEquals(1, arena.scale(), 1e-9); assertEquals(reach, attribute(arena, Attribute.ENTITY_INTERACTION_RANGE), 1e-9); assertEquals(step, attribute(arena, Attribute.STEP_HEIGHT), 1e-9);
        assertEquals(0, attribute(arena, Attribute.KNOCKBACK_RESISTANCE), 1e-9); assertFalse(gauge(arena, arena.player).contains("泰坦"));
        clean(arena);
    }

    @Test void underACeilingTheTitanIsOnlyAsLargeAsTheRoom() {
        Arena arena = titan();
        BoundingBox roof = new BoundingBox(-4, Arena.FLOOR + 2.6, -4, 4, Arena.FLOOR + 3.6, 4);
        arena.walls.add(roof); arena.tick(30);
        assertEquals(1.25, arena.scale(), 1e-9);
        arena.walls.set(0, new BoundingBox(-4, Arena.FLOOR + 2, -4, 4, Arena.FLOOR + 3, 4)); arena.tick(4);
        assertEquals(1, arena.scale(), 1e-9);
        arena.walls.clear(); arena.tick(30);
        assertEquals(1.75, arena.scale(), 1e-9);
        clean(arena);
    }

    @Test void everyWeaponHitIsASlamAndFastWeaponsGainNothing() {
        double[] dealt = new double[2];
        for (int way = 0; way < 2; way++) {
            Arena arena = titan(); Fighter foe = arena.foe(0, 3), beside = arena.foe(1.5, 3), apart = arena.foe(0, 7.5), friend = arena.friend(-1, 3);
            for (int t = 0; t < 140; t++) { if (t % (way == 0 ? 7 : 14) == 0) arena.strike(foe); arena.tick(1); }
            dealt[way] = foe.taken(DamagePool.ULTIMATE);
            assertEquals(dealt[way] * .6, beside.taken(), .02); assertEquals(0, apart.taken()); assertTrue(friend.hits.isEmpty());
            clean(arena);
        }
        assertTrue(dealt[0] > 1.5, "ten blows: " + dealt[0]);
        assertEquals(dealt[1], dealt[0], dealt[1] * .15, "twice as fast is not twice as much");
    }

    @Test void aSwingWithoutAHitStillBringsTheFistDown() {
        Arena arena = titan(); Fighter small = arena.foe(1, 3.5);
        arena.tick(30); arena.swing(); arena.tick(8);
        assertEquals(1, small.hits.size());
        clean(arena);
    }

    @Test void blowsAgainstTheShellFeedTheNextSlam() {
        Arena arena = titan(); Fighter foe = arena.foe(0, 3);
        arena.tick(30);
        arena.swing(); arena.tick(8); double weak = foe.taken(); foe.hits.clear();
        assertEquals(7, struck(arena, arena.player, foe, 10), 1e-6); assertTrue(pressure(arena) > 0, "what the shell caught is pressure");
        arena.hurt(foe, 20); arena.tick(20); int before = pressure(arena);
        arena.swing(); arena.tick(8);
        assertEquals(before - 10, pressure(arena)); assertTrue(foe.taken() > weak * 1.3, foe.taken() + " after " + weak);
        clean(arena);
    }

    @Test void aLandingShakesTheGroundOnceInTwoSeconds() {
        Arena arena = titan(); Fighter foe = arena.foe(3, 0), far = arena.foe(0, 6);
        arena.tick(30);
        for (int jump = 0; jump < 2; jump++) { arena.hero.velocity = new Vector(0, .5, 0); arena.tick(16); }
        assertEquals(1, foe.hits.size()); assertEquals(power(arena) * .07, foe.taken(), .01); assertEquals(0, far.taken());
        arena.tick(20); arena.hero.velocity = new Vector(0, .2, 0); arena.tick(16);
        assertEquals(1, foe.hits.size(), "a hop is no landing");
        arena.hero.velocity = new Vector(0, .5, 0); arena.tick(16);
        assertEquals(2, foe.hits.size());
        clean(arena);
    }

    @Test void monstersKeepTurningToTheTitan() {
        Arena arena = arena(); Fighter friend = arena.friend(0, -3), foe = arena.monster(Zombie.class, EntityType.ZOMBIE, 0, 6), boss = arena.monster(Warden.class, EntityType.WARDEN, 5, 5);
        foe.memory.put("Target", friend.body); boss.memory.put("Target", friend.body);
        assertTrue(arena.cast("earth_avatar"));
        int mine = 0, bosses = 0;
        for (int t = 0; t < 240; t++) { arena.tick(1); if (bait(arena, foe) == arena.player) mine++; if (bait(arena, boss) == arena.player) bosses++; }
        assertTrue(mine > 200, "a monster listens all the time: " + mine); assertEquals(mine / 2.0, bosses, 25, "a boss half of it");
        arena.tick(70); assertNull(bait(arena, foe));
        clean(arena);
    }

    @Test void aLoneBossTakesAboutThePowerOfTheTitanFromAGoodPlayer() {
        Arena arena = titan(); Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 3); boss.width = 1.4; boss.height = 3;
        for (int t = 0; t < 260; t++) {
            if (t % 13 == 0) arena.strike(boss);
            if (t % 48 == 30) arena.hero.velocity = new Vector(0, .5, 0);
            if (t % 40 == 20) arena.hurt(boss, 8);
            arena.tick(1);
        }
        double share = boss.taken(DamagePool.ULTIMATE) / power(arena);
        assertTrue(share >= .8 && share <= 1.3, "share of the power: " + share);
        clean(arena);
    }

    @Test void theSecondPressBurstsTheShellAndLeavesFourStones() {
        Arena arena = titan(); Fighter foe = arena.foe(0, 4), friend = arena.friend(2, 2);
        arena.tick(10); assertFalse(arena.open("earth_avatar"), "the same press does not end it");
        arena.tick(30); fill(arena, foe); assertTrue(arena.again("earth_avatar"));
        assertEquals(1, arena.scale(), 1e-9);
        arena.tick(EarthVfx.Shed.LAND + 1);
        assertEquals(power(arena) * .1, foe.taken(), .01); assertEquals(0, pressure(arena)); assertTrue(friend.hits.isEmpty());
        arena.tick(20); assertFalse(arena.open("earth_avatar"));
        foe.hits.clear(); foe.at.setX(0); foe.at.setZ(4);
        double own = arena.tree.talent("earth_reprisal").power(3);
        assertTrue(arena.cast("earth_reprisal"), "the stones stand"); arena.tick(40);
        assertEquals(own * .4, foe.taken() , .02, "four of them burst; the ring itself is too small without pressure");
        clean(arena);
    }

    @Test void twoTitansAreIndependentAndACancelledOneOnlyShrinks() {
        Arena arena = titan(); Fighter foe = arena.foe(0, 3), friend = arena.friend(-6, 0);
        Player other = (Player) friend.body;
        learn(arena, other, "earth_avatar");
        assertTrue(arena.hub.cast(other, arena.tree.talent("earth_avatar"), 1)); arena.tick(30);
        assertEquals(1.75, other.getAttribute(Attribute.SCALE).getValue(), 1e-9);
        arena.strike(foe); arena.hub.cancel(arena.player); foe.hits.clear();
        assertEquals(1, arena.scale(), 1e-9); assertEquals(0, attribute(arena, Attribute.KNOCKBACK_RESISTANCE), 1e-9);
        arena.tick(40);
        assertTrue(foe.hits.isEmpty(), "neither the fist on its way nor a burst"); assertFalse(arena.cast("earth_reprisal"), "no stones either");
        assertEquals(1.75, other.getAttribute(Attribute.SCALE).getValue(), 1e-9);
        arena.tick(260); assertEquals(1, other.getAttribute(Attribute.SCALE).getValue(), 1e-9);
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
