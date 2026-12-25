package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the spear, the staff, the bow and the musket from the village. */
class VillageArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;
    private final Fighter foe = arena.foe(0, 4).health(1e6);

    private double power(String id) { return stage.weapon(id).art().skill().power(1); }
    private double again(String id) { return stage.weapon(id).art().again().power(1); }
    private double value(String id, String key) { return stage.weapon(id).art().skill().value(key, 1); }
    private double second(String id, String key) { return stage.weapon(id).art().again().value(key, 1); }
    private void start(String id, int ticks) { arena.lookAt(foe); assertTrue(stage.perform(id)); arena.tick(ticks); }
    private void press(String id, Fighter target) { arena.lookAt(target); assertTrue(stage.again(id)); }

    // ---- the laundry pole

    @Test void theVaultEndsBehindTheEnemy() {
        start("star_spear", 50); assertEquals(foe.at.getZ() + value("star_spear", "over"), arena.hero.at.getZ(), .4); assertEquals(foe.at.getY(), arena.hero.at.getY(), .1);
        assertEquals(power("star_spear"), foe.taken(), 1e-9);
    }
    @Test void thePoleComesDownWhereTheHolderLooks() {
        Fighter far = arena.foe(5, 9).health(1e6); start("star_spear", 16); assertTrue(arena.hero.at.getY() > foe.at.getY() + 2, "high above him");
        press("star_spear", far); arena.tick(12);
        assertEquals(again("star_spear"), far.taken(), 1e-9); assertEquals(power("star_spear"), foe.taken(), 1e-9); assertTrue(arena.hub.controls().held((LivingEntity) far.body)); assertFalse(arena.hub.controls().held((LivingEntity) foe.body));
        assertTrue(arena.hero.at.distance(far.at) < 2.2, "he comes down with it"); arena.tick((int) (second("star_spear", "root") * 20)); assertFalse(arena.hub.controls().held((LivingEntity) far.body));
    }
    @Test void aBossIsStruckButNotHungUp() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 9).health(1e6); boss.boss = true; start("star_spear", 16); press("star_spear", boss); arena.tick(12);
        assertEquals(again("star_spear"), boss.taken(), 1e-9); assertFalse(arena.hub.controls().held((LivingEntity) boss.body));
    }
    @Test void aWallStopsTheVaultInFrontOfIt() { arena.wall(-6, 5.5, 6, 6.5, 6); start("star_spear", 50); assertTrue(arena.hero.at.getZ() < 5.5); assertFalse(arena.hero.buried()); }

    // ---- the lamp

    /** The one it leaves stops burning, the next one gets the rest of it, and more the farther he stands. */
    private double[] hop(double distance) {
        ArtStage fresh = new ArtStage(); Fighter first = fresh.arena.foe(0, 4).health(1e6), next = fresh.arena.foe(distance, 4).health(1e6);
        fresh.arena.lookAt(first); assertTrue(fresh.perform("star_staff")); fresh.arena.tick(30); fresh.arena.lookAt(next); assertTrue(fresh.again("star_staff")); fresh.arena.tick(150);
        return new double[]{first.taken(), next.taken()};
    }
    @Test void theFlameIsStrongerTheFartherItJumps() {
        double[] near = hop(2), far = hop(9); assertTrue(near[0] < power("star_staff")); assertEquals(near[0], far[0], 1e-9); assertTrue(far[1] > near[1] + .1);
        assertEquals(power("star_staff") + again("star_staff") * (1 + second("star_staff", "more")), far[0] + far[1], 1e-9);
    }
    @Test void theFlameWaitsWhereSomebodyFell() {
        Fighter next = arena.foe(3, 6).health(1e6); start("star_staff", 25); double before = foe.taken(); arena.kill(foe); arena.tick(25); assertTrue(stage.open("star_staff"));
        press("star_staff", next); arena.tick(150); assertTrue(next.taken() >= power("star_staff") - before + again("star_staff") - 1e-9, "nothing of it is lost"); assertEquals(java.util.List.of(), arena.onStage());
    }
    @Test void withNobodyLeftTheFlameKeepsWaiting() {
        start("star_staff", 25); arena.kill(foe); arena.tick(5); assertTrue(stage.again("star_staff")); assertTrue(stage.open("star_staff"), "the press was not wasted"); arena.tick(120); assertFalse(stage.open("star_staff")); assertEquals(java.util.List.of(), arena.onStage());
    }

    // ---- the birds

    @Test void theBirdsSitDownOnTheOneTheHolderLooksAt() {
        Fighter next = arena.foe(5, 8).health(1e6); start("star_bow", 50); assertEquals(power("star_bow"), foe.taken(), 1e-9); press("star_bow", next); arena.tick(12); var controls = arena.hub.controls(); LivingEntity body = (LivingEntity) next.body;
        assertEquals(second("star_bow", "slow"), controls.slowed(body), 1e-9); assertEquals(1 + second("star_bow", "expose"), controls.incoming(body), 1e-9); assertEquals(0, controls.slowed((LivingEntity) foe.body)); arena.tick(60);
        assertEquals(power("star_bow"), foe.taken(), 1e-9); assertEquals(0, controls.slowed(body)); assertTrue(next.taken() >= again("star_bow") - 1e-9); assertEquals(java.util.List.of(), arena.onStage());
    }
    @Test void birdsThatAreCalledOffEarlyDiveWhereTheySit() {
        Fighter next = arena.foe(5, 8).health(1e6); start("star_bow", 18); double before = foe.taken(); assertTrue(before > 0); press("star_bow", next); arena.tick(80);
        assertEquals(before, foe.taken(), 1e-9); assertTrue(next.taken() >= power("star_bow") - before + again("star_bow") - 1e-9);
    }
    @Test void theOfferOfTheBowOutlastsAClickIntoTheAir() { start("star_bow", 10); assertTrue(stage.open("star_bow")); arena.tick(30); assertTrue(stage.open("star_bow")); }

    // ---- the rocket

    @Test void theRocketFliesWhereTheHolderLooks() {
        foe.at.setZ(14); Fighter side = arena.foe(9, 11).health(1e6); start("star_musket", 6); arena.lookAt(side); arena.tick(90); assertEquals(power("star_musket"), side.taken(), 1e-9); assertEquals(0, foe.taken());
    }
    /** By itself it touches nobody here. Pressed beside them it reaches farther than a burst that comes by itself. */
    @Test void nowMeansWhereTheRocketIs() {
        foe.at.setX(3.9); foe.at.setZ(6); arena.look(0, 0); assertTrue(stage.perform("star_musket")); arena.tick(13); assertEquals(0, foe.taken()); assertTrue(stage.again("star_musket")); arena.tick(1); double red = foe.taken(); arena.tick(30);
        assertEquals(power("star_musket"), red, 1e-9); assertEquals(power("star_musket") + again("star_musket"), foe.taken(), 1e-9);
        ArtStage late = new ArtStage(); Fighter missed = late.arena.foe(3.9, 6).health(1e6); late.arena.look(0, 0); assertTrue(late.perform("star_musket")); late.arena.tick(150); assertEquals(0, missed.taken());
    }
    @Test void aRocketBurstsWhereWhomItSticksToFell() { Fighter beside = arena.foe(1.5, 4.5).health(1e6); start("star_musket", 16); arena.kill(foe); arena.tick(40); assertEquals(power("star_musket"), beside.taken(), 1e-9); }
}
