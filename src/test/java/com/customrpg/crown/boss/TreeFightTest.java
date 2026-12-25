package com.customrpg.crown.boss;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the rotten tree. Everything it shares with the others is in {@link FightContractTest}. */
class TreeFightTest {
    private static BossStage tree(int heroes) {
        var stage = BossStage.of("tree", heroes).begin().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        return stage;
    }
    private static double taken(BossStage stage, int hero) { return stage.heroes.get(hero).fighter.taken(); }

    /** Runs until a heart is bare. Roots that hold somebody can be struck as well, but they lie on the floor. */
    private static Spot heart(BossStage stage) {
        for (int i = 0; i < 600; i++) { for (Spot spot : stage.spots()) if (spot.at().getY() > stage.floor.floor() + .3) return spot; stage.run(1); }
        throw new AssertionError("no heart");
    }

    @Test void theRingsRotOneAfterTheOther() {
        for (boolean outward : new boolean[]{true, false}) {
            var stage = tree(4);
            double[] far = {3, 7, 12, 17};
            for (int i = 0; i < 4; i++) stage.heroes.get(i).at(far[i], 0);
            stage.start(outward ? "outward" : "inward");
            int windup = stage.fight.current().windup;
            stage.run(windup - 1);
            for (int i = 0; i < 4; i++) assertEquals(0, taken(stage, i));
            for (int turn = 0; turn < 4; turn++) {
                stage.run(turn == 0 ? 2 : 22);
                for (int i = 0; i < 4; i++) {
                    int mine = outward ? i : 3 - i;
                    assertEquals(mine <= turn, taken(stage, i) > 0, (outward ? "outward" : "inward") + ": ring " + i + " at beat " + turn);
                }
            }
        }
    }
    @Test void steppingIntoTheRingThatHasJustBurstIsSafe() {
        var stage = tree(1);
        stage.hero().at(7, 0);
        stage.start("outward").run(stage.fight.current().windup + 4);
        stage.hero().at(4, 0);
        stage.run(80);
        assertEquals(0, taken(stage, 0));
    }
    @Test void itNeverTakesAStep() {
        var stage = tree(3);
        for (int i = 0; i < 30; i++) {
            stage.run(20);
            assertTrue(stage.floor.distance(stage.at()) < .4);
        }
    }
    @Test void itsHeartsOpenInTurnAndABrokenOneOpensIt() {
        var stage = tree(1);
        assertEquals(.8, stage.taken(), 1e-9, "bark");
        double before = Double.NaN;
        for (int round = 0; round < 3; round++) {
            Spot heart = heart(stage);
            double angle = Math.atan2(heart.at().getX(), heart.at().getZ());
            assertNotEquals(before, angle, "another one each time");
            before = angle;
            for (int i = 0; i < 8 && !heart.gone(); i++) stage.strike(stage.hero(), heart, .0086);
            assertTrue(stage.isOpen());
            assertEquals(1.25, stage.taken(), 1e-9);
            stage.run(130);
            assertFalse(stage.isOpen());
        }
    }
    @Test void aHeartNobodyStrikesClosesAgain() {
        var stage = tree(1);
        stage.hero().at(16, 0);
        Spot heart = heart(stage);
        int ticks = 0;
        while (!heart.gone() && ticks < 400) { stage.run(1); ticks++; }
        assertTrue(ticks > 100 && ticks < 240, "open for " + ticks);
        assertEquals(0, stage.openings);
    }
    @Test void aFriendCutsTheRootsThatHold() {
        for (boolean help : new boolean[]{true, false}) {
            var stage = tree(2);
            stage.heroes.get(0).at(8, 0);
            stage.heroes.get(1).at(-14, 0);
            stage.start("bind").run(stage.fight.current().windup + 2);
            assertTrue(stage.arena.hub.controls().held(stage.hero().player));
            var roots = stage.spots().stream().filter(spot -> spot.at().getX() > 6).findFirst().orElseThrow();
            if (help) stage.strike(stage.heroes.get(1), roots, .005);
            stage.run(2);
            assertEquals(!help, stage.arena.hub.controls().held(stage.hero().player));
            stage.run(40);
            assertFalse(stage.arena.hub.controls().held(stage.hero().player), "never longer than two seconds");
            assertTrue(roots.gone());
        }
    }
    @Test void theThirteenthRingSparesTheHealthyPlaces() {
        var stage = tree(2).health(.2).run(10);
        stage.start("thirteenth");
        var threat = stage.fight.threats().getLast();
        double[] safe = null;
        int green = 0, all = 0;
        for (double x = -17; x <= 17; x++) for (double z = -17; z <= 17; z++) if (Math.hypot(x, z) < 17) {
            all++;
            if (!threat.covers(x, z, stage.arena.now() + stage.fight.current().windup)) { green++; safe = new double[]{x, z}; }
        }
        assertTrue(green > 10 && green < all / 5, green + " of " + all);
        stage.heroes.get(0).at(safe[0], safe[1]);
        double before = taken(stage, 0), other = taken(stage, 1);
        stage.run(stage.fight.current().windup + 3);
        assertEquals(before, taken(stage, 0));
        assertTrue(taken(stage, 1) > other + 3);
    }
    @Test void spidersComeDownInTheSecondPhaseOnlyUpToTheLimit() {
        var stage = tree(8).health(.5).run(60);
        for (int i = 0; i < 90; i++) { stage.health(.5).run(20); assertTrue(stage.adds().size() <= stage.fight.plan.adds()); }
        assertFalse(stage.adds().isEmpty());
    }

    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss") void measure() { Measure.print("tree"); }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-tree") void pictures() {
        var stage = BossStage.of("tree", 2).enter().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        stage.film(76).picture("1-entrance", "", 14, 30, 40, 52, 62, 74);
        stage.heroes.get(0).at(4, -6);
        stage.heroes.get(1).at(-4, -9);
        stage.finish();
        for (String attack : new String[]{"outward", "lash", "bind"}) {
            stage.start(attack);
            int w = stage.fight.current().windup;
            stage.film(attack.equals("outward") ? w + 80 : w + 30);
            switch (attack) {
                case "outward" -> { stage.picture("2-rings", "", w - 12, w + 2, w + 24, w + 46); stage.picture("2-rings", "eye", w - 4, w + 23); }
                case "lash" -> stage.picture("3-lash", "", 8, w - 5, w - 2, w + 1, w + 8, w + 18);
                default -> stage.picture("4-bind", "", w - 6, w + 4);
            }
            stage.finish().run(30);
        }
        Spot heart = heart(stage);
        double a = Math.atan2(heart.at().getX(), heart.at().getZ());
        stage.hero().at(Math.sin(a + .25) * 5.5, Math.cos(a + .25) * 5.5);
        stage.film(22).picture("5-heart", "eye", 20);
        stage.strike(stage.hero(), heart, 1);
        stage.film(50).picture("6-open", "", 6, 40);
        stage.run(80).health(.5).film(50).picture("7-phase", "", 12, 30);
        stage.start("spores").film(70).picture("8-spores", "", 14, 28, 36, 52);
        stage.finish().start("brood").film(40).picture("9-brood", "", 14, 28);
        stage.finish().health(.2).run(60).start("thirteenth").film(96).picture("A-thirteenth", "", 10, 34, 60, 67, 78);
        stage.picture("A-thirteenth", "eye", 30, 66);
        stage.kill().film(102).picture("B-fall", "", 4, 22, 40, 54, 70, 92);
    }
}
