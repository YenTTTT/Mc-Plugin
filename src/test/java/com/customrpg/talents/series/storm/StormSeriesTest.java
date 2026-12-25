package com.customrpg.talents.series.storm;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class StormSeriesTest {
    private static final double CLOSE = 1e-6;
    private static final String[] SKILLS = {"storm_arc", "storm_strike", "storm_gust", "storm_rod", "storm_dash", "storm_field", "storm_flip", "storm_tempest"};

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

    @Test void theFieldDrawsOppositesTogetherUntilTheySpark() {
        Fighter a = arena.foe(2.5, 6), b = arena.foe(-2.5, 6);
        charge(a, Pole.PLUS, 1); charge(b, Pole.MINUS, 1);
        arena.look(0, 15);
        assertTrue(arena.cast("storm_field")); arena.tick(40);
        assertTrue(apart(a, b) < 2, "still " + apart(a, b) + " apart");
        assertTrue(a.taken() > 0 && b.taken() > 0);
    }

    @Test void theCloudFollowsStrikesInTurnAndEndsWithEveryone() {
        List<Fighter> foes = List.of(arena.foe(4, 5), arena.foe(-4, 5), arena.foe(0, -6));
        assertTrue(arena.cast("storm_tempest"));
        arena.tick(Cloud.GATHER + 100);
        assertTrue(foes.stream().allMatch(f -> f.hits.size() > 1), "it takes turns");
        int release = Cloud.GATHER + 160;
        arena.tick(release - Cloud.GATHER - 100);
        List<Integer> before = foes.stream().map(f -> f.hits.size()).toList();
        arena.tick(2);
        for (int i = 0; i < foes.size(); i++) assertTrue(foes.get(i).hits.size() > before.get(i), "the end hits everybody");
        assertEquals(List.of("", "", ""), foes.stream().map(this::read).toList());
        List<Double> taken = foes.stream().map(Fighter::taken).toList();
        arena.tick(100);
        assertEquals(taken, foes.stream().map(Fighter::taken).toList());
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
