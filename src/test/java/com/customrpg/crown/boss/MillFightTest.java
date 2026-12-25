package com.customrpg.crown.boss;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the scout captain. Everything it shares with the others is in {@link FightContractTest}. */
class MillFightTest {
    private static BossStage mill(int heroes) { return BossStage.of("mill", heroes).begin().immortal(); }
    private static BossStage headless(int heroes) { return mill(heroes).health(.4).run(60); }
    private static void still(BossStage stage) { stage.heroes.forEach(BossStage.Hero::stand); }
    private static double angle(BossStage stage, BossStage.Hero hero) {
        Location from = stage.at(), to = hero.fighter.at;
        return Math.abs(Math.toDegrees(Math.IEEEremainder(Math.atan2(to.getX() - from.getX(), to.getZ() - from.getZ()) - stage.facing(), Math.PI * 2)));
    }
    /** Somebody in front of it, seen from where it stands. */
    private static void inFront(BossStage stage, BossStage.Hero hero, double ahead, double aside) {
        double a = stage.facing();
        hero.at(stage.at().getX() + Math.sin(a) * ahead + Math.cos(a) * aside, stage.at().getZ() + Math.cos(a) * ahead - Math.sin(a) * aside);
    }

    @Test void theStoneRollsOutAndComesBackAndTheWaysideIsSafe() {
        var stage = mill(3);
        still(stage);
        var inTheWay = stage.heroes.get(0);
        stage.start("millstone");
        inFront(stage, inTheWay, 6, 0);
        inFront(stage, stage.heroes.get(1), 6, 2);
        inFront(stage, stage.heroes.get(2), 5, -2);
        int windup = stage.fight.current().windup;
        stage.run(windup - 1);
        assertEquals(0, inTheWay.fighter.taken(), "it is still being spun up");
        stage.run(24);
        double out = inTheWay.fighter.taken();
        assertTrue(out > 0, "the way out");
        inFront(stage, inTheWay, 6, 0);
        stage.run(24);
        assertTrue(inTheWay.fighter.taken() > out * 1.5, "the way back");
        assertEquals(0, stage.heroes.get(1).fighter.taken() + stage.heroes.get(2).fighter.taken(), "one step aside is enough");
    }
    @Test void pillarsStopTheStone() {
        var stage = mill(1);
        still(stage);
        double z = stage.at().getZ();
        // A pillar between the two of them; behind it one is safe.
        stage.wall(1, z - 1, 2, z + 1);
        stage.hero().at(6, z);
        stage.start("millstone").run(90);
        assertEquals(0, stage.hero().fighter.taken());
    }
    @Test void barrelsLeavePuddlesThatHoldAndDryUp() {
        var stage = mill(1);
        still(stage);
        stage.start("barrels").run(60);
        assertTrue(stage.arena.hub.controls().slowed(stage.hero().player) > .3, "it sticks");
        stage.hero().at(-9, 0).play = BossStage.Play.STAND;
        for (int i = 0; i < 14; i++) stage.run(1);
        assertEquals(0, stage.arena.hub.controls().slowed(stage.hero().player), "outside one walks freely");
    }
    @Test void withoutItsHeadItRunsToWhoeverStruckItLast() {
        var stage = headless(2);
        still(stage);
        var quiet = stage.heroes.get(0);
        var loud = stage.heroes.get(1);
        stage.finish();
        quiet.at(stage.at().getX() + 2, stage.at().getZ());
        loud.at(stage.at().getX() - 1, stage.at().getZ() + 5);
        stage.force("blind");
        for (int i = 0; i < 200 && !stage.attack().equals("blind"); i++) { stage.strike(loud, .0001); stage.run(1); }
        assertTrue(angle(stage, loud) < 15, "it looks toward the noise");
        assertTrue(angle(stage, quiet) > 40, "and not at the one who stands closer");
        stage.strike(loud, .0001);
        assertTrue(stage.said().contains("誰打出聲音"), "players are told");
    }
    @Test void theHelmetIsItsWeakSpot() {
        var stage = headless(1);
        still(stage);
        assertEquals(.75, stage.taken(), 1e-9, "blows on the empty armour ring hollow");
        assertEquals(1, stage.spots().size());
        Spot helmet = stage.spots().getFirst();
        for (int i = 0; i < 200; i++) {
            assertTrue(stage.floor.distance(helmet.at()) < 5 && helmet.at().getY() - stage.floor.floor() < 1.6, "within reach");
            stage.run(1);
        }
        for (int i = 0; i < 6 && !helmet.gone(); i++) stage.strike(stage.hero(), helmet, .0086);
        assertTrue(helmet.gone(), "six good blows");
        assertTrue(stage.isOpen());
        assertEquals(1.25, stage.taken(), 1e-9);
        stage.run(100 + 50);
        assertFalse(stage.isOpen());
        assertEquals(1, stage.spots().size(), "the head is off again");
        assertFalse(stage.spots().getFirst().open(), "but it keeps its distance for a while");
        stage.run(200);
        assertTrue(stage.spots().getFirst().open());
    }
    @Test void aNoiseAtTheRightMomentMakesItMissItsOwnStone() {
        for (boolean noise : new boolean[]{true, false}) {
            var stage = headless(1);
            still(stage);
            stage.start("millstone");
            inFront(stage, stage.hero(), 2, 2.5);
            stage.run(stage.fight.current().windup + 33);
            if (noise) stage.strike(stage.hero(), .0001);
            stage.run(14);
            assertEquals(noise, stage.isOpen(), "noise: " + noise);
        }
        var seeing = mill(1);
        still(seeing);
        seeing.start("millstone").run(seeing.fight.current().windup + 33);
        seeing.strike(seeing.hero(), .0001);
        seeing.run(14);
        assertFalse(seeing.isOpen(), "with its head on it catches the stone");
    }

    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss") void measure() { Measure.print("mill"); }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-mill") void pictures() {
        var stage = BossStage.of("mill", 2).enter().immortal();
        still(stage);
        stage.film(66).picture("1-entrance", "", 4, 22, 32, 42, 52, 60);
        stage.finish();
        for (String attack : new String[]{"sweep", "slam", "millstone", "barrels"}) {
            stage.start(attack);
            int w = stage.fight.current().windup;
            stage.film(attack.equals("millstone") ? w + 60 : w + 30);
            switch (attack) {
                case "sweep" -> stage.picture("2-sweep", "", 10, w - 2, w, w + 3);
                case "slam" -> stage.picture("3-slam", "", w - 2, w + 6, w + 12, w + 18);
                case "millstone" -> { stage.picture("4-stone", "", 8, w - 6, w + 10, w + 24, w + 38, w + 50); stage.picture("4-stone", "eye", w - 6, w + 10); }
                default -> { stage.picture("5-barrels", "", 6, w / 2 + 7, w + 2, w + 25); stage.picture("5-barrels", "top", w - 2); }
            }
            stage.finish().run(40);
        }
        stage.run(160).health(.45).film(90).picture("6-head", "", 8, 16, 30, 50, 80);
        stage.start("blind").strike(stage.hero(), .0001);
        stage.film(60).picture("7-blind", "", 4, 16, 24, 32);
        stage.finish().start("millstone").run(stage.fight.current().windup + 33).strike(stage.hero(), .0001);
        stage.film(80).picture("8-own-stone", "", 10, 18, 34, 60);
        stage.run(20).spots().forEach(spot -> stage.strike(stage.hero(), spot, 1));
        stage.film(60).picture("9-open", "", 8, 30);
        stage.kill().film(92).picture("A-fall", "", 6, 14, 24, 40, 54, 70);
    }
}
