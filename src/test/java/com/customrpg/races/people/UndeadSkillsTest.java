package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What makes the skills of the undead special. One ordinary hit of the hero is worth 10 here. */
class UndeadSkillsTest {
    final RaceStage stage = new RaceStage("undead"); final Arena arena = stage.arena;

    @Test void drainGoesOnUntilTheVictimIsGone() {
        assertFalse(stage.cast("undead_drain"), "nobody there"); arena.hero.maxHealth = 100;
        Fighter foe = arena.foe(0, 6); arena.hero.health = 50; stage.use("undead_drain"); arena.tick(UndeadVfx.Hands.GRIP - 1); assertEquals(0, foe.taken());
        arena.tick(60); assertEquals(RaceStage.skill("undead_drain").power(1), foe.taken(), 1e-6); assertEquals(62, arena.hero.health, 1e-6);
        Fighter escaping = arena.foe(0, 4); stage.use("undead_drain"); arena.tick(UndeadVfx.Hands.GRIP + 2); double once = escaping.taken(); assertTrue(once > 0);
        escaping.at.setZ(60); arena.tick(40); assertEquals(once, escaping.taken(), 1e-9);
    }
    /** A hero with plenty of health, so that single payments can be told apart. */
    private double rich() { arena.hero.maxHealth = arena.hero.health = 1000; return 1000; }
    @Test void theDebtIsPaidInFiveStepsAndNewOnesAreAdded() {
        rich(); Fighter foe = arena.foe(0, 2); assertEquals(75, arena.blow(foe, 100), 1e-9); assertEquals(925, arena.hero.health, 1e-9);
        arena.tick(19); assertEquals(925, arena.hero.health, 1e-9); arena.tick(2); assertEquals(920, arena.hero.health, 1e-9);
        arena.blow(foe, 100); arena.tick(20); assertEquals(920 - 75 - 10, arena.hero.health, 1e-9);
        arena.tick(140); assertEquals(1000 - 200, arena.hero.health, 1e-9, "all of it, once"); arena.tick(20); assertEquals(List.of(), arena.onStage());
    }
    @Test void nobodyDiesOfDebtsAndAKillCancelsThem() {
        rich(); Fighter foe = arena.foe(0, 2); arena.blow(foe, 400); arena.hero.health = 60; arena.tick(130); assertEquals(50, arena.hero.health, 1e-9, "half a heart is left");
        rich(); arena.blow(foe, 100); arena.kill(foe); arena.tick(130); assertEquals(925, arena.hero.health, 1e-9);
    }
    @Test void fallsAndFireHaveToBePaidAtOnceAndLeavingClearsTheDebt() {
        rich(); Fighter foe = arena.foe(0, 2); assertEquals(10, stage.suffer(DamageCause.FALL), 1e-9); assertEquals(10, stage.suffer(DamageCause.LAVA), 1e-9); assertEquals(100, arena.blow(foe, 100, DamageCause.POISON), 1e-9);
        rich(); arena.blow(foe, 100); arena.hub.cancel(arena.player); arena.tick(130); assertEquals(925, arena.hero.health, 1e-9);
        stage.become("elf"); assertEquals(100, arena.blow(foe, 100), 1e-9);
    }

    @Test void theHeadBitesOnItsWayOutAndOnItsWayHome() {
        Fighter foe = arena.foe(0, 8), other = arena.foe(0, 9.2); arena.lookAt(foe); stage.use("undead_head");
        arena.tick(16); assertEquals(.45, foe.taken(), 1e-6); assertTrue(stage.open("undead_head")); arena.tick(80);
        assertEquals(.9, foe.taken(), 1e-6); assertTrue(other.taken() < .55, "" + other.taken()); assertFalse(stage.open("undead_head")); assertEquals(List.of(), arena.onStage());
    }
    /** Where the player waits decides who stands in the way of the head. */
    @Test void theWayHomeLeadsToWhereThePlayerIsNow() {
        Fighter foe = arena.foe(0, 8), aside = arena.foe(5, 5); arena.lookAt(foe); stage.use("undead_head"); arena.tick(20); assertEquals(0, aside.taken());
        arena.hero.at.setX(10); arena.hero.at.setZ(0); arena.tick(80); assertEquals(.27, aside.taken(), 1e-6); assertEquals(.45, foe.taken(), 1e-6);
    }
    @Test void theBodyFollowsButNotIntoAWall() {
        arena.wall(-3, 10, 3, 14, 6); arena.look(0, 0); stage.use("undead_head"); arena.tick(24); assertTrue(stage.again("undead_head"));
        assertTrue(arena.hero.at.getZ() > 8.5 && arena.hero.at.getZ() < 10, "" + arena.hero.at); assertFalse(arena.hero.buried()); arena.tick(60); assertEquals(List.of(), arena.onStage());
        Fighter foe = arena.foe(0, 5); arena.look(180, 0); arena.hero.at.setZ(9); arena.lookAt(foe); stage.use("undead_head"); arena.tick(14); assertTrue(stage.again("undead_head")); double once = foe.taken(); arena.tick(80);
        assertEquals(.45, once, 1e-6); assertEquals(once, foe.taken(), 1e-9, "whoever follows it has no second bite"); assertTrue(arena.hero.at.getZ() < 5, "behind him");
    }

    /** A blow that would kill, as the fight rules ask about it. */
    private boolean deadly(DamageCause cause) {
        var event = mock(EntityDamageEvent.class); when(event.getEntity()).thenReturn(arena.player); when(event.getCause()).thenReturn(cause); when(event.getFinalDamage()).thenReturn(1e4); when(event.getDamage()).thenReturn(1e4);
        return arena.hub.lastStand(event, arena.player);
    }
    @Test void theGraveSavesOnceAndNotFromTheVoid() {
        assertFalse(deadly(DamageCause.ENTITY_ATTACK), "no grave yet"); stage.use("undead_grave"); arena.tick(30); arena.hero.at.setX(12);
        assertFalse(deadly(DamageCause.VOID)); assertFalse(deadly(DamageCause.KILL)); assertTrue(deadly(DamageCause.ENTITY_ATTACK)); assertEquals(25, arena.hero.health, 1e-9);
        Fighter foe = arena.foe(12, 2); assertEquals(0, arena.blow(foe, 50), "nobody dies twice at once"); arena.tick(2); assertEquals(0, arena.hero.at.getX(), 1e-6); assertFalse(stage.open("undead_grave")); assertEquals(0, stage.lasts("undead_grave"));
        assertFalse(deadly(DamageCause.ENTITY_ATTACK)); assertTrue(stage.waits("undead_grave") > 110, "it was used"); arena.tick(60); assertEquals(List.of(), arena.onStage());
    }
    @Test void onlyAGraveNobodyNeededIsPaidBackInPart() {
        stage.use("undead_grave"); arena.tick(420); assertEquals(60, stage.waits("undead_grave")); assertFalse(deadly(DamageCause.ENTITY_ATTACK));
        stage.use("undead_grave"); arena.hero.at.setZ(-9); assertTrue(stage.again("undead_grave")); assertEquals(0, arena.hero.at.getZ(), 1e-6); arena.tick(420); assertEquals(120, stage.waits("undead_grave")); assertFalse(deadly(DamageCause.ENTITY_ATTACK));
        stage.use("undead_grave"); arena.tick(5); arena.hub.cancel(arena.player); assertFalse(deadly(DamageCause.ENTITY_ATTACK)); arena.tick(30); assertEquals(120, stage.waits("undead_grave"));
    }
    @Test void somethingOnTheGraveLeavesHimWhereHeIs() {
        stage.use("undead_grave"); arena.tick(5); arena.hero.at.setX(9); arena.wall(-3, -3, 3, 3, 8);
        assertTrue(stage.again("undead_grave")); assertEquals(9, arena.hero.at.getX(), 1e-6); assertTrue(stage.open("undead_grave"), "the offer stays");
        assertTrue(deadly(DamageCause.FALL)); arena.tick(3); assertEquals(9, arena.hero.at.getX(), 1e-6); assertEquals(25, arena.hero.health, 1e-9); assertFalse(arena.hero.buried());
    }
}
