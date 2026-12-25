package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of beastkin special. One ordinary hit of the hero is worth 10 here. */
class BeastkinSkillsTest {
    final RaceStage stage = new RaceStage("beastkin"); final Arena arena = stage.arena;

    @Test void pounceMakesTheFirstBlowTheWorst() {
        Fighter foe = arena.foe(0, 5), other = arena.foe(1, 5); stage.use("beastkin_pounce"); arena.tick(8); assertTrue(arena.hero.at.getZ() > 1.5, "" + arena.hero.at);
        assertEquals(10, stage.shoot(foe), 1e-9);
        // Asked twice before it lands, for example because a shield blocked the first attempt.
        var blocked = RaceStage.attack(arena.player, foe, 10); stage.skills.onDamage(blocked); assertEquals(16, blocked.getDamage(), 1e-9); arena.tick(1);
        assertEquals(16, stage.swing(other), 1e-9); assertEquals(10, stage.swing(other), 1e-9); assertEquals(10, stage.swing(foe), 1e-9);
    }
    @Test void friendsAreNoPrey() {
        Fighter friend = arena.friend(0, 3); stage.use("beastkin_pounce");
        var event = RaceStage.attack(arena.player, friend, 10); stage.skills.onDamage(event); assertEquals(10, event.getDamage());
    }

    // ---- the nose

    @Test void theNoseFindsTheWoundedAndMakesTheWayShorter() {
        Fighter hurt = arena.foe(0, 15), whole = arena.foe(4, 6), far = arena.foe(0, -30), friend = arena.friend(3, 3); hurt.health = hurt.maxHealth * .35; far.health = 1; friend.health = 10; arena.wall(-3, 8, 3, 9, 4);
        arena.tick(10); assertEquals(4, arena.recorder.models(), "one paw, through the wall"); assertEquals(1, stage.walk(), 1e-9);
        arena.hero.walking(0, .2); arena.tick(12); assertEquals(1.1, stage.walk(), 1e-9);
        arena.hero.walking(0, -.2); arena.tick(24); assertEquals(1, stage.walk(), 1e-9, "running away is no hunt");
        hurt.health = hurt.maxHealth; arena.tick(8); assertEquals(List.of(), arena.onStage()); assertEquals(0, whole.taken());
    }
    @Test void theNoseCountsToFourAndForgets() {
        for (int i = 0; i < 9; i++) arena.foe(i - 4, 6).health = 1000;
        arena.tick(10); assertEquals(16, arena.recorder.models()); assertEquals(1, arena.onStage().size());
        for (Fighter one : List.copyOf(arena.fighters)) if (one != arena.hero) arena.kill(one);
        arena.tick(8); assertEquals(List.of(), arena.onStage());
    }

    // ---- the bone

    @Test void aBoneBitesWhoStepsOnItAndNobodyElse() {
        Fighter foe = arena.foe(0, 5), beside = arena.foe(.8, 5.4); foe.walking(0, -.12); stage.use("beastkin_bone");
        arena.tick(20); assertEquals(0, foe.taken()); arena.tick(20); assertEquals(.9, foe.taken(), 1e-9); assertEquals(0, beside.taken()); assertTrue(arena.hub.controls().held(foe.body));
        arena.tick(40); assertFalse(arena.hub.controls().held(foe.body)); assertEquals(.9, foe.taken(), 1e-9, "one bone, one bite"); assertEquals(List.of(), arena.onStage());
    }
    @Test void aBossIsBittenButNotHeld() {
        Fighter boss = arena.foe(0, 4); boss.boss = true; boss.walking(0, -.1); stage.use("beastkin_bone"); arena.tick(34);
        assertEquals(.9, boss.taken(), 1e-9); assertFalse(arena.hub.controls().held(boss.body)); assertTrue(arena.hub.controls().slowed(boss.body) > 0);
    }
    @Test void onlyThreeBonesAndTheOldestGoes() {
        for (int i = 0; i < 4; i++) { arena.hero.at.setZ(i * 5); stage.use("beastkin_bone"); arena.tick(20); }
        assertEquals(3, arena.onStage().size()); Fighter first = arena.foe(0, 1.5), last = arena.foe(0, 16.5); arena.tick(8); assertEquals(0, first.taken()); assertEquals(.9, last.taken(), 1e-9);
        arena.hub.cancel(arena.player); arena.tick(8); assertEquals(List.of(), arena.onStage());
    }
    @Test void hisOwnBoneIsASnackNotAKitchen() {
        arena.hero.health = 50; stage.use("beastkin_bone"); arena.hero.at.setZ(1.5); arena.tick(40); assertEquals(50, arena.hero.health, 1e-9, "he has not been away yet");
        arena.hero.at.setZ(-3); arena.tick(4); arena.hero.at.setZ(1.5); arena.tick(4); assertEquals(55, arena.hero.health, 1e-9);
        arena.hero.at.setZ(0); stage.use("beastkin_bone"); arena.tick(20); arena.hero.at.setZ(-3); arena.tick(4); arena.hub.cancel(arena.player);
        stage.use("beastkin_bone"); arena.tick(20); arena.hero.at.setZ(-8); arena.tick(4); arena.hero.at.setZ(-1.5); arena.tick(20); assertEquals(55, arena.hero.health, 1e-9, "not hungry again, whatever he tried");
        arena.tick(320); assertEquals(60, arena.hero.health, 1e-9);
        arena.hero.health = 100; arena.hero.at.setZ(0); stage.use("beastkin_bone"); arena.tick(20); arena.hero.at.setZ(-3); arena.tick(330); arena.hero.at.setZ(1.5); arena.tick(10); assertFalse(arena.onStage().isEmpty(), "whoever is well leaves it where it is");
    }

    // ---- four legs

    @Test void whoeverIsPassedGetsTheClawsTwiceAtMost() {
        Fighter foe = arena.foe(1, 3), other = arena.foe(1.2, 4), stands = arena.foe(-1, 0); stage.use("beastkin_run"); assertEquals(1.45, stage.walk(), 1e-9); assertEquals(6, stage.lasts("beastkin_run"));
        arena.tick(10); assertEquals(0, stands.taken(), "standing side by side hurts nobody"); arena.kill(stands);
        arena.hero.walking(0, .3); arena.tick(22); assertEquals(.5, foe.taken(), .51); assertTrue(foe.taken() > 0);
        for (int i = 0; i < 3; i++) { arena.hero.walking(0, i % 2 == 0 ? -.4 : .4); arena.tick(16); }
        assertEquals(1, foe.taken(), 1e-9); assertEquals(.6, other.taken(), 1e-9);
        arena.hero.walking(0, 0); arena.tick(60); assertEquals(1, stage.walk(), 1e-9); assertEquals(List.of(), arena.hero.changed()); assertTrue(arena.playing.toString().contains("Skid"));
    }
    @Test void theLeapEndsTheRunWhereHeLooks() {
        Fighter ahead = arena.foe(0, 5), aside = arena.foe(5, 0); stage.use("beastkin_run"); arena.tick(10); arena.look(-90, 0); assertTrue(stage.again("beastkin_run")); assertEquals(1, stage.walk(), 1e-9);
        arena.tick(20); assertEquals(.5, aside.taken(), 1e-9); assertEquals(0, ahead.taken()); assertTrue(arena.hero.at.getX() > 2.5, "" + arena.hero.at);
        assertFalse(stage.open("beastkin_run")); arena.tick(40); assertEquals(List.of(), arena.onStage());
    }
    @Test void noClawsThroughAWall() {
        Fighter behind = arena.foe(0, 1.5); arena.wall(-4, .6, 4, .9, 3); stage.use("beastkin_run"); arena.hero.walking(.3, 0); arena.tick(4); arena.hero.walking(-.3, 0); arena.tick(10); assertEquals(0, behind.taken());
    }
}
