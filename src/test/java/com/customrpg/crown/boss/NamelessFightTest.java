package com.customrpg.crown.boss;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the nameless king. Everything he shares with the others is in {@link FightContractTest}. */
class NamelessFightTest {
    private static final double LAMPS = 10.5;
    private static BossStage king(int heroes, double health) {
        var stage = BossStage.of("nameless", heroes).begin().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        return health >= 1 ? stage : stage.health(health).run(70);
    }
    private static void toLamp(BossStage.Hero hero, int lamp) { hero.at(Math.sin(lamp * Math.PI * 2 / 13) * LAMPS, Math.cos(lamp * Math.PI * 2 / 13) * LAMPS); }
    private static void breakPiece(BossStage stage) {
        for (int i = 0; i < 400 && stage.spots().isEmpty(); i++) stage.run(1);
        stage.strike(stage.hero(), stage.spots().getFirst(), 1);
    }

    @Test void twoBrokenPiecesBringHimToHisKnees() {
        var stage = king(1, 1);
        assertEquals(.75, stage.taken(), 1e-9);
        stage.start("blades").finish();
        assertEquals(1, stage.spots().size(), "one piece does not come home");
        var piece = stage.spots().getFirst();
        assertTrue(stage.floor.distance(piece.at()) < stage.floor.radius() - 2 && stage.at().distance(piece.at()) < 12, "within reach");
        breakPiece(stage);
        assertFalse(stage.isOpen());
        stage.start("blades").finish();
        breakPiece(stage);
        assertTrue(stage.isOpen());
        stage.run(130);
        assertFalse(stage.isOpen());
        assertEquals("", stage.spots().isEmpty() ? "" : "a piece is left");
    }
    @Test void aPieceNobodyBreaksFliesHome() {
        var stage = king(1, 1);
        stage.start("blades").finish().run(8 * 20 + 5);
        assertTrue(stage.spots().isEmpty());
    }
    @Test void everyLessonIsHeardOnceBeforeOneIsRepeated() {
        var stage = king(1, .6);
        stage.hero().play = BossStage.Play.FIGHT;
        for (int i = 0; i < 60; i++) stage.health(.6).run(20);
        var lessons = stage.deeds.stream().filter(deed -> !java.util.List.of("cleave", "verdict", "blades").contains(deed)).limit(7).toList();
        assertEquals(lessons.size(), lessons.stream().distinct().count(), "repeated: " + lessons);
        assertTrue(lessons.size() == 7, "too slow: " + stage.deeds);
        assertEquals(java.util.List.of(), stage.faults);
    }
    @Test void aStepIntoTheBurstRingAndBackEscapesTheYears() {
        for (boolean careful : new boolean[]{true, false}) {
            var stage = king(1, .6);
            // The second ring is safe first, the first one afterward.
            stage.hero().at(5.6, 0);
            stage.start("years").hero().at(5.6, 0);
            double before = stage.hero().fighter.taken();
            stage.run(stage.fight.current().windup + 3);
            assertEquals(before, stage.hero().fighter.taken(), "the first burst spares the light ring");
            if (careful) stage.hero().at(2.5, 0);
            stage.run(30);
            assertEquals(careful, stage.hero().fighter.taken() == before);
        }
    }
    @Test void theDarkTakesWhoeverStandsAwayFromALamp() {
        var stage = king(2, .3);
        toLamp(stage.heroes.get(0), 0);
        stage.heroes.get(1).at(0, 4);
        stage.start("dark");
        toLamp(stage.heroes.get(0), 0);
        stage.heroes.get(1).at(0, 4);
        double before = stage.heroes.get(0).fighter.taken(), other = stage.heroes.get(1).fighter.taken();
        stage.run(stage.fight.current().windup + 4);
        assertEquals(before, stage.heroes.get(0).fighter.taken(), "the lamp keeps it away");
        assertEquals(4, stage.heroes.get(1).fighter.taken() - other, .1, "nothing else does");
        // The same lamp is tired the next time, another one is not.
        stage.finish().start("dark");
        toLamp(stage.heroes.get(0), 0);
        toLamp(stage.heroes.get(1), 5);
        double tired = stage.heroes.get(0).fighter.taken(), fresh = stage.heroes.get(1).fighter.taken();
        stage.run(stage.fight.current().windup + 4);
        assertTrue(stage.heroes.get(0).fighter.taken() > tired + 3.5);
        assertEquals(fresh, stage.heroes.get(1).fighter.taken());
    }
    @Test void oneHeroAloneLightsAllThirteenAndTheCrownStandsStill() {
        var stage = king(1, .3);
        double last = stage.taken();
        for (int lamp = 0; lamp < 13; lamp++) {
            assertFalse(stage.isOpen());
            // As far as from one lamp to the next one walks about 24 ticks.
            toLamp(stage.hero(), lamp);
            stage.run(24);
            assertTrue(stage.taken() > last, "every name weakens him");
            last = stage.taken();
        }
        assertTrue(stage.isOpen());
        assertTrue(stage.said().contains("這盞燈"), "he knows this one");
        stage.hero().at(0, 0);
        stage.run(170);
        assertFalse(stage.isOpen());
        assertTrue(stage.taken() < .6, "the dark has taken the names back");
    }
    @Test void atTheEndHeOnlyDefendsHimselfAndAsksForHisName() {
        var stage = king(1, .06);
        stage.deeds.clear();
        for (int i = 0; i < 20; i++) stage.health(.06).run(20);
        assertTrue(stage.deeds.stream().allMatch(deed -> deed.equals("ward") || deed.equals("rain")), "not " + stage.deeds);
        stage.kill().run(30);
        assertFalse(stage.said().contains("叫我什麼"), "first the crown stands still");
        stage.run(25);
        assertTrue(stage.said().contains("叫我什麼"));
    }

    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss") void measure() { Measure.print("nameless"); }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-nameless|king-1") void pictures() {
        var stage = BossStage.of("nameless", 2).enter().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        stage.heroes.get(0).at(2, 6);
        stage.film(80).picture("1-entrance", "", 4, 24, 40, 56, 66, 78);
        stage.picture("1-entrance", "eye", 30, 78);
        stage.run(10);
        for (String attack : new String[]{"cleave", "verdict", "blades"}) shoot(stage, attack);
        stage.start("blades").finish();
        breakPiece(stage);
        stage.start("blades").finish().run(20);
        stage.strike(stage.hero(), stage.spots().getFirst(), 1);
        stage.film(50).picture("5-open", "", 6, 40);
    }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-nameless|king-2") void pictures2() {
        var stage = BossStage.of("nameless", 2).begin().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        stage.health(.6).film(60).picture("6-phase2", "", 12, 30);
        for (String lesson : new String[]{"stone", "years", "toll", "doors", "horns", "gold", "spears"}) shoot(stage, lesson);
    }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-nameless|king-3") void pictures3() {
        var stage = BossStage.of("nameless", 2).begin().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        stage.health(.3).film(80).picture("8-phase3", "", 14, 28, 44, 70);
        for (int lamp = 0; lamp < 5; lamp++) { toLamp(stage.hero(), lamp); stage.run(14); }
        shoot(stage, "dark");
        for (int lamp = 5; lamp < 13; lamp++) { toLamp(stage.hero(), lamp); stage.run(14); }
        stage.hero().at(0, 7);
        stage.film(40).picture("9-lamps", "", 2, 30);
        stage.run(200).health(.05).film(60).picture("A-phase4", "", 20, 50);
        for (String attack : new String[]{"ward", "rain"}) shoot(stage, attack);
        stage.hero().at(stage.at().getX(), stage.at().getZ() + 6);
        stage.heroes.get(1).at(stage.at().getX() - 3, stage.at().getZ() + 6);
        stage.kill().film(102).picture("B-fall", "", 4, 18, 30, 46, 58, 68, 78, 88, 96);
        stage.picture("B-fall", "eye", 28, 50, 70, 86);
    }
    private static void shoot(BossStage stage, String attack) {
        stage.finish().run(10).start(attack);
        int w = stage.fight.current().windup;
        stage.film(w + 100);
        switch (attack) {
            case "cleave", "verdict", "ward", "rain" -> stage.picture("2-" + attack, "", w / 2, w - 2, w + 2, w + 9);
            case "spears" -> stage.picture("7-spears", "", w - 2, w + 3, w + 18, w + 34);
            case "blades", "dark" -> { stage.picture("3-" + attack, "", w / 2, w - 2, w + 8, w + 30); stage.picture("3-" + attack, "eye", w - 4); }
            default -> { stage.picture("7-" + attack, "", w / 2, w - 2, w + 20, w + 60); stage.picture("7-" + attack, "eye", w - 2, w + 14); }
        }
    }
}
