package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.attribute.Attribute;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the skills of dwarves special. One ordinary hit of the hero is worth 10 here. */
class DwarfSkillsTest {
    final RaceStage stage = new RaceStage("dwarf"); final Arena arena = stage.arena;

    @Test void bulwarkIsAWallThatWalksSlowly() {
        Fighter foe = arena.foe(2, 0); stage.use("dwarf_bulwark"); arena.hero.walking(.05, 0); arena.tick(10);
        assertEquals(6.5, stage.suffer(foe), 1e-9); assertEquals(.85, stage.walk(), 1e-9); assertEquals(10, stage.swing(foe), 1e-9);
        arena.hurt(foe, 5); arena.tick(202); assertEquals(10, stage.suffer(foe), 1e-9);
    }

    // ---- 站得住

    private double steady() { return arena.player.getAttribute(Attribute.KNOCKBACK_RESISTANCE).getValue(); }
    @Test void whoeverStandsStillIsHardToMove() {
        Fighter foe = arena.foe(0, 2); assertEquals(10, stage.suffer(foe), 1e-9); arena.tick(20); assertEquals(10, stage.suffer(foe), 1e-9, "not yet"); arena.tick(12);
        assertTrue(arena.onStage().toString().contains("Cairn")); assertEquals(8.8, stage.suffer(foe), 1e-9); assertEquals(8.8, stage.suffer(DamageCause.FIRE), 1e-9); assertEquals(1, steady(), 1e-9, "the blow does not move him");
        arena.look(120, 40); arena.tick(60); assertEquals(0, steady(), 1e-9); assertEquals(List.of(), arena.onStage(), "stones lie down when nothing happens"); assertEquals(8.8, stage.suffer(foe), 1e-9, "he may look around"); arena.tick(1); assertTrue(arena.onStage().toString().contains("Cairn"));
        arena.hero.at.setX(.3); assertEquals(10, stage.suffer(foe), 1e-9, "the first step ends it at once"); arena.tick(12); assertEquals(0, steady(), 1e-9); assertEquals(List.of(), arena.onStage()); assertEquals(10, stage.suffer(foe), 1e-9); assertEquals(0, steady(), 1e-9);
        arena.tick(20); assertEquals(8.8, stage.suffer(foe), 1e-9, "and it begins again"); arena.hub.cancel(arena.player); assertEquals(0, steady(), 1e-9);
    }
    @Test void onlyDwarvesStandLikeThat() { stage.become("elf"); arena.tick(60); assertEquals(10, stage.suffer(arena.foe(0, 2)), 1e-9); assertEquals(0, steady(), 1e-9); assertEquals(List.of(), arena.onStage()); }

    // ---- 鑽地

    private static final double DIG = RaceStage.skill("dwarf_tunnel").power(1);
    @Test void underTheGroundNothingReachesHim() {
        Fighter foe = arena.monster(org.bukkit.entity.Husk.class, org.bukkit.entity.EntityType.HUSK, 0, 6); stage.use("dwarf_tunnel"); arena.tick(3);
        assertTrue(arena.hub.stealth().hidden(arena.player)); assertNull(foe.memory.get("Target")); assertEquals(-1, stage.suffer(foe), 1e-9); assertEquals(0, stage.suffer(DamageCause.LAVA), 1e-9); assertEquals(0, arena.blow(foe, 8), 1e-9); assertEquals(1.4, stage.walk(), 1e-9);
        arena.tick(60); assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(10, stage.suffer(foe), 1e-9); assertEquals(1, stage.walk(), 1e-9); assertEquals(0, foe.taken());
    }
    @Test void heComesUpWhereHeWantsAndWhoStandsThereFlies() {
        Fighter above = arena.foe(0, 8), edge = arena.foe(2.6, 8), far = arena.foe(0, 14); stage.use("dwarf_tunnel"); arena.hero.walking(0, .4); arena.tick(20); arena.hero.walking(0, 0); arena.hero.at.setZ(7.8);
        assertTrue(stage.again("dwarf_tunnel")); assertEquals(DIG, above.taken(), 1e-9); assertEquals(DIG * .6, edge.taken(), 1e-9); assertEquals(0, far.taken()); assertFalse(arena.hub.stealth().hidden(arena.player));
        double high = 0, low = 0; for (int i = 0; i < 20; i++) { arena.tick(1); high = Math.max(high, above.at.getY() - Arena.FLOOR); low = Math.max(low, edge.at.getY() - Arena.FLOOR); }
        assertTrue(high > 2 && high > low + .8, high + " and " + low); arena.tick(60); assertEquals(DIG, above.taken(), 1e-9, "once"); assertFalse(stage.open("dwarf_tunnel"));
    }
    @Test void aBlowGivesHimAway() {
        Fighter foe = arena.foe(0, 1.5); stage.use("dwarf_tunnel"); arena.tick(12); arena.strike(foe); arena.tick(2); assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(DIG, foe.taken(), 1e-9); assertEquals(0, stage.lasts("dwarf_tunnel"));
    }
    @Test void aBossStaysOnTheGround() { Fighter boss = arena.foe(0, 1.5); boss.boss = true; stage.use("dwarf_tunnel"); arena.tick(51); assertEquals(DIG, boss.taken(), 1e-9); arena.tick(3); assertTrue(boss.at.getY() < Arena.FLOOR + .5); }

    // ---- 打鐵

    private static final double HEAT = RaceStage.value("dwarf_forge", "heat");
    /** Presses so many ticks after each of these blows. */
    private static void forge(RaceStage stage, int late, int... blows) {
        stage.use("dwarf_forge"); long start = stage.arena.now();
        for (int blow : blows) { until(stage, start + DwarfSkills.FIRST + blow * DwarfSkills.BEAT + late); assertTrue(stage.again("dwarf_forge")); assertFalse(stage.open("dwarf_forge"), "one press for each blow"); }
        until(stage, start + DwarfVfx.Anvil.LAST + DwarfSkills.LATE + 3);
    }
    private static void until(RaceStage stage, long tick) { stage.arena.tick((int) (tick - stage.arena.now())); }
    @Test void everyGoodBlowMakesTheWeaponHotter() {
        for (int good = 1; good <= 3; good++) {
            RaceStage own = new RaceStage("dwarf"); int[] blows = new int[good]; for (int i = 0; i < good; i++) blows[i] = i;
            forge(own, 1, blows); assertEquals(10, own.lasts("dwarf_forge")); Fighter foe = own.arena.foe(0, 2);
            for (int i = 0; i < 12; i++) { own.swing(foe); own.arena.tick(4); } own.arena.tick(30);
            assertTrue(foe.taken() >= 3 * good * HEAT - 1e-9 && foe.taken() <= 4 * good * HEAT + 1e-9, good + " good blows burn " + foe.taken()); assertTrue(foe.taken() / 3 <= .24);
            double before = foe.taken(); own.arena.tick(200); own.swing(foe); own.arena.tick(30); assertEquals(before, foe.taken(), 1e-9, "it cools down");
        }
    }
    @Test void theWindowForgivesAHundredMilliseconds() {
        for (int late = -DwarfSkills.EARLY - 2; late <= DwarfSkills.LATE; late++) {
            RaceStage own = new RaceStage("dwarf"); forge(own, late, 1); assertEquals(late >= -DwarfSkills.EARLY ? 10 : 0, own.lasts("dwarf_forge"), "pressed at " + late);
        }
        assertTrue(DwarfSkills.EARLY + DwarfSkills.LATE + 1 >= 7);
    }
    @Test void whoeverWalksAwayKeepsWhatHeHas() {
        stage.use("dwarf_forge"); arena.tick(DwarfSkills.FIRST); assertTrue(stage.again("dwarf_forge")); arena.tick(3); assertEquals(0, stage.lasts("dwarf_forge")); arena.hero.at.setZ(-4); arena.tick(2);
        assertEquals(10, stage.lasts("dwarf_forge")); assertFalse(stage.open("dwarf_forge")); Fighter foe = arena.foe(0, -2); stage.swing(foe); arena.tick(25); assertEquals(HEAT, foe.taken(), 1e-9);
        arena.hub.cancel(arena.player); stage.swing(foe); arena.tick(25); assertEquals(HEAT, foe.taken(), 1e-9);
    }
    @Test void nobodyForgesInsideAWall() { arena.wall(-3, 1, 3, 4, 4); assertFalse(stage.cast("dwarf_forge")); assertEquals(0, stage.waits("dwarf_forge")); }
}
