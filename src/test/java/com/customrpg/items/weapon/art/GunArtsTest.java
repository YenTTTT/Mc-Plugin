package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** What is special about the second presses of firearms. */
class GunArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;
    private final Fighter foe = arena.foe(0, 5).health(1e6);

    private double power(String id) { return stage.weapon(id).art().skill().power(1); }
    private double again(String id) { return stage.weapon(id).art().again().power(1); }
    private double value(String id, String key) { return stage.weapon(id).art().again().value(key, 1); }
    private void start(String id, int ticks) { arena.lookAt(foe); assertTrue(stage.perform(id)); arena.tick(ticks); }
    private void press(String id, Fighter target) { arena.lookAt(target); assertTrue(stage.again(id)); }
    private LivingEntity body(Fighter fighter) { return fighter.body; }

    // ---- 空中補槍

    @Test void theShotFromTheAirHitsHarderThanTheOneFromTheGround() {
        start("gun_scout", 5); assertTrue(arena.hero.at.getY() > Arena.FLOOR + .3); press("gun_scout", foe); arena.tick(10);
        assertEquals(power("gun_scout") + again("gun_scout"), foe.taken(), 1e-9); assertEquals(value("gun_scout", "slow"), arena.hub.controls().slowed(body(foe)), 1e-9);
    }
    @Test void theShotFromTheGroundStillCountsForSomething() {
        start("gun_scout", 35); assertEquals(Arena.FLOOR, arena.hero.at.getY(), .01); press("gun_scout", foe); arena.tick(12);
        assertEquals(power("gun_scout") + again("gun_scout") * value("gun_scout", "ground"), foe.taken(), 1e-9);
    }
    @Test void theSecondKickCarriesTheHolderFurther() {
        start("gun_scout", 60); double alone = arena.hero.at.getZ();
        ArtStage other = new ArtStage(); Fighter target = other.arena.foe(0, 5).health(1e6); other.arena.lookAt(target); other.perform("gun_scout"); other.arena.tick(6); other.arena.lookAt(target); assertTrue(other.again("gun_scout")); other.arena.tick(54);
        assertTrue(other.arena.hero.at.getZ() < alone - .5, alone + " and " + other.arena.hero.at.getZ());
    }

    // ---- 第三根

    @Test void theSlugGoesThroughEverybodyInLineAndTheAimedOneTakesTheMost() {
        Fighter first = arena.foe(4, 7).health(1e6), second = arena.foe(6, 10.5).health(1e6), wide = arena.foe(9, 5).health(1e6); start("gun_dwarf", 10); double before = first.taken() + second.taken(); assertEquals(0, before);
        press("gun_dwarf", second); arena.tick(20);
        assertEquals(again("gun_dwarf"), first.taken() + second.taken() - again("gun_dwarf") * .6, 1e-9); assertEquals(0, wide.taken()); assertEquals(power("gun_dwarf"), foe.taken(), 1e-9);
    }
    @Test void theSlugStopsAtAWall() {
        Fighter behind = arena.foe(0, 15).health(1e6); start("gun_dwarf", 10); arena.wall(-3, 12, 3, 12.5, 4); press("gun_dwarf", behind); arena.tick(20); assertEquals(0, behind.taken());
    }

    // ---- 散熱

    @Test void theHeatWaitsUntilSomebodyComesClose() {
        Fighter near = arena.foe(-3, 0).health(1e6); start("gun_ember", 30); assertEquals(0, near.taken()); foe.at.setZ(12); press("gun_ember", foe); arena.tick(12);
        assertEquals(power("gun_ember"), foe.taken(), 1e-9); assertEquals(again("gun_ember"), near.taken(), 1e-9); assertTrue(near.at.getX() < -3.8, "blown away");
    }
    @Test void aBossGetsWarmButStays() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 3, 0).health(1e6); boss.boss = true; start("gun_ember", 30); press("gun_ember", foe); arena.tick(12); assertTrue(boss.taken() > 0); assertTrue(boss.at.getX() < 4);
    }

    // ---- 改落點

    @Test void theBallComesDownWhereTheHolderLooksNow() {
        Fighter next = arena.foe(9, 12).health(1e6), beside = arena.foe(11.8, 12).health(1e6); start("gun_siege", 15); press("gun_siege", next); arena.tick(30);
        assertEquals(0, foe.taken()); assertEquals(power("gun_siege") + again("gun_siege"), next.taken(), 1e-9); assertEquals(power("gun_siege") * .6, beside.taken(), 1e-9, "not in the middle");
    }
    @Test void aLatePressLeavesTimeToSeeWhereItGoes() {
        Fighter next = arena.foe(9, 12).health(1e6); start("gun_siege", 30); press("gun_siege", next); arena.tick(10); assertEquals(0, next.taken()); arena.tick(3); assertTrue(next.taken() > 0); arena.tick(60); assertEquals(0, foe.taken()); assertEquals(List.of(), arena.onStage());
    }
    @Test void aLookAtTheSkyDoesNotWasteThePress() {
        Fighter next = arena.foe(9, 12).health(1e6); start("gun_siege", 10); arena.look(0, -80); assertTrue(stage.again("gun_siege")); assertTrue(stage.open("gun_siege")); press("gun_siege", next); arena.tick(40); assertTrue(next.taken() > power("gun_siege")); assertEquals(0, foe.taken());
    }

    // ---- 鑽洞

    @Test void theHolderComesOutBehindTheOneHeHitAndLooksAtHim() {
        start("gun_silent", 24); press("gun_silent", foe); assertEquals(foe.at.getZ() + 1.5, arena.hero.at.getZ(), .3); assertTrue(arena.hero.at.getDirection().getZ() < -.7, "he looks back"); arena.tick(10);
        assertEquals(power("gun_silent") + again("gun_silent"), foe.taken(), 1e-9);
    }
    @Test void withoutAnybodyItIsAWayThroughTheWorld() {
        foe.at.setX(20); arena.look(0, 0); assertTrue(stage.perform("gun_silent")); arena.tick(24); assertTrue(stage.again("gun_silent")); assertTrue(arena.hero.at.getZ() > 28, "" + arena.hero.at); assertEquals(Arena.FLOOR, arena.hero.at.getY(), .1);
    }
    @Test void aWallKeepsTheHolderOnItsSide() {
        arena.wall(-4, 5.6, 4, 6, 5); start("gun_silent", 24); if (stage.open("gun_silent")) press("gun_silent", foe); arena.tick(10); assertTrue(arena.hero.at.getZ() < 5.6); assertFalse(arena.hero.buried());
    }
    @Test void aDoorThatClosesInBetweenClosesTheHole() {
        start("gun_silent", 24); arena.wall(-4, 2, 4, 2.4, 5); arena.lookAt(foe); stage.again("gun_silent"); assertEquals(0, arena.hero.at.getZ(), .01); assertTrue(arena.messages.toString().contains("站不下人")); assertTrue(stage.open("gun_silent"), "the press is not used up");
        arena.tick(80); assertFalse(stage.open("gun_silent")); assertEquals(List.of(), arena.onStage());
    }
}
