package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What decides over the skills of elite weapons: when somebody presses again, where the holder stands and whom the holder looks at. */
class EliteArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;

    private Fighter foe(double x, double z) { return arena.foe(x, z).health(1e6); }
    private Fighter boss(double x, double z) { Fighter made = arena.monster(Warden.class, EntityType.WARDEN, x, z).health(1e6); made.boss = true; return made; }
    private void start(String id, Fighter target) { arena.lookAt(target); assertTrue(stage.perform(id), () -> "" + arena.messages); }
    private void press(String id) { assertTrue(stage.open(id), "offered"); assertTrue(stage.again(id)); }
    private double power(String id) { return stage.weapon(id).art().skill().power(1); }
    private double more(String id) { return stage.weapon(id).art().again().power(1); }
    private static double apart(Fighter who, double x, double z) { return Math.hypot(who.at.getX() - x, who.at.getZ() - z); }

    @Test void theShadowCutsWhoeverIsBetweenAndTheHolderIsBackAtTheOldPost() {
        Fighter foe = foe(0, 5), aside = foe(4, 2); start("lookout_dagger", foe); arena.tick(12); assertTrue(arena.hero.at.getZ() > 6);
        arena.hero.at.setX(6); arena.hero.at.setZ(3); press("lookout_dagger"); arena.tick(15);
        assertEquals(power("lookout_dagger"), foe.taken(), 1e-9, "not on the way any more"); assertEquals(more("lookout_dagger"), aside.taken(), 1e-9, "on the way from the post to the holder");
        assertTrue(apart(arena.hero, 0, 0) < .1); assertTrue(arena.player.getLocation().getDirection().getX() > .5, "looks back at where the holder was");
    }
    @Test void theBearSweepsThemWhereTheHolderLooks() {
        Fighter foe = foe(0, 7), gone = foe(1, 7.5); start("honey_ladle", foe); arena.tick(20); double before = gone.taken(); gone.at.setX(9);
        arena.look(90, 10); press("honey_ladle"); arena.tick(25);
        assertEquals(power("honey_ladle") + more("honey_ladle"), foe.taken(), 1e-9); assertEquals(before, gone.taken(), 1e-9, "who left the honey is safe"); assertTrue(foe.at.getX() < -2, "thrown to where the holder looks: " + foe.at);
        arena.tick(5); assertEquals(0, arena.hub.controls().slowed(foe.body), 1e-9, "the honey is gone");
    }
    @Test void theFlagComesHomeThroughThemAndTakesItsHelpAlong() {
        Fighter near = foe(0, 2.5), later = foe(6, -5); start("black_flag", near); arena.tick(20); assertTrue(arena.hub.controls().outgoing(near.body) < 1);
        arena.hero.at.setX(12); arena.hero.at.setZ(-11.5); press("black_flag"); arena.tick(40);
        assertEquals(power("black_flag") + more("black_flag"), near.taken(), 1e-9); assertEquals(more("black_flag") * .6, later.taken(), 1e-9, "on the way home"); assertEquals(1, arena.hub.controls().outgoing(near.body), 1e-9);
    }
    @Test void theThreadPullsToAWallButNeverIntoIt() {
        arena.wall(-3, 6, 3, 9, 5); arena.look(0, 0); assertTrue(stage.perform("mist_fang"), () -> "" + arena.messages); arena.tick(20);
        assertTrue(arena.hero.at.getZ() > 4.4 && arena.hero.at.getZ() < 5.75, "in front of the wall: " + arena.hero.at); assertFalse(arena.hero.buried());
        press("mist_fang"); assertTrue(stage.open("mist_fang"), "nobody to wrap: the offer stays"); Fighter foe = foe(0, 1); arena.lookAt(foe); arena.tick(5); press("mist_fang"); arena.tick(10);
        assertEquals(more("mist_fang"), foe.taken(), 1e-9); assertTrue(arena.hub.controls().held(foe.body));
    }
    @Test void whatStandsInTheWayStopsTheHolderSoTheEnemyComesInstead() {
        Fighter foe = foe(0, 8.5); arena.wall(-2, 5, 2, 5.05, 1.18); start("mist_fang", foe); arena.tick(20);
        assertTrue(apart(arena.hero, 0, 0) < .1, "stays: " + arena.hero.at); assertTrue(foe.at.getZ() < 8, "comes nearer: " + foe.at); assertEquals(power("mist_fang"), foe.taken(), 1e-9);
        ArtStage empty = new ArtStage(); empty.arena.look(0, -20); assertFalse(empty.perform("mist_fang"), "nothing within reach");
    }
    @Test void theCocoonIsForTheOneTheHolderLooksAtAndHardlyForABoss() {
        Fighter first = foe(0, 5), second = foe(3, 6); start("mist_fang", first); arena.tick(12); arena.lookAt(second); press("mist_fang"); arena.tick(12);
        assertEquals(power("mist_fang"), first.taken(), 1e-9); assertEquals(more("mist_fang"), second.taken(), 1e-9); assertTrue(arena.hub.controls().held(second.body)); arena.tick(30); assertFalse(arena.hub.controls().held(second.body));
        ArtStage other = new ArtStage(); Fighter boss = other.arena.monster(Warden.class, EntityType.WARDEN, 0, 5).health(1e6); boss.boss = true; other.arena.lookAt(boss); assertTrue(other.perform("mist_fang")); other.arena.tick(12); other.arena.lookAt(boss); assertTrue(other.again("mist_fang")); other.arena.tick(10);
        assertFalse(other.arena.hub.controls().held(boss.body)); assertEquals(.3, other.arena.hub.controls().slowed(boss.body), 1e-9); assertEquals(1.5, boss.taken(), 1e-9);
    }
    @Test void theRingsPullToWhereTheyGrewNotToTheHolder() {
        Fighter foe = foe(0, 3.8), boss = boss(-3.5, 0), late = foe(8, 0); start("ring_staff", foe); arena.tick(26); arena.hero.at.setX(7); arena.hero.at.setZ(3); late.at.setX(3); double before = late.taken();
        arena.lookAt(foe); press("ring_staff"); arena.tick(20);
        assertTrue(apart(foe, 0, 0) < 1.6, "dragged to the middle: " + foe.at); assertTrue(apart(boss, 0, 0) > 2, "a boss hardly moves: " + boss.at); assertEquals(0, before); assertEquals(more("ring_staff") * .6, late.taken(), 1e-9, "who came in later is counted too");
    }
    @Test void whereTheHolderLooksDecidesWhichSideOfTheFlagItIs() {
        Fighter foe = foe(0, 4), friend = arena.friend(-2, 0); start("split_banner", foe); arena.tick(24); double shield = arena.hero.absorption;
        press("split_banner"); arena.tick(10); assertEquals(power("split_banner") + more("split_banner"), foe.taken(), 1e-6); assertEquals(shield, arena.hero.absorption, 1e-9);
        ArtStage other = new ArtStage(); Fighter safe = other.arena.foe(0, 4).health(1e6), pal = other.arena.friend(-2, 0); other.arena.lookAt(safe); assertTrue(other.perform("split_banner")); other.arena.tick(24); double had = other.arena.hero.absorption;
        other.arena.look(180, 0); assertTrue(other.again("split_banner")); other.arena.tick(10);
        assertEquals(power("split_banner"), safe.taken(), 1e-6); assertTrue(other.arena.hero.absorption > had + 5); assertTrue(pal.absorption > friend.absorption);
    }
    @Test void theGroundCavesInWhereTheThreeRunsMet() {
        Fighter foe = foe(0, 8), left = foe(1.5, 8), boss = boss(-1.5, 8.5); start("foreman_pick", foe); arena.tick(20); double before = left.taken(); left.at.setX(7);
        press("foreman_pick"); arena.tick(8); assertTrue(arena.hub.controls().held(foe.body)); assertFalse(arena.hub.controls().held(boss.body)); assertEquals(before, left.taken(), 1e-9); assertFalse(arena.hub.controls().held(left.body));
        arena.tick(30); assertFalse(arena.hub.controls().held(foe.body)); assertEquals(power("foreman_pick") + more("foreman_pick"), foe.taken(), 1e-9);
    }
    @Test void theLanternLeadsThemToTheCrosshairAndBurstsThere() {
        Fighter foe = foe(0, 6), boss = boss(-1.5, 7); start("bog_lantern_staff", foe); arena.tick(15); arena.look(-55, 10); press("bog_lantern_staff"); arena.tick(45);
        assertTrue(foe.at.getX() > 5, "came along: " + foe.at); assertEquals(power("bog_lantern_staff") + more("bog_lantern_staff"), foe.taken(), 1e-9); assertEquals(0, boss.taken(), "a boss stays where it is, so lead the light to it"); arena.tick(60); assertEquals(1.5, foe.taken(), 1e-9, "it bursts once");
    }
    @Test void theGuardsStrikeWithEverySwingAndOweWhatNobodyWasThereFor() {
        Fighter foe = foe(0, 2.5); start("oath_scythe", foe); arena.tick(9); for (int i = 0; i < 6; i++) { arena.swing(); arena.tick(9); }
        assertEquals(power("oath_scythe"), foe.taken(), 1e-9, "six swings, six strokes"); arena.tick(10); assertFalse(stage.open("oath_scythe"), "the work is done");
        ArtStage idle = new ArtStage(); Fighter far = idle.arena.foe(0, 11).health(1e6); idle.arena.lookAt(far); assertTrue(idle.perform("oath_scythe"));
        for (int i = 0; i < 8; i++) { idle.arena.swing(); idle.arena.tick(9); } assertEquals(0, far.taken()); assertTrue(idle.again("oath_scythe")); idle.arena.tick(20);
        assertEquals(power("oath_scythe") + more("oath_scythe"), far.taken(), 1e-9, "all that they still owed, at once");
    }
    @Test void theGuardsWaitForAnOrderThatMakesSense() {
        Fighter foe = foe(0, 10); start("oath_scythe", foe); arena.tick(10); arena.look(180, 0); press("oath_scythe"); assertTrue(stage.open("oath_scythe"), "nobody there: they stay"); arena.lookAt(foe); press("oath_scythe"); arena.tick(2);
        arena.kill(foe); arena.tick(20); arena.hub.cancel(arena.player); arena.swing(); arena.tick(3); assertEquals(java.util.List.of(), arena.faults); assertEquals(java.util.List.of(), arena.onStage());
    }
}
