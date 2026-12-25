package com.customrpg.crown.boss;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the bell ringer. Everything he shares with the others is in {@link FightContractTest}. */
class MineFightTest {
    /** The old bells hang at 60, 180 and 300 degrees. */
    private static final double HANGING = 6.6;
    private static BossStage mine(int heroes) {
        var stage = BossStage.of("mine", heroes).begin().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        return stage;
    }
    private static void under(BossStage.Hero hero, int bell) {
        double a = Math.PI / 3 + bell * Math.PI * 2 / 3;
        hero.at(Math.sin(a) * HANGING, Math.cos(a) * HANGING);
    }
    /** Lets him strike at somebody who walks under a bell and steps aside in time. */
    private static void lead(BossStage stage, int bell) {
        stage.start("hammer").run(20);
        under(stage.hero(), bell);
        stage.run(stage.fight.current().windup - 18);
        stage.hero().at(0, 0);
        stage.run(26);
    }
    private static Threat wave(BossStage stage) { return stage.fight.threats().stream().filter(threat -> threat.to - threat.from > 20).reduce((a, b) -> b).orElseThrow(); }

    @Test void everyStrokeHasTwoSilentLanes() {
        var stage = mine(2);
        stage.start("toll").run(stage.fight.current().windup - 20);
        Threat wave = wave(stage);
        double lane = -1, loud = -1;
        for (int i = 0; i < 360; i++) {
            double a = Math.toRadians(i), x = Math.sin(a) * 8, z = Math.cos(a) * 8;
            boolean hurt = false;
            for (long tick = wave.from; tick <= wave.to; tick++) hurt |= wave.covers(x, z, tick);
            if (hurt) loud = a; else if (lane < 0) lane = a + .1;
        }
        var lucky = stage.heroes.get(0);
        var deaf = stage.heroes.get(1);
        lucky.at(Math.sin(lane) * 8, Math.cos(lane) * 8);
        deaf.at(Math.sin(loud) * 8, Math.cos(loud) * 8);
        while (stage.arena.now() <= wave.from + 32) { deaf.at(Math.sin(loud) * 8, Math.cos(loud) * 8); stage.run(1); }
        assertEquals(0, lucky.fighter.taken());
        assertEquals(1, deaf.fighter.hits.size(), "one stroke, one blow");
    }
    @Test void aLoneHeroLeadsHisBlowUnderAnOldBell() {
        var stage = mine(1);
        assertEquals(.78, stage.taken(), 1e-9, "clothes without anybody in them");
        lead(stage, 0);
        assertTrue(stage.isOpen(), "the echo brings him down");
        assertEquals(0, stage.hero().fighter.taken(), "and there was time to step aside");
        stage.run(120);
        lead(stage, 0);
        assertFalse(stage.isOpen(), "a cracked bell has no echo");
        stage.run(60);
        lead(stage, 1);
        assertTrue(stage.isOpen(), "the next one has");
    }
    @Test void aBlowOnTheOpenFloorOpensNothing() {
        var stage = mine(1);
        stage.start("hammer");
        stage.hero().at(0, 3);
        stage.run(80);
        assertTrue(stage.hero().fighter.taken() > 0);
        assertFalse(stage.isOpen());
    }
    @Test void afterTwelveStrokesComesTheThirteenth() {
        var stage = mine(1);
        stage.hero().at(0, 12);
        for (int i = 0; i < 3; i++) { assertFalse(stage.bubbles().contains("十二")); stage.start("toll"); stage.finish(); }
        assertTrue(stage.bubbles().contains("十二"), "he counts aloud: " + stage.bubbles());
        for (int i = 0; i < 60 && !stage.attack().equals("thirteenth"); i++) stage.run(1);
        assertEquals("thirteenth", stage.attack());
        stage.finish();
        assertTrue(stage.bubbles().contains("十三"));
    }
    @Test void onlyACrackedBellKeepsTheThirteenthOut() {
        for (int bell = 0; bell < 2; bell++) {
            var stage = BossStage.of("mine", 1).begin();
            var hero = stage.hero().stand();
            lead(stage, 0);
            assertTrue(stage.isOpen());
            stage.run(110).finish();
            hero.fighter.health = hero.fighter.maxHealth;
            stage.start("thirteenth");
            under(hero, bell);
            stage.run(stage.fight.current().windup + 2);
            if (bell == 1) { assertTrue(hero.fighter.health < hero.fighter.maxHealth * .45, "under a whole one it is loud"); continue; }
            assertEquals(hero.fighter.maxHealth, hero.fighter.health, 1e-9, "under the cracked one it is quiet");
            stage.finish().run(20);
            lead(stage, 0);
            assertTrue(stage.isOpen(), "the stroke has mended the bell");
        }
    }
    @Test void whoNeverCrackedABellStillGetsASmallRefuge() {
        var stage = mine(1);
        stage.hero().at(0, 5);
        stage.start("thirteenth").run(2);
        Threat flood = stage.fight.threats().getLast();
        long quiet = 0;
        for (int bell = 0; bell < 3; bell++) { double a = Math.PI / 3 + bell * Math.PI * 2 / 3; if (!flood.covers(Math.sin(a) * HANGING, Math.cos(a) * HANGING, flood.from)) quiet++; }
        assertEquals(1, quiet);
    }
    @Test void inTheSecondPhaseEveryOtherStrokeIsFalse() {
        var stage = mine(1).health(.5).run(80);
        stage.finish();
        stage.bubbles().clear();
        stage.start("toll").finish();
        assertEquals(3, stage.bubbles().stream().filter("……"::equals).count());
        assertEquals(4, stage.bubbles().stream().filter(word -> word.length() <= 2 && !word.equals("……")).count(), "strokes that ring: " + stage.bubbles());
    }
    @Test void aPushAtTheLastFalseStrokeTurnsItAgainstHim() {
        var stage = mine(1).health(.5).run(80);
        stage.finish().start("toll");
        for (int i = 0; i < 400 && !stage.attack().isEmpty() && !stage.isOpen(); i++) {
            // Every other moment he does not mind.
            stage.strike(stage.hero(), .0001);
            stage.run(1);
        }
        assertTrue(stage.isOpen());
        assertEquals(3, stage.bubbles().stream().filter("……"::equals).count(), "only the last one can be pushed");
        stage.run(60);
        assertFalse(stage.isOpen(), "and not for long");
    }
    @Test void theBellsWanderInTheThirdPhase() {
        var stage = mine(1).health(.25).run(600);
        stage.finish();
        assertEquals(3, stage.phase());
        boolean missed = false;
        for (int bell = 0; bell < 3 && !missed; bell++) { lead(stage, bell); missed = !stage.isOpen(); stage.run(140); }
        assertTrue(missed, "they are not where they used to be");
    }

    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss") void measure() { Measure.print("mine"); }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-mine") void pictures() {
        var stage = BossStage.of("mine", 2).enter().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        stage.arena.fighters.stream().filter(fighter -> fighter.body instanceof org.bukkit.entity.Husk).forEach(fighter -> fighter.width = fighter.height = .05);
        stage.film(68).picture("1-entrance", "", 4, 16, 27, 40, 52, 61);
        stage.finish();
        for (String attack : new String[]{"swing", "hammer", "toll", "rocks", "thirteenth"}) {
            stage.start(attack);
            int w = stage.fight.current().windup;
            stage.film(attack.equals("toll") ? w + 120 : w + 60);
            switch (attack) {
                case "swing" -> stage.picture("2-swing", "front", 10, w - 3, w, w + 4);
                case "hammer" -> stage.picture("3-hammer", "", 12, w + 8, w + 20, w + 27, w + 34, w + 50);
                case "toll" -> { stage.picture("4-toll", "", 12, w - 4, w + 4, w + 16, w + 30, w + 44); stage.picture("4-toll", "eye", w - 4, w + 14); }
                case "rocks" -> stage.picture("5-rocks", "", 13, 32, 42, 60);
                default -> { stage.picture("6-thirteen", "", 20, w - 20, w - 1, w + 3); stage.picture("6-thirteen", "eye", w - 4, w + 2); }
            }
            stage.finish().run(40);
        }
        stage.heroes.forEach(hero -> under(hero, 0));
        stage.start("hammer").run(stage.fight.current().windup + 22);
        stage.film(60).picture("7-open", "front", 3, 10, 20, 50);
        stage.run(80).health(.5).film(60).picture("8-phase2", "front", 8, 12, 40, 54);
        stage.start("miners").film(50).picture("9-miners", "", 20, 30, 40);
        stage.finish().health(.2).film(46).picture("A-loose", "", 14, 21, 30);
        stage.run(40).kill().film(96).picture("B-fall", "front", 10, 22, 30, 40, 64, 84);
    }
}
