package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of angels special. One ordinary hit of the hero is worth 10 here. */
class AngelSkillsTest {
    final RaceStage stage = new RaceStage("angel"); final Arena arena = stage.arena;

    @Test void shelterCoversEverybodyNearby() {
        arena.hero.maxHealth = 100; Fighter friend = arena.friend(3, 0), far = arena.friend(20, 0), foe = arena.foe(0, 3); for (Fighter f : List.of(arena.hero, friend, far)) f.health = 50;
        stage.use("angel_shelter"); arena.tick(2); assertEquals(50, friend.health); arena.tick(AngelVfx.Shelter.CLOSE);
        assertEquals(62, friend.health, 1e-6); assertEquals(62, arena.hero.health, 1e-6); assertEquals(50, far.health); assertEquals(8, stage.suffer(foe), 1e-9);
    }

    // ---- the trait

    /** Lets the hero drop from so high, with the fall distance the game would count, until he stands. Returns the ticks it took. */
    private int drop(double height, int crouchAt) {
        arena.hero.at.setY(Arena.FLOOR + height); arena.hero.velocity.setY(0); double fallen = 0;
        for (int i = 1; i < 400; i++) {
            if (i == crouchAt) arena.crouch(true);
            double before = arena.hero.at.getY(); arena.tick(1);
            fallen = arena.hero.potion(PotionEffectType.SLOW_FALLING) > 0 ? 0 : fallen + before - arena.hero.at.getY(); arena.hero.memory.put("FallDistance", (float) fallen);
            if (arena.hero.at.getY() <= Arena.FLOOR) { if (crouchAt > 0) arena.crouch(false); return i; }
        }
        return fail("never lands");
    }
    @Test void wingsOpenAfterFourBlocksAndSaveTheFall() {
        int slow = drop(20, 0); assertTrue(arena.playing.toString().contains("Glide")); assertEquals(0, stage.suffer(DamageCause.FALL)); assertEquals(10, stage.suffer(DamageCause.LAVA));
        arena.tick(20); assertEquals(List.of(), arena.onStage()); assertEquals(0, arena.hero.potion(PotionEffectType.SLOW_FALLING));
        stage.become("elf"); int fast = drop(20, 0); assertEquals(10, stage.suffer(DamageCause.FALL)); assertTrue(slow > fast * 1.6, slow + " " + fast);
    }
    @Test void aSmallFallIsNothingSpecialAndCrouchingFoldsTheWings() {
        drop(3, 0); assertEquals(10, stage.suffer(DamageCause.FALL)); assertEquals(List.of(), arena.playing); arena.tick(4);
        drop(30, 26); assertEquals(1, arena.playing.size(), "they stay folded " + arena.playing); assertEquals(10, stage.suffer(DamageCause.FALL)); assertEquals(0, arena.hero.potion(PotionEffectType.SLOW_FALLING));
        arena.tick(10); drop(12, 0); assertEquals(0, stage.suffer(DamageCause.FALL), "and open again after the next jump");
    }
    @Test void wingsDoNotOutliveTheirOwner() {
        arena.hero.at.setY(Arena.FLOOR + 40); arena.hero.memory.put("FallDistance", 5f); arena.tick(6); assertEquals(1, arena.onStage().size());
        arena.hub.cancel(arena.player); assertEquals(0, arena.hero.potion(PotionEffectType.SLOW_FALLING)); arena.hero.memory.put("FallDistance", 0f); arena.tick(9); assertEquals(List.of(), arena.onStage());
    }

    // ---- scales

    private double judged(double mine, double his, boolean cheat) {
        RaceStage stage = new RaceStage("angel"); Arena arena = stage.arena; Fighter foe = arena.foe(0, 6).health(1e6); foe.health = 1e6 * his; arena.hero.maxHealth = 100; arena.hero.health = 100 * mine; arena.lookAt(foe);
        stage.use("angel_scales"); arena.tick(5); if (cheat) assertTrue(stage.again("angel_scales")); arena.tick(AngelVfx.Balance.STRIKE - 6); assertEquals(0, foe.taken()); arena.tick(1);
        healed = arena.hero.healed; return foe.taken();
    }
    private double healed;
    @Test void theScalesWeighWhatBothHaveLeft() {
        assertEquals(.5, judged(1, 1, false), 1e-9); assertEquals(0, healed); assertEquals(.5, judged(1, .2, false), 1e-9);
        assertEquals(.75, judged(.5, .8, false), 1e-9); assertEquals(6, healed, 1e-6); assertEquals(1, judged(.3, 1, false), 1e-9); assertEquals(12, healed, 1e-6);
    }
    @Test void aFingerHitsHarderAndHealsNobody() {
        assertEquals(.8, judged(1, 1, true), 1e-9); assertEquals(1, judged(.3, 1, true), 1e-9, "never more than all"); assertEquals(0, healed);
    }

    // ---- lift

    @Test void theyHangAndComeDownWhereTheyStood() {
        Fighter foe = arena.foe(0, 6), other = arena.foe(1.5, 7), far = arena.foe(8, 6); arena.wall(-2, 8, 4, 9, 12); arena.lookAt(foe); stage.use("angel_lift"); arena.tick(16);
        for (Fighter up : List.of(foe, other)) { assertEquals(Arena.FLOOR + 4, up.at.getY(), .4); assertTrue(arena.hub.controls().stunned(up.body)); assertEquals(0, up.taken()); }
        assertEquals(Arena.FLOOR, far.at.getY()); arena.tick(20);
        assertEquals(1, foe.taken(), 1e-9); assertEquals(.6, other.taken(), 1e-9); assertEquals(Arena.FLOOR, foe.at.getY(), .01); assertEquals(6, foe.at.getZ(), .1); assertEquals(7, other.at.getZ(), .1); assertEquals(0, far.taken()); assertFalse(arena.hub.controls().stunned(foe.body));
    }
    @Test void aLowCeilingStopsThem() {
        Fighter foe = arena.foe(0, 6); arena.walls.add(new BoundingBox(-3, Arena.FLOOR + 3, 3, 3, Arena.FLOOR + 4, 9)); arena.lookAt(foe); stage.use("angel_lift");
        for (int i = 0; i < 24; i++) { arena.tick(1); assertTrue(foe.at.getY() + foe.height <= Arena.FLOOR + 3 + 1e-6); assertFalse(foe.buried()); }
        assertTrue(foe.at.getY() > Arena.FLOOR + .5); arena.tick(12); assertEquals(1, foe.taken(), 1e-9);
    }
    @Test void aSlamGoesWhereYouLookAndHitsWhoStandsThere() {
        Fighter foe = arena.foe(0, 6), there = arena.foe(5, 6.6); arena.lookAt(foe); stage.use("angel_lift"); arena.tick(10); arena.lookAt(there); assertTrue(stage.again("angel_lift")); arena.tick(7);
        assertEquals(1, foe.taken(), 1e-9); assertTrue(foe.at.getX() > 3.5, "" + foe.at); assertEquals(Arena.FLOOR, foe.at.getY(), .01); assertEquals(RaceStage.value("angel_lift", "splash"), there.taken(), 1e-9); arena.tick(30); assertEquals(1, foe.taken(), 1e-9);
    }
    @Test void aSlamDoesNotGoThroughWalls() {
        Fighter foe = arena.foe(0, 6); arena.wall(1.5, 4, 2, 12, 12); arena.lookAt(foe); stage.use("angel_lift"); arena.tick(10); arena.look(-45, 20); assertTrue(stage.again("angel_lift"));
        for (int i = 0; i < 30; i++) { arena.tick(1); assertTrue(foe.at.getX() < 1.5); assertFalse(foe.buried()); } assertEquals(1, foe.taken(), 1e-9);
    }
    @Test void aBossStaysDownAndIsHitAllTheSame() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 6).health(1e6); boss.boss = true; arena.lookAt(boss); stage.use("angel_lift"); assertFalse(stage.open("angel_lift")); arena.tick(15);
        assertEquals(Arena.FLOOR, boss.at.getY(), .01); assertEquals(1.15, arena.hub.controls().incoming(boss.body), 1e-9); assertFalse(arena.hub.controls().held(boss.body)); arena.tick(20); assertEquals(1, boss.taken(), .16);
    }
}
