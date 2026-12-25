package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the second presses of the event weapons a decision. */
class EventArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;
    private String weapon;

    private Fighter foe(double x, double z) { return arena.foe(x, z).health(1e6); }
    private Fighter boss(double x, double z) { Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, x, z).health(1e6); boss.boss = true; return boss; }
    private void use(String id, Fighter at, int ticks) { weapon = id; arena.lookAt(at); assertTrue(stage.perform(id), () -> "" + arena.messages); arena.tick(ticks); }
    private void press(int after) { assertTrue(stage.again(weapon)); arena.tick(after); }
    private double first() { return stage.weapon(weapon).art().skill().power(1); }
    private double second() { return stage.weapon(weapon).art().again().power(1); }
    private double away(Fighter who) { return who.at.distance(arena.hero.at); }

    @Test void theCrescentCutsWhereItIsStopped() {
        Fighter near = foe(0, 2.8);
        use("moon_scythe", near, 3); press(100); assertEquals(first() + second(), near.taken(), 1e-9, "stopped above him");
        near.hits.clear(); use("moon_scythe", near, 15); press(100); assertEquals(first(), near.taken(), 1e-9, "stopped far behind him");
    }

    /** What the enemy takes when the holder presses at this tick, or not at all. */
    private static double moon(int press) {
        EventArtsTest test = new EventArtsTest(); Fighter foe = test.foe(0, 4);
        test.use("moon_greatsword", foe, press > 0 ? press : 80); if (press > 0) test.press(80);
        return foe.taken();
    }
    @Test void theFullMoonIsWorthWaitingFor() {
        weapon = "moon_greatsword"; double part = stage.weapon(weapon).art().again().value("part", 1);
        assertEquals(first(), moon(0), 1e-9, "it falls by itself");
        for (int full = EventVfx.FULL; full <= EventVfx.FULL + EventVfx.WINDOW; full++) assertEquals(first() + second(), moon(full), 1e-9, "at " + full);
        for (int other : new int[]{4, 15, EventVfx.FULL - 2, EventVfx.FULL + EventVfx.WINDOW + 1, EventVfx.FALLS - 1}) assertEquals(first() + second() * part, moon(other), 1e-9, "at " + other);
    }
    @Test void theMoonFallsWhereTheHolderLooksInTheEnd() {
        Fighter before = foe(-5, 2), after = foe(5, 2);
        use("moon_greatsword", before, EventVfx.FULL); arena.lookAt(after); press(40);
        assertEquals(0, before.taken()); assertEquals(first() + second(), after.taken(), 1e-9);
    }

    @Test void theAxeBringsHimAlongAndTheStarFollows() {
        Fighter far = foe(0, 12);
        use("star_iron_axe", far, 12); press(12); assertTrue(away(far) < 4.5, "he stands before the holder: " + away(far));
        Fighter here = foe(1, 3); arena.tick(80); assertEquals(first() + second(), far.taken(), 1e-9); assertTrue(here.taken() > 0, "the star came along");
    }
    @Test void aBossStaysAndTheStarFindsHimThere() {
        Fighter boss = boss(0, 12);
        use("star_iron_axe", boss, 14); press(100); assertTrue(away(boss) > 10); assertEquals(first() + second(), boss.taken(), 1e-9);
    }
    @Test void anAxeInTheGroundFetchesWhoStandsInItsWay() {
        arena.look(0, 0); weapon = "star_iron_axe"; assertTrue(stage.perform(weapon)); arena.tick(60);
        Fighter between = foe(0, 7); press(30); assertEquals(second(), between.taken(), 1e-9); assertTrue(away(between) < 4.5);
    }

    @Test void allStarsTogetherReachFartherThanTheyGoAlone() {
        Fighter far = foe(0, 20), beside = foe(1.5, 20);
        use("star_iron_staff", far, 40); assertEquals(0, far.taken()); press(60);
        assertEquals(first() + second(), far.taken(), 1e-9); assertEquals((first() + second()) * .6, beside.taken(), 1e-9);
    }
    @Test void starsThatHaveLeftAreMissing() {
        Fighter near = foe(0, 6);
        use("star_iron_staff", near, 30); press(60); assertEquals(first() + second() * .5, near.taken(), 1e-9, "three of six were left");
        use("star_iron_staff", near, 60); assertFalse(stage.open(weapon), "none is left");
    }

    @Test void theEmptyArmourRunsToTheCrosshairAndGivesTheHolderAway() {
        Fighter far = foe(0, 11);
        use("false_flag_spear", far, 10); assertTrue(arena.hub.stealth().hidden(arena.player)); press(1); assertFalse(arena.hub.stealth().hidden(arena.player));
        arena.tick(60); assertEquals(first() + second(), far.taken(), 1e-9);
    }

    @Test void whoWearsTheMasksIsWeakAndForgetsWhomHeHunts() {
        Fighter wearer = foe(0, 5), boss = boss(3, 6); wearer.memory.put("Target", arena.player); boss.memory.put("Target", arena.player);
        use("mask_bow", wearer, 9); int open = 0; while (stage.open(weapon)) { arena.tick(1); open++; } assertTrue(open >= 30, "bows need time for the second click, not " + open);
        arena.tick(40); wearer.hits.clear(); use(weapon, wearer, 20); wearer.memory.put("Target", arena.player); press(20);
        assertNull(wearer.memory.get("Target")); assertEquals(.75, arena.hub.controls().outgoing(wearer.body), 1e-9);
        arena.look(180, 0); arena.tick(100); assertEquals(first() + second(), wearer.taken(), 1e-9, "the masks go on biting when nobody looks"); assertEquals(1, arena.hub.controls().outgoing(wearer.body), 1e-9);
        use(weapon, boss, 20); press(20); assertNotNull(boss.memory.get("Target")); assertEquals(.75, arena.hub.controls().outgoing(boss.body), 1e-9);
    }
    @Test void withNobodyThereTheMasksWaitForSomebody() {
        weapon = "mask_bow"; arena.look(0, 0); assertTrue(stage.perform(weapon)); arena.tick(12); press(3); assertTrue(stage.open(weapon), "nothing was used up");
        Fighter late = foe(0, 6); arena.lookAt(late); press(100); assertTrue(late.taken() > second());
    }

    @Test void theFeathersFlyAtWhomTheHolderLooksAt() {
        Fighter near = foe(2.5, 9), looked = foe(-4, 14); arena.look(0, 0); weapon = "golden_feather"; assertTrue(stage.perform(weapon)); arena.tick(40);
        near.hits.clear(); looked.hits.clear(); arena.lookAt(looked); press(40); assertEquals(second(), looked.taken(), 1e-9); assertEquals(0, near.taken());
        assertTrue(stage.perform(weapon)); arena.tick(24 + EventVfx.WAIT); assertFalse(stage.open(weapon), "they do not wait for ever");
    }

    @Test void theChicksPeckWhomTheHolderLookedAtAndLeave() {
        Fighter main = foe(0, 6), other = foe(2, 7);
        use("egg_cannon", main, 16); press(12); var brood = arena.hub.summons().of(arena.player); assertEquals(6, brood.size());
        double before = other.taken(); arena.tick(140); assertEquals(first() + second(), main.taken(), 1e-6); assertEquals(before, other.taken(), 1e-9, "there is no second bang");
        assertTrue(arena.hub.summons().of(arena.player).isEmpty());
    }
    @Test void pressedInFlightTheEggsStillHaveToLandFirst() {
        Fighter main = foe(0, 6);
        use("egg_cannon", main, 7); press(8); assertTrue(arena.hub.summons().of(arena.player).isEmpty()); arena.tick(12); assertEquals(6, arena.hub.summons().of(arena.player).size());
        arena.hub.cancel(arena.player); assertTrue(arena.hub.summons().of(arena.player).isEmpty(), "nobody stays behind");
    }
}
