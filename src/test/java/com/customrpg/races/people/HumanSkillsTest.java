package com.customrpg.races.people;

import com.customrpg.managers.WeaponManager.WeaponCategory;
import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of humans special. One ordinary hit of the hero is worth 10 here. */
class HumanSkillsTest {
    final RaceStage stage = new RaceStage("human"); final Arena arena = stage.arena;

    @Test void resolveMakesHitsHarderAndSavesOnce() {
        arena.hero.maxHealth = arena.hero.health = 100; Fighter foe = arena.foe(0, 3); stage.use("human_resolve"); arena.tick(1);
        org.mockito.Mockito.verify(stage.mana).restoreMana(arena.player, RaceStage.value("human_resolve", "mana"));
        assertEquals(12, stage.swing(foe), 1e-9); assertEquals(12, stage.shoot(foe), 1e-9);
        arena.hurt(foe, 40); arena.tick(1); assertEquals(0, arena.hero.absorption, "not in danger yet");
        arena.hurt(foe, 40); arena.tick(1); assertEquals(15, arena.hero.absorption, 1e-9);
        arena.hero.absorption = 0; arena.hurt(foe, 5); arena.tick(1); assertEquals(0, arena.hero.absorption, "only once");
    }

    private WeaponCategory held = WeaponCategory.SWORD;
    private void armed() { arena.hub.all().stream().filter(HumanSkills.class::isInstance).map(HumanSkills.class::cast).findFirst().orElseThrow().hand = player -> held; }

    @Test void aChangeOfWeaponsCountsOnce() {
        armed(); Fighter foe = arena.foe(0, 2); assertEquals(10, stage.swing(foe), 1e-9, "nothing has changed yet");
        held = WeaponCategory.AXE; assertEquals(12.5, stage.swing(foe), 1e-9); assertTrue(arena.playing.toString().contains("Changed")); assertEquals(10, stage.swing(foe), 1e-9, "the same axe again");
        held = WeaponCategory.SWORD; assertEquals(10, stage.swing(foe), 1e-9, "too soon"); arena.tick(100); assertEquals(10, stage.swing(foe), 1e-9, "that change is over");
        held = WeaponCategory.UNKNOWN; assertEquals(10, stage.swing(foe), 1e-9); held = WeaponCategory.SWORD; assertEquals(10, stage.swing(foe), 1e-9, "a fist is no weapon");
        held = WeaponCategory.BOW; assertEquals(12.5, stage.shoot(foe), 1e-9);
        stage.become("elf"); held = WeaponCategory.SPEAR; arena.tick(100); assertEquals(10, stage.swing(foe), 1e-9);
    }

    /** Waits for the next gap and a little longer, as somebody with a slow line does. */
    private void waitForTheGap(int late) {
        int gaps = gaps(); for (int i = 0; i < 40 && gaps() == gaps; i++) arena.tick(1);
        assertTrue(gaps() > gaps, "he never stops"); arena.tick(late);
    }
    private int gaps() { return (int) arena.playing.stream().filter(name -> name.contains("Turn")).count(); }

    @Test void whoAnswersInTheGapsWinsTheQuarrel() {
        Fighter foe = arena.foe(0, 6); arena.lookAt(foe); stage.use("human_quarrel");
        for (int i = 0; i < 3; i++) { waitForTheGap(10); assertTrue(stage.again("human_quarrel")); }
        arena.tick(HumanVfx.Retort.FLY + 1); assertEquals(RaceStage.skill("human_quarrel").power(1), foe.taken(), 1e-6); assertTrue(arena.hub.controls().stunned(foe.body), "speechless"); assertFalse(stage.open("human_quarrel"));
    }
    @Test void whoInterruptsLoses() {
        Fighter foe = arena.foe(0, 6); arena.lookAt(foe); stage.use("human_quarrel"); arena.tick(2); assertTrue(stage.again("human_quarrel"), "a finger that slipped"); assertTrue(stage.open("human_quarrel"));
        arena.tick(8); stage.again("human_quarrel"); arena.tick(60); assertFalse(stage.open("human_quarrel")); assertEquals(0, foe.taken()); assertTrue(arena.playing.toString().contains("LastWord"));
    }
    @Test void whoArguesDoesNotStrike() {
        Fighter foe = arena.foe(0, 4), other = arena.foe(2, 3), boss = arena.foe(-3, 3); boss.boss = true; arena.lookAt(foe); stage.use("human_quarrel"); arena.tick(2);
        assertEquals(0, stage.suffer(foe)); assertEquals(10, stage.suffer(other), 1e-9); arena.settle(200); assertEquals(10, stage.suffer(foe), 1e-9, "that was all he had to say");
        arena.lookAt(boss); stage.use("human_quarrel"); arena.tick(2); assertEquals(10, stage.suffer(boss), 1e-9, "he goes on"); assertEquals(.8, arena.hub.controls().outgoing(boss.body), 1e-9, "but his heart is not in it");
    }

    @Test void theRanksGuardOrThrustAsOrdered() {
        Fighter ahead = arena.foe(0, 4), behind = arena.foe(0, -2.5); stage.use("human_ranks"); arena.tick(12);
        assertEquals(8, stage.suffer(ahead), 1e-9); assertEquals(10, stage.swing(ahead), 1e-9);
        assertTrue(stage.again("human_ranks")); arena.tick(HumanVfx.Ranks.STRIKE + 1); assertEquals(.315, ahead.taken(), 1e-6); assertEquals(0, behind.taken(), "spears point ahead");
        assertEquals(10, stage.suffer(ahead), 1e-9); assertEquals(11.5, stage.swing(ahead), 1e-9); assertEquals(11.5, stage.shoot(ahead), 1e-9); assertFalse(stage.open("human_ranks"), "one order after the other");
        arena.tick(80); assertTrue(stage.again("human_ranks")); arena.tick(HumanVfx.Ranks.STRIKE + 2); assertTrue(behind.taken() > .2, "shields go everywhere"); assertTrue(behind.at.getZ() < -2.6, "" + behind.at); assertEquals(.315, ahead.taken(), 1e-6, "but not far"); assertEquals(8, stage.suffer(ahead), 1e-9);
        arena.tick(200); assertEquals(10, stage.suffer(ahead), 1e-9); assertEquals(List.of(), arena.onStage());
    }
}
