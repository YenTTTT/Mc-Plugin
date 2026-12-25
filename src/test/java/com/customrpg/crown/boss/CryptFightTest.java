package com.customrpg.crown.boss;

import org.bukkit.entity.Husk;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the king of the tomb. Everything he shares with the others is in {@link FightContractTest}. */
class CryptFightTest {
    private static BossStage crypt(int heroes) {
        var stage = BossStage.of("crypt", heroes).begin().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        return stage;
    }
    /** Somewhere in the arena where a threat does or does not reach during its whole time. */
    private static double[] place(Threat threat, boolean safe, double radius) {
        for (int i = 0; i < 360; i += 3) {
            double x = Math.sin(Math.toRadians(i)) * radius, z = Math.cos(Math.toRadians(i)) * radius;
            boolean hit = false;
            for (double dx = -.6; dx <= .6; dx += .6) for (double dz = -.6; dz <= .6; dz += .6) {
                boolean here = false;
                for (long tick = threat.from; tick <= threat.to; tick++) here |= threat.covers(x + dx, z + dz, tick);
                if (safe) hit |= here; else if (!here) { hit = false; dx = dz = 1; } else hit = true;
            }
            if (hit != safe) return new double[]{x, z};
        }
        throw new AssertionError("no such place");
    }
    private static void gather(BossStage stage) { for (int i = 0; i < stage.heroes.size(); i++) stage.heroes.get(i).at(-1 + i * 2, 5); }
    private static void chained(BossStage stage) { stage.finish().start("guards").run(stage.fight.current().windup + 6); }

    @Test void everyRowHasOneOpenDoor() {
        var stage = crypt(2);
        stage.start("doors").run(2);
        Threat row = stage.fight.threats().getLast();
        double[] open = place(row, true, 5), shut = place(row, false, 5);
        stage.heroes.get(0).at(open[0], open[1]);
        stage.heroes.get(1).at(shut[0], shut[1]);
        stage.run((int) (row.from - stage.arena.now()) - 1);
        assertEquals(0, stage.heroes.get(1).fighter.taken(), "the doors are still far away");
        while (stage.arena.now() <= row.to) { stage.heroes.get(0).at(open[0], open[1]); stage.heroes.get(1).at(shut[0], shut[1]); if (stage.heroes.get(1).fighter.hits.size() == 1) break; stage.run(1); }
        assertEquals(1, stage.heroes.get(1).fighter.hits.size());
        while (stage.fight.threats().contains(row) && stage.arena.now() < row.from + 40) stage.run(1);
        assertTrue(stage.heroes.get(0).fighter.hits.size() <= 1, "only the next row can reach who stands in the door");
    }
    @Test void chainsProtectHimUntilTheLastOneBreaks() {
        var stage = crypt(1);
        assertEquals(.95, stage.taken(), 1e-9);
        chained(stage);
        assertEquals(2, stage.spots().size());
        assertEquals(2, stage.adds().size());
        assertEquals(.45, stage.taken(), 1e-9);
        for (int i = 0; i < 120; i++) { stage.strike(stage.hero(), .0001); stage.run(1); }
        assertTrue(stage.said().contains("鐵鍊"), "players are told");
        for (int i = 0; i < 2; i++) {
            assertFalse(stage.isOpen());
            Spot ring = stage.spots().getFirst();
            assertTrue(stage.floor.distance(ring.at()) < stage.floor.radius() - 2 && ring.at().getY() - stage.floor.floor() < 1, "within reach");
            for (int blow = 0; blow < 4 && !ring.gone(); blow++) stage.strike(stage.hero(), ring, .0086);
            assertTrue(ring.gone(), "three or four good blows");
            assertEquals(1 - i, stage.adds().size(), "its guard goes with it");
        }
        assertTrue(stage.isOpen());
        assertEquals(1.25, stage.taken(), 1e-9);
        stage.run(130);
        assertEquals(.95, stage.taken(), 1e-9);
    }
    @Test void aGuardThatDiesTakesItsChainAlong() {
        var stage = crypt(1);
        chained(stage);
        for (int i = 0; i < 2; i++) { var guard = stage.adds().getFirst(); guard.remove(); stage.fight.died(guard); }
        assertEquals(0, stage.spots().size());
        assertTrue(stage.isOpen());
    }
    @Test void aVerdictInASarcophagusBringsHimDown() {
        for (boolean carried : new boolean[]{true, false}) {
            var stage = crypt(1).health(.5).run(60);
            stage.finish().start("verdict").run(2);
            Threat doom = stage.fight.threats().getLast();
            double before = stage.hero().fighter.taken();
            double[] to = place(doom, carried, 9);
            stage.hero().at(to[0], to[1]);
            stage.run(stage.fight.current().windup);
            assertEquals(carried, stage.hero().fighter.taken() == before);
            stage.run(16);
            assertEquals(carried, stage.isOpen());
        }
    }
    @Test void aVerdictBreaksAChainFirstAndStrikesOnlyTheAccused() {
        var stage = crypt(2).health(.5).run(60);
        chained(stage);
        int chains = stage.spots().size();
        stage.finish().start("verdict").run(2);
        double before = stage.heroes.stream().mapToInt(hero -> hero.fighter.hits.size()).sum();
        // Whoever is meant, only one of them can be struck.
        stage.heroes.forEach(hero -> hero.at(0, 4));
        stage.run(stage.fight.current().windup);
        assertEquals(before + 1, stage.heroes.stream().mapToInt(hero -> hero.fighter.hits.size()).sum());
        stage.finish().start("verdict").run(2);
        double[] grave = place(stage.fight.threats().getLast(), true, 9);
        stage.heroes.forEach(hero -> hero.at(grave[0], grave[1]));
        stage.run(stage.fight.current().windup + 16);
        assertEquals(chains - 1, stage.spots().size(), "one chain lets go");
        assertFalse(stage.isOpen());
    }
    @Test void theDoorsOfTheLastPhasePushButDoNotHurt() {
        var stage = crypt(1);
        chained(stage);
        stage.health(.2).run(1);
        assertEquals(List.of(), stage.spots(), "nobody holds him any more");
        assertEquals(List.of(), stage.adds());
        double before = stage.hero().fighter.taken();
        stage.hero().at(0, 12.5);
        stage.run(50);
        assertEquals(before, stage.hero().fighter.taken());
        assertTrue(stage.floor.distance(stage.hero().fighter.at) < 10.2, "he was pushed inside, to " + stage.floor.distance(stage.hero().fighter.at));
        assertEquals(1, stage.taken(), 1e-9, "he hides behind nothing");
        stage.hero().at(8, 0);
        for (int i = 0; i < 600; i++) { stage.run(1); assertTrue(stage.floor.distance(stage.at()) < 9.6, "he stays inside as well"); }
    }
    @Test void besideHimIsTheOnlyPlaceWhenEverythingShuts() {
        var stage = crypt(2).health(.2).run(60);
        gather(stage);
        stage.finish().start("lock").run(20);
        double near = stage.heroes.get(0).fighter.taken(), far = stage.heroes.get(1).fighter.taken();
        stage.heroes.get(0).at(2.5, 0);
        stage.heroes.get(1).at(7, 0);
        stage.run(stage.fight.current().windup - 18);
        assertEquals(near, stage.heroes.get(0).fighter.taken());
        assertTrue(stage.heroes.get(1).fighter.taken() > far + 2);
    }

    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss") void measure() { Measure.print("crypt"); }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-crypt") void pictures() {
        var stage = BossStage.of("crypt", 2).enter().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        // The sarcophagi of the map.
        for (double[] at : new double[][]{{0, 11}, {8, 8}, {11, 0}, {8, -8}, {0, -11}, {-8, -8}, {-11, 0}, {-8, 8}}) stage.arena.wall(at[0] - 1.5, at[1] - .5, at[0] + 1.5, at[1] + .5, 1.5);
        stage.arena.fighters.stream().filter(fighter -> fighter.body instanceof Husk).forEach(fighter -> fighter.width = fighter.height = .05);
        stage.film(74).picture("1-entrance", "front", 10, 24, 36, 50, 60, 72);
        stage.finish();
        for (String attack : new String[]{"guards", "cleave", "lunge", "doors"}) {
            gather(stage);
            stage.start(attack);
            int w = stage.fight.current().windup;
            stage.film(attack.equals("doors") ? w + 150 : w + 40);
            switch (attack) {
                case "cleave" -> stage.picture("2-cleave", "front", 12, w - 3, w + 1, w + 19);
                case "lunge" -> stage.picture("3-lunge", "", 14, w - 1, w + 5, w + 12);
                case "guards" -> { stage.picture("4-guards", "", 14, 28, w + 5, w + 30); stage.picture("4-guards", "eye", 28, w + 30); }
                default -> { stage.picture("5-doors", "", 20, w + 12, w + 40, w + 70, w + 100, w + 140); stage.picture("5-doors", "eye", w - 2, w + 30); }
            }
            stage.finish().run(20);
        }
        stage.spots().forEach(spot -> { stage.strike(stage.hero(), spot, 1); stage.run(2); });
        stage.film(50).picture("6-open", "front", 2, 8, 20, 48);
        stage.run(90).health(.5).film(48).picture("7-phase2", "", 12, 20, 28, 40);
        gather(stage);
        stage.start("verdict").film(120).picture("8-verdict", "", 10, 40, 80, 93);
        stage.picture("8-verdict", "eye", 30, 80);
        gather(stage);
        stage.finish().health(.2).film(50).picture("9-walls", "", 10, 25, 46);
        gather(stage);
        stage.finish().start("lock").film(80).picture("A-lock", "", 24, 50, 53, 62);
        gather(stage);
        stage.finish().start("doors").film(150).picture("B-doors3", "", 30, 70, 100, 130);
        stage.finish().kill().film(100).picture("C-fall", "front", 12, 32, 50, 62, 78, 88);
    }
}
