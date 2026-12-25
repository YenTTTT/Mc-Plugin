package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the relics of the undead, the beasts, the orcs, the dragons, the demons and the nameless. */
class EmberRelicArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;

    private double power(String id) { return stage.weapon(id).art().skill().power(1); }
    private double again(String id) { return stage.weapon(id).art().again().power(1); }
    private double value(String id, String key) { return stage.weapon(id).art().skill().value(key, 1); }
    private double second(String id, String key) { return stage.weapon(id).art().again().value(key, 1); }
    private Fighter foe(double x, double z) { return arena.foe(x, z).health(1e6); }
    private Fighter boss(double x, double z) { Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, x, z).health(1e6); boss.boss = true; return boss; }
    private void start(String id, Fighter target, int ticks) { arena.lookAt(target); assertTrue(stage.perform(id)); arena.tick(ticks); }
    private void press(String id, Fighter target) { arena.lookAt(target); assertTrue(stage.again(id)); }
    private boolean held(Fighter who) { return arena.hub.controls().held((LivingEntity) who.body); }

    // ---- the ship

    @Test void theShipGoesOnWithoutTheHolderWhereHeLooks() {
        Fighter aboard = foe(0, 4), aside = foe(8, 9); start("relic_undead", aboard, 14); assertEquals(0, aside.taken()); double at = arena.hero.at.getZ();
        press("relic_undead", aside); arena.tick(30);
        assertEquals(again("relic_undead"), aside.taken(), 1e-9, "the one he looks at pays all of it"); assertTrue(arena.hero.at.getZ() < at + .5, "he stays behind");
    }
    @Test void whoeverIsStillAboardRidesOn() {
        Fighter aboard = foe(0, 4); start("relic_undead", aboard, 14); double at = aboard.at.getZ(); press("relic_undead", aboard); arena.tick(30);
        assertTrue(aboard.at.getZ() > at + 5, "from " + at + " to " + aboard.at.getZ()); assertEquals(power("relic_undead") + again("relic_undead"), aboard.taken(), 1e-9);
    }
    @Test void theShipWaitsForAMomentAndNoLonger() {
        Fighter aboard = foe(0, 4); start("relic_undead", aboard, 40); assertTrue(stage.open("relic_undead")); arena.tick(5); assertFalse(stage.open("relic_undead"));
    }

    // ---- the wolf

    @Test void theSoonerTheWolvesChangeTheMoreIsLeftForTheNextOne() {
        double early = changed(11), late = changed(40);
        assertEquals(again("relic_beast"), late, 1e-9); assertEquals(again("relic_beast") + power("relic_beast") * .6, early, 1e-9);
    }
    private double changed(int after) {
        ArtStage fresh = new ArtStage(); Fighter first = fresh.arena.foe(0, 5).health(1e6), next = fresh.arena.foe(4, 6).health(1e6); fresh.arena.lookAt(first); assertTrue(fresh.perform("relic_beast")); fresh.arena.tick(after);
        double bitten = first.taken(); fresh.arena.lookAt(next); assertTrue(fresh.again("relic_beast")); fresh.arena.tick(80); assertEquals(bitten, first.taken(), "they let go of the first"); return next.taken();
    }
    @Test void onTheSameEnemyTheyThrowHimAndABossStaysWhereHeIs() {
        Fighter foe = foe(0, 5); start("relic_beast", foe, 20); press("relic_beast", foe); arena.tick(60); assertTrue(foe.at.getZ() > 8, "" + foe.at); assertEquals(power("relic_beast") + again("relic_beast"), foe.taken(), 1e-9);
        ArtStage other = new ArtStage(); Fighter boss = other.arena.monster(Warden.class, EntityType.WARDEN, 0, 5).health(1e6); boss.boss = true; other.arena.lookAt(boss); assertTrue(other.perform("relic_beast")); other.arena.tick(20); assertTrue(other.again("relic_beast"));
        other.arena.tick(60); assertEquals(power("relic_beast") + again("relic_beast"), boss.taken(), 1e-9); assertTrue(boss.at.getZ() < 6.7, "" + boss.at);
    }
    @Test void whenTheFirstOneDiesTheyTakeTheNearest() {
        Fighter foe = foe(0, 5), near = foe(2, 7); start("relic_beast", foe, 12); arena.kill(foe); arena.look(180, 0); assertTrue(stage.again("relic_beast")); arena.tick(60); assertTrue(near.taken() > again("relic_beast"));
    }

    // ---- the drums

    private static int beat(int nth) { return EmberRelicArts.FIRST + nth * EmberRelicArts.APART; }
    /** Presses at these ticks and tells what the second part was worth. */
    private double dance(Fighter foe, int... presses) {
        arena.lookAt(foe); assertTrue(stage.perform("relic_orc")); int next = 0;
        for (int i = 1; i <= 120; i++) { arena.tick(1); if (next < presses.length && presses[next] == i) { assertTrue(stage.again("relic_orc"), "pressed at " + i); next++; } }
        return foe.taken() - power("relic_orc");
    }
    /** What the holder sees and does arrives late: with a tenth of a second of delay on top he still hits the beat. */
    @ParameterizedTest @ValueSource(ints = {-3, 0, 2, 5}) void whoKeepsTimeGetsAllOfIt(int off) { assertEquals(again("relic_orc"), dance(foe(0, 3), beat(1) + off, beat(2) + off, beat(3) + off, beat(4) + off), 1e-9); }
    @Test void besideTheBeatItIsOnlyHalfATurnToTheFront() {
        Fighter behind = foe(0, -3.6); double weak = dance(foe(0, 3), beat(1) - 6); assertTrue(weak > 0 && weak <= again("relic_orc") * .051, "" + weak); assertEquals(power("relic_orc") * .6, behind.taken(), 1e-9);
    }
    @Test void everyTurnInARowIsHeavier() {
        double one = dance(foe(0, 3), beat(1)), two = new EmberRelicArtsTest().again(beat(1), beat(2)); assertEquals(one * 3, two, 1e-9);
    }
    private double again(int... presses) { return dance(foe(0, 3), presses); }
    @Test void twoSpoiledPressesEndTheSongForTheHolderButNotTheDrums() {
        Fighter foe = foe(0, 3); arena.lookAt(foe); stage.perform("relic_orc"); arena.tick(18); assertTrue(stage.again("relic_orc")); arena.tick(3); assertTrue(stage.again("relic_orc")); arena.tick(8); double now = foe.taken();
        assertFalse(stage.open("relic_orc")); arena.tick(70); assertFalse(stage.open("relic_orc")); assertEquals(now + power("relic_orc") * 3 / 8, foe.taken(), 1e-9);
    }

    // ---- the dragon

    @Test void theBittenOneIsThrownIntoTheOthers() {
        Fighter foe = foe(0, 4), behind = foe(0, 9.5); start("relic_dragon", foe, 40); assertEquals(0, behind.taken()); press("relic_dragon", foe); arena.tick(60);
        assertTrue(foe.at.getZ() > 8, "" + foe.at); assertEquals(again("relic_dragon") * .6, behind.taken(), 1e-9); assertEquals(power("relic_dragon") + again("relic_dragon"), foe.taken(), 1e-9);
    }
    @Test void aBossIsBittenButNotThrown() {
        Fighter boss = boss(0, 4), behind = foe(0, 9.5); start("relic_dragon", boss, 40); press("relic_dragon", boss); arena.tick(60); assertEquals(power("relic_dragon") + again("relic_dragon"), boss.taken(), 1e-9); assertEquals(0, behind.taken()); assertEquals(4, boss.at.getZ(), .5);
    }
    @Test void theHeadWaitsWhenItCannotReach() {
        Fighter foe = foe(0, 4), far = foe(5, 8); start("relic_dragon", foe, 40); double before = far.taken(); press("relic_dragon", far); arena.tick(10); assertEquals(before, far.taken(), .2); assertTrue(stage.open("relic_dragon")); press("relic_dragon", foe); arena.tick(6); assertFalse(stage.open("relic_dragon")); assertTrue(held(foe));
    }

    // ---- the contract

    @Test void tornEarlyItIsPaidAtOnceAndNobodyIsPulled() {
        Fighter foe = foe(0, 6); start("relic_demon", foe, 12); press("relic_demon", foe); arena.tick(5); assertEquals(power("relic_demon") + again("relic_demon"), foe.taken(), 1e-9); arena.tick(60); assertEquals(6, foe.at.getZ(), .1); assertEquals(power("relic_demon") + again("relic_demon"), foe.taken(), 1e-9);
        ArtStage late = new ArtStage(); Fighter other = late.arena.foe(0, 6).health(1e6); late.arena.lookAt(other); late.perform("relic_demon"); late.arena.tick(45); assertTrue(other.at.getZ() < 5); assertTrue(late.again("relic_demon")); late.arena.tick(20); assertEquals(foe.taken(), other.taken(), 1e-9);
    }
    @Test void everybodyWhoSignedGivesSomeBloodBack() {
        double back = second("relic_demon", "back"); double one = blood(1), three = blood(3); assertTrue(one > 0); assertEquals(one * 3, three, 1e-6); assertTrue(three < value("relic_demon", "cost") * 100 && back * 4 <= .06);
    }
    private static double blood(int signed) {
        ArtStage stage = new ArtStage(); Arena arena = stage.arena; Fighter foe = arena.foe(0, 4).health(1e6); for (int i = 1; i < signed; i++) arena.foe(i * 2, 4).health(1e6); arena.lookAt(foe); assertTrue(stage.perform("relic_demon")); arena.tick(20);
        double before = arena.hero.health; assertTrue(stage.again("relic_demon")); arena.tick(30); return (arena.hero.health - before) / arena.hero.maxHealth * 100;
    }

    // ---- the lamp

    @Test void theLightStaysWhereHeSatDown() {
        Fighter foe = foe(0, 8); foe.health(1e6); start("relic_nameless", foe, 15); press("relic_nameless", foe); arena.hero.at.setZ(-14); arena.tick(130);
        assertEquals(power("relic_nameless") + again("relic_nameless"), foe.taken(), 1e-9, "what the walk had left is given there");
    }
    @Test void theyForgetThereAsWellAndFriendsAreWarm() {
        Fighter one = arena.monster(Husk.class, EntityType.HUSK, 0, 8).health(1e6), friend = arena.friend(3, 9); start("relic_nameless", one, 12); press("relic_nameless", one); arena.hero.at.setZ(-14); friend.health = 50;
        for (int second = 0; second < 5; second++) { one.memory.put("Target", arena.player); arena.tick(20); assertNull(one.memory.get("Target"), "second " + second); }
        assertTrue(friend.health > 50);
    }
    @Test void nothingOfHimIsLeftWhenTheHolderIsGone() {
        Fighter foe = foe(0, 5); start("relic_nameless", foe, 20); press("relic_nameless", foe); arena.tick(30); arena.hub.cancel(arena.player); double before = foe.taken(); arena.tick(3); assertEquals(java.util.List.of(), arena.onStage()); arena.tick(100); assertEquals(before, foe.taken());
    }
}
