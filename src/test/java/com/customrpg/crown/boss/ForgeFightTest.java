package com.customrpg.crown.boss;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the colossus: heat. Everything it shares with the others is in {@link FightContractTest}. */
class ForgeFightTest {
    private static BossStage forge(int heroes) { return BossStage.of("forge", heroes).begin().immortal(); }
    private static void still(BossStage stage) { stage.heroes.forEach(BossStage.Hero::stand); }

    private static void inFront(BossStage stage, BossStage.Hero hero, double ahead, double aside) {
        double a = stage.facing();
        var place = stage.floor.inside(stage.at().add(Math.sin(a) * ahead + Math.cos(a) * aside, 0, Math.cos(a) * ahead - Math.sin(a) * aside), 1);
        hero.at(place.getX(), place.getZ());
    }

    private static void beside(BossStage stage, BossStage.Hero hero, Spot trough) {
        var at = trough.at();
        double far = Math.hypot(at.getX(), at.getZ());
        hero.at(at.getX() * (1 - 1.5 / far), at.getZ() * (1 - 1.5 / far));
    }
    private static Spot trough(BossStage stage, int number) { return stage.spots().get(number); }

    @Test void whoStrikesATroughIsHeardAndTheSteamBreaksTheGold() {
        var stage = forge(1);
        still(stage);
        stage.finish().run(5);
        assertEquals(3, stage.spots().size());
        assertEquals(.6, stage.taken(), .01, "gold that glows is hard");
        // From the other end of the room.
        stage.hero().at(-trough(stage, 1).at().getX() * .8, -trough(stage, 1).at().getZ() * .8);
        stage.strike(stage.hero(), trough(stage, 1), .001);
        for (int i = 0; i < 200 && !stage.attack().equals("answer"); i++) stage.run(1);
        int w = stage.fight.current().windup;
        stage.run(w - 1);
        assertFalse(stage.isOpen());
        stage.run(3);
        assertTrue(stage.isOpen(), "one hero, one blow, one trough");
        assertTrue(stage.at().distance(trough(stage, 1).at()) < 5, "it went there");
        assertEquals(1.5, stage.taken(), 1e-9, "and cold gold is brittle");
        stage.run(170);
        assertFalse(stage.isOpen());
        assertEquals(.9, stage.taken(), .05, "the crust stays brittle for a while");
        stage.run(200);
        assertFalse(trough(stage, 1).open(), "it needs time to fill up again");
        assertTrue(trough(stage, 0).open() || trough(stage, 2).open(), "the others are full");
    }
    @Test void itCanAlsoBeLuredWithoutASound() {
        var stage = forge(1);
        still(stage);
        stage.finish();
        beside(stage, stage.hero(), trough(stage, 0));
        stage.start("hammer").run(stage.fight.current().windup + 2);
        assertTrue(stage.isOpen());
        assertTrue(stage.hero().fighter.taken() > 0, "bait should step aside in time");
    }
    @Test void whoNeverCoolsItBurnsAndWhoStandsAtTheWaterLives() {
        var stage = forge(2);
        still(stage);
        var dry = stage.heroes.get(0);
        var wet = stage.heroes.get(1);
        for (int i = 0; i < 60 * 20 && !stage.attack().equals("boil"); i++) { dry.at(0, 1); wet.at(0, -1); stage.run(1); }
        assertEquals("boil", stage.attack(), "it boils over");
        int w = stage.fight.current().windup;
        stage.run(w - 4);
        dry.at(0, 1);
        beside(stage, wet, trough(stage, 2));
        dry.fighter.health(100);
        wet.fighter.health(100);
        double before = wet.fighter.taken();
        stage.run(60);
        assertTrue(dry.fighter.health < 12, "nearly nothing is left of him: " + dry.fighter.health);
        assertEquals(before, wet.fighter.taken());
    }
    @Test void itsStepsBurnOnlyWhileItGlows() {
        var stage = forge(1);
        still(stage);
        stage.finish();
        int glowing = 0, cold = 0;
        for (int i = 0; i < 120; i++) { stage.film(1); glowing = Math.max(glowing, prints(stage)); stage.hero().at(i % 60 < 30 ? 9 : -9, 0); }
        assertTrue(glowing > 0);
        stage.finish().open(150);
        stage.run(135);
        for (int i = 0; i < 60; i++) { stage.film(1); cold = Math.max(cold, prints(stage)); stage.hero().at(i < 30 ? 9 : -9, 0); }
        assertEquals(0, cold);
    }
    /** Thin glowing boards on the floor. */
    private static int prints(BossStage stage) {
        return (int) stage.arena.frames.getLast().bodies().stream().filter(part -> part.look().id().equals("magma_block") && part.scale().y() < .08 && part.scale().z() > .5).count();
    }
    @Test void goldRunsOverEverythingButThePlates() {
        var stage = forge(1);
        still(stage);
        stage.start("pour");
        int w = stage.fight.current().windup;
        stage.film(20);
        var plate = stage.arena.frames.getLast().bodies().stream().filter(part -> part.look().id().equals("polished_blackstone_bricks") && part.at().y() < com.customrpg.talents.runtime.Arena.FLOOR + .3 && part.scale().x() > 3).findFirst().orElseThrow();
        stage.hero().at(plate.at().x(), plate.at().z());
        double before = stage.hero().fighter.taken();
        stage.run(w);
        assertEquals(before, stage.hero().fighter.taken(), "dry feet");
        // No plate rises right beside the colossus.
        stage.hero().at(stage.at().getX() * .9, stage.at().getZ() * .9);
        stage.run(8);
        assertTrue(stage.hero().fighter.taken() > before, "wet feet");
    }
    @Test void theFacesInThePuddlesStayDownWhenSomebodyStandsOnThem() {
        for (boolean kept : new boolean[]{false, true}) {
            var stage = forge(1);
            still(stage);
            stage.health(.55).run(80).start("pour");
            stage.run(stage.fight.current().windup + 46 + 12);
            for (int i = 0; i < 100; i++) {
                stage.film(1);
                if (kept) stage.arena.frames.getLast().bodies().stream().filter(part -> part.look().id().contains("gold") && part.scale().y() < .4 && part.scale().x() > 2.2 && part.at().y() < com.customrpg.talents.runtime.Arena.FLOOR + .3)
                        .findFirst().ifPresent(puddle -> stage.hero().at(puddle.at().x(), puddle.at().z()));
            }
            assertEquals(!kept, !stage.adds().isEmpty(), "kept down: " + kept);
        }
    }
    @Test void theArmGoesOnByItself() {
        var stage = forge(1);
        still(stage);
        stage.health(.28).run(60).finish();
        stage.hero().fighter.hits.clear();
        stage.open(40);
        double before = stage.hero().fighter.taken();
        stage.run(36);
        assertEquals(before, stage.hero().fighter.taken(), "it rests when the colossus rests");
        stage.run(400);
        assertTrue(stage.hero().fighter.taken() > before);
    }

    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss") void measure() { Measure.print("forge"); }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-forge") void pictures() {
        var stage = BossStage.of("forge", 2).enter().immortal();
        still(stage);
        stage.film(76).near(9, 11).picture("1-entrance", "", 8, 22, 36, 48, 58, 72);
        for (String attack : new String[]{"hammer", "sweep", "tears", "pour", "answer", "boil"}) {
            stage.finish();
            inFront(stage, stage.hero(), 6, 0);
            inFront(stage, stage.heroes.get(1), 4, 3);
            if (attack.equals("answer")) { stage.hero().at(-9, 0); stage.run(1); stage.strike(stage.hero(), stage.spots().getFirst(), .001); }
            stage.start(attack);
            int w = stage.fight.current().windup;
            stage.film(w + 90).near(attack.equals("pour") || attack.equals("boil") ? 20 : 11, 11);
            switch (attack) {
                case "hammer" -> stage.picture("2-hammer", "", 10, w - 9, w - 1, w, w + 4, w + 14);
                case "sweep" -> stage.picture("3-sweep", "", 10, w - 5, w - 1, w + 1, w + 4, w + 12);
                case "tears" -> stage.picture("4-tears", "", 10, w - 12, w - 4, w, w + 4, w + 12);
                case "pour" -> { stage.picture("5-pour", "", 14, w - 4, w + 3, w + 14, w + 40, w + 54); stage.picture("5-pour", "eye", w - 4, w + 20); }
                case "answer" -> stage.picture("6-quench", "", 12, w - 2, w + 3, w + 12, w + 24, w + 60);
                default -> { stage.picture("7-boil", "", 12, w / 2, w - 4, w + 4, w + 8, w + 14); stage.picture("7-boil", "eye", w - 4, w + 4); }
            }
        }
        stage.finish().run(60).health(.28).film(60).near(8, 9).picture("8-arm", "", 8, 24, 30, 37, 50, 58);
        var lying = stage.at();
        stage.hero().at(lying.getX() > 0 ? -2 : 2, 4);
        stage.run(45).film(140).picture("8-grab", "eye", 20, 60, 100, 130);
        stage.finish().kill().film(100).near(7, 9).picture("9-cooling", "", 4, 24, 44, 70, 86, 95);
    }
}
