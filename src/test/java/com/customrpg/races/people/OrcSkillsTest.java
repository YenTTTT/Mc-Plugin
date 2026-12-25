package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of orcs special. One ordinary hit of the hero is worth 10 here. */
class OrcSkillsTest {
    final RaceStage stage = new RaceStage("orc"); final Arena arena = stage.arena;

    @Test void theFirstBlowComesBeforeTheQuestion() {
        Fighter foe = arena.foe(0, 2), hurt = arena.foe(1, 2); foe.health(1000); hurt.health(1000); hurt.health = 900;
        assertEquals(10, stage.swing(hurt), 1e-9, "somebody was here before"); assertEquals(14, stage.swing(foe), 1e-9); assertTrue(arena.playing.toString().contains("First")); arena.tick(3); assertTrue(foe.at.getZ() > 2.1, "" + foe.at);
        foe.health = 950; assertEquals(10, stage.swing(foe), 1e-9);
        stage.become("elf"); foe.health = 1000; assertEquals(10, stage.swing(foe), 1e-9, "not everybody's nature");
    }
    @Test void roarIsHeardByThoseNearby() {
        Fighter near = arena.foe(3, 3), far = arena.foe(0, 20); stage.use("orc_roar"); arena.tick(OrcVfx.Roar.ROAR + 1);
        near.health(1000).health = 900; assertEquals(13.5, stage.swing(near), 1e-9); assertEquals(10, stage.shoot(near), 1e-9); assertEquals(11.5, stage.suffer(near), 1e-9);
        assertSame(arena.player, near.memory.get("Target")); assertNull(far.memory.get("Target"));
        assertEquals(.85, arena.hub.controls().outgoing(near.body), 1e-9); assertEquals(1, arena.hub.controls().outgoing(far.body), 1e-9);
    }

    // ---- 衝撞

    private static final double CHARGE = RaceStage.skill("orc_charge").power(1);
    @Test void aRunCarriesTheFirstOneAlongAndShovesTheOthersAside() {
        Fighter foe = arena.foe(0, 4), other = arena.foe(.5, 9), friend = arena.friend(0, 7); stage.use("orc_charge"); arena.tick(20);
        assertTrue(foe.at.getY() > Arena.FLOOR + .5, "on the shoulder " + foe.at); assertEquals(CHARGE / 2, foe.taken(), 1e-9); assertEquals(0, stage.suffer(foe), 1e-9, "from up there he hits nobody");
        arena.tick(40); assertTrue(arena.hero.at.getZ() > 20, "" + arena.hero.at); assertTrue(foe.at.getZ() > 20, "" + foe.at); assertEquals(CHARGE, foe.taken(), 1e-9);
        assertTrue(other.taken() > 0 && other.taken() < CHARGE / 2); assertTrue(other.at.getX() > 1.2, "aside " + other.at); assertTrue(other.at.getZ() < 13); assertEquals(0, friend.taken());
        arena.settle(100); assertEquals(Arena.FLOOR, foe.at.getY(), 1e-6); assertEquals(List.of(), arena.hero.changed());
    }
    @Test void theLookSteersTheRunButSlowly() {
        stage.use("orc_charge"); arena.tick(OrcSkills.LOWER); arena.look(-90, 0); arena.tick(6); double soon = arena.hero.at.getX();
        assertTrue(arena.hero.at.getZ() > 2.5 && soon < 1.2, "not at once " + arena.hero.at); arena.tick(40); assertTrue(arena.hero.at.getX() > 12, "" + arena.hero.at);
    }
    @Test void aWallIsWorthHalfAsMuchAgainAndNobodyEndsUpInside() {
        Fighter foe = arena.foe(0, 4); arena.wall(-8, 12, 8, 14, 5); stage.use("orc_charge"); arena.tick(60);
        assertEquals(CHARGE * 1.5, foe.taken(), 1e-9); assertTrue(arena.hero.at.getZ() < 11.75); assertFalse(foe.buried()); assertFalse(arena.hero.buried()); assertTrue(foe.at.getZ() < 12);
        RaceStage along = new RaceStage("orc"); Fighter other = along.arena.foe(0, 3); along.arena.wall(-3, -2, -.6, 40, 5); along.arena.wall(.6, -2, 3, 40, 5); along.use("orc_charge");
        for (int i = 0; i < 70; i++) { along.arena.tick(1); assertFalse(other.buried(), "in a narrow alley at " + i); }
        assertEquals(CHARGE, other.taken(), 1e-9);
    }
    @Test void aWallStuns() {
        Fighter foe = arena.foe(0, 4); arena.wall(-8, 9, 8, 14, 5); stage.use("orc_charge"); arena.tick(26); assertEquals(CHARGE * 1.5, foe.taken(), 1e-9); assertTrue(arena.hub.controls().stunned(foe.body)); arena.tick(30); assertFalse(arena.hub.controls().stunned(foe.body));
    }
    @Test void aThrowGoesWhereHeLooksThen() {
        Fighter foe = arena.foe(0, 4), behind = arena.foe(4.5, 9); arena.wall(7, 0, 9, 20, 5); stage.use("orc_charge"); arena.tick(LIFTED); assertTrue(stage.open("orc_charge")); double z = arena.hero.at.getZ();
        behind.at.setZ(z); arena.look(-90, 0); assertTrue(stage.again("orc_charge")); arena.tick(20);
        assertTrue(foe.at.getX() > 3, "" + foe.at); assertEquals(CHARGE * 1.5, foe.taken(), 1e-9, "the wall over there counts as well"); assertTrue(behind.taken() > 0 && behind.taken() < CHARGE / 2, "he flew into somebody"); assertTrue(arena.hero.at.getZ() < z + 1.5, "the run is over");
        arena.settle(100); assertFalse(foe.buried());
    }
    private static final int LIFTED = 16;
    @Test void whoeverCarriesNobodyMayStop() {
        stage.use("orc_charge"); arena.tick(OrcSkills.STUBBORN - 2); assertFalse(stage.open("orc_charge")); arena.tick(4); double z = arena.hero.at.getZ(); assertTrue(stage.again("orc_charge")); arena.tick(20); assertTrue(arena.hero.at.getZ() < z + 1, "" + arena.hero.at); assertEquals(List.of(), arena.hero.changed());
    }
    @Test void aBossIsNotCarriedAndTakesItAll() {
        Fighter boss = arena.foe(0, 5); boss.boss = true; stage.use("orc_charge"); arena.tick(40); assertEquals(CHARGE, boss.taken(), 1e-9); assertEquals(5, boss.at.getZ(), .5); assertTrue(arena.hero.at.getZ() < 5); assertFalse(stage.open("orc_charge"));
    }

    // ---- 單挑

    @Test void twoSettleItAndTheOthersCountHalf() {
        Fighter foe = arena.foe(0, 4), other = arena.foe(2, 4); for (Fighter each : List.of(foe, other)) { each.health(1000); each.health = 900; }
        stage.use("orc_duel"); assertEquals(8, stage.lasts("orc_duel")); assertSame(arena.player, foe.memory.get("Target")); arena.tick(2);
        assertEquals(12, stage.swing(foe), 1e-9); assertEquals(12, stage.shoot(foe), 1e-9); assertEquals(10, stage.swing(other), 1e-9);
        assertEquals(12, stage.suffer(foe), 1e-9); assertEquals(5, stage.suffer(other), 1e-9); assertEquals(10, stage.suffer(org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL), 1e-9);
        arena.tick(160); assertEquals(10, stage.swing(foe), 1e-9); assertEquals(10, stage.suffer(other), 1e-9); assertEquals(0, stage.lasts("orc_duel"));
    }
    @Test void skillsKeepTheBargainToo() {
        Fighter foe = arena.foe(0, 4), other = arena.foe(2, 4); stage.use("orc_duel"); arena.tick(2);
        assertEquals(12, stage.skill(foe), 1e-9); assertEquals(10, stage.skill(other), 1e-9); arena.tick(160); assertEquals(10, stage.skill(foe), 1e-9);
    }
    @Test void whoeverFallsPaysForTheHealing() {
        Fighter foe = arena.foe(0, 4); arena.hero.health = 50; stage.use("orc_duel"); arena.tick(20); arena.kill(foe); arena.tick(2);
        assertEquals(70, arena.hero.health, 1e-9); assertEquals(20, stage.waits("orc_duel")); assertEquals(0, stage.lasts("orc_duel"));
        RaceStage late = new RaceStage("orc"); Fighter other = late.arena.foe(0, 4); late.arena.hero.health = 50; late.use("orc_duel"); late.arena.tick(162); late.arena.kill(other); late.arena.tick(2); assertEquals(50, late.arena.hero.health, 1e-9); assertEquals(40, late.waits("orc_duel"));
    }
    @Test void whoeverDisappearsHasNotFallen() {
        Fighter foe = arena.foe(0, 4); arena.hero.health = 50; stage.use("orc_duel"); arena.tick(20); foe.removed = true; arena.tick(1);
        assertEquals(50, arena.hero.health, 1e-9); assertEquals(0, stage.lasts("orc_duel")); assertEquals(40, stage.waits("orc_duel")); arena.tick(14); assertEquals(List.of(), arena.onStage());
    }
    @Test void theRingStaysAndHoldsTheOtherOne() {
        Fighter foe = arena.foe(0, 4); stage.use("orc_duel"); foe.walking(0, .2); arena.tick(80); foe.walking(0, 0); arena.tick(20); assertTrue(foe.at.getZ() < 10, "he is thrown back " + foe.at);
        arena.hero.at.setZ(-6); arena.tick(10); assertTrue(stage.lasts("orc_duel") > 0, "a step outside is forgiven"); arena.tick(15); assertEquals(0, stage.lasts("orc_duel")); assertTrue(arena.messages.getLast().contains("獠牙圈"));
    }
}
