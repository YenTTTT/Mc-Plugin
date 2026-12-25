package com.customrpg.crown.boss;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the champion: the crowd. Everything he shares with the others is in {@link FightContractTest}. */
class ArenaFightTest {
    private static BossStage arena(int heroes) { return BossStage.of("arena", heroes).begin().immortal(); }
    private static void still(BossStage stage) { stage.heroes.forEach(BossStage.Hero::stand); }

    private static void behind(BossStage stage, BossStage.Hero hero) { inFront(stage, hero, -2, 0); }
    /** Strikes his back until the crowd has seen enough. Returns how many blows it took. */
    private static int applauded(BossStage stage) {
        for (int blows = 1; blows < 400; blows++) {
            behind(stage, stage.hero());
            stage.strike(stage.hero(), .0005);
            stage.run(1);
            if (stage.isOpen()) return blows;
        }
        throw new AssertionError("nobody cheered");
    }
    /** Where the present is going to lie: the crowd is told apart from it by its height. */
    private static Location gift(BossStage stage) {
        stage.film(1);
        var gold = stage.arena.frames.getLast().bodies().stream().filter(part -> part.look().id().contains("yellow_stained_glass")).findFirst().orElseThrow();
        return new Location(stage.arena.world, gold.at().x(), gold.at().y(), gold.at().z());
    }

    @Test void blowsIntoHisBackFillTheGaugeAndBlowsIntoHisFaceDoNot() {
        var stage = arena(1);
        still(stage);
        for (int i = 0; i < 400; i++) { inFront(stage, stage.hero(), 2, 0); stage.strike(stage.hero(), .0002); stage.run(1); if (stage.attack().equals("dare")) stage.finish(); }
        int openings = stage.openings;
        assertTrue(applauded(stage) > 20, "it takes more than one lucky moment");
        assertEquals(openings + 1, stage.openings);
        assertTrue(stage.said().contains("火腿") || stage.said().contains("野餐"), "he is insulted");
        assertEquals(1.25, stage.taken(), 1e-9);
    }
    @Test void thePresentIsASpearThatKeepsHimOpenOrAHamForTheHungry() {
        for (boolean hungry : new boolean[]{false, true}) {
            var stage = arena(1);
            still(stage);
            if (hungry) stage.hero().fighter.health *= .3;
            applauded(stage);
            stage.run(20);
            double before = stage.hero().fighter.health;
            var gift = gift(stage);
            assertTrue(stage.floor.distance(gift) < stage.floor.radius(), "it lies in the arena");
            stage.hero().at(gift.getX(), gift.getZ());
            stage.run(72);
            assertEquals(!hungry, stage.isOpen(), "the spear adds two and a half seconds to the first four and a half");
            if (hungry) assertTrue(stage.hero().fighter.health > before * 1.5, "the ham fills him up");
            stage.run(60);
            assertFalse(stage.isOpen());
        }
    }
    @Test void whoAnswersHisDareIsCheeredAndWhoRunsIsPelted() {
        var brave = arena(1);
        still(brave);
        brave.start("dare").run(10);
        brave.strike(brave.hero(), .02);
        assertTrue(brave.taken() > 1, "he did not expect that");
        brave.run(20);
        assertEquals(0, brave.hero().fighter.taken());

        var coward = arena(1);
        still(coward);
        coward.start("dare");
        coward.hero().at(coward.at().getX() > 0 ? -10 : 10, 0);
        coward.run(coward.fight.current().windup + 2);
        assertEquals(0, coward.hero().fighter.taken());
        coward.run(26);
        assertTrue(coward.hero().fighter.taken() > 0, "tomatoes");
    }
    @Test void whoOnlyStandsAboutIsPeltedAndWhoFightsIsNot() {
        var stage = arena(2);
        still(stage);
        for (int i = 0; i < 25 * 20; i++) { stage.strike(stage.hero(), .00001); stage.run(1); }
        assertTrue(stage.said().contains("買了票"), "the one who does nothing is told");
    }
    @Test void hisRushEndsInTheWallWhenNobodyIsInTheWay() {
        for (boolean hit : new boolean[]{false, true}) {
            var stage = arena(1);
            still(stage);
            stage.hero().at(stage.at().getX(), stage.at().getZ() - 5);
            stage.start("rush");
            if (!hit) inFront(stage, stage.hero(), 3, 4);
            int w = stage.fight.current().windup;
            stage.run(w + 34);
            assertEquals(hit, stage.hero().fighter.taken() > 0);
            assertEquals(hit ? .8 : 1.15, stage.taken(), 1e-9, "dazed only when he met the wall");
            stage.run(60);
            if (!stage.isOpen()) assertEquals(.8, stage.taken(), 1e-9);
        }
    }
    @Test void theSecondAxeLooksAfterHisBack() {
        for (int phase = 1; phase <= 2; phase++) {
            var stage = arena(1);
            still(stage);
            if (phase == 2) stage.health(.55).run(60);
            stage.start("cleave");
            behind(stage, stage.hero());
            int w = stage.fight.current().windup;
            stage.run(w + 4);
            assertEquals(0, stage.hero().fighter.taken(), "behind him the first cut does not reach");
            stage.run(30);
            assertEquals(phase == 2, stage.hero().fighter.taken() > 0);
        }
    }
    @Test void hisAxeFliesThroughWhoeverItIsThrownAtAndSparesWhoStepsAside() {
        var stage = arena(2);
        still(stage);
        stage.hero().at(stage.at().getX(), stage.at().getZ() - 7);
        stage.heroes.get(1).at(stage.at().getX(), stage.at().getZ() - 7.5);
        stage.start("hurl");
        inFront(stage, stage.heroes.get(1), -3, 0);
        stage.run(stage.fight.current().windup + 50);
        assertTrue(stage.hero().fighter.taken() > 0);
        assertEquals(0, stage.heroes.get(1).fighter.taken());
    }

    /** Somebody in front of him, seen from where he stands. */
    private static void inFront(BossStage stage, BossStage.Hero hero, double ahead, double aside) {
        double a = stage.facing();
        var place = stage.floor.inside(stage.at().add(Math.sin(a) * ahead + Math.cos(a) * aside, 0, Math.cos(a) * ahead - Math.sin(a) * aside), 1);
        hero.at(place.getX(), place.getZ());
    }

    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss") void measure() { Measure.print("arena"); }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-arena") void pictures() {
        var stage = BossStage.of("arena", 2).enter().immortal();
        still(stage);
        stage.film(66).near(7, 12).picture("1-entrance", "", 8, 22, 27, 36, 50, 60);
        for (int phase = 1; phase <= 2; phase++) {
            if (phase == 2) { stage.finish().health(.55).film(60).near(8, 9).picture("7-second-axe", "", 14, 22, 29, 46, 50); }
            for (String attack : new String[]{"cleave", "rush", "hurl", "whirl", "leap", "dare"}) {
                if (phase == 2 && !attack.equals("cleave") && !attack.equals("hurl")) continue;
                stage.finish();
                inFront(stage, stage.hero(), 4, 0);
                inFront(stage, stage.heroes.get(1), 3, 3);
                stage.start(attack);
                int w = stage.fight.current().windup;
                stage.film(w + 90).near(attack.equals("rush") ? 12 : 9, 6);
                String name = phase + "-" + attack;
                switch (attack) {
                    case "cleave" -> stage.picture(name, "", 8, w - 5, w, w + 3, w + 28, w + 31);
                    case "rush" -> stage.picture(name, "", 12, w - 2, w + 5, w + 10, w + 18, w + 35);
                    case "hurl" -> stage.picture(name, "", 8, w - 4, w + 10, w + 24, w + 38, w + 44);
                    case "whirl" -> stage.picture(name, "", w - 6, w + 3, w + 6, w + 24, w + 40, w + 54);
                    case "leap" -> stage.picture(name, "", w, w + 8, w + 15, w + 34, w + 45, w + 50);
                    default -> stage.picture(name, "", 8, 16, 40, w - 4, w + 16, w + 26);
                }
            }
        }
        stage.finish().health(.25).film(60).near(8, 9).picture("8-undress", "", 12, 17, 22, 28, 34, 44);
        stage.finish();
        stage.hero().at(0, -8);
        applauded(stage);
        stage.film(50).picture("9-present", "eye", 12, 20);
        stage.near(7, 9).picture("9-present", "", 12, 20, 34);
        stage.hero().at(gift(stage).getX(), gift(stage).getZ());
        stage.film(40).near(9, 9).picture("9-spear", "", 5, 10, 20);
        stage.kill().film(98).picture("A-bow", "eye", 30, 56, 70, 88);
        stage.near(8, 9).picture("A-bow", "", 8, 14, 30, 54, 79, 88);
    }
}
