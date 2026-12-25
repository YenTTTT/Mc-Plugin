package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of elves special. One ordinary hit of the hero is worth 10 here. */
class ElfSkillsTest {
    final RaceStage stage = new RaceStage("elf"); final Arena arena = stage.arena;

    @Test void windIsForFeetAndArrows() {
        Fighter foe = arena.foe(0, 8); stage.use("elf_wind"); arena.tick(1);
        assertEquals(1.3, stage.walk(), 1e-9); assertEquals(12.5, stage.shoot(foe), 1e-9); assertEquals(10, stage.swing(foe), 1e-9);
        int before = arena.vfx.stats().active(); var arrow = arena.arrow(arena.hero, 2); arena.hub.all().forEach(runtime -> runtime.shot(arena.player, arrow.body)); arena.tick(2);
        assertEquals(before + 1, arena.vfx.stats().active(), "leaves behind the arrow"); arena.tick(60); assertEquals(before, arena.vfx.stats().active());
    }
    @Test void usingItAgainReplacesTheOldOne() {
        stage.use("elf_wind"); arena.tick(30); stage.use("elf_wind"); arena.tick(1); assertEquals(1.3, stage.walk(), 1e-9); arena.tick(180); assertEquals(1.3, stage.walk(), 1e-9); arena.tick(30); assertEquals(1, stage.walk(), 1e-9);
    }

    @Test void remembersTheLastThreeWhoHurtHim() {
        List<Fighter> foes = new ArrayList<>(); for (int i = 0; i < 4; i++) { Fighter foe = arena.foe(i - 2, 3); foes.add(foe); assertEquals(10, stage.swing(foe), 1e-9); }
        for (Fighter foe : foes) { arena.hurt(foe, 1); arena.tick(2); }
        assertEquals(10, stage.swing(foes.get(0)), 1e-9, "three are enough to remember"); for (Fighter foe : foes.subList(1, 4)) { assertEquals(10.8, stage.swing(foe), 1e-9); assertEquals(10.8, stage.shoot(foe), 1e-9); }
        arena.hurt(foes.get(1), 1); arena.hurt(foes.get(0), 1); arena.tick(1); assertEquals(10.8, stage.swing(foes.get(1)), 1e-9, "he did it again"); assertEquals(10, stage.swing(foes.get(2)), 1e-9);
        arena.tick(400); for (Fighter foe : foes) assertEquals(10, stage.swing(foe), 1e-9, "in the end"); assertEquals(List.of(), arena.onStage());
    }

    @Test void leavesCarryHimWhereHeLooks() {
        Fighter foe = arena.foe(0, 20); stage.use("elf_leaves"); arena.tick(10); assertTrue(arena.hero.at.getY() > Arena.FLOOR + 2, "" + arena.hero.at); assertEquals(12.5, stage.shoot(foe), 1e-9); assertEquals(10, stage.swing(foe), 1e-9);
        double x = arena.hero.at.getX(); arena.look(90, 0); assertTrue(stage.again("elf_leaves")); arena.tick(8); assertTrue(arena.hero.at.getX() < x - 4, "to the right " + arena.hero.at);
        double z = arena.hero.at.getZ(); arena.look(0, -40); assertTrue(stage.again("elf_leaves")); arena.tick(8); assertTrue(arena.hero.at.getZ() > z + 3, "and ahead " + arena.hero.at);
        assertTrue(stage.again("elf_leaves")); assertFalse(stage.open("elf_leaves"), "three leaves"); assertEquals(0, stage.suffer(DamageCause.FALL)); assertEquals(10, stage.suffer(DamageCause.LAVA), 1e-9);
        arena.tick(80); assertEquals(0, stage.lasts("elf_leaves")); assertEquals(10, stage.suffer(DamageCause.FALL), 1e-9, "the next cliff is his own affair"); assertEquals(10, stage.shoot(foe), 1e-9);
    }
    @Test void whoLandsHasNoMoreSteps() {
        stage.use("elf_leaves"); for (int i = 0; i < 60 && arena.playing.stream().noneMatch(name -> name.contains("Landed")); i++) arena.tick(1);
        assertFalse(stage.open("elf_leaves")); assertEquals(0, stage.suffer(DamageCause.FALL), "the landing itself"); arena.tick(25); assertEquals(10, stage.suffer(DamageCause.FALL), 1e-9);
    }

    private double collect(int blows, Fighter from, Fighter target, int wait) {
        for (int i = 0; i < blows; i++) { arena.hurt(from, 1); arena.tick(10); }
        arena.tick(wait); double before = target.taken(); arena.lookAt(target); stage.use("elf_ledger"); arena.tick(ElfVfx.Ghosts.HIT - 1); assertEquals(before, target.taken(), "not before the arrows are there"); arena.tick(2);
        return target.taken() - before;
    }
    @Test void theLedgerCountsEveryBlowOfTheLastTenSeconds() {
        Fighter foe = arena.foe(0, 12), other = arena.foe(4, 12); arena.hero.health = arena.hero.maxHealth = 1000;
        assertEquals(.5, collect(0, foe, foe, 0), 1e-6, "a matter of principle"); assertEquals(.5, collect(3, other, foe, 0), 1e-6, "those were somebody else"); assertEquals(.74, collect(2, foe, foe, 0), 1e-6);
        arena.tick(210); assertEquals(1.1, collect(8, foe, foe, 0), 1e-6); assertEquals(.5, collect(1, foe, foe, 210), 1e-6, "too long ago"); assertEquals(0, other.taken());
    }
    @Test void aBossPaysAsWell() {
        Fighter boss = arena.foe(0, 8); boss.boss = true; arena.hero.health = arena.hero.maxHealth = 1000; assertEquals(1.1, collect(5, boss, boss, 0), 1e-6);
    }
}
