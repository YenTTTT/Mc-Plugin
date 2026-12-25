package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What makes the skills of halflings special. One ordinary hit of the hero is worth 10 here. */
class HalflingSkillsTest {
    final RaceStage stage = new RaceStage("halfling"); final Arena arena = stage.arena;

    @Test void luckMeansNotBeingThere() {
        Fighter foe = arena.foe(0, 2); stage.use("halfling_luck"); arena.tick(5); assertEquals(1.25, stage.walk(), 1e-9); assertEquals(35, stage.waits("halfling_luck"));
        assertEquals(-1, stage.suffer(foe)); assertEquals(18, stage.waits("halfling_luck")); arena.tick(6); assertTrue(Math.abs(arena.hero.at.getX()) > .4, "a step aside");
        assertEquals(10, stage.suffer(foe), 1e-9); assertEquals(1.25, stage.walk(), 1e-9, "the good mood stays");
    }

    // ---- the die

    /** Hits until the die has fallen, and says what the last blow was worth. */
    private double sixth(Fighter foe) { for (int i = 0; i < 5; i++) assertEquals(10, stage.swing(foe), 1e-9, "blow " + (i + 1)); return stage.swing(foe); }
    @Test void everySixthBlowRollsADie() {
        Fighter foe = arena.foe(0, 2); foe.health(1e6); double sum = 0; Set<Long> seen = new TreeSet<>();
        for (int round = 0; round < 60; round++) { double worth = sixth(foe); sum += worth - 10; seen.add(Math.round(worth)); arena.tick(30); }
        assertEquals(Set.of(10L, 11L, 12L, 13L, 14L, 20L), seen); assertTrue(sum / 60 > 2.3 && sum / 60 < 4.4, "a third of a blow on average: " + sum / 60);
        assertEquals(60, arena.playing.stream().filter(name -> name.startsWith("Die")).count(), "one die for six blows");
        stage.become("elf"); for (int i = 0; i < 12; i++) assertEquals(10, stage.swing(foe), 1e-9);
    }
    @Test void theDieShowsWhatTheBlowWasWorth() {
        Fighter foe = arena.foe(0, 2), other = arena.foe(1, 2); foe.health(1e6); other.health(1e6); double worth;
        do { arena.tick(30); worth = sixth(foe); } while (worth < 12);
        do {
            for (int i = 0; i < 5; i++) stage.swing(foe);
            worth = ask(foe); assertEquals(worth, ask(foe), 1e-9, "asked twice, answered the same"); assertEquals(10, ask(other), 1e-9, "one die for one enemy");
            long before = arena.playing.stream().filter(name -> name.startsWith("Die")).count(); arena.tick(2);
            assertEquals(before, arena.playing.stream().filter(name -> name.startsWith("Die")).count(), "a blow that never landed uses up nothing"); assertEquals(worth, stage.swing(foe), 1e-9);
        } while (worth < 15);
    }
    private double ask(Fighter target) { var event = RaceStage.attack(arena.player, target, 10); stage.skills.onDamage(event); return event.getDamage(); }

    // ---- dinner

    @Test void dinnerIsWorthWhatWasThrownIn() {
        Fighter foe = arena.foe(0, 3); foe.health(1e6); arena.hero.health = 40;
        stage.use("halfling_pot"); assertTrue(stage.again("halfling_pot")); assertTrue(arena.messages.getLast().contains("水")); assertTrue(stage.open("halfling_pot"), "the pot waits");
        for (int i = 0; i < 3; i++) { stage.swing(foe); stage.swing(foe); arena.tick(12); }
        assertTrue(stage.again("halfling_pot")); arena.tick(10); assertEquals(47.5, arena.hero.health, 1e-6, "three things, not six: one hand throws in every half a second"); assertEquals(1, stage.walk(), 1e-9);
        assertEquals(0, stage.lasts("halfling_pot")); assertFalse(stage.open("halfling_pot"));
    }
    @Test void friendsCookAndEatTogether() {
        Fighter foe = arena.foe(0, 3), friend = arena.friend(3, 0), away = arena.friend(8, 0), gone = arena.friend(14, 0); foe.health(1e6); for (Fighter each : List.of(arena.hero, friend, away)) each.health = 40;
        stage.use("halfling_pot");
        for (int i = 0; i < 2; i++) { stage.swing(foe); arena.basic(friend, foe); arena.basic(away, foe); arena.basic(gone, foe); arena.tick(12); }
        arena.tick(20); for (Fighter each : List.of(arena.hero, friend)) { assertEquals(55, each.health, 1e-6); assertEquals(.27, each.body.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue(), 1e-9); }
        assertEquals(40, away.health, "cooks, but sits too far away"); arena.tick(170); assertEquals(1, stage.walk(), 1e-9); assertEquals(List.of(), friend.changed());
    }
    @Test void dinnerIsServedWhenTheTimeIsOver() {
        Fighter foe = arena.foe(0, 3); foe.health(1e6); arena.hero.health = 40; stage.use("halfling_pot"); stage.swing(foe); arena.tick(240); assertEquals(42.5, arena.hero.health, 1e-6); arena.tick(3); assertEquals(0, stage.lasts("halfling_pot"));
        stage.use("halfling_pot"); arena.tick(245); assertEquals(42.5, arena.hero.health, 1e-6, "water"); assertEquals(0, stage.lasts("halfling_pot"));
    }

    // ---- light fingers

    @Test void whoeverHasNothingInHisHandsStrikesSofter() {
        Fighter foe = arena.foe(0, 4), other = arena.foe(2, 4); foe.health(1e6); arena.lookAt(foe); stage.use("halfling_steal"); arena.tick(HalflingVfx.Theft.GRAB + 1);
        assertEquals(.7, arena.hub.controls().outgoing(foe.body), 1e-9); assertEquals(1, arena.hub.controls().outgoing(other.body), 1e-9);
        arena.tick(112); assertEquals(.7, arena.hub.controls().outgoing(foe.body), 1e-9); arena.tick(12); assertEquals(1, arena.hub.controls().outgoing(foe.body), 1e-9); assertEquals(0, foe.taken()); assertFalse(stage.open("halfling_steal"));
    }
    @Test void thrownBackEarlyItHurtsMoreAndHeHasItAgain() {
        double[] worth = new double[2];
        for (int i = 0; i < 2; i++) {
            RaceStage own = new RaceStage("halfling"); Fighter foe = own.arena.foe(0, 4); foe.health(1e6); own.arena.lookAt(foe); own.use("halfling_steal"); own.arena.tick(HalflingVfx.Theft.BACK + 1 + 110 * i);
            assertTrue(own.again("halfling_steal")); own.arena.tick(12); worth[i] = foe.taken(); assertEquals(1, own.arena.hub.controls().outgoing(foe.body), 1e-9, "he has it back");
        }
        assertEquals(.9, worth[0], .02); assertEquals(.38, worth[1], .04);
    }
    @Test void itGoesWhereHeLooks() {
        Fighter foe = arena.foe(0, 4), other = arena.foe(8, 6); arena.lookAt(foe); stage.use("halfling_steal"); arena.tick(12); arena.lookAt(other); assertTrue(stage.again("halfling_steal")); arena.tick(12); assertEquals(0, foe.taken()); assertTrue(other.taken() > .85);
    }
    @Test void aBossMissesHisSwordAsWell() {
        Fighter boss = arena.monster(WitherSkeleton.class, EntityType.WITHER_SKELETON, 0, 4); boss.health(1e6).boss = true; arena.lookAt(boss);
        ItemStack sword = TestItems.of(Material.STONE_SWORD, 1), nothing = mock(ItemStack.class); when(boss.body.getEquipment().getItemInMainHand()).thenReturn(sword);
        try (var items = mockStatic(ItemStack.class)) {
            items.when(ItemStack::empty).thenReturn(nothing);
            stage.use("halfling_steal"); arena.tick(14); assertEquals(.7, arena.hub.controls().outgoing(boss.body), 1e-9);
        }
    }
}
