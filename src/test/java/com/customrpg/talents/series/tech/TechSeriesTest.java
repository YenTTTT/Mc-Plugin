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
        put("tech_turret", 0, 3); arena.tick(30);
        assertEquals(2, cables(), "the third in the middle joins them");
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

    @Test void theDomePushesEnemiesAndShieldsFriends() {
        Fighter foe = arena.foe(0, 3), friend = arena.friend(2, 0);
        assertTrue(arena.cast("tech_shield")); arena.tick(14);
        assertEquals(power("tech_shield"), foe.taken(), .01);
        assertTrue(foe.at.getZ() > 3.5, "pushed to " + foe.at.getZ());
        assertTrue(friend.absorption > 0 && arena.hero.absorption > 0, "both stand under it");
        assertTrue(friend.hits.isEmpty());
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

    private Fighter boss(double x, double z) { return arena.monster(org.bukkit.entity.Warden.class, org.bukkit.entity.EntityType.WARDEN, x, z); }

    // ---- the hook

    @Test void theHookPullsASmallEnemyAndLeavesItsCable() {
        Fighter foe = arena.foe(0, 14), friend = arena.friend(0, 6);
        arena.lookAt(foe);
        assertTrue(arena.cast("tech_hook")); arena.tick(24);
        assertTrue(foe.at.getZ() < 3.5, "it stands before the caster, at " + foe.at.getZ());
        assertEquals(0, arena.hero.at.getZ(), .01, "the caster has not moved");
        assertEquals(power("tech_hook") * .8, foe.taken(DamagePool.TALENT), .01, "caught, and arrived");
        assertEquals(1, cables()); assertNull(tech.gauge(arena.player), "a cable is no machine");
        arena.tick(130);
        assertTrue(foe.taken(DamagePool.PROC) > .3, "it keeps shocking: " + foe.taken(DamagePool.PROC));
        assertTrue(foe.taken() <= power("tech_hook") * 1.6 + .05, "in all " + foe.taken());
        assertEquals(0, cables()); assertEquals(0, arena.recorder.models());
        assertTrue(friend.hits.isEmpty());
    }

    @Test void theHeavierEndStays() {
        Fighter boss = boss(0, 14);
        arena.lookAt(boss);
        assertTrue(arena.cast("tech_hook")); arena.tick(24);
        assertEquals(14, boss.at.getZ(), .01);
        assertTrue(arena.hero.at.getZ() > 11.5 && arena.hero.at.getZ() < 13.2, "in front of it, at " + arena.hero.at.getZ());
        Fighter passing = arena.foe(0, 6); arena.tick(30);
        assertTrue(passing.taken(DamagePool.PROC) > 0, "the cable lies over the whole way");
        assertEquals(0, passing.taken(DamagePool.TALENT));

        Arena close = Arena.of(TalentBranch.TECH);
        Fighter giant = close.monster(org.bukkit.entity.Warden.class, org.bukkit.entity.EntityType.WARDEN, 0, 1.8);
        close.lookAt(giant); assertTrue(close.cast("tech_hook")); close.tick(24);
        assertEquals(0, close.hero.at.getZ(), .7, "there already");
        assertEquals(power("tech_hook") * .8, giant.taken(DamagePool.TALENT), .01, "and it costs nothing");
    }

    @Test void theHookCarriesToMachinesAndEdgesButNeverIntoAWall() {
        put("tech_turret", 0, 9); arena.tick(30);
        arena.look(0, Math.toDegrees(Math.atan2(1, 9)));
        assertTrue(arena.cast("tech_hook")); arena.tick(24);
        assertTrue(arena.hero.at.getZ() > 6.5 && arena.hero.at.getZ() < 8.5, "beside the turret, at " + arena.hero.at.getZ());

        Arena second = Arena.of(TalentBranch.TECH);
        second.wall(-8, 10, 8, 16, 3); second.look(0, -4);
        assertTrue(second.cast("tech_hook"));
        // Bodies of the arena fall through the tops of walls, so the moment of arrival counts.
        for (int i = 0; i < 40 && second.hero.at.getZ() < 10.2; i++) second.tick(1);
        assertTrue(second.hero.at.getZ() > 10.1 && second.hero.at.getY() > 66.7, "on the edge: " + second.hero.at);

        Arena high = Arena.of(TalentBranch.TECH);
        high.wall(-8, 10, 8, 16, 20); high.look(0, -30);
        assertTrue(high.cast("tech_hook")); double top = 0;
        for (int i = 0; i < 26; i++) { high.tick(1); top = Math.max(top, high.hero.at.getY()); }
        assertTrue(high.hero.at.getZ() > 8.5 && !high.player.collidesAt(high.hero.at), "at the wall, not in it: " + high.hero.at);
        assertTrue(top > 68, "pulled up it: " + top);

        Arena third = Arena.of(TalentBranch.TECH);
        third.look(0, -30);
        assertFalse(third.cast("tech_hook"), "nothing up there");
        third.look(0, 80);
        assertFalse(third.cast("tech_hook"), "its own feet");
    }

    @Test void aHookedEnemyBehindAWallIsLetGo() {
        Fighter foe = arena.foe(0, 14); arena.lookAt(foe);
        assertTrue(arena.cast("tech_hook"));
        arena.wall(-5, 6, 5, 6.5, 5); arena.tick(40);
        assertTrue(foe.hits.isEmpty()); assertEquals(14, foe.at.getZ(), .01);
        assertEquals(0, cables()); assertEquals(0, arena.recorder.models());
    }

    // ---- the walker

    private static final double LIMIT = 1.5;
    private List<String> ready() { return arena.hub.keys(arena.player).stream().filter(key -> key.left() == 0).map(com.customrpg.talents.runtime.TalentRuntime.Key::name).toList(); }
    private org.bukkit.event.entity.EntityDamageEvent struck(Fighter by) {
        var event = org.mockito.Mockito.mock(org.bukkit.event.entity.EntityDamageEvent.class); double[] amount = {10};
        org.mockito.Mockito.when(event.getDamage()).thenAnswer(call -> amount[0]);
        org.mockito.Mockito.doAnswer(call -> { amount[0] = call.getArgument(0); return null; }).when(event).setDamage(org.mockito.ArgumentMatchers.anyDouble());
        arena.hub.mitigate(event, arena.player, by == null ? null : by.body, 10);
        return event;
    }

    @Test void theWalkerLendsItsBodyAndTakesItBack() {
        assertNull(arena.hub.keys(arena.player));
        assertTrue(arena.cast("tech_mech")); arena.tick(5);
        assertEquals(1.3, arena.scale(), 1e-9);
        assertEquals(20, arena.hero.absorption, .5);
        assertTrue(ready().isEmpty(), "still being put together"); assertFalse(arena.press(0));
        arena.tick(17);
        assertEquals(List.of("飛彈", "鑽頭", "力場", "噴火"), ready());
        assertEquals(8, struck(null).getDamage(), .01, "20% less");
        assertTrue(tech.gauge(arena.player).contains("鐵偶機甲"));
        arena.tick(243);
        assertNull(arena.hub.keys(arena.player)); assertEquals(1, arena.scale(), 1e-9); assertEquals(0, arena.hero.absorption, .01);
        assertEquals(10, struck(null).getDamage(), .01);
        assertTrue(arena.hero.at.getY() > Arena.FLOOR + 1 && arena.hero.at.getZ() < -.5, "thrown up and out: " + arena.hero.at);
        arena.tick(60);
        assertFalse(arena.flying()); assertTrue(rigs().isEmpty()); assertEquals(0, arena.recorder.models());
    }

    @Test void theWalkerFindsRoomOrStaysSmall() {
        arena.wall(.36, -4, 3, 4, 5);
        assertTrue(arena.cast("tech_mech")); arena.tick(2);
        assertEquals(1.15, arena.scale(), 1e-9);
    }

    @Test void theGunFollowsTheCrosshair() {
        Fighter left = arena.foe(5, 9), right = arena.foe(-5, 9), friend = arena.friend(1, 3);
        arena.lookAt(left); arena.cast("tech_mech"); arena.tick(70);
        assertTrue(left.taken() > 0); assertEquals(0, right.taken());
        left.hits.clear(); arena.lookAt(right); arena.tick(40);
        assertTrue(right.taken() > 0); assertTrue(left.hits.size() <= 1, "one shot at most was still loaded");
        assertTrue(friend.hits.isEmpty());
    }

    /** Presses every key as soon as it works, aims at the first enemy, and says what the first enemy took. */
    private double fight(Fighter main) {
        for (int i = 0; i < 300; i++) {
            arena.lookAt(main);
            var keys = arena.hub.keys(arena.player);
            if (keys != null) for (int key = 0; key < 4; key++) if (keys.get(key).left() == 0 && (key != 1 || i % 2 == 0)) arena.press(key);
            arena.tick(1);
        }
        return main.taken(DamagePool.ULTIMATE);
    }
    @Test void aLoneBossIsWorthTheWholeUltimate() {
        Fighter boss = boss(0, 5);
        arena.lookAt(boss); arena.cast("tech_mech");
        double dealt = fight(boss), power = power("tech_mech");
        assertTrue(dealt > power * .8 && dealt <= power * LIMIT + .01, "dealt " + dealt);
    }
    @Test void aFastWalkerStillKeepsItsLastBlast() {
        for (int i = 0; i < 5; i++) put("tech_shield", 0, 1);
        arena.tick(30);
        Fighter boss = boss(0, 6);
        arena.lookAt(boss); arena.cast("tech_mech"); arena.tick(30);
        for (int i = 0; i < 3; i++) { arena.lookAt(boss); arena.cast("tech_gun"); arena.tick(5); }
        double dealt = fight(boss), power = power("tech_mech");
        assertTrue(dealt <= power * LIMIT + .01, "dealt " + dealt);
        assertEquals(power * .25, boss.hits.stream().filter(h -> h.pool() == DamagePool.ULTIMATE).toList().getLast().k(), .01, "the last blast is whole");
    }
    @Test void aGroupIsDrilledRocketedAndBurnt() {
        Fighter a = arena.foe(0, 5), b = arena.foe(1.6, 6), c = arena.foe(-1.6, 6.5), friend = arena.friend(.6, 5.5);
        arena.lookAt(a); arena.cast("tech_mech");
        fight(a);
        assertEquals(0, arena.rejectedModels, "all four keys at once find room on stage");
        for (Fighter foe : List.of(a, b, c)) assertTrue(foe.taken() > power("tech_mech") * .1 && foe.taken() <= power("tech_mech") * LIMIT + .01, "took " + foe.taken());
        assertTrue(friend.hits.isEmpty());
    }

    @Test void theDrillGoesThroughEverybody() {
        arena.cast("tech_mech"); arena.tick(24);
        Fighter one = arena.foe(0, 3), two = arena.foe(.5, 6);
        arena.look(0, 60);
        assertTrue(arena.press(1)); assertFalse(arena.press(1), "it cools down"); arena.tick(12);
        assertEquals(8, arena.hero.at.getZ(), .3);
        assertTrue(one.taken() > 0 && two.taken() > 0);
        arena.wall(-5, arena.hero.at.getZ() + .7, 5, 20, 5); arena.tick(80);
        arena.look(0, 0);
        assertFalse(arena.press(1), "no way"); assertEquals(0, arena.hub.keys(arena.player).get(1).left(), "and nothing is spent");
    }

    @Test void theFieldThrowsHitsBack() {
        arena.cast("tech_mech"); arena.tick(24);
        Fighter foe = arena.foe(6, -3), boss = boss(-6, -3);
        assertTrue(arena.press(2)); arena.tick(2);
        org.mockito.Mockito.verify(struck(foe)).setCancelled(true);
        assertEquals(3.2, struck(boss).getDamage(), .01, "a boss gets some of it through");
        arena.tick(3);
        assertTrue(foe.taken() > 0 && boss.taken() > 0);
        foe.hits.clear(); arena.tick(45); assertEquals(8, struck(foe).getDamage(), .01); arena.tick(2); assertTrue(foe.hits.isEmpty(), "two seconds, no longer");
    }

    @Test void theWalkerIsAMachineOfTheGrid() {
        put("tech_turret", 0, 4); arena.tick(20);
        arena.cast("tech_mech"); arena.tick(24);
        assertEquals(1, cables());
        Rig walker = rigs().getLast();
        assertEquals(Rig.Kind.WALKER, walker.kind); assertEquals(2, walker.grid);
        for (int i = 0; i < 3; i++) put("tech_turret", -3 + i * 2, 4);
        arena.tick(20);
        assertEquals(5, rigs().size(), "it takes no place: four turrets and the walker");
        arena.cast("tech_overload"); arena.tick(40);
        assertEquals(List.of(walker), rigs(), "the overload runs through it"); assertTrue(walker.hot, "and overclocks it");
        assertNotNull(arena.hub.keys(arena.player));
    }

    @Test void leavingEarlyLeavesABombBehind() {
        arena.cast("tech_mech"); arena.tick(30);
        assertFalse(arena.open("tech_mech"), "not by a double press");
        arena.tick(20);
        Fighter near = arena.foe(1, -2.5), friend = arena.friend(-1, 1);
        assertTrue(arena.again("tech_mech"));
        assertNull(arena.hub.keys(arena.player)); assertEquals(1, arena.scale(), 1e-9);
        arena.tick(Walker.EXIT - 1); assertTrue(near.hits.isEmpty());
        arena.tick(2); assertEquals(power("tech_mech") * .25, near.taken(), .01);
        assertTrue(friend.hits.isEmpty()); assertTrue(rigs().isEmpty());
        arena.tick(40); assertEquals(0, arena.recorder.models());
    }

    @Test void cancellingAWalkerReturnsEverythingAtOnce() {
        Fighter foe = arena.foe(0, 5); arena.lookAt(foe);
        arena.cast("tech_mech"); arena.tick(40); arena.press(0); arena.press(3); arena.tick(3);
        arena.hub.cancel(arena.player); foe.hits.clear();
        assertNull(arena.hub.keys(arena.player)); assertEquals(1, arena.scale(), 1e-9); assertEquals(0, arena.hero.absorption, .01);
        arena.tick(60);
        assertTrue(foe.hits.isEmpty()); assertTrue(rigs().isEmpty()); assertEquals(0, arena.recorder.models());
    }

    @Test void twoPilotsDoNotShareAWalker() {
        Fighter other = arena.friend(12, 0); Player second = (Player) other.body;
        arena.talents.getPlayerTalents(second).setTalentLevel("tech_mech", 1);
        arena.cast("tech_mech"); arena.tick(30);
        assertTrue(arena.hub.cast(second, arena.tree.talent("tech_mech"), 1)); arena.tick(25);
        assertTrue(arena.press(0) || arena.press(1));
        assertEquals(4, arena.hub.keys(second).stream().filter(key -> key.left() == 0).count(), "his keys are his own");
        arena.hub.cancel(second); arena.tick(2);
        assertNull(arena.hub.keys(second)); assertNotNull(arena.hub.keys(arena.player)); assertEquals(1.3, arena.scale(), 1e-9);
    }
}
