package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of dragonkin special. One ordinary hit of the hero is worth 10 here. */
class DragonkinSkillsTest {
    final RaceStage stage = new RaceStage("dragonkin"); final Arena arena = stage.arena;

    @Test void wingsLiftOffAndBurn() {
        double fire = RaceStage.value("dragonkin_wings", "fire"); Fighter foe = arena.foe(0, 3);
        stage.use("dragonkin_wings"); assertEquals(true, arena.hero.memory.get("AllowFlight")); assertNull(arena.hero.memory.get("Flying"), "the client would stop it on the ground");
        arena.tick(DragonkinVfx.Wings.BEAT + 1); assertTrue(arena.hero.at.getY() > Arena.FLOOR + .5); arena.tick(7); assertEquals(true, arena.hero.memory.get("Flying"));
        assertEquals(10, stage.swing(foe), 1e-9); arena.tick(2); assertEquals(fire, foe.taken(), 1e-9);
        arena.tick(250); assertEquals(false, arena.hero.memory.get("AllowFlight")); stage.swing(foe); arena.tick(2); assertEquals(fire, foe.taken(), 1e-9, "no fire afterwards");
    }

    // ---- the trait

    @Test void threeScalesTakeThreeHitsAndGrowBackOneAfterTheOther() {
        Fighter foe = arena.foe(0, 3); assertEquals(8, stage.suffer(foe), 1e-9); assertEquals(8, stage.suffer(foe), 1e-9); assertEquals(8, stage.suffer(foe), 1e-9); assertEquals(10, stage.suffer(foe), 1e-9, "no scale is left");
        arena.tick(115); assertEquals(10, stage.suffer(foe), 1e-9, "a hit begins the wait anew"); arena.tick(122); assertEquals(8, stage.suffer(foe), 1e-9); assertEquals(10, stage.suffer(foe), 1e-9, "only one is back so far");
        arena.tick(160); for (int i = 0; i < 3; i++) assertEquals(8, stage.suffer(foe), 1e-9); assertEquals(1, arena.onStage().size()); arena.tick(260); assertEquals(List.of(), arena.onStage(), "nothing to see in peace");
    }
    @Test void scalesDoNotHelpAgainstFireAndFalling() {
        for (DamageCause cause : List.of(DamageCause.FALL, DamageCause.LAVA, DamageCause.FIRE_TICK)) assertEquals(10, stage.suffer(cause)); assertEquals(List.of(), arena.onStage());
        Fighter foe = arena.foe(0, 3); assertEquals(8, stage.suffer(foe), 1e-9); arena.hub.cancel(arena.player); arena.tick(1); assertEquals(List.of(), arena.onStage()); stage.become("elf"); assertEquals(10, stage.suffer(foe), 1e-9);
    }

    // ---- the tail

    private final double tail = RaceStage.skill("dragonkin_tail").power(1), sweep = RaceStage.value("dragonkin_tail", "sweep"), kept = RaceStage.value("dragonkin_tail", "kept");
    private static final int DONE = DragonkinVfx.Tail.SWEPT + 2;
    @Test void theSweepMeetsWhoStandsBehindAndBesideButNotAhead() {
        Fighter ahead = arena.foe(0, 3), behind = arena.foe(0, -3.5), left = arena.foe(3, 0), far = arena.foe(0, -6); arena.look(0, 0); stage.use("dragonkin_tail"); arena.tick(DONE);
        assertEquals(0, ahead.taken()); assertEquals(0, far.taken()); assertEquals(tail * sweep, left.taken(), 1e-9, "the tail comes from the left"); assertEquals(tail * sweep * .6, behind.taken(), 1e-9); assertTrue(behind.at.getZ() < -3.6, "and is thrown back");
        assertTrue(stage.again("dragonkin_tail")); arena.tick(DragonkinVfx.Tail.SLAM + 1); assertEquals(tail * (1 - sweep), ahead.taken(), 1e-9); assertEquals(tail * sweep, left.taken(), 1e-9);
    }
    @Test void whoSweepsWithHisBackAndTurnsRoundGetsAllOfIt() {
        Fighter foe = arena.monster(Warden.class, EntityType.WARDEN, 0, 3).health(1e6); foe.boss = true; arena.look(180, 0); stage.use("dragonkin_tail"); arena.tick(DONE); arena.lookAt(foe); assertTrue(stage.again("dragonkin_tail")); arena.tick(8); assertEquals(tail, foe.taken(), 1e-9);
    }
    @Test void aSweepThatMeetsNobodyLeavesItsStrengthForTheSlam() {
        Fighter foe = arena.foe(0, 3); arena.lookAt(foe); stage.use("dragonkin_tail"); arena.tick(DONE); assertEquals(0, foe.taken()); assertTrue(stage.again("dragonkin_tail")); arena.tick(8); assertEquals(tail * kept, foe.taken(), 1e-9);
        arena.tick(30); assertEquals(0, stage.lasts("dragonkin_tail")); assertEquals(List.of(), arena.onStage());
    }

    // ---- the dragon

    private final double fire = RaceStage.skill("dragonkin_real").power(1), breath = RaceStage.value("dragonkin_real", "breath");
    @Test void theFireRunsAlongTheLookAndBurnsOn() {
        Fighter near = arena.foe(0, 4), end = arena.foe(1, 24), beside = arena.foe(4, 8), past = arena.foe(0, 29), back = arena.foe(0, -4); arena.look(0, 0); stage.use("dragonkin_real");
        arena.tick(Flyover.reaches(6)); assertEquals(fire * breath, near.taken(), fire * .1); assertEquals(0, end.taken(), "it is not there yet"); arena.tick(150);
        assertEquals(fire, near.taken(), .01); assertEquals(fire * .6, end.taken(), .01); for (Fighter safe : List.of(beside, past, back)) assertEquals(0, safe.taken());
    }
    @Test void whoRunsOutOfTheFireStopsBurning() {
        Fighter foe = arena.foe(0, 4); arena.look(0, 0); stage.use("dragonkin_real"); arena.tick(Flyover.reaches(4) + 1); foe.at.setX(6); double taken = foe.taken(); assertTrue(taken > 0); arena.tick(120); assertEquals(taken, foe.taken(), 1e-9);
    }
    @Test void itTurnsWhereYouLook() {
        Fighter aside = arena.foe(-9, 14); arena.look(0, 0); stage.use("dragonkin_real"); arena.tick(150); assertEquals(0, aside.taken());
        stage.use("dragonkin_real"); arena.tick(16); arena.lookAt(aside); assertTrue(stage.again("dragonkin_real")); arena.tick(150); assertEquals(fire, aside.taken(), fire * .1);
    }
    @Test void aWallStopsTheFire() {
        Fighter before = arena.foe(0, 4), behind = arena.foe(0, 14); arena.wall(-6, 9, 6, 10, 8); arena.look(0, 0); stage.use("dragonkin_real"); arena.tick(150); assertEquals(fire, before.taken(), .01); assertEquals(0, behind.taken());
    }
}
