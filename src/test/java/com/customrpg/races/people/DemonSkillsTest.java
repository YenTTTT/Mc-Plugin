package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What makes the skills of demons special. One ordinary hit of the hero is worth 10 here. */
class DemonSkillsTest {
    final RaceStage stage = new RaceStage("demon"); final Arena arena = stage.arena;

    @Test void burstRunsFromTheInsideOut() {
        Fighter first = arena.foe(0, 1.5), last = arena.foe(0, 4.5), outside = arena.foe(0, 8); stage.use("demon_burst"); arena.tick(60);
        assertEquals(1, first.taken(), 1e-6); assertTrue(last.taken() > .4 && last.taken() < 1, "" + last.taken()); assertEquals(0, outside.taken());
        assertEquals(2, arena.ignited.size()); assertEquals(1, first.hits.size()); assertEquals(1, last.hits.size());
        assertTrue(first.hits.getFirst().tick() < last.hits.getFirst().tick());
    }
    @Test void whoeverTouchesHimBurnsHisHands() {
        Fighter foe = arena.foe(0, 2), other = arena.foe(1, 2); stage.suffer(foe); assertEquals(0, arena.ignited.size(), "not inside the blow"); arena.tick(2); assertEquals(1, arena.ignited.size());
        stage.suffer(foe); arena.tick(2); assertEquals(1, arena.ignited.size(), "only every four seconds"); stage.suffer(other); arena.tick(2); assertEquals(2, arena.ignited.size());
        arena.tick(80); stage.suffer(foe); arena.tick(2); assertEquals(3, arena.ignited.size()); assertTrue(arena.ignited.getLast().endsWith(" 40"));
        stage.become("elf"); arena.tick(90); stage.suffer(foe); arena.tick(2); assertEquals(3, arena.ignited.size());
    }
    @Test void anArrowTouchesNobodyAndFireIsAnOldFriend() {
        Fighter foe = arena.foe(0, 6); Arrow arrow = mock(Arrow.class); when(arrow.getShooter()).thenReturn(foe.body);
        var event = RaceStage.attack(arrow, arena.hero, 10); arena.hub.mitigate(event, arena.player, foe.body, 10); arena.tick(2); assertEquals(0, arena.ignited.size());
        for (var cause : List.of(DamageCause.FIRE, DamageCause.FIRE_TICK, DamageCause.LAVA, DamageCause.HOT_FLOOR, DamageCause.CAMPFIRE)) assertEquals(4, stage.suffer(cause), 1e-9, cause.name());
        assertEquals(10, stage.suffer(DamageCause.FALL), 1e-9);
    }

    /** Runs along these corners, a step of .3 each tick. */
    private void run(double... corners) {
        for (int i = 0; i < corners.length; i += 2) {
            double x = corners[i] - arena.hero.at.getX(), z = corners[i + 1] - arena.hero.at.getZ(); int steps = (int) Math.ceil(Math.hypot(x, z) / .3);
            for (int s = 0; s < steps; s++) { arena.hero.at.add(x / steps, 0, z / steps); arena.tick(1); }
        }
    }
    @Test void onlyWhatIsInsideTheLineBurns() {
        // An L: the corner that is cut out of it lies inside every circle around it.
        Fighter in = arena.foe(1, 1.2), out = arena.foe(3.8, 3.8); stage.use("demon_circle"); assertTrue(stage.walk() > 1.2);
        run(5, 0, 5, 2, 2, 2, 2, 5, 0, 5, 0, .5); arena.tick(DemonVfx.Ring.FILL + 2);
        assertEquals(1.1, in.taken(), 1e-6); assertEquals(0, out.taken()); arena.tick(100); assertEquals(1, stage.walk(), 1e-9); assertEquals(List.of(), arena.onStage());
    }
    @Test void runningToAndFroClosesNothingAndAnEmptyRingIsForFree() {
        Fighter foe = arena.foe(8, 0); stage.use("demon_circle"); run(0, 5, 0, 0); arena.tick(12); assertFalse(arena.playing.toString().contains("Ring"));
        run(-2, 0, -2, 2.6, 0, 2.6, 0, 0); assertTrue(arena.playing.toString().contains("Ring")); arena.tick(12); assertEquals(0, foe.taken()); assertTrue(stage.open("demon_circle"));
        double before = arena.playing.stream().filter(name -> name.startsWith("Ring")).count(); arena.hero.at.setX(6.5); arena.hero.at.setZ(-1.5); arena.tick(1); run(9.5, -1.5); assertEquals(before, arena.playing.stream().filter(name -> name.startsWith("Ring")).count());
    }
    @Test void theLineBurnsWhoeverStandsOnItAndBothTogetherStayWithinTheLimit() {
        Fighter on = arena.foe(0, 3), off = arena.foe(3, 3); stage.use("demon_circle"); run(0, 6); assertTrue(stage.again("demon_circle")); arena.tick(12);
        assertEquals(.5, on.taken(), 1e-6); assertEquals(0, off.taken()); arena.tick(3); assertEquals(1, stage.walk(), 1e-9); assertFalse(stage.open("demon_circle"));
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 20, 0).health(1e6); boss.boss = true; boss.width = .9; arena.hero.at.setX(20); arena.hero.at.setZ(-1.9); arena.tick(40); stage.use("demon_circle");
        run(21.9, -1.9, 21.9, 1.9, 18.1, 1.9, 18.1, -1.9, 20, -1.9); arena.tick(1); assertTrue(arena.playing.toString().contains("Ring")); run(20, -.6); assertTrue(stage.again("demon_circle")); arena.tick(20);
        assertTrue(boss.taken() >= 1.1 - 1e-6 && boss.taken() <= 1.1 * 1.25 + 1e-6, "" + boss.taken()); assertEquals(0, boss.at.getZ(), .2);
    }
    @Test void aWallKeepsTheRingOut() {
        Fighter hidden = arena.foe(2, 2); arena.wall(1.2, 1.2, 1.5, 2.8, 4); arena.wall(2.5, 1.2, 2.8, 2.8, 4); arena.wall(1.2, 1.2, 2.8, 1.5, 4); arena.wall(1.2, 2.5, 2.8, 2.8, 4);
        stage.use("demon_circle"); run(4, 0, 4, 4, 0, 4, 0, 0); arena.tick(12); assertTrue(arena.playing.toString().contains("Ring")); assertEquals(0, hidden.taken());
    }

    @Test void theHostStrikesWhomTheDemonLooksAt() {
        Fighter host = arena.monster(Zombie.class, EntityType.ZOMBIE, 0, 7), left = arena.foe(1.6, 7), right = arena.foe(-1.6, 7); arena.lookAt(host); stage.use("demon_possess");
        var swing = RaceStage.attack(arena.player, left, 10); stage.skills.onDamage(swing);
        assertTrue(arena.hub.stealth().hidden(arena.player)); assertEquals(0, swing.getDamage(), 1e-9, "without hands");
        for (int i = 0; i < 45; i++) { arena.lookAt(left); arena.tick(1); assertNull(host.memory.get("Target")); assertEquals(0, arena.blow(right, 10)); assertFalse(arena.hero.buried()); }
        assertTrue(left.taken() >= .3 - 1e-9, "" + left.taken()); assertEquals(0, right.taken()); assertEquals(0, host.taken());
        arena.tick(10); assertEquals(1, host.taken(), 1e-6); assertTrue(left.taken() < 1); assertSame(arena.player, host.memory.get("Target"), "it comes to its senses");
        assertFalse(arena.hub.stealth().hidden(arena.player)); assertFalse(arena.flying()); assertTrue(arena.blow(right, 10) > 0); assertEquals(1, stage.walk(), 1e-9);
    }
    @Test void whoeverComesOutSoonerBringsLess() {
        Fighter host = arena.foe(0, 4); arena.lookAt(host); stage.use("demon_possess"); arena.tick(20); assertTrue(stage.again("demon_possess")); arena.tick(60); assertEquals(.64, host.taken(), .02);
        assertFalse(stage.open("demon_possess"));
    }
    @Test void aBossCannotReachHisOwnBack() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 6).health(1e6), foe = arena.foe(6, 0); boss.boss = true; boss.height = 2.9; arena.lookAt(boss); stage.use("demon_possess"); arena.tick(20);
        assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(0, arena.blow(boss, 10)); assertEquals(10, arena.blow(foe, 10), 1e-9); assertSame(arena.player, boss.memory.get("Target")); assertTrue(arena.hero.at.distance(boss.at) < 2.6, "" + arena.hero.at);
        arena.tick(40); assertEquals(1, boss.taken(), 1e-6); assertEquals(6, boss.at.getZ(), .3);
    }
    @Test void theHostDiesOrTheDemonIsCalledAway() {
        Fighter host = arena.monster(Zombie.class, EntityType.ZOMBIE, 0, 4), near = arena.foe(1.5, 4); arena.lookAt(host); stage.use("demon_possess"); arena.tick(6); arena.kill(host); arena.tick(2);
        assertFalse(arena.hub.stealth().hidden(arena.player)); assertTrue(near.taken() > 0); assertEquals(0, stage.lasts("demon_possess")); arena.tick(40);
        Fighter next = arena.monster(Zombie.class, EntityType.ZOMBIE, 0, 4); arena.lookAt(next); arena.hero.at.setZ(0); arena.hero.at.setX(0); arena.lookAt(next); stage.use("demon_possess"); arena.tick(6); arena.hub.cancel(arena.player); arena.tick(60);
        assertEquals(0, next.taken()); assertSame(arena.player, next.memory.get("Target")); assertFalse(arena.flying()); assertEquals(List.of(), arena.onStage());
    }
    /** Between two walls there is only the way he came from. */
    @Test void heNeverEndsUpInsideAWall() {
        Fighter host = arena.foe(0, 6); arena.wall(-4, 6.4, 4, 9, 5); arena.wall(-3, 2, -.5, 9, 5); arena.wall(.5, 2, 3, 9, 5); arena.lookAt(host); stage.use("demon_possess");
        for (int i = 0; i < 60; i++) { arena.look(i * 9, 0); arena.tick(1); assertFalse(arena.hero.buried(), "" + arena.hero.at); }
        assertEquals(1, host.taken(), 1e-6);
    }
}
