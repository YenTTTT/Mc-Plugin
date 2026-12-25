package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of golems special. One ordinary hit of the hero is worth 10 here. */
class GolemSkillsTest {
    final RaceStage stage = new RaceStage("golem"); final Arena arena = stage.arena;

    @Test void quakeShakesTheGround() {
        Fighter near = arena.foe(2, 0), second = arena.foe(-2, 0), far = arena.foe(0, 9); stage.use("golem_quake"); arena.tick(GolemVfx.Fists.SLAM - 1); assertEquals(0, near.taken()); arena.tick(6);
        assertEquals(.9, Math.max(near.taken(), second.taken()), 1e-6); assertTrue(Math.min(near.taken(), second.taken()) > .4); assertEquals(0, far.taken());
        assertTrue(near.at.getX() > 2.3 && near.at.getY() > Arena.FLOOR); assertEquals(7.5, stage.suffer(near), 1e-9);
    }

    // ---- weight

    private double firmness() { return arena.player.getAttribute(Attribute.KNOCKBACK_RESISTANCE).getValue(); }
    @Test void landingShakesTheGroundAndHurtsOnlyOthers() {
        Fighter near = arena.foe(2, 0), far = arena.foe(4.5, 0); assertEquals(0, stage.suffer(DamageCause.FALL)); assertEquals(.25, near.taken(), 1e-6); assertEquals(0, far.taken());
        arena.tick(10); assertEquals(0, stage.suffer(DamageCause.FALL)); assertEquals(.25, near.taken(), 1e-6, "once a second"); arena.tick(11); stage.suffer(DamageCause.FALL); assertEquals(.5, near.taken(), 1e-6);
        assertEquals(10, stage.suffer(DamageCause.LAVA), 1e-9, "heavy, not fireproof"); stage.become("elf"); assertEquals(10, stage.suffer(DamageCause.FALL), 1e-9);
    }
    @Test void aBlowMovesHimHalfAsFar() {
        Fighter foe = arena.foe(0, 2); assertEquals(0, firmness()); assertEquals(10, stage.suffer(foe), 1e-9); assertEquals(.5, firmness(), 1e-9); arena.hub.controls().push(arena.player, new org.bukkit.util.Vector(1, 0, 0)); assertEquals(.5, arena.hero.velocity.getX(), 1e-9);
        arena.tick(6); assertEquals(0, firmness(), "nothing stays"); stage.become("orc"); stage.suffer(foe); assertEquals(0, firmness());
    }

    // ---- throwing people

    @Test void heHangsOverTheHeadAndCanDoNothing() {
        Fighter foe = arena.foe(0, 3); arena.lookAt(foe); stage.use("golem_throw"); arena.tick(GolemThrow.UP + 3);
        assertTrue(foe.at.getY() > Arena.FLOOR + 1.9, "" + foe.at); assertTrue(Math.hypot(foe.at.getX(), foe.at.getZ()) < .3, "" + foe.at); assertEquals(0, arena.hub.controls().outgoing(foe.body)); assertEquals(0, foe.taken());
        arena.hero.walk = new org.bukkit.util.Vector(.2, 0, 0); arena.tick(20); assertTrue(Math.abs(foe.at.getX() - arena.hero.at.getX()) < .5, "he comes along"); arena.hero.walk = new org.bukkit.util.Vector();
        arena.hub.cancel(arena.player); arena.tick(12); assertEquals(1, arena.hub.controls().outgoing(foe.body)); assertTrue(foe.body instanceof Zombie zombie && zombie.isAware()); assertEquals(Arena.FLOOR, foe.at.getY(), .01); assertEquals(0, foe.taken());
    }
    @Test void heIsThrownAtWhomeverTheGolemLooksAt() {
        Fighter foe = arena.foe(0, 3), other = arena.foe(9, 6), bystander = arena.foe(-6, 6); arena.lookAt(foe); stage.use("golem_throw"); arena.tick(20); arena.lookAt(other); assertTrue(stage.again("golem_throw")); arena.tick(20);
        assertEquals(1.1, foe.taken(), 1e-6); assertEquals(.66, other.taken(), 1e-6); assertEquals(0, bystander.taken()); assertTrue(foe.at.distance(other.at) < 4, foe.at + " " + other.at); assertFalse(stage.open("golem_throw")); assertEquals(0, stage.lasts("golem_throw"));
    }
    @Test void heThrowsByHimselfWhenHisArmsAreTired() {
        Fighter foe = arena.foe(0, 3); arena.lookAt(foe); stage.use("golem_throw"); arena.look(90, 10); arena.tick(60); assertEquals(0, foe.taken()); arena.tick(25); assertEquals(1.1, foe.taken(), 1e-6); assertTrue(foe.at.getX() < -4, "" + foe.at);
    }
    @Test void aBossAndEverybodyOutOfReachGetARock() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 3).health(1e6); arena.lookAt(boss); stage.use("golem_throw"); arena.tick(14); assertTrue(boss.at.getY() < Arena.FLOOR + .1); assertTrue(stage.again("golem_throw")); arena.tick(20); assertEquals(1.1, boss.taken(), 1e-6);
        RaceStage second = new RaceStage("golem"); Fighter far = second.arena.foe(0, 11); second.arena.lookAt(far); second.use("golem_throw"); second.arena.tick(14); assertEquals(Arena.FLOOR, far.at.getY(), .01); assertTrue(second.again("golem_throw")); second.arena.tick(20); assertEquals(1.1, far.taken(), 1e-6);
    }
    @Test void nobodyIsPushedIntoCeilingsOrWalls() {
        arena.walls.add(new org.bukkit.util.BoundingBox(-8, Arena.FLOOR + 3, -8, 8, Arena.FLOOR + 4, 12)); arena.wall(-8, 7, 8, 8, 3);
        Fighter foe = arena.foe(0, 3); arena.lookAt(foe); stage.use("golem_throw");
        for (int i = 0; i < 30; i++) { arena.tick(1); assertFalse(foe.buried(), "tick " + i + " " + foe.at); }
        assertTrue(Math.abs(foe.at.getX()) > .7 && foe.at.getY() < Arena.FLOOR + .6, "under the arm: " + foe.at);
        arena.look(0, 0); assertTrue(stage.again("golem_throw")); for (int i = 0; i < 25; i++) { arena.tick(1); assertFalse(foe.buried(), "" + foe.at); } assertEquals(1.1, foe.taken(), 1e-6); assertTrue(foe.at.getZ() < 7);
    }

    // ---- three words

    @Test void haltBegoneAndWell() {
        Fighter foe = arena.foe(0, 4), beside = arena.foe(4, 0); arena.lookAt(foe); stage.use("golem_word"); assertFalse(stage.open("golem_word"), "one word after the other"); arena.tick(GolemWord.SAID + 1);
        assertEquals(.4, foe.taken(), 1e-6); assertEquals(0, beside.taken()); assertTrue(arena.hub.controls().stunned(foe.body)); arena.tick(24); assertFalse(arena.hub.controls().stunned(foe.body));
        assertTrue(stage.again("golem_word")); arena.tick(GolemWord.SAID + 30); assertEquals(.9, foe.taken(), 1e-6); assertTrue(foe.at.getZ() > 7.5 && foe.at.getZ() < 11, "" + foe.at);
        assertEquals(0, arena.hero.absorption); assertTrue(stage.again("golem_word")); arena.tick(GolemWord.SAID + 1); assertEquals(8, arena.hero.absorption, 1e-6); assertFalse(stage.open("golem_word"));
    }
    @Test void aWordThatIsNotSaidInTimeIsNotSaid() { arena.foe(0, 4); stage.use("golem_word"); arena.tick(GolemWord.SAID + 78); assertTrue(stage.open("golem_word")); arena.tick(4); assertFalse(stage.open("golem_word")); }
    @Test void begoneGoesWhereHeLooksNow() {
        Fighter foe = arena.foe(0, 4), left = arena.foe(4, 0); arena.lookAt(foe); stage.use("golem_word"); arena.tick(12); arena.lookAt(left); assertTrue(stage.again("golem_word")); arena.tick(12); assertEquals(.4, foe.taken(), 1e-6); assertEquals(.5, left.taken(), 1e-6);
    }
    @Test void aBossListensButStays() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 4).health(1e6); arena.lookAt(boss); stage.use("golem_word"); arena.tick(9); assertFalse(arena.hub.controls().stunned(boss.body)); assertEquals(.3, arena.hub.controls().slowed(boss.body), 1e-9);
        stage.again("golem_word"); arena.tick(30); assertEquals(.9, boss.taken(), 1e-6); assertTrue(boss.at.getZ() < 5.3, "" + boss.at);
    }
}
