package com.customrpg.crown.boss;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.List;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the marshal. Everything he shares with the others is in {@link FightContractTest}. */
class MarshalFightTest {
    private static BossStage marshal(int heroes, double health) {
        var stage = BossStage.of("marshal", heroes).begin().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        return health >= 1 ? stage.run(10) : stage.health(health).run(70);
    }
    /** Waits for the next banner and tears it down. */
    private static void breakBanner(BossStage stage) {
        for (int i = 0; i < 400 && stage.spots().stream().noneMatch(Spot::open); i++) stage.run(1);
        stage.strike(stage.hero(), stage.spots().stream().filter(Spot::open).findFirst().orElseThrow(), 1);
    }
    private static TreeSet<String> deedsOf(BossStage stage, int ticks) {
        stage.deeds.clear();
        stage.run(ticks);
        return new TreeSet<>(stage.deeds);
    }

    @Test void theUniformDecidesHowHeFightsAndABrokenBannerTearsItOff() {
        var stage = marshal(1, 1);
        assertEquals(.75, stage.taken(), 1e-9);
        assertEquals(1, stage.spots().size(), "his banner stands");
        assertEquals(new TreeSet<>(List.of("line", "thrust")), deedsOf(stage, 600));
        stage.finish();
        breakBanner(stage);
        assertTrue(stage.isOpen(), "somebody alone can do it");
        assertEquals(1.25, stage.taken(), 1e-9);
        stage.run(140);
        assertFalse(stage.isOpen());
        assertTrue(stage.said().contains("紫的"), "the next uniform");
        assertEquals(new TreeSet<>(List.of("hammer", "trench")), deedsOf(stage, 600));
    }
    @Test void whileTheBannerStandsArrowsAndSoldiersKeepComing() {
        var stage = marshal(1, 1);
        stage.run(400);
        assertEquals(1, stage.adds().size());
        // The soldier is dismissed with his banner, and nobody takes his place.
        breakBanner(stage);
        stage.adds().forEach(add -> stage.fight.died(add));
        int calls = stage.calls.size();
        stage.run(110);
        assertEquals(0, stage.adds().size());
        assertEquals(calls, stage.calls.size(), "no order without a banner");
    }
    @Test void theArrowsLeaveRoomOnTheirSide() {
        for (double health : new double[]{1, .5, .2}) {
            var stage = marshal(1, health);
            stage.hero().play = BossStage.Play.FIGHT;
            for (int i = 0; i < 60; i++) stage.health(health).run(20);
            assertEquals(0, stage.hero().fighter.taken(), "whoever steps aside is never hit");
            assertEquals(List.of(), stage.faults);
        }
    }
    @Test void inTheSecondPhaseTheBannerRunsButNotTooFast() {
        var stage = marshal(1, .5);
        for (int i = 0; i < 100 && stage.spots().isEmpty(); i++) stage.run(1);
        Spot banner = stage.spots().getFirst();
        Location from = banner.at().clone();
        stage.run(20);
        double way = from.distance(banner.at());
        assertTrue(way > .8, "it runs");
        assertTrue(way < 20 * .2, "anybody who walks catches it");
        assertTrue(stage.floor.distance(banner.at()) < stage.floor.radius() - 4);
    }
    @Test void everyBannerThatFallsInTheLastPhaseWakesAnArmy() {
        var stage = marshal(1, .3);
        assertEquals(3, stage.spots().size());
        int[] lengths = new int[3];
        for (int i = 0; i < 3; i++) {
            breakBanner(stage);
            assertTrue(stage.isOpen());
            assertEquals(2 - i, stage.spots().size());
            while (stage.isOpen()) { stage.run(1); lengths[i]++; }
            stage.run(3);
        }
        assertTrue(lengths[0] < lengths[1] && lengths[1] < lengths[2], "every army buys a second more");
        assertTrue(stage.said().contains("自己看"), "he notices at the third");
        stage.run(160);
        assertEquals(3, stage.spots().size(), "but he has more banners");
    }
    @Test void betweenTheSquadsOneSlipsThrough() {
        for (boolean careful : new boolean[]{true, false}) {
            var stage = marshal(1, 1);
            stage.finish();
            double before = stage.hero().fighter.taken();
            stage.hero().play = careful ? BossStage.Play.FIGHT : BossStage.Play.STAND;
            stage.start("line").finish();
            assertEquals(careful, stage.hero().fighter.taken() == before);
        }
    }
    @Test void theHelmetSpeaksAfterItHasFallen() {
        var stage = marshal(1, .1);
        stage.kill().run(25);
        assertFalse(stage.said().contains("沒有我"));
        stage.run(15);
        assertTrue(stage.said().contains("沒有我"));
    }

    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss") void measure() { Measure.print("marshal"); }
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "boss|boss-marshal") void pictures() {
        var stage = BossStage.of("marshal", 2).enter().immortal();
        stage.heroes.forEach(BossStage.Hero::stand);
        stage.heroes.get(0).at(1, 5);
        stage.film(80).picture("1-entrance", "eye", 12, 30, 44, 76);
        for (String attack : new String[]{"thrust", "line"}) shoot(stage, attack);
        stage.run(150);
        breakBanner(stage);
        stage.film(40).picture("5-open", "", 8, 30);
        stage.run(260);
        for (String attack : new String[]{"hammer", "trench"}) shoot(stage, attack);
        stage.health(.5).film(90).picture("6-phase2", "", 10, 22, 50, 88);
        for (String attack : new String[]{"cuts", "cavalry"}) shoot(stage, attack);
        stage.health(.2).film(150).picture("7-phase3", "", 30, 75, 110, 140);
        stage.run(60);
        breakBanner(stage);
        stage.film(40).picture("8-salute", "", 8, 14, 20, 36);
        stage.picture("8-salute", "side", 8, 14, 20, 36);
        stage.run(200);
        stage.heroes.get(0).at(stage.at().getX() + 1, stage.at().getZ() + (stage.at().getZ() > 0 ? -7 : 7));
        stage.kill().film(102).picture("9-fall", "eye", 5, 14, 26, 44, 60, 84);
    }
    private static void shoot(BossStage stage, String attack) {
        stage.finish().run(10).start(attack);
        int w = stage.fight.current().windup;
        stage.film(w + 100);
        switch (attack) {
            case "line", "cavalry" -> { stage.picture("3-" + attack, "", w / 2, w - 2, w + 22, w + 46); stage.picture("3-" + attack, "eye", w, w + 24); }
            case "trench" -> stage.picture("4-trench", "", w / 2, w - 2, w + 4, w + 26);
            default -> stage.picture("2-" + attack, "", w / 2, w - 2, w + 2, w + 20);
        }
    }
}
