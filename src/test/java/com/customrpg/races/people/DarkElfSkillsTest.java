package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of dark elves special. One ordinary hit of the hero is worth 10 here. */
class DarkElfSkillsTest {
    final RaceStage stage = new RaceStage("dark_elf"); final Arena arena = stage.arena;

    @Test void veilHidesUntilTheFirstBlow() {
        var stealth = arena.hub.stealth();
        Fighter foe = arena.foe(0, 3); stage.use("dark_elf_veil"); assertFalse(stealth.hidden(arena.player)); arena.tick(DarkElfVfx.Curtain.GONE); assertTrue(stealth.hidden(arena.player));
        assertEquals(15, stage.swing(foe), 1e-9); assertFalse(stealth.hidden(arena.player)); assertEquals(10, stage.swing(foe), 1e-9); assertEquals(8, stage.suffer(foe), 1e-9);
        arena.hub.cancel(arena.player); stage.use("dark_elf_veil"); arena.tick(DarkElfVfx.Curtain.GONE + 81); assertFalse(stealth.hidden(arena.player)); assertEquals(15, stage.swing(foe), 1e-9, "the blow waits for the whole eight seconds");
    }

    // ---- on tiptoe

    private Fighter wanderer(double x, double z) { Fighter made = arena.monster(Husk.class, EntityType.HUSK, x, z); made.memory.remove("Target"); return made; }
    private boolean missedBy(Fighter monster) { return arena.hub.overlooked(monster.body, arena.player); }

    @Test void whoeverSneaksIsSeenLate() {
        Fighter far = wanderer(0, 9), near = wanderer(0, -4), boss = wanderer(9, 0); boss.boss = true; assertFalse(missedBy(far)); arena.tick(6); assertEquals(List.of(), arena.onStage());
        arena.crouch(true); assertTrue(missedBy(far)); assertFalse(missedBy(near)); assertFalse(missedBy(boss)); arena.tick(6); assertTrue(arena.onStage().toString().contains("Hem"));
        arena.crouch(false); assertFalse(missedBy(far)); arena.tick(14); assertEquals(List.of(), arena.onStage());
        stage.become("elf"); arena.crouch(true); assertFalse(missedBy(far));
    }
    @Test void nobodyIsForgottenByATapOnTheSneakKey() {
        Fighter hunter = arena.monster(Husk.class, EntityType.HUSK, 0, 9), other = wanderer(3, 9); arena.crouch(true); assertFalse(missedBy(hunter), "it is after him already"); assertTrue(missedBy(other));
        stage.shoot(hunter); assertFalse(missedBy(other), "a shot is heard"); arena.tick(60); arena.crouch(false); arena.crouch(true); assertFalse(missedBy(other)); arena.tick(45); assertTrue(missedBy(other));
        arena.blow(hunter, 5); arena.tick(1); assertFalse(missedBy(other)); arena.tick(110); assertTrue(missedBy(other));
        stage.use("dark_elf_sleep"); assertFalse(missedBy(other), "and so is a skill");
    }

    // ---- sleep

    @Test void sleepLastsUntilSomethingHurts() {
        Fighter foe = arena.foe(0, 6), other = arena.foe(1.2, 6); arena.lookAt(foe); stage.use("dark_elf_sleep"); arena.tick(DarkElfNight.Powder.LAND + 1);
        assertTrue(arena.hub.controls().stunned(foe.body)); assertFalse(arena.hub.controls().stunned(other.body)); arena.tick(60); assertTrue(arena.hub.controls().stunned(foe.body)); assertEquals(0, foe.taken());
        foe.health -= 1; arena.tick(1); assertFalse(arena.hub.controls().stunned(foe.body), "a pinprick is enough, whoever did it"); arena.tick(4); assertEquals(.7, foe.taken(), 1e-9);
        foe.health -= 50; arena.tick(30); assertEquals(.7, foe.taken(), 1e-9, "only once"); assertEquals(0, other.taken());
    }
    @Test void whoeverIsLeftAloneWakesByHimself() {
        Fighter foe = arena.foe(0, 6); arena.lookAt(foe); stage.use("dark_elf_sleep"); arena.tick(DarkElfNight.Powder.LAND + 82); assertFalse(arena.hub.controls().stunned(foe.body));
        arena.strike(foe); arena.tick(10); assertEquals(0, foe.taken()); assertEquals(List.of(), arena.onStage());
    }
    @Test void aBossOnlyDozes() {
        Fighter boss = arena.foe(0, 6); boss.boss = true; arena.lookAt(boss); stage.use("dark_elf_sleep"); arena.tick(DarkElfNight.Powder.LAND + 1); var controls = arena.hub.controls();
        assertFalse(controls.stunned(boss.body)); assertEquals(.25, controls.slowed(boss.body), 1e-9); assertEquals(.75, controls.outgoing(boss.body), 1e-9);
        arena.strike(boss); arena.tick(5); assertEquals(.7, boss.taken(), 1e-9);
    }
    @Test void playersAreNeverPutToSleep() {
        arena.pvp = true; Fighter rival = arena.rival(0, 6); arena.lookAt(rival); stage.use("dark_elf_sleep"); arena.tick(DarkElfNight.Powder.LAND + 1); assertFalse(arena.hub.controls().stunned(rival.body)); assertEquals(.25, arena.hub.controls().slowed(rival.body), 1e-9);
    }
    @Test void whenTheElfIsGoneTheSpellIsToo() {
        Fighter foe = arena.foe(0, 6); arena.lookAt(foe); stage.use("dark_elf_sleep"); arena.tick(20); arena.hub.cancel(arena.player); assertFalse(arena.hub.controls().stunned(foe.body)); assertEquals(List.of(), foe.changed());
    }

    // ---- moths

    @Test void mothsFlyWhereHeLooksAndNobodyTouchesThem() {
        Fighter foe = arena.foe(0, 4), beside = arena.foe(.8, 5), far = arena.foe(5, 5); arena.look(0, 0); stage.use("dark_elf_moths"); arena.tick(3);
        assertTrue(arena.hub.stealth().hidden(arena.player)); assertTrue(stage.suffer(foe) <= 0); assertEquals(0, stage.suffer(DamageCause.LAVA), 1e-9);
        arena.tick(12); assertEquals(.3, foe.taken(), 1e-9); assertEquals(.18, beside.taken(), 1e-9); assertEquals(.3, arena.hub.controls().slowed(foe.body), 1e-9); arena.look(-90, 0); arena.tick(20);
        assertEquals(.6, foe.taken(), 1e-9); assertEquals(.36, beside.taken(), 1e-9); assertEquals(0, far.taken()); assertTrue(arena.hero.at.getX() > 4, "" + arena.hero.at); assertTrue(arena.hero.at.getZ() > 5, "" + arena.hero.at);
        assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(10, stage.suffer(foe), 1e-9); assertTrue(Math.hypot(arena.hero.at.getX(), arena.hero.at.getZ()) <= 14.5);
    }
    @Test void aSecondPressMakesHimWholeAtOnce() {
        Fighter foe = arena.foe(0, 2); arena.look(0, 0); stage.use("dark_elf_moths"); arena.tick(6); double at = arena.hero.at.getZ(); assertTrue(stage.again("dark_elf_moths")); assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(.6, foe.taken(), 1e-9);
        arena.tick(30); assertTrue(arena.hero.at.getZ() < at + 1); assertEquals(.6, foe.taken(), 1e-9); assertEquals(List.of(), arena.onStage()); assertEquals(0, stage.lasts("dark_elf_moths"));
    }
    @Test void mothsStopAtWallsAndNeverFlyTooHighToLand() {
        arena.wall(-5, 4, 5, 5, 6); arena.look(0, 0); stage.use("dark_elf_moths"); arena.tick(40); assertTrue(arena.hero.at.getZ() < 4, "" + arena.hero.at); assertFalse(arena.hero.buried());
        arena.hero.at.setZ(-20); arena.look(180, -89); stage.use("dark_elf_moths"); double top = 0; for (int i = 0; i < 40; i++) { arena.tick(1); top = Math.max(top, arena.hero.at.getY() - Arena.FLOOR); }
        assertTrue(top > 4 && top < 9, "" + top); assertEquals(0, stage.suffer(DamageCause.FALL), 1e-9); arena.tick(80); assertEquals(10, stage.suffer(DamageCause.FALL), 1e-9);
        arena.hero.at.setY(Arena.FLOOR + 40); arena.look(0, 0); double z = arena.hero.at.getZ(); stage.use("dark_elf_moths"); arena.tick(28); assertTrue(arena.hero.at.getZ() < z + .5, "over an abyss they only sink");
    }
}
