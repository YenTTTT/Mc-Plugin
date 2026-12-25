package com.customrpg.crown.boss;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What every boss fight owes its players. A fight that is registered in {@link Fights} is tested here without another
 * line of code; {@code -Dfight=mill} runs one alone.
 */
class FightContractTest {
    static Stream<String> fights() {
        String only = System.getProperty("fight", "");
        return Stream.concat(Stream.of("sample"), Fights.ids().stream().sorted()).filter(id -> only.isBlank() || id.equals(only));
    }
    private static BossStage stage(String boss, int heroes) { return boss.equals("sample") ? SampleFight.stage(heroes) : BossStage.of(boss, heroes); }
    /** Health in the middle of a phase, counted from 1. */
    private static double middle(BossStage stage, int phase) {
        var marks = stage.fight.plan.phases();
        double top = phase == 1 ? 1 : marks.get(phase - 2), bottom = phase > marks.size() ? 0 : marks.get(phase - 1);
        return bottom + (top - bottom) * .6;
    }
    private static void sound(BossStage stage) {
        assertEquals(List.of(), stage.arena.recorder.failures, "effects that broke");
        assertEquals(Set.of(), stage.arena.recorder.unknown, "blocks, items or sounds the game does not know");
        assertEquals(0, stage.arena.refused, "effects without room on the stage");
        assertEquals(0, stage.arena.rejectedModels, "models over the limit of an effect, an owner or a tick");
    }

    @ParameterizedTest @MethodSource("fights") void theEntranceIsAShowAndHurtsNobody(String boss) {
        var stage = stage(boss, 3).enter();
        int ticks = 0;
        while (stage.fight.state() == Fight.State.ENTRANCE && ticks < 400) {
            assertEquals(0, stage.taken(), "it cannot be hurt before the fight");
            stage.run(1);
            ticks++;
        }
        assertTrue(ticks >= 40 && ticks <= 80, "the entrance takes 2 to 4 seconds, not " + ticks + " ticks");
        for (var hero : stage.heroes) assertEquals(0, hero.fighter.taken());
        assertTrue(stage.arena.worstModels + stage.arena.recorder.sounds.size() > 0, "nothing was shown");
        sound(stage);
    }

    @ParameterizedTest @MethodSource("fights") void everyAttackIsUsedAndAnnounced(String boss) {
        var stage = stage(boss, 4).begin().immortal();
        // Two who stand in the way of everything and two who fight.
        stage.heroes.get(0).stand();
        stage.heroes.get(3).stand();
        for (int phase = 1; phase <= stage.fight.phases(); phase++) {
            stage.health(middle(stage, phase)).run(60);
            assertEquals(phase, stage.phase());
            for (int i = 0; i < 70 * 20; i += 20) stage.health(middle(stage, phase)).run(20);
        }
        assertEquals(List.of(), stage.faults);
        for (Attack attack : stage.fight.attacks()) assertTrue(stage.deeds.contains(attack.id), attack.id + " was never used; used were " + new TreeSet<>(stage.deeds));
        for (int i = 1; i < stage.deeds.size(); i++) assertNotEquals(stage.deeds.get(i - 1), stage.deeds.get(i), "twice in a row");
        double pace = stage.active / 20.0 / stage.calls.size();
        assertTrue(pace >= 1.5 && pace <= 4.5, "players should have to react every 2.5 to 4 seconds, not every " + pace);
        sound(stage);
    }

    @ParameterizedTest @MethodSource("fights") void whoStandsStillDies(String boss) {
        int phases = stage(boss, 1).fight.phases();
        for (int phase = 1; phase <= phases; phase++) {
            var stage = stage(boss, 1).begin();
            stage.hero().stand().at(stage.at().getX() * .6, stage.at().getZ() * .6 + 3);
            stage.health(middle(stage, phase));
            int ticks = 0;
            while (!stage.hero().fighter.dead() && ticks++ < 60 * 20) stage.health(middle(stage, phase)).run(1);
            assertTrue(stage.hero().fighter.dead(), "a hero who does not move survived a minute of phase " + phase + " with " + Math.round(stage.hero().fighter.health) + " health");
        }
    }

    @ParameterizedTest @MethodSource("fights") void whoWalksOutOfEveryWarningWins(String boss) {
        for (int heroes : new int[]{1, 4}) {
            var stage = stage(boss, heroes).begin();
            int ticks = 0;
            while (stage.fighting() && ticks++ < 240 * 20) stage.run(1);
            String what = heroes + " heroes, " + ticks / 20 + " s, " + stage.openings + " openings, " + stage.deeds;
            assertFalse(stage.fighting(), "they never won: " + what);
            for (var hero : stage.heroes) assertTrue(hero.fighter.health >= hero.fighter.maxHealth * .5, "health " + Math.round(hero.fighter.health) + " after " + what + " hits " + hero.fighter.hits);
            assertTrue(ticks >= 40 * 20 && ticks <= 180 * 20, "a fight of " + what);
            assertTrue(stage.openings > 0, "nobody ever found its weakness: " + what);
            assertEquals(List.of(), stage.faults);
            sound(stage);
        }
    }

    @ParameterizedTest @MethodSource("fights") void onlyWhatIsWorthABlowDrawsSkills(String boss) {
        var stage = stage(boss, 2).begin().immortal();
        var targeting = stage.arena.hub.targeting();
        int closed = 0;
        for (int phase = 1; phase <= stage.fight.phases(); phase++) for (int i = 0; i < 40 * 20; i++) {
            if (i % 20 == 0) stage.health(middle(stage, phase));
            stage.run(1);
            assertTrue(targeting.enemy(stage.hero().player, stage.fight.body()), "skills cannot find the boss");
            for (Spot spot : stage.spots()) {
                if (spot.gone()) continue;
                assertEquals(spot.open(), targeting.enemy(stage.hero().player, spot.body), "a part that is " + (spot.open() ? "open" : "closed"));
                if (!spot.open()) closed++;
            }
        }
        if (Set.of("forge", "marshal", "mill").contains(boss)) assertTrue(closed > 0, "none of its parts was ever closed");
    }

    @ParameterizedTest @MethodSource("fights") void eightPlayersDoNotBreakTheStage(String boss) {
        var stage = stage(boss, 8).begin().immortal();
        for (int phase = 1; phase <= stage.fight.phases(); phase++) for (int i = 0; i < 30 * 20; i += 20) {
            stage.health(middle(stage, phase)).run(20);
            assertTrue(stage.floor.distance(stage.at()) <= stage.floor.radius() + 1.5, "it left its arena");
            assertTrue(stage.adds().size() <= stage.fight.plan.adds());
        }
        sound(stage);
    }

    @ParameterizedTest @MethodSource("fights") void anOpeningStopsItAndMakesItWeak(String boss) {
        var stage = stage(boss, 1).begin();
        // He only watches, or he would earn an opening of his own.
        stage.hero().immortal().stand();
        for (Attack attack : stage.fight.attacks()) {
            if (attack.numbers.from() > 1 || attack.numbers.weight() == 0) continue;
            stage.health(1).start(attack.id).run(4).open(60);
            assertTrue(stage.isOpen());
            assertEquals(1 + stage.fight.plan.bonus(), stage.taken(), 1e-9);
            assertEquals("", stage.attack(), "an opening breaks the attack off");
            stage.run(30);
            assertEquals("", stage.attack(), "it attacks while it is open");
            stage.run(60);
            assertFalse(stage.isOpen());
        }
        sound(stage);
    }

    @ParameterizedTest @MethodSource("fights") void itsFallIsAScene(String boss) {
        var stage = stage(boss, 2).begin().immortal().run(200);
        for (int phase = 1; phase <= stage.fight.phases(); phase++) stage.health(middle(stage, phase)).run(60);
        double before = stage.hero().fighter.taken();
        stage.kill();
        int ticks = 0;
        while (!stage.over() && ticks < 400) { stage.run(1); ticks++; }
        assertTrue(ticks >= 60 && ticks <= 100, "the fall takes 3 to 5 seconds, not " + ticks + " ticks");
        assertEquals(before, stage.hero().fighter.taken(), "it struck somebody after its death");
        stage.run(40);
        assertEquals(List.of(), stage.leftovers());
        sound(stage);
    }

    @ParameterizedTest @MethodSource("fights") void nothingRemainsWhenItIsBrokenOff(String boss) {
        int attacks = stage(boss, 1).fight.attacks().size();
        for (int i = 0; i < attacks; i++) for (int moment : new int[]{3, 45}) {
            var stage = stage(boss, 2).begin().immortal();
            Attack attack = stage.fight.attacks().get(i);
            stage.health(middle(stage, Math.min(attack.numbers.from(), stage.fight.phases()))).run(80);
            stage.start(attack.id).run(moment).end().run(40);
            assertEquals(List.of(), stage.leftovers(), attack.id + " after " + moment + " ticks");
            double before = stage.hero().fighter.taken();
            stage.run(100);
            assertEquals(before, stage.hero().fighter.taken(), attack.id + " went on without its boss");
        }
    }

    @ParameterizedTest @MethodSource("fights") void itLosesItsPatience(String boss) {
        var stage = stage(boss, 1).begin();
        stage.hero().immortal().stand();
        assertFalse(stage.fight.enraged());
        stage.run(stage.fight.plan.enrage() + 2);
        assertTrue(stage.fight.enraged());
        sound(stage);
    }

    /** The heroes of this test are only worth something when they can be hit. */
    @Test void aStrikeWithoutAWarningIsNoticed() {
        var stage = SampleFight.stage(1).begin();
        stage.run(30);
        stage.fight.hit(stage.fight.circle(stage.hero().fighter.at, 2), 1, Fight.ONLY);
        assertEquals(1, stage.faults.size());
    }
}
