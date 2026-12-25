package com.customrpg.talents.series.storm;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StormSeriesTest {
    private static final double CLOSE = 1e-6;
    private static final String[] SKILLS = {"storm_arc", "storm_strike", "storm_gust", "storm_rod", "storm_dash", "storm_ball", "storm_flip", "storm_whirl", "storm_cloud", "storm_surge", "storm_unity"};

    private final Arena arena = Arena.of(TalentBranch.STORM);

    private static StormSeries storm(Arena arena) { return (StormSeries) arena.hub.of(TalentBranch.STORM); }
    private void charge(Fighter foe, Pole pole, int count) { storm(arena).charges.add(arena.player, foe.body, pole, count); }
    /** The charge of an enemy as the player reads it over its head: +++, -- or nothing. */
    private static String read(Arena arena, Player player, Fighter foe) {
        Pole pole = storm(arena).charges.sign(player, foe.body);
        return pole == null ? "" : (pole == Pole.PLUS ? "+" : "-").repeat(storm(arena).charges.count(player, foe.body));
    }
    private String read(Fighter foe) { return read(arena, arena.player, foe); }
    private double power(String skill) { return arena.tree.talent(skill).power(arena.tree.talent(skill).maxRank()); }
    private static double apart(Fighter a, Fighter b) { return a.at.distance(b.at); }

    @Test void weaponHitsChargeUpToThreeAndEverySkillTurnsTheSign() {
        Fighter foe = arena.foe(0, 4);
        arena.basics(foe, 2);
        assertEquals("++", read(foe));
        arena.basics(foe, 3);
        assertEquals("+++", read(foe), "three is the limit");
        assertTrue(foe.hits.isEmpty(), "charging alone does no damage");
        assertTrue(storm(arena).gauge(arena.player).contains(Pole.PLUS.text));

        arena.look(180, 20);
        assertFalse(arena.cast("storm_arc"), "nobody behind the hero");
        assertTrue(storm(arena).gauge(arena.player).contains(Pole.PLUS.text), "a skill that was refused turns nothing");
        assertTrue(arena.cast("storm_rod"));
        assertTrue(storm(arena).gauge(arena.player).contains(Pole.MINUS.text));
    }

    @Test void oppositeChargesSetEachOtherOffAndComeTogether() {
        Fighter near = arena.foe(2.5, 5), partner = arena.foe(-2.5, 5), equal = arena.foe(2.5, 7);
        charge(near, Pole.MINUS, 3); charge(partner, Pole.PLUS, 2); charge(equal, Pole.MINUS, 1);
        double before = apart(near, partner);
        arena.basic(near); arena.tick(1);
        assertEquals("", read(near));
        assertEquals("", read(partner));
        assertEquals("-", read(equal), "an equal charge is no partner, however close it is");
        assertEquals(3 * StormSeries.SPARK, near.taken(), CLOSE);
        assertEquals(2 * StormSeries.SPARK, partner.taken(), CLOSE);
        arena.tick(25);
        assertTrue(apart(near, partner) < before - 3, "they are dragged together, " + apart(near, partner) + " are left");
        assertTrue(near.at.getX() > partner.at.getX() - .6, "and do not fly past each other");
    }

    @Test void aLoneBossDischargesIntoTheGroundAndHarderNextToARod() {
        for (boolean rod : new boolean[]{false, true}) {
            Arena alone = Arena.of(TalentBranch.STORM);
            Fighter boss = alone.monster(Warden.class, EntityType.WARDEN, 0, 6);
            boss.memory.remove("Target");
            storm(alone).charges.add(alone.player, boss.body, Pole.MINUS, 3);
            // Close to its feet, but the boss is hit before the rod draws its first bolt.
            if (rod) { alone.look(0, 30); assertTrue(alone.cast("storm_rod")); storm(alone).charges.take(alone.player, boss.body); storm(alone).charges.add(alone.player, boss.body, Pole.PLUS, 3); }
            alone.basic(boss); alone.tick(1);
            assertEquals("", read(alone, alone.player, boss));
            assertEquals(3 * StormSeries.SPARK * (rod ? StormSeries.EARTHED : 1), boss.taken(), CLOSE);
            assertEquals(6, boss.at.getZ(), CLOSE, "nothing to be dragged to");
        }
    }

    @Test void theStrikeCashesInTheChargeOfItsTarget() {
        Fighter empty = arena.foe(0, 5);
        arena.lookAt(empty);
        assertTrue(arena.cast("storm_strike")); arena.tick(20);
        assertEquals(.4 * power("storm_strike"), empty.taken(), CLOSE);

        Fighter full = arena.foe(5, 0);
        charge(full, Pole.PLUS, 3);
        arena.lookAt(full);
        assertTrue(arena.cast("storm_strike")); arena.tick(16);
        assertEquals(power("storm_strike"), full.taken(), CLOSE);
        assertEquals("", read(full));
        assertTrue(arena.hub.controls().stunned(full.body));
    }

    @Test void aSecondArcFindsOppositeChargesEverywhere() {
        List<Fighter> foes = List.of(arena.foe(0, 4), arena.foe(2, 7), arena.foe(-1, 10), arena.foe(1, 13));
        arena.lookAt(foes.getFirst());
        assertTrue(arena.cast("storm_arc")); arena.tick(20);
        assertEquals(List.of("+", "-", "+", "-"), foes.stream().map(this::read).toList());
        List<Double> first = foes.stream().map(Fighter::taken).toList();
        arena.lookAt(foes.getFirst());
        assertTrue(arena.cast("storm_arc")); arena.tick(40);
        for (int i = 0; i < foes.size(); i++) assertTrue(foes.get(i).taken() > first.get(i) * 2, "the second arc adds its discharge on " + i);
    }

    @Test void everyChainEndsAndTouchesNobodyTwice() {
        List<Fighter> ring = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Fighter foe = arena.foe(3 * Math.cos(i * Math.PI / 6), 6 + 3 * Math.sin(i * Math.PI / 6));
            charge(foe, i % 2 == 0 ? Pole.MINUS : Pole.PLUS, 3); ring.add(foe);
        }
        arena.basic(ring.getFirst()); arena.tick(100);
        int links = (int) arena.tree.talent("storm_conductor").value("links", 3);
        assertEquals(2 + links, ring.stream().filter(f -> !f.hits.isEmpty()).count(), "the first, its partner and one more for each link");
        assertTrue(ring.stream().allMatch(f -> f.hits.size() <= 1));

        // Between a lone enemy and a rod the arc comes back once and not for ever.
        Arena alone = Arena.of(TalentBranch.STORM);
        Fighter foe = alone.foe(0, 8);
        alone.look(0, 14);
        assertTrue(alone.cast("storm_rod")); alone.tick(8);
        alone.lookAt(foe);
        assertTrue(alone.cast("storm_arc")); alone.tick(60);
        long arcs = foe.hits.stream().filter(hit -> hit.k() > .3).count();
        assertEquals(2, arcs);
    }

    @Test void flippingSetsOffEveryPairAndLeavesTheOtherSign() {
        Fighter a = arena.foe(2, 5), b = arena.foe(-2, 5), untouched = arena.foe(0, 9);
        assertFalse(arena.cast("storm_flip"), "nothing to turn");
        charge(a, Pole.PLUS, 3); charge(b, Pole.PLUS, 3);
        assertTrue(arena.cast("storm_flip")); arena.tick(30);
        assertEquals(power("storm_flip"), a.taken() + b.taken() - Math.min(a.taken(), b.taken()), CLOSE);
        assertTrue(Math.min(a.taken(), b.taken()) > 0, "two equal signs go off against each other as well");
        assertEquals(List.of("-", "-", ""), List.of(read(a), read(b), read(untouched)));
        assertTrue(untouched.hits.isEmpty());
    }

    @Test void theGustThrowsEqualsAndHooksOpposites() {
        Fighter equal = arena.foe(1.5, 4), opposite = arena.foe(-1.5, 5);
        charge(equal, Pole.PLUS, 2); charge(opposite, Pole.MINUS, 1);
        assertTrue(arena.cast("storm_gust")); arena.tick(30);
        assertTrue(equal.at.getZ() > 5.5, "thrown to " + equal.at.getZ());
        assertTrue(opposite.at.getZ() < 3.5, "hooked to " + opposite.at.getZ());
    }

    // ---- everything into one

    private double unity(String key) { return arena.tree.talent("storm_unity").value(key, 1); }
    private static void wait(Arena arena) { arena.tick(UnityVfx.GATHER + 4); }

    @Test void theStrokeTakesEveryChargeAndHurtsOnlyOne() {
        Fighter target = arena.foe(0, 8), left = arena.foe(5, 6), right = arena.foe(-6, 12), beside = arena.foe(.9, 8.5), far = arena.foe(0, 27);
        charge(target, Pole.PLUS, 3); charge(left, Pole.MINUS, 3); charge(right, Pole.PLUS, 1); charge(far, Pole.PLUS, 3);
        arena.lookAt(target);
        assertTrue(storm(arena).gauge(arena.player).contains("120%"), storm(arena).gauge(arena.player));
        assertTrue(arena.cast("storm_unity"));
        assertEquals(List.of("", "", "", "+++"), List.of(read(target), read(left), read(right), read(far)), "it takes what is in reach");
        arena.tick(UnityVfx.GATHER - 3);
        assertTrue(target.hits.isEmpty(), "nothing before the stroke");
        arena.tick(7);
        assertEquals(1, target.hits.size(), "one stroke");
        assertEquals(1.2 * power("storm_unity"), target.taken(DamagePool.ULTIMATE), CLOSE);
        arena.tick(100);
        assertEquals(1, target.hits.size());
        for (Fighter other : List.of(left, right, beside, far)) assertTrue(other.hits.isEmpty(), "nobody else is hurt");
    }

    @Test void chargeDecidesWhatTheStrokeIsWorth() {
        double[] wanted = {unity("empty"), .6 + .4 / 3, .6 + .8 / 3, 1};
        for (int count = 0; count <= 3; count++) {
            Arena alone = Arena.of(TalentBranch.STORM);
            Fighter boss = alone.monster(Warden.class, EntityType.WARDEN, 0, 6);
            boss.boss = true;
            storm(alone).charges.add(alone.player, boss.body, Pole.MINUS, count);
            alone.lookAt(boss);
            assertTrue(alone.cast("storm_unity")); wait(alone);
            assertEquals(wanted[count] * power("storm_unity"), boss.taken(), CLOSE, count + " charges on a lone boss");
        }
        // However many give, the crowd adds no more than its limit.
        Fighter target = arena.foe(0, 6);
        charge(target, Pole.PLUS, 3);
        for (int i = 0; i < 9; i++) charge(arena.foe(-8 + 2 * i, 10), Pole.MINUS, 3);
        arena.lookAt(target);
        assertTrue(arena.cast("storm_unity")); wait(arena);
        assertEquals((1 + unity("most")) * power("storm_unity"), target.taken(), CLOSE);
    }

    @Test void theStrokeFollowsItsTargetBehindAWall() {
        Fighter target = arena.foe(0, 6);
        arena.wall(2, 0, 2.5, 20, 6);
        charge(target, Pole.PLUS, 3);
        arena.lookAt(target);
        assertTrue(arena.cast("storm_unity"));
        arena.tick(5); target.at.setX(6);
        arena.tick(UnityVfx.GATHER);
        assertEquals(power("storm_unity"), target.taken(), CLOSE);
    }

    @Test void aDeadTargetLeavesItsChargeToTheNext() {
        Fighter target = arena.foe(0, 6), next = arena.foe(3, 8), other = arena.foe(-6, 8);
        charge(target, Pole.PLUS, 3);
        arena.lookAt(target);
        assertTrue(arena.cast("storm_unity"));
        arena.tick(UnityVfx.GATHER - 2);
        arena.kill(target);
        arena.tick(4);
        assertTrue(next.hits.isEmpty(), "first the jump is seen");
        arena.tick(UnityVfx.QUIET);
        assertEquals(power("storm_unity"), next.taken(), CLOSE);
        assertTrue(other.hits.isEmpty());
    }

    @Test void withoutAnybodyTheStrokeHitsTheGround() {
        Fighter target = arena.foe(0, 6), distant = arena.foe(0, 18);
        arena.lookAt(target);
        assertTrue(arena.cast("storm_unity"));
        arena.tick(5); arena.kill(target);
        arena.tick(80);
        assertTrue(distant.hits.isEmpty());
        assertEquals(0, arena.vfx.stats().active());
        arena.look(180, 0);
        assertFalse(arena.cast("storm_unity"), "it needs somebody");
    }

    @Test void theStrokeStaysSmallEnoughToDraw() {
        Fighter target = arena.foe(0, 8);
        charge(target, Pole.PLUS, 3);
        for (int i = 0; i < 10; i++) charge(arena.foe(-10 + 2 * i, 14), i % 2 == 0 ? Pole.PLUS : Pole.MINUS, 3);
        arena.lookAt(target);
        assertTrue(arena.cast("storm_unity"));
        int before = 0, after = 0;
        for (int i = 0; i < UnityVfx.GATHER + 40; i++) {
            arena.tick(1);
            if (i < UnityVfx.GATHER - 1) before = Math.max(before, arena.vfx.stats().models()); else after = Math.max(after, arena.vfx.stats().models());
        }
        assertTrue(before <= 48 && after <= 92, before + " models before and " + after + " at the stroke");
        assertEquals(0, arena.rejectedModels);
    }

    // ---- ball lightning

    @Test void theBallStrikesTheClosestAndTurnsItsSign() {
        Fighter near = arena.foe(0, 4), far = arena.foe(0, 13);
        charge(near, Pole.PLUS, 2);
        arena.lookAt(near);
        assertTrue(arena.cast("storm_ball"));
        arena.tick(StormSeries.BEAT + Current.TRAVEL + 1);
        assertEquals(1, near.hits.size());
        assertEquals("--", read(near), "the same strength, the other sign");
        arena.tick(StormSeries.BEAT);
        assertEquals("++", read(near));
        arena.tick(120);
        assertEquals(power("storm_ball") * (1 - StormSeries.BURST), near.taken(), power("storm_ball") * .07, "without the end only its strokes");
        assertTrue(far.hits.isEmpty());
        assertFalse(arena.open("storm_ball"), "its time is over");
    }

    @Test void theBallGoesWhereItsOwnerLooks() {
        Fighter right = arena.foe(9, 1);
        arena.look(0, 0);
        assertTrue(arena.cast("storm_ball")); arena.tick(20);
        assertTrue(right.hits.isEmpty());
        arena.lookAt(right); arena.tick(75);
        assertFalse(right.hits.isEmpty(), "led to the side");
    }

    @Test void theSecondPressCarriesItsOwnerThereAndGoesOff() {
        Fighter foe = arena.foe(0, 6), beside = arena.foe(-1.5, 7.5), out = arena.foe(0, 12);
        Fighter friend = arena.friend(-1, 5);
        arena.lookAt(foe);
        assertTrue(arena.cast("storm_ball")); arena.tick(75);
        double before = foe.taken(), aside = beside.taken();
        assertTrue(arena.again("storm_ball"));
        assertTrue(arena.hero.at.getZ() > 3.5, "stands at " + arena.hero.at.getZ());
        double burst = power("storm_ball") * StormSeries.BURST;
        assertEquals(burst * 1.6, foe.taken() - before + beside.taken() - aside, CLOSE);
        assertTrue(out.hits.isEmpty()); assertTrue(friend.hits.isEmpty());
        int hits = foe.hits.size();
        arena.tick(60);
        assertEquals(hits, foe.hits.size(), "the ball is gone");
        assertFalse(arena.open("storm_ball"));
    }

    @Test void aPatientOwnerGetsTheWholePowerOutOfOneBoss() {
        for (int others = 0; others <= 2; others += 2) {
            Arena scene = Arena.of(TalentBranch.STORM);
            Fighter boss = scene.monster(Warden.class, EntityType.WARDEN, 0, 5);
            boss.boss = true;
            for (int i = 0; i < others; i++) scene.foe(-1.2, 6.5 + i * .5);
            scene.lookAt(boss);
            assertTrue(scene.cast("storm_ball"));
            for (int i = 0; i < 98; i++) { scene.lookAt(boss); scene.tick(1); }
            assertTrue(scene.again("storm_ball")); scene.tick(10);
            double all = scene.fighters.stream().filter(f -> f != scene.hero).mapToDouble(Fighter::taken).sum();
            assertTrue(all >= power("storm_ball") * .85 && all <= power("storm_ball") * (others == 0 ? 1.01 : 1.6), all + " with " + others + " others");
        }
    }

    @Test void nobodyFollowsTheBallThroughAWall() {
        arena.look(0, 0);
        assertTrue(arena.cast("storm_ball")); arena.tick(40);
        arena.wall(-20, 2, 20, 2.4, 8);
        assertTrue(arena.again("storm_ball"));
        assertEquals(0, arena.hero.at.getZ(), CLOSE);
        assertTrue(arena.open("storm_ball"), "the key stays open");
        arena.walls.clear();
        assertTrue(arena.again("storm_ball"));
        assertTrue(arena.hero.at.getZ() > 2.5);
    }

    @Test void anArcDividesAtTheBall() {
        for (boolean ball : new boolean[]{false, true}) {
            Arena scene = Arena.of(TalentBranch.STORM);
            Fighter first = scene.foe(0, 7);
            List<Fighter> all = new ArrayList<>(List.of(first));
            for (int i = 0; i < 5; i++) { all.add(scene.foe(-3 - i * 2.5, 8)); all.add(scene.foe(4 + i * 2.5, 6)); }
            scene.look(0, 0);
            if (ball) { assertTrue(scene.cast("storm_ball")); scene.tick(5); all.forEach(f -> f.hits.clear()); }
            scene.lookAt(first);
            assertTrue(scene.cast("storm_arc")); scene.tick(25);
            long struck = all.stream().filter(f -> f.hits.stream().anyMatch(hit -> hit.k() > .3)).count();
            assertTrue(all.stream().allMatch(f -> f.hits.stream().filter(hit -> hit.k() > .3).count() <= 1), "no arc finds the same body twice");
            if (ball) assertTrue(struck > 7, "only " + struck); else assertTrue(struck <= 7, struck + " without a ball");
        }
    }

    @Test void twoPlayersHaveTheirOwnBallAndStroke() {
        Fighter foe = arena.foe(0, 6), other = arena.friend(3, 0);
        Player second = (Player) other.body;
        for (String id : List.of("storm_unity", "storm_ball")) arena.talents.getPlayerTalents(second).setTalentLevel(id, 1);
        charge(foe, Pole.PLUS, 3);
        storm(arena).charges.add(second, foe.body, Pole.MINUS, 3);
        arena.lookAt(foe);
        other.at.setYaw((float) Math.toDegrees(Math.atan2(3, 6)));
        assertTrue(arena.cast("storm_unity"));
        assertEquals("---", read(arena, second, foe), "charge of others stays theirs");
        assertTrue(arena.hub.cast(second, arena.tree.talent("storm_ball"), 1));
        assertTrue(arena.hub.cast(second, arena.tree.talent("storm_unity"), 1));
        arena.hub.cancel(second);
        wait(arena);
        assertEquals(power("storm_unity"), foe.taken(), CLOSE, "one leaves, the other's stroke still falls");
        assertFalse(arena.hub.open(second, arena.tree.talent("storm_ball")));
    }

    @Test void twoPlayersKeepTheirOwnSigns() {
        Fighter other = arena.friend(3, 0), foe = arena.foe(0, 4);
        Player second = (Player) other.body;
        arena.talents.getPlayerTalents(second).setTalentLevel("storm_arc", 1);
        arena.basics(foe, 2);
        other.at.setYaw((float) Math.toDegrees(Math.atan2(3, 4)));
        assertTrue(arena.hub.cast(second, arena.tree.talent("storm_arc"), 1));
        arena.tick(20);
        assertEquals("+", read(arena, second, foe));
        double before = foe.taken();
        arena.hub.basicHit(second, foe.body, 20); arena.tick(1);
        assertEquals("", read(arena, second, foe), "the second player's signs meet");
        assertTrue(foe.taken() > before);
        assertEquals("++", read(foe), "and leave those of the first alone");
        arena.hub.basicHit(second, foe.body, 20); arena.tick(1);
        assertEquals("-", read(arena, second, foe));
        arena.hub.cancel(second); arena.tick(1);
        assertEquals("", read(arena, second, foe));
        assertEquals("++", read(foe));
        assertTrue(storm(arena).gauge(arena.player).contains(Pole.PLUS.text), "only a player's own skills turn the sign");
    }

    // ---- whirlwind

    private static final int WHIRL = 60;
    private static double away(Arena arena, Fighter foe) { return Math.hypot(foe.at.getX() - arena.hero.at.getX(), foe.at.getZ() - arena.hero.at.getZ()); }

    @Test void theWindCarriesEverybodyRoundAndKeepsTheEyeEmpty() {
        Fighter close = arena.foe(.2, 1), middle = arena.foe(0, 4), rim = arena.foe(-5.5, 0), out = arena.foe(0, 9);
        Fighter friend = arena.friend(3, 0);
        assertTrue(arena.cast("storm_whirl"));
        double turned = 0, last = Math.atan2(middle.at.getX(), middle.at.getZ());
        for (int i = 0; i < WHIRL; i++) {
            arena.tick(1);
            double now = Math.atan2(middle.at.getX(), middle.at.getZ());
            turned += Math.IEEEremainder(now - last, Math.PI * 2); last = now;
            if (i > 15) for (Fighter foe : List.of(close, middle, rim)) assertTrue(away(arena, foe) > WindVfx.EYE && away(arena, foe) < 6, "at " + away(arena, foe));
        }
        assertTrue(turned > Math.PI * 1.5, "came round by " + turned);
        assertTrue(out.hits.isEmpty()); assertEquals(9, out.at.getZ(), CLOSE);
        assertEquals(3, friend.at.getX(), CLOSE); assertTrue(friend.hits.isEmpty());
    }

    @Test void neighboursRubToOppositeSignsAndGoOffTogether() {
        List<Fighter> foes = List.of(arena.foe(0, 4), arena.foe(4, 0), arena.foe(0, -4), arena.foe(-4, 0));
        assertTrue(arena.cast("storm_whirl")); arena.tick(WHIRL + 1);
        for (int i = 0; i < 4; i++) {
            assertEquals(3, read(foes.get(i)).length());
            assertNotEquals(read(foes.get(i)), read(foes.get((i + 1) % 4)), "neighbours");
        }
        List<Double> before = foes.stream().map(Fighter::taken).toList();
        arena.tick(8);
        for (int i = 0; i < 4; i++) { assertEquals("", read(foes.get(i))); assertTrue(foes.get(i).taken() > before.get(i)); }
    }

    @Test void aBossStaysButPaysTheWholePower() {
        for (double far : new double[]{1.2, 5}) {
            Arena scene = Arena.of(TalentBranch.STORM);
            Fighter boss = scene.monster(Warden.class, EntityType.WARDEN, 0, far);
            boss.boss = true;
            assertTrue(scene.cast("storm_whirl")); scene.tick(WHIRL);
            assertEquals(far, boss.at.getZ(), CLOSE);
            assertEquals(3, read(scene, scene.player, boss).length());
            scene.tick(20);
            assertEquals(power("storm_whirl"), boss.taken(), CLOSE);
        }
    }

    @Test void theWindGoesWithItsCasterAndWallsStopIt() {
        Fighter foe = arena.foe(0, 4);
        arena.hero.walk = new org.bukkit.util.Vector(.2, 0, 0);
        assertTrue(arena.cast("storm_whirl")); arena.tick(WHIRL - 1);
        assertTrue(arena.hero.at.getX() > 8 && away(arena, foe) < 6);

        Arena room = Arena.of(TalentBranch.STORM);
        Fighter stuck = room.foe(0, 4);
        room.wall(1, 2.2, 1.4, 8, 5); room.wall(-1.4, 2.2, -1, 8, 5);
        assertTrue(room.cast("storm_whirl")); room.tick(WHIRL - 1);
        assertTrue(Math.abs(stuck.at.getX()) < 1, "between two walls at " + stuck.at.getX());
    }

    // ---- cloud

    @Test void theCloudStrikesSignAfterSign() {
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe);
        assertTrue(arena.cast("storm_cloud"));
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < 230; i++) { arena.tick(1); seen.add(read(foe)); }
        assertEquals(Set.of("", "+"), seen, "every second bolt sets off what the one before has left");
        assertEquals(4, foe.hits.stream().filter(hit -> hit.k() > .2).count());
        assertEquals(0, arena.vfx.stats().active());
    }

    @Test void theCloudFindsRoomUnderALowCeiling() {
        Fighter boss = arena.foe(0, 5); boss.boss = true; arena.lookAt(boss);
        arena.walls.add(new org.bukkit.util.BoundingBox(-3, Arena.FLOOR + 2, 2, 3, Arena.FLOOR + 3, 9));
        assertTrue(arena.cast("storm_cloud")); arena.tick(190);
        assertTrue(boss.hits.size() >= 5, "bolts that came down: " + boss.hits.size());
    }

    @Test void theCloudKeepsItsBoltWhileItsCasterIsStunned() {
        Fighter boss = arena.foe(0, 5); boss.boss = true; arena.lookAt(boss);
        assertTrue(arena.cast("storm_cloud")); arena.tick(10);
        arena.hub.controls().stun(null, arena.player, 30); arena.tick(29);
        assertTrue(boss.hits.isEmpty(), "it would hurt nobody");
        arena.tick(12); assertEquals(1, boss.hits.size());
    }

    @Test void whoeverStrikesUnderTheCloudIsAnswered() {
        for (boolean friendly : new boolean[]{false, true}) {
            Arena scene = Arena.of(TalentBranch.STORM);
            Fighter foe = scene.foe(0, 6), other = scene.foe(3, 6), friend = scene.friend(1, 4);
            scene.lookAt(foe);
            assertTrue(scene.cast("storm_cloud")); scene.tick(26);
            int before = foe.hits.size();
            if (friendly) scene.hub.hurt((Player) friend.body, other.body, 5); else scene.hurt(other, 5);
            scene.tick(CloudVfx.GROWL + 3);
            assertEquals(before, foe.hits.size(), "somebody else's blow");
            for (int i = 0; i < 160; i++) {
                if (i % 5 == 0) { if (friendly) scene.hub.hurt((Player) friend.body, foe.body, 1); else scene.hurt(foe, 1); }
                scene.tick(1);
            }
            assertEquals(6, foe.hits.stream().filter(hit -> hit.k() > .2).count(), "no more than it holds");
            assertTrue(foe.taken() <= 1.5 * power("storm_cloud") && foe.taken() >= .9 * power("storm_cloud"), "took " + foe.taken());
            assertTrue(other.hits.isEmpty());
        }
    }

    @Test void theCloudDriftsToTheNextWithTheBoltsItHasLeft() {
        Fighter foe = arena.foe(0, 6), next = arena.foe(6, 8), far = arena.foe(-14, 6);
        arena.lookAt(foe);
        assertTrue(arena.cast("storm_cloud")); arena.tick(30);
        arena.kill(foe); arena.tick(12);
        assertTrue(next.hits.isEmpty(), "it needs a moment");
        arena.tick(180);
        assertEquals(3, next.hits.stream().filter(hit -> hit.k() > .2).count());
        assertTrue(far.hits.isEmpty());
    }

    // ---- surge

    private static double pace(Player player) { return Objects.requireNonNull(player.getAttribute(Attribute.MOVEMENT_SPEED)).getValue() / .25; }

    @Test void theSurgeGoesToAFriendAndHalfOfItStays() {
        Fighter friend = arena.friend(0, 5), foe = arena.foe(1, 7), second = arena.foe(-1, 8);
        Player other = (Player) friend.body;
        arena.lookAt(friend);
        assertTrue(arena.cast("storm_surge"));
        assertEquals(1.25, arena.hub.haste(other), CLOSE); assertEquals(1.125, arena.hub.haste(arena.player), CLOSE);
        assertEquals(1.15, pace(other), CLOSE); assertEquals(1.075, pace(arena.player), CLOSE);
        for (int i = 0; i < 2; i++) { arena.basic(friend, foe); arena.tick(10); }
        assertTrue(foe.hits.isEmpty(), "two hits only light the lamps");
        assertEquals("", read(foe));
        arena.basic(friend, foe); arena.tick(6);
        assertEquals(1, foe.hits.size()); assertEquals(1, second.hits.size());
        assertEquals("-", read(foe), "charged for the one who cast it"); assertEquals("+", read(second));
        arena.tick(160);
        for (Player player : List.of(other, arena.player)) { assertEquals(1, arena.hub.haste(player), CLOSE); assertEquals(1, pace(player), CLOSE); }
    }

    @Test void slowAndFastWeaponsGetTheSameOutOfIt() {
        for (int interval : new int[]{8, 12, 20}) {
            Arena scene = Arena.of(TalentBranch.STORM);
            Fighter boss = scene.monster(Warden.class, EntityType.WARDEN, 0, 3);
            boss.boss = true;
            assertTrue(scene.cast("storm_surge"));
            for (int i = 0; i < 170; i++) { if (i % interval == 0) scene.basic(boss); scene.tick(1); }
            double sparks = boss.taken(DamagePool.TALENT);
            assertTrue(sparks >= .6 * power("storm_surge") && sparks <= 1.5 * power("storm_surge"), interval + " ticks a swing: " + sparks);
        }
    }

    @Test void whateverEndsTheSurgeGivesEverythingBack() {
        for (boolean caster : new boolean[]{true, false}) {
            Arena scene = Arena.of(TalentBranch.STORM);
            Fighter friend = scene.friend(0, 5);
            Player other = (Player) friend.body;
            scene.lookAt(friend);
            assertTrue(scene.cast("storm_surge")); scene.tick(10);
            scene.hub.cancel(caster ? scene.player : other); scene.tick(1);
            assertEquals(1, scene.hub.haste(other), CLOSE); assertEquals(1, pace(other), CLOSE);
            assertEquals(caster ? 1 : 1.125, scene.hub.haste(scene.player), CLOSE, "one who leaves does not take it from the other");
            assertEquals(caster ? 1 : 1.075, pace(scene.player), CLOSE);
            scene.hub.clear();
            assertEquals(1, scene.hub.haste(scene.player), CLOSE); assertEquals(1, pace(scene.player), CLOSE);
        }
    }

    @Test void halfOfOnesOwnNeverReplacesTheGiftOfAFriend() {
        Fighter friend = arena.friend(0, 5);
        Player other = (Player) friend.body;
        arena.talents.getPlayerTalents(other).setTalentLevel("storm_surge", 3);
        friend.at.setYaw(180);
        assertTrue(arena.hub.cast(other, arena.tree.talent("storm_surge"), 3));
        arena.tick(5);
        arena.lookAt(friend);
        assertTrue(arena.cast("storm_surge"));
        assertEquals(1.25, arena.hub.haste(arena.player), CLOSE);
        assertEquals(1.25, arena.hub.haste(other), CLOSE);
    }

    // ---- variants

    @Test void whatFlewAwayComesBackCharged() {
        for (boolean learned : new boolean[]{true, false}) {
            Arena scene = learned ? Arena.of(TalentBranch.STORM) : Arena.of(TalentBranch.STORM).without("storm_gust_pull");
            Fighter equal = scene.foe(.5, 4), hooked = scene.foe(-1.5, 5);
            storm(scene).charges.add(scene.player, equal.body, Pole.PLUS, 1); storm(scene).charges.add(scene.player, hooked.body, Pole.MINUS, 1);
            assertTrue(scene.cast("storm_gust")); scene.tick(25);
            double far = equal.at.getZ(), before = equal.taken(), other = hooked.taken();
            assertTrue(far > 5);
            assertEquals(learned, scene.again("storm_gust"));
            scene.tick(30);
            if (!learned) continue;
            assertTrue(equal.at.getZ() < 3, "lies at " + equal.at.getZ());
            assertEquals("+++", read(scene, scene.player, equal));
            assertEquals(.25 * power("storm_gust"), equal.taken() - before, CLOSE);
            assertEquals(other, hooked.taken(), CLOSE, "only those that flew");
            assertTrue(storm(scene).gauge(scene.player).contains(Pole.MINUS.text));
            scene.basic(equal); scene.tick(2);
            assertEquals("", read(scene, scene.player, equal), "the next blow sets it off");
        }
    }

    /** What is left of a blow of ten. */
    private static double blow(Arena arena, Fighter victim, Fighter attacker) {
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        double[] damage = {10};
        when(event.getDamage()).thenAnswer(call -> damage[0]);
        doAnswer(call -> { damage[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        arena.hub.mitigate(event, (Player) victim.body, attacker == null ? null : attacker.body, 10);
        return damage[0];
    }

    @Test void theRodTakesABlowAndGivesItOn() {
        Fighter foe = arena.foe(0, 5), friend = arena.friend(2, 4), away = arena.friend(-9, 0);
        arena.lookAt(foe);
        assertTrue(arena.cast("storm_rod")); arena.tick(12);
        assertEquals(10, blow(arena, friend, null), CLOSE, "a fall is no blow");
        assertEquals(10, blow(arena, away, foe), CLOSE);
        assertEquals(5, blow(arena, friend, foe), CLOSE);
        assertEquals(10, blow(arena, arena.hero, foe), CLOSE, "one in four seconds");
        arena.tick(15);
        double strong = foe.hits.getFirst().k();
        foe.hits.clear(); arena.tick(70);
        assertEquals(1.5, strong / foe.hits.stream().mapToDouble(Arena.Hit::k).max().orElseThrow(), CLOSE);
        assertEquals(5, blow(arena, arena.hero, foe), CLOSE);

        Arena plain = Arena.of(TalentBranch.STORM).without("storm_rod_ground");
        Fighter enemy = plain.foe(0, 5);
        plain.lookAt(enemy);
        assertTrue(plain.cast("storm_rod")); plain.tick(20);
        assertEquals(10, blow(plain, plain.hero, enemy), CLOSE);
    }

    @Test void theSecondDashGoesAnotherWayWithTheOtherSign() {
        Fighter first = arena.foe(0, 4), aside = arena.foe(-4, 8);
        arena.look(0, 0);
        assertTrue(arena.cast("storm_dash")); arena.tick(12);
        assertEquals("++", read(first));
        arena.look(90, 0);
        assertTrue(arena.again("storm_dash")); arena.tick(12);
        assertTrue(arena.hero.at.getX() < -5, "stands at " + arena.hero.at.getX());
        assertEquals("--", read(aside)); assertEquals(power("storm_dash"), aside.taken(), CLOSE);
        assertFalse(arena.open("storm_dash"), "twice, not for ever");

        Arena back = Arena.of(TalentBranch.STORM);
        Fighter boss = back.monster(Warden.class, EntityType.WARDEN, 0, 4);
        boss.boss = true;
        back.look(0, 0);
        assertTrue(back.cast("storm_dash")); back.tick(12);
        back.look(180, 0);
        assertTrue(back.again("storm_dash")); back.tick(20);
        assertEquals("", read(back, back.player, boss), "there and back is a discharge");
        assertTrue(boss.taken() > 1.2 * power("storm_dash") && boss.taken() <= 1.5 * power("storm_dash"), "took " + boss.taken());
    }

    @Test void aWallInFrontDoesNotUseUpTheSecondDash() {
        arena.look(0, 0);
        assertTrue(arena.cast("storm_dash")); arena.tick(12);
        arena.wall(-3, 8.35, 3, 9, 4);
        assertTrue(arena.again("storm_dash")); arena.tick(1);
        assertTrue(arena.open("storm_dash"));
        arena.look(180, 0);
        assertTrue(arena.again("storm_dash")); arena.tick(12);
        assertTrue(arena.hero.at.getZ() < 2);
    }

    @Test void friendsStayUnharmedAndNothingOutlivesItsCaster() {
        for (String skill : SKILLS) {
            Arena scene = Arena.of(TalentBranch.STORM);
            Fighter friend = scene.friend(0, 3), foe = scene.foe(0, 5), other = scene.foe(2, 5);
            storm(scene).charges.add(scene.player, foe.body, Pole.PLUS, 2);
            storm(scene).charges.add(scene.player, other.body, Pole.MINUS, 2);
            scene.lookAt(foe);
            assertTrue(scene.cast(skill), skill);
            scene.tick(40);
            assertTrue(friend.hits.isEmpty(), skill + " hurt a friend");
            assertEquals(0, friend.at.getX(), CLOSE, skill); assertEquals(3, friend.at.getZ(), CLOSE, skill);

            scene.lookAt(foe); scene.cast(skill); scene.tick(5);
            scene.hub.cancel(scene.player);
            int hits = foe.hits.size() + other.hits.size();
            scene.tick(300);
            assertEquals(hits, foe.hits.size() + other.hits.size(), skill + " still hits after its caster left");
            assertEquals(0, scene.vfx.stats().active(), skill + " leaves something standing");
            assertEquals("", read(scene, scene.player, foe));
            assertNull(Objects.requireNonNull(scene.player.getAttribute(Attribute.MOVEMENT_SPEED)).getModifier(new NamespacedKey("customrpg", "storm_footwork")), skill + " leaves the speed");
        }
    }
}
