package com.customrpg.talents.series.tech;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class TechSeriesTest {
    private final Arena arena = Arena.of(TalentBranch.TECH);
    private final TechSeries tech = (TechSeries) arena.hub.of(TalentBranch.TECH);

    private void aim(double x, double z) { arena.look(Math.toDegrees(Math.atan2(-(x - arena.hero.at.getX()), z - arena.hero.at.getZ())), Math.toDegrees(Math.atan2(1.62, Math.hypot(x - arena.hero.at.getX(), z - arena.hero.at.getZ())))); }
    private void put(String skill, double x, double z) { aim(x, z); assertTrue(arena.cast(skill), skill); }
    private List<Rig> rigs() { return tech.standing(arena.player); }
    private int cables() { return tech.cables(arena.player).size(); }
    private double power(String skill) { return arena.tree.talent(skill).power(arena.tree.talent(skill).maxRank()); }

    @Test void neighboursAreWiredAndWorkFaster() {
        Fighter foe = arena.foe(0, 9);
        put("tech_turret", -3, 4); arena.tick(180);
        assertEquals(0, cables());
        double alone = foe.taken();
        assertTrue(alone > 0);

        Arena second = Arena.of(TalentBranch.TECH);
        TechSeries wired = (TechSeries) second.hub.of(TalentBranch.TECH);
        Fighter same = second.foe(0, 9);
        second.look(Math.toDegrees(Math.atan2(3, 4)), 18); second.cast("tech_turret");
        // Three shields far from the enemy only lend their power.
        second.look(0, 0);
        for (int i = 0; i < 3; i++) second.cast("tech_shield");
        second.tick(180);
        assertEquals(3, wired.cables(second.player).size(), "four machines need three cables");
        assertTrue(wired.standing(second.player).stream().allMatch(rig -> rig.grid == 4));
        assertTrue(same.taken() > alone * 1.2, same.taken() + " with a grid, " + alone + " without");
    }

    @Test void distanceAndWallsKeepMachinesApart() {
        put("tech_turret", -5, 2); put("tech_turret", 5, 2); arena.tick(30);
        assertEquals(0, cables(), "ten blocks are too far");
        put("tech_tesla", 0, 3); arena.tick(30);
        assertEquals(2, cables(), "the tower in the middle joins them");
        arena.wall(-2.6, -5, -2.4, 9, 4); arena.tick(10);
        assertEquals(1, cables(), "a wall cuts a cable");
        assertEquals(List.of(1, 2, 2), rigs().stream().map(rig -> rig.grid).sorted().toList());
    }

    @Test void theOldestMachineMakesRoomAndOnlyOneDroneFlies() {
        for (int i = 0; i < 7; i++) { put("tech_turret", -3 + i, 4); arena.tick(3); }
        assertEquals(5, rigs().size(), "four and the extra slot");
        assertEquals(-1, rigs().getFirst().anchor.at().x(), .1, "the first two are gone");
        arena.cast("tech_drone"); arena.cast("tech_drone"); arena.tick(5);
        assertEquals(5, rigs().size());
        assertEquals(1, rigs().stream().filter(rig -> rig.kind == Rig.Kind.DRONE).count());
        arena.tick(500);
        assertTrue(rigs().isEmpty(), "everything has its time");
        assertEquals(0, arena.recorder.models());
        assertNull(tech.gauge(arena.player));
    }

    @Test void cablesShockWhoTouchesThemOnceASecond() {
        put("tech_shield", 0, 1); arena.hero.at.setX(6); arena.tick(1); put("tech_shield", 6, 1);
        Fighter foe = arena.foe(3, 0), beside = arena.foe(3, 4), friend = arena.friend(2, 0);
        arena.tick(10); foe.hits.clear(); beside.hits.clear();
        foe.at.setX(3); foe.at.setZ(0); foe.velocity.zero(); beside.at.setZ(5); beside.velocity.zero();
        arena.tick(60);
        assertEquals(1, cables());
        long shocks = foe.hits.stream().filter(h -> h.pool() == DamagePool.PROC).count();
        assertTrue(shocks >= 2 && shocks <= 3, "shocks: " + shocks);
        assertTrue(arena.hub.controls().slowed(foe.body) > .3);
        assertTrue(beside.hits.isEmpty(), "only the cable bites");
        assertTrue(friend.hits.isEmpty());
    }

    @Test void theDroneDragsItsCableAlong() {
        put("tech_shield", 0, 1); arena.cast("tech_drone"); arena.tick(30);
        assertEquals(1, cables());
        Rig drone = rigs().getLast();
        Rig.Wire wire = tech.cables(arena.player).getFirst();
        for (int i = 0; i < 25; i++) { arena.hero.at.add(.2, 0, 0); arena.tick(1); }
        arena.tick(15);
        assertEquals(arena.hero.at.getX(), drone.anchor.at().x(), 1.6);
        assertSame(wire, tech.cables(arena.player).getFirst(), "the same cable, only longer");
        arena.hero.at.add(8, 0, 0); arena.tick(40);
        assertEquals(0, cables(), "until it is too far");
    }

    @Test void theRifleOverclocksTheWholeGrid() {
        put("tech_turret", 0, 4); put("tech_turret", -5, 5); arena.tick(30);
        arena.look(90, 0); arena.cast("tech_gun"); arena.tick(5);
        assertTrue(rigs().stream().noneMatch(rig -> rig.hot), "a shot into the blue wakes nobody");
        arena.look(0, 5); arena.cast("tech_gun"); arena.tick(5);
        assertTrue(rigs().stream().allMatch(rig -> rig.hot), "past one machine, along the cable to the other");
        assertTrue(tech.gauge(arena.player).contains("超頻"));
        arena.tick(130);
        assertTrue(rigs().stream().noneMatch(rig -> rig.hot));
    }

    @Test void theOverloadRunsAlongTheCablesAndSpendsEverything() {
        assertFalse(arena.cast("tech_overload"), "nothing to blow up");
        put("tech_shield", 0, 1); put("tech_turret", 0, 5); put("tech_turret", 0, 10); arena.tick(25);
        assertEquals(2, cables());
        Fighter near = arena.foe(1.5, 0), far = arena.foe(1.5, 10), friend = arena.friend(-1, 5);
        // They stand where they stand, also when the shield pushed them.
        arena.tick(1); near.hits.clear(); far.hits.clear();
        long start = arena.now();
        assertTrue(arena.cast("tech_overload"));
        arena.tick(40);
        assertTrue(rigs().isEmpty());
        assertEquals(TechVfx.FUSE, near.hits.stream().filter(h -> h.pool() == DamagePool.TALENT && h.skill().equals("tech_overload") && h.k() > .2).findFirst().orElseThrow().tick() - start);
        assertEquals(TechVfx.FUSE + 2 * TechVfx.HOP, far.hits.getLast().tick() - start, "two cables later");
        assertTrue(far.hits.getLast().k() > near.hits.getFirst().k() * 1.1, "the last one is the strongest");
        assertTrue(friend.hits.isEmpty());
    }

    @Test void aLoneBossTakesNoMoreThanOneAndAHalfTimesTheOverload() {
        for (int i = 0; i < 5; i++) put("tech_shield", 0, 1);
        arena.tick(25);
        Fighter boss = arena.foe(0, 1.2); boss.boss = true;
        arena.cast("tech_overload"); arena.tick(60);
        double blasts = boss.hits.stream().filter(h -> h.pool() == DamagePool.TALENT).mapToDouble(Arena.Hit::k).sum();
        assertTrue(blasts > power("tech_overload") && blasts <= power("tech_overload") * 1.5 + .01, "took " + blasts);
        assertTrue(rigs().isEmpty());
    }

    @Test void anOverloadedDroneThrowsItselfAtTheEnemy() {
        arena.cast("tech_drone"); arena.tick(12);
        Fighter foe = arena.foe(0, 8);
        arena.cast("tech_overload"); arena.tick(TechVfx.FUSE - 1);
        assertTrue(rigs().getFirst().anchor.at().z() > 6.5, "it left the shoulder of its owner");
        arena.tick(5);
        assertEquals(power("tech_overload") / 3.2, foe.hits.stream().filter(h -> h.skill().equals("tech_overload")).mapToDouble(Arena.Hit::k).max().orElse(0), .01);
    }

    @Test void theDomePushesEnemiesShieldsFriendsAndGuidesOneMoreBeam() {
        Fighter foe = arena.foe(0, 3), friend = arena.friend(2, 0);
        assertTrue(arena.cast("tech_shield")); arena.tick(14);
        assertEquals(power("tech_shield"), foe.taken(), .01);
        assertTrue(foe.at.getZ() > 3.5, "pushed to " + foe.at.getZ());
        assertTrue(friend.absorption > 0 && arena.hero.absorption > 0, "both stand under it");
        assertTrue(friend.hits.isEmpty());
        foe.hits.clear(); arena.lookAt(foe);
        assertTrue(arena.cast("tech_orbital")); arena.tick(130);
        assertEquals(power("tech_orbital") * 1.06, foe.taken(), .05, "the column follows a single enemy, and the machine adds one beam");
    }

    @Test void theDomeMendsAShieldAndNeverShrinksIt() {
        assertTrue(arena.cast("tech_shield")); arena.tick(14);
        double full = arena.hero.absorption;
        assertTrue(full > 0);
        arena.tick(70);
        assertEquals(full, arena.hero.absorption, .01, "nobody hit it, so nothing is missing");
        arena.hero.absorption = 1; arena.tick(60);
        assertEquals(1 + arena.hero.maxHealth * arena.tree.talent("tech_shield").value("more", 3), arena.hero.absorption, .3, "mended, not replaced");
    }

    @Test void aReplacedMachineShortensTheCooldownThatBeginsWithItsSuccessor() {
        var skills = org.mockito.Mockito.mock(com.customrpg.managers.TalentSkillManager.class);
        org.mockito.Mockito.when(arena.hub.plugin().getTalentSkillManager()).thenReturn(skills);
        arena.cast("tech_drone"); arena.tick(5); arena.cast("tech_drone");
        // The cooldown is written after the cast, so whatever is taken off before is lost.
        org.mockito.Mockito.verify(skills, org.mockito.Mockito.never()).reduceCooldown(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyDouble());
        arena.tick(2);
        org.mockito.Mockito.verify(skills).reduceCooldown(arena.player, "tech_drone", arena.tree.talent("tech_scrap").value("seconds", 3));
    }

    @Test void aMineWaitsUntilSomebodyComes() {
        aim(0, 5); arena.cast("tech_mine"); arena.tick(60);
        assertEquals(1, rigs().size());
        V3 at = new V3(rigs().getFirst().anchor.at().x(), rigs().getFirst().anchor.at().z());
        Fighter foe = arena.foe(at.x, at.z + 6), friend = arena.friend(at.x + 1, at.z);
        arena.tick(40);
        assertTrue(foe.hits.isEmpty() && !rigs().isEmpty(), "friends do not set it off");
        foe.walking(0, -.12); arena.tick(50);
        assertEquals(power("tech_mine"), foe.taken(), .01);
        assertTrue(rigs().isEmpty());
        assertTrue(friend.hits.isEmpty());
    }
    private record V3(double x, double z) {}

    @Test void machinesShootWhomTheirOwnerFights() {
        Fighter near = arena.foe(3, 5), chosen = arena.foe(-5, 8);
        put("tech_turret", 1, 4); arena.tick(40);
        assertTrue(near.taken() > 0); assertEquals(0, chosen.taken(), "the nearest by itself");
        near.hits.clear(); arena.basic(chosen); arena.tick(40);
        assertTrue(chosen.taken() > 0); assertTrue(near.hits.isEmpty(), "then the one its owner hit");
    }

    @Test void twoEngineersKeepTheirGridsApart() {
        Fighter other = arena.friend(3, 0);
        Player second = (Player) other.body;
        arena.talents.getPlayerTalents(second).setTalentLevel("tech_turret", 1);
        put("tech_turret", 0, 4); arena.tick(1);
        other.at.setYaw(0); other.at.setPitch(22);
        assertTrue(arena.hub.cast(second, arena.tree.talent("tech_turret"), 1)); arena.tick(30);
        assertEquals(0, cables()); assertTrue(tech.cables(second).isEmpty());
        assertEquals(1, rigs().size()); assertEquals(1, tech.standing(second).size());
        arena.cast("tech_overload"); arena.tick(30);
        assertEquals(1, tech.standing(second).size(), "only his own go off");
        arena.hub.cancel(second); arena.tick(20);
        assertTrue(tech.standing(second).isEmpty());
        assertEquals(0, arena.recorder.models());
    }

    @Test void cancellingInTheMiddleOfAnOverloadLeavesNothing() {
        put("tech_turret", -2, 4); put("tech_turret", 2, 4); arena.cast("tech_drone"); arena.tick(25);
        Fighter foe = arena.foe(0, 5);
        arena.cast("tech_overload"); arena.tick(8);
        arena.hub.cancel(arena.player); foe.hits.clear(); arena.tick(60);
        assertTrue(foe.hits.isEmpty()); assertTrue(rigs().isEmpty()); assertEquals(0, cables());
        assertEquals(0, arena.recorder.models());
    }
}
