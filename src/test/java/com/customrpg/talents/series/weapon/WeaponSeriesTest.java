package com.customrpg.talents.series.weapon;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.talents.runtime.TalentRuntime;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class WeaponSeriesTest {
    private static final double LITTLE = 1e-6;
    private static Arena arena() { return Arena.of(TalentBranch.WEAPON); }
    private static String gauge(Arena arena) { return gauge(arena, arena.player); }
    private static String gauge(Arena arena, Player player) { return String.valueOf(arena.hub.of(TalentBranch.WEAPON).gauge(player)); }
    private static void unharmed(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }

    /** Skills are used one after another in a fight, and all of them share one stage. */
    @Test void aWholeFightFitsOnTheStage() {
        // Everything there was before the small skills, and what fits on five keys together with them.
        for (List<String> skills : List.of(List.of("weapon_recall", "weapon_hammer", "weapon_twin", "weapon_shield", "weapon_bolts", "weapon_axe", "weapon_spear"),
                List.of("weapon_recall", "weapon_borrow", "weapon_chain", "weapon_twin", "weapon_shield"), List.of("weapon_borrow", "weapon_ride", "weapon_hammer", "weapon_bolts", "weapon_spear"))) for (int crowd : new int[]{1, 4}) {
            Arena arena = arena();
            List<Fighter> foes = new ArrayList<>();
            for (int i = 0; i < crowd; i++) foes.add(arena.foe(i * 1.5 - crowd * .75 + .75, 4 + i % 2));
            Fighter foe = foes.getFirst();
            Map<String, Integer> ready = new HashMap<>(); Map<Integer, Integer> missing = new TreeMap<>(); Map<String, Integer> used = new TreeMap<>();
            for (int t = 0, next = 0; t < 600; t++) {
                arena.lookAt(foe);
                if (foe.at.distance(arena.hero.at) > 2.8) arena.hero.velocity.add(foe.at.toVector().subtract(arena.hero.at.toVector()).setY(0).normalize().multiply(.2));
                if (t % 12 == 0) arena.strike(foe);
                if (t % 20 == 10) strike(arena, foe);
                if (arena.open("weapon_shield") && t % 10 == 0) arena.again("weapon_shield");
                int out = gauge(arena).contains("兵器") ? Integer.parseInt(gauge(arena).replaceAll(".*兵器 (\\d).*", "$1")) : 0;
                if (t >= next) for (String id : java.util.stream.Stream.concat(java.util.stream.Stream.of("weapon_host"), skills.stream()).toList()) {
                    if (ready.getOrDefault(id, id.equals("weapon_host") ? 300 : 0) > t || id.equals("weapon_recall") && out < 4 || !arena.cast(id)) continue;
                    used.merge(id, 1, Integer::sum);
                    ready.put(id, t + (int) (arena.tree.talent(id).cooldown() * 20)); next = t + 15;
                    break;
                }
                int before = arena.rejectedModels;
                arena.tick(1);
                if (arena.rejectedModels > before) missing.put(t, arena.rejectedModels - before);
            }
            assertEquals(0, arena.refused, "every effect finds its place: " + skills);
            assertTrue(arena.rejectedModels < 500, arena.rejectedModels + " parts were missing in half a minute");
            unharmed(arena);
        }
    }
    private static void strike(Arena arena, Fighter attacker) {
        var event = org.mockito.Mockito.mock(org.bukkit.event.entity.EntityDamageEvent.class);
        org.mockito.Mockito.when(event.getDamage()).thenReturn(10.0);
        arena.hub.mitigate(event, arena.player, attacker.body, 10);
    }

    /** Effects follow anchors in the world, demonstrations follow them on a small stage. Both must work wherever that stage stands. */
    @Test void demonstrationsLookTheSameEverywhere() {
        Arena arena = arena();
        for (String id : arena.tree.talents().keySet()) {
            TalentRuntime.Preview here = arena.hub.preview(TalentBranch.WEAPON, id, 42), there = arena.hub.preview(TalentBranch.WEAPON, id, 42);
            assertNotNull(here, id);
            V far = new V(1000, 70, -500);
            VfxSheet.Recorder[] recorders = {new VfxSheet.Recorder(), new VfxSheet.Recorder()};
            VfxRuntime[] stages = {new VfxRuntime(recorders[0], VfxRuntime.Limits.defaults(), () -> 0), new VfxRuntime(recorders[1], VfxRuntime.Limits.defaults(), () -> 0)};
            assertNotNull(stages[0].play(id, new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, here.effect(), 42, false, 0, 2));
            assertNotNull(stages[1].play(id, new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), far, new V(1, 0, 0), 0, null), VfxRuntime.Mode.PREVIEW, there.effect(), 42, false, 0, 2));
            for (int t = 0; t < here.effect().duration(); t++) {
                stages[0].tick(); stages[1].tick();
                double[] near = reach(recorders[0].capture(List.of()), V.ZERO), away = reach(recorders[1].capture(List.of()), far);
                assertArrayEquals(near, away, 1e-3, id + " at tick " + t);
            }
            assertTrue(recorders[1].failures.isEmpty(), () -> String.valueOf(recorders[1].failures));
        }
    }
    private static double[] reach(VfxSheet.Frame frame, V from) { return frame.bodies().stream().mapToDouble(body -> body.at().sub(from).length()).sorted().toArray(); }

    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.WEAPON, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }
    private static double power(Arena arena, String id, int rank) { return arena.tree.talent(id).power(rank); }
    private static double value(Arena arena, String id, String key) { return arena.tree.talent(id).value(key, 3); }
    private static int standing(Arena arena, Player player) { String text = gauge(arena, player); return text.contains("兵器") ? Integer.parseInt(text.replaceAll(".*兵器 (\\d+).*", "$1")) : 0; }
    private static int standing(Arena arena) { return standing(arena, arena.player); }
    private static void use(Arena arena, String id, int ticks) { assertTrue(arena.cast(id), id); arena.tick(ticks); }

    @Test void everySkillLeavesItsWeaponButOnlySoMany() {
        Arena arena = beginner("weapon_spear");
        assertEquals(0, standing(arena));
        for (int i = 1; i <= 8; i++) { arena.look(i * 40, 0); use(arena, "weapon_spear", 15); assertEquals(Math.min(6, i), standing(arena)); }
        arena.tick(250);
        assertEquals(0, standing(arena), "their time is over");

        Arena full = arena();
        full.foe(0, 6);
        for (String id : List.of("weapon_spear", "weapon_axe", "weapon_bolts", "weapon_hammer")) { int before = standing(full); use(full, id, 55); assertEquals(before + 1, standing(full), id); }
        use(full, "weapon_twin", 100);
        assertEquals(6, standing(full), "two blades");
        full.hero.at.add(0, 0, -40); full.tick(2);
        assertEquals(0, standing(full), "weapons do not stay without their owner");
        unharmed(full);
    }

    @Test void theRecallIsWorthWhatStandsAndHowDifferentItIs() {
        Arena none = beginner("weapon_spear", "weapon_recall");
        assertFalse(none.cast("weapon_recall"), "nothing to call");

        for (int spears : new int[]{1, 3, 6}) {
            Arena arena = beginner("weapon_spear", "weapon_recall");
            for (int i = 0; i < spears; i++) use(arena, "weapon_spear", 15);
            Fighter foe = arena.foe(0, 4);
            foe.boss = true;
            use(arena, "weapon_recall", 60);
            assertEquals(power(arena, "weapon_recall", 1) * spears / 6, foe.taken(), LITTLE, spears + " spears");
            assertEquals(0, standing(arena));
        }
        // A seventh weapon in the rack is worth as much as each of the others.
        Arena rack = beginner("weapon_spear", "weapon_rack", "weapon_recall");
        for (int i = 0; i < 7; i++) use(rack, "weapon_spear", 15);
        assertEquals(7, standing(rack));
        Fighter struck = rack.foe(0, 4);
        struck.boss = true;
        use(rack, "weapon_recall", 60);
        assertEquals(power(rack, "weapon_recall", 1) * 7 / 6, struck.taken(), LITTLE, "seven spears");
        Arena mixed = beginner("weapon_spear", "weapon_axe", "weapon_recall");
        use(mixed, "weapon_spear", 40); use(mixed, "weapon_axe", 40);
        Fighter foe = mixed.foe(0, 1.8);
        use(mixed, "weapon_recall", 60);
        assertEquals(power(mixed, "weapon_recall", 1) * 2 / 6 * (1 + value(mixed, "weapon_recall", "variety")), foe.taken(), LITTLE, "two kinds");
        unharmed(mixed);
    }

    @Test void aSpearHurtsEverybodyInItsWayOnTheWayHome() {
        Arena arena = beginner("weapon_spear", "weapon_recall");
        use(arena, "weapon_spear", 15);
        Fighter far = arena.foe(0, 7), near = arena.foe(0, 3.5);
        use(arena, "weapon_recall", 60);
        assertEquals(power(arena, "weapon_recall", 1) / 6, far.taken(), LITTLE);
        assertEquals(far.taken(), near.taken(), LITTLE);
    }

    @Test void theBladesCutWhoeverStaysCloseAndAFullArmouryPaysOff() {
        Arena arena = arena().without("weapon_twin_reach");
        Fighter boss = arena.foe(0, 2), away = arena.foe(0, -6);
        boss.boss = true;
        use(arena, "weapon_twin", 100);
        double twin = power(arena, "weapon_twin", 3);
        assertTrue(boss.taken() > twin * .75 && boss.taken() <= twin + LITTLE, "blades " + boss.taken());
        assertEquals(0, away.taken(), LITTLE);

        use(arena, "weapon_host", 250);
        assertEquals(6, standing(arena));
        boss.hits.clear();
        arena.look(0, 0); use(arena, "weapon_recall", 80);
        double recall = power(arena, "weapon_recall", 3) * (1 + 5 * value(arena, "weapon_recall", "variety"));
        assertTrue(boss.taken() > recall * .7 && boss.taken() < recall * 1.2, "recall " + boss.taken() + " of " + recall);
    }

    @Test void ordinaryHitsWakeOneWeaponAtATime() {
        Arena arena = beginner("weapon_spear");
        Fighter foe = arena.foe(0, 8);
        arena.basic(foe); arena.tick(20);
        assertEquals(0, foe.taken(), LITTLE, "nothing stands there");
        use(arena, "weapon_spear", 20);
        foe.hits.clear();
        arena.basic(foe); arena.tick(2); arena.basic(foe); arena.tick(20);
        assertEquals(.07, foe.taken(), LITTLE, "a second hit in the same moment wakes nobody");
        arena.basic(foe); arena.tick(20);
        assertEquals(.14, foe.taken(), LITTLE);
        assertEquals(1, standing(arena), "it is still there");
        Fighter far = arena.foe(0, -6);
        arena.basic(far); arena.tick(20);
        assertEquals(0, far.taken(), LITTLE, "too far from any weapon");
    }

    @Test void wallsStopTheSpearButNotTheWayHome() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 7);
        arena.wall(-3, 5, 3, 6, 3);
        use(arena, "weapon_spear", 20);
        assertEquals(0, foe.taken(), LITTLE);
        assertEquals(1, standing(arena), "it sticks in the wall");

        Arena behind = arena();
        use(behind, "weapon_spear", 20);
        behind.wall(-3, 5, 3, 6, 3);
        use(behind, "weapon_recall", 80);
        // Home means that it circles its owner now and takes the next blow.
        assertEquals(10 * (1 - value(behind, "weapon_guard", "block")), blow(behind, behind.foe(0, 2)), LITTLE);
        unharmed(behind);
    }
    /** A weapon that is stopped by a town is lost; the others still come home. */
    @Test void aTownKeepsOneWeaponAndTheRestComesHome() {
        Arena arena = arena();
        use(arena, "weapon_spear", 20); arena.look(90, 0); use(arena, "weapon_spear", 20);
        var towns = org.mockito.Mockito.mock(com.customrpg.managers.ProtectionAreaManager.class);
        org.mockito.Mockito.when(towns.isInProtectedArea2D(org.mockito.ArgumentMatchers.any())).thenAnswer(call -> { double z = call.<org.bukkit.Location>getArgument(0).getZ(); return z > 3 && z < 7; });
        org.mockito.Mockito.when(arena.plugin.getProtectionAreaManager()).thenReturn(towns);
        use(arena, "weapon_recall", 60);
        Fighter foe = arena.foe(0, 2);
        assertTrue(blow(arena, foe) < 10); arena.tick(20);
        assertEquals(10, blow(arena, foe), LITTLE, "only one came back");
    }
    private static double blow(Arena arena, Fighter attacker) {
        var event = org.mockito.Mockito.mock(org.bukkit.event.entity.EntityDamageEvent.class);
        double[] damage = {10};
        org.mockito.Mockito.when(event.getDamage()).thenAnswer(call -> damage[0]);
        org.mockito.Mockito.doAnswer(call -> damage[0] = call.getArgument(0)).when(event).setDamage(org.mockito.ArgumentMatchers.anyDouble());
        arena.hub.mitigate(event, arena.player, attacker.body, 10);
        return damage[0];
    }

    @Test void everyGuardTakesOneBlowAndAnswersIt() {
        Arena arena = arena();
        use(arena, "weapon_spear", 20); use(arena, "weapon_axe", 40);
        use(arena, "weapon_recall", 50);
        Fighter foe = arena.foe(0, 2), archer = arena.foe(0, 14);
        double kept = 10 * (1 - value(arena, "weapon_guard", "block"));
        assertEquals(kept, blow(arena, foe), LITTLE);
        assertEquals(10, blow(arena, foe), LITTLE, "the next one needs a moment");
        arena.tick(20);
        assertEquals(.1, foe.taken(), LITTLE);
        assertEquals(kept, blow(arena, archer), LITTLE);
        arena.tick(20);
        assertEquals(0, archer.taken(), LITTLE, "nobody is stabbed from afar");
        assertEquals(10, blow(arena, foe), LITTLE, "both have done their duty");
    }

    @Test void changingWeaponsBuildsTheRhythm() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 4);
        double bonus = value(arena, "weapon_rhythm", "bonus"), spear = power(arena, "weapon_spear", 3);
        use(arena, "weapon_spear", 20);
        assertEquals(spear, foe.taken(), LITTLE);
        assertFalse(gauge(arena).contains("節奏"));
        use(arena, "weapon_axe", 30);
        assertTrue(gauge(arena).contains("節奏 1"));
        foe.hits.clear(); foe.at.set(0, 64, 4);
        use(arena, "weapon_spear", 20);
        assertEquals(spear * (1 + 2 * bonus), foe.taken(), LITTLE);
        use(arena, "weapon_spear", 20);
        assertFalse(gauge(arena).contains("節奏"), "the same weapon twice is no rhythm");
    }

    @Test void theShieldCoversFriendsAndTakesWeaponsAlong() {
        Arena arena = arena().without("weapon_shield_bounce");
        Fighter friend = arena.friend(1.5, -1), foe = arena.foe(0, 5);
        use(arena, "weapon_axe", 40);
        foe.hits.clear();
        use(arena, "weapon_shield", 15);
        assertTrue(arena.hero.absorption > 0 && friend.absorption > 0);
        assertTrue(arena.open("weapon_shield"));
        double before = foe.at.getZ();
        assertTrue(arena.again("weapon_shield")); arena.tick(40);
        assertFalse(arena.open("weapon_shield"));
        assertEquals(power(arena, "weapon_shield", 3) * (1 + value(arena, "weapon_rhythm", "bonus")), foe.taken(), LITTLE);
        assertTrue(foe.at.getZ() > before + 1, "thrown ahead");
        assertEquals(2, standing(arena));
        // The axe bit the ground three blocks ahead; now it stands next to the shield, out of reach of a hit near the owner.
        Fighter near = arena.foe(0, 1);
        near.at.set(0, 64, -1); arena.basic(near); arena.tick(20);
        assertEquals(0, near.taken(), LITTLE);
        unharmed(arena);
    }

    // ---- the sickle on its chain

    private static double level(Fighter a, Fighter b) { return a.at.toVector().subtract(b.at.toVector()).setY(0).length(); }
    /** Nothing may cut through what the owner sees right before the eyes. */
    private static void clearOfTheEyes(Arena arena, String what) {
        var frame = arena.frames.getLast();
        var eye = arena.hero.at.toVector().add(new org.bukkit.util.Vector(0, 1.62, 0));
        for (var body : frame.bodies()) for (double along = -.5; along <= .5; along += .125) {
            V at = body.at().add(body.rotation().rotate(new V(0, body.scale().y() * along, 0)));
            var to = new org.bukkit.util.Vector(at.x(), at.y(), at.z()).subtract(eye);
            if (to.length() < .55 && to.angle(arena.hero.at.getDirection()) < Math.toRadians(40)) fail(what + ", tick " + arena.now() + ": " + body.look().id() + " is " + to + " from the eye");
        }
    }

    @Test void theChainBringsTheLightOnesAndTakesYouToTheHeavyOnes() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 11), aside = arena.foe(5, 11);
        use(arena, "weapon_chain", 40);
        assertEquals(power(arena, "weapon_chain", 3), foe.taken(), LITTLE);
        assertTrue(level(foe, arena.hero) < 2.6 && foe.at.getZ() > 1, "at the feet, not behind them: " + foe.at);
        assertEquals(0, arena.hero.at.getZ(), .01); assertEquals(0, aside.taken(), LITTLE);
        assertEquals(1, standing(arena));

        Arena heavy = arena();
        Fighter boss = boss(heavy, 0, 11);
        use(heavy, "weapon_chain", 40);
        assertEquals(power(heavy, "weapon_chain", 3), boss.taken(), LITTLE);
        assertEquals(11, boss.at.getZ(), .01); assertTrue(level(boss, heavy.hero) < 2.6, "he comes to it: " + heavy.hero.at);
        unharmed(arena); unharmed(heavy);
    }

    @Test void theSickleIsAKindOfItsOwnAndTripsOnItsWayHome() {
        Arena arena = beginner("weapon_spear", "weapon_chain", "weapon_recall");
        use(arena, "weapon_spear", 20); use(arena, "weapon_chain", 40);
        assertEquals(2, standing(arena), "it also stands where it hit nobody");
        Fighter foe = arena.foe(0, 4);
        use(arena, "weapon_recall", 12);
        int[] slow = {0};
        for (int t = 0; t < 50; t++) { arena.tick(1); if (arena.hub.controls().slowed(foe.body) > 0) slow[0]++; }
        assertEquals(power(arena, "weapon_recall", 1) * 2 / 6 * (1 + value(arena, "weapon_recall", "variety")), foe.taken(), LITTLE);
        assertTrue(slow[0] > 0, "tripped");
        assertEquals(0, standing(arena));
        unharmed(arena);
    }

    // ---- the borrowed weapon

    /** Which skill leaves which weapon at the hand; the first one is what comes when none was used yet. */
    private static final Map<String, String> LENT = Map.of("", "長槍", "weapon_axe", "巨斧", "weapon_twin", "雙刃", "weapon_bolts", "連弩", "weapon_shield", "塔盾", "weapon_hammer", "戰錘", "weapon_chain", "鎖鐮", "weapon_ride", "巨劍");
    /** The weapon has been used long ago, nothing of it stands any more. */
    private static Arena lent(String skill) {
        Arena arena = arena().without("weapon_rhythm");
        if (!skill.isEmpty()) { use(arena, skill, 1); arena.tick(460); arena.hero.at.set(0, Arena.FLOOR, 0); arena.look(0, 0); arena.hero.velocity.zero(); }
        assertEquals(0, standing(arena), skill);
        use(arena, "weapon_borrow", 10);
        return arena;
    }

    @Test void everyBorrowedWeaponIsWorthTheSameAgainstOne() {
        for (var kind : LENT.entrySet()) {
            Arena arena = lent(kind.getKey());
            Fighter foe = boss(arena, 0, 2.5);
            assertTrue(gauge(arena).contains("借" + kind.getValue() + " §f6 下"), gauge(arena));
            arena.keepFrames = true;
            for (int i = 0; i < 9; i++) {
                if (i == 1) assertTrue(gauge(arena).contains("§f5 下"), gauge(arena));
                arena.basic(foe);
                for (int t = 0; t < 12; t++) { arena.tick(1); clearOfTheEyes(arena, kind.getValue()); }
            }
            assertEquals(power(arena, "weapon_borrow", 3), foe.taken() - standingBites(foe), .02, kind.getValue());
            assertFalse(gauge(arena).contains("借"), "six hits and no more");
            assertEquals(1, standing(arena), kind.getValue() + " stays where it struck last");
            unharmed(arena);
        }
    }
    /** What the weapon did after it stood in the ground again. */
    private static double standingBites(Fighter foe) { return foe.hits.stream().mapToDouble(Arena.Hit::k).filter(k -> Math.abs(k - .07) < LITTLE).sum(); }

    @Test void everyBorrowedWeaponHasItsTrick() {
        Arena spear = lent("");
        Fighter front = boss(spear, 0, 2.5), behind = boss(spear, 0, 5.5), beside = boss(spear, 2, 2.5);
        spear.basic(front); spear.tick(12);
        assertTrue(behind.taken() > 0); assertEquals(0, beside.taken(), LITTLE);

        Arena axe = lent("weapon_axe");
        front = boss(axe, 0, 2.5); behind = boss(axe, 0, 5.5); beside = boss(axe, 2, 2.5);
        axe.basic(front); axe.tick(12);
        assertTrue(beside.taken() > 0); assertEquals(0, behind.taken(), LITTLE);

        Arena bow = lent("weapon_bolts");
        front = boss(bow, 0, 2.5); behind = boss(bow, 3, 9);
        bow.basic(front); bow.tick(12);
        assertEquals(0, front.taken(), LITTLE); assertEquals(power(bow, "weapon_borrow", 3) / 6, behind.taken(), LITTLE);

        Arena blades = lent("weapon_twin");
        front = boss(blades, 0, 2.5);
        blades.basic(front); blades.tick(12);
        assertEquals(2, front.hits.size());

        Arena shield = lent("weapon_shield");
        shield.hero.absorption = 0; front = boss(shield, 0, 2.5);
        shield.basic(front); shield.tick(12);
        assertEquals(shield.hero.maxHealth * value(shield, "weapon_borrow", "guard"), shield.hero.absorption, .01);

        Arena hammer = lent("weapon_hammer");
        Fighter small = hammer.foe(0, 2.5);
        hammer.basic(small); hammer.tick(9);
        assertFalse(hammer.hub.controls().held(small.body), "the first only hurts");
        hammer.basic(small); hammer.tick(9);
        assertTrue(hammer.hub.controls().held(small.body), "the second rings");

        Arena sickle = lent("weapon_chain");
        front = boss(sickle, 0, 2.5); small = sickle.foe(3, 5.5);
        double before = level(small, sickle.hero);
        sickle.basic(front); sickle.tick(14);
        assertTrue(small.taken() > 0 && level(small, sickle.hero) < before - .5, "dragged closer: " + level(small, sickle.hero));
        for (Arena arena : List.of(spear, axe, bow, blades, shield, hammer, sickle)) unharmed(arena);
    }

    @Test void anotherWeaponChangesTheRestAndTimeEndsTheLoan() {
        Arena arena = lent("");
        Fighter foe = boss(arena, 0, 2.5);
        arena.basic(foe); arena.tick(2); arena.basic(foe); arena.tick(12);
        assertTrue(gauge(arena).contains("借長槍 §f5 下"), "two blows in one moment are one: " + gauge(arena));
        use(arena, "weapon_axe", 40);
        assertTrue(gauge(arena).contains("借巨斧 §f5 下"), gauge(arena));
        arena.tick(160);
        assertFalse(gauge(arena).contains("借"));
        arena.tick(240); foe.hits.clear();
        arena.basic(foe); arena.tick(12);
        assertEquals(0, foe.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void aLoanGoesOnDuringTheHost() {
        Arena arena = lent("");
        Fighter foe = boss(arena, 0, 3);
        host(arena);
        assertTrue(gauge(arena).contains("隨行") && gauge(arena).contains("借長槍"), gauge(arena));
        for (int i = 0; i < 6; i++) { arena.strike(foe); arena.tick(12); }
        arena.tick(6);
        assertFalse(gauge(arena).contains("借")); assertTrue(gauge(arena).contains("隨行"), "nothing broke it off");
        assertEquals(power(arena, "weapon_borrow", 3), foe.taken(com.customrpg.balance.DamagePool.PROC), .02);
        unharmed(arena);
    }

    // ---- the ride

    private static double high(Arena arena) { return arena.hero.at.getY() - Arena.FLOOR; }
    private static void grounded(Arena arena, String why) { assertFalse(arena.flying(), why); assertFalse(arena.player.isFlying(), why); assertFalse(gauge(arena).contains("御劍"), why); assertFalse(arena.open("weapon_ride"), why); }

    @Test void theRideCarriesUpToItsHeightAndGivesTheFlightBack() {
        Arena arena = arena();
        arena.look(0, -60); assertTrue(arena.cast("weapon_ride"));
        double most = 0;
        arena.keepFrames = true;
        for (int t = 0; t < 50; t++) { arena.tick(1); most = Math.max(most, high(arena)); clearOfTheEyes(arena, "the ride"); if (t == 20) { assertTrue(arena.flying()); assertTrue(gauge(arena).contains("御劍")); arena.look(90, 0); } }
        assertTrue(most > 4 && most < value(arena, "weapon_ride", "height") + .8, "height " + most);
        assertTrue(arena.hero.at.getX() < -10, "it turns where he looks: " + arena.hero.at);
        arena.tick(30);
        grounded(arena, "the time is over");
        assertEquals(1, standing(arena));

        for (String end : List.of("crouch", "key", "cancel", "axe")) {
            Arena other = arena();
            
            other.look(0, -20); use(other, "weapon_ride", 25);
            assertTrue(other.flying());
            switch (end) {
                case "crouch" -> other.crouch(true); case "key" -> assertTrue(other.again("weapon_ride")); case "cancel" -> other.hub.cancel(other.player);
                default -> { other.look(0, 5); assertTrue(other.cast("weapon_axe")); assertTrue(other.flying(), "other skills go well with it"); other.crouch(true); }
            }
            other.tick(2);
            grounded(other, end);
            unharmed(other);
        }
    }

    @Test void theRideCutsOnceAndTheSwordDoesTheRest() {
        Arena arena = arena();
        Fighter foe = boss(arena, 0, 5), second = boss(arena, 0, 22);
        use(arena, "weapon_ride", 24);
        double power = power(arena, "weapon_ride", 3);
        assertEquals(power / 2, foe.taken(), LITTLE, "brushed once"); assertEquals(1, foe.hits.size());
        arena.look(180, 10); arena.tick(3); arena.lookAt(foe);
        assertTrue(arena.again("weapon_ride")); arena.tick(30);
        assertEquals(power, foe.taken(), LITTLE, "and the sword is the other half");
        assertEquals(0, second.taken(), LITTLE); assertEquals(1, standing(arena));
        unharmed(arena);
    }

    @Test void aWallEndsTheRideAndKeepsTheSword() {
        Arena arena = arena();
        Fighter foe = boss(arena, 0, 14);
        arena.wall(-4, 9, 4, 10, 12);
        arena.look(0, -10); use(arena, "weapon_ride", 40);
        grounded(arena, "the wall");
        assertTrue(arena.hero.at.getZ() < 9 && arena.hero.at.getZ() > 4, "in front of it: " + arena.hero.at);
        assertEquals(1, standing(arena)); assertEquals(0, foe.taken(), LITTLE);
        // A step is no wall.
        Arena step = arena();
        step.wall(-4, 5, 4, 30, 1);
        use(step, "weapon_ride", 35);
        assertTrue(step.flying()); assertTrue(step.hero.at.getZ() > 7 && high(step) >= 1, "over the step: " + step.hero.at);
        unharmed(arena); unharmed(step);
    }

    @Test void standingWeaponsRideAlongAndStandWhereHeJumpsOff() {
        Arena arena = arena();
        use(arena, "weapon_axe", 40); use(arena, "weapon_spear", 20);
        assertEquals(2, standing(arena));
        use(arena, "weapon_ride", 40);
        assertTrue(standing(arena) < 2, "at least the axe came along");
        arena.crouch(true); arena.tick(30);
        assertEquals(3, standing(arena));
        Fighter foe = arena.foe(0, arena.hero.at.getZ() + 2);
        arena.basic(foe); arena.tick(20);
        assertTrue(foe.taken() > 0, "they stand around him");
        unharmed(arena);

        Arena broken = arena();
        use(broken, "weapon_axe", 40); use(broken, "weapon_ride", 25);
        broken.hub.cancel(broken.player); broken.tick(30);
        assertEquals(0, standing(broken)); assertEquals(0, broken.vfx.stats().active());
    }

    @Test void theHostFollowsTheRider() {
        Arena arena = host(arena());
        Fighter foe = boss(arena, 0, 14);
        use(arena, "weapon_ride", 10);
        assertTrue(gauge(arena).contains("隨行") && gauge(arena).contains("御劍"), gauge(arena));
        swing(arena, 2, 12);
        assertTrue(foe.taken(com.customrpg.balance.DamagePool.ULTIMATE) > 0);
        arena.tick(40);
        grounded(arena, "the ride is over"); assertTrue(gauge(arena).contains("隨行"));
        unharmed(arena);
    }

    @Test void twoRidersDoNotTakeEachOthersThings() {
        Arena arena = arena();
        Fighter other = arena.friend(6, 0);
        Player second = (Player) other.body;
        for (String id : List.of("weapon_ride", "weapon_borrow", "weapon_axe")) arena.talents.getPlayerTalents(second).setTalentLevel(id, 1);
        assertTrue(arena.hub.cast(second, arena.tree.talent("weapon_axe"), 1)); arena.tick(40);
        other.at.setYaw(180); assertTrue(arena.hub.cast(second, arena.tree.talent("weapon_borrow"), 1));
        assertTrue(arena.hub.cast(second, arena.tree.talent("weapon_ride"), 1));
        arena.look(-65, 0); use(arena, "weapon_ride", 15); use(arena, "weapon_borrow", 4);
        assertEquals(1, standing(arena, second), "he flew past, but it is not his");
        arena.basic(boss(arena, arena.hero.at.getX(), arena.hero.at.getZ() + 2)); arena.tick(1);
        assertTrue(gauge(arena, second).contains("借巨劍 §f6"), gauge(arena, second)); assertTrue(gauge(arena).contains("借巨劍 §f5"), gauge(arena));
        arena.hub.cancel(arena.player);
        assertFalse(arena.flying()); assertTrue(gauge(arena, second).contains("御劍")); assertTrue(gauge(arena, second).contains("借巨劍"));
        assertTrue(second.getAllowFlight());
        unharmed(arena);
    }

    // ---- old skills played another way

    @Test void theSpearCanBeFollowed() {
        Arena arena = arena();
        Fighter foe = boss(arena, .4, 9), late = boss(arena, 0, 3);
        arena.look(-7, 0); use(arena, "weapon_spear", 14);
        double spear = power(arena, "weapon_spear", 3), share = value(arena, "weapon_spear_leap", "share");
        double first = foe.taken(); assertTrue(first > 0);
        late.hits.clear();
        assertTrue(arena.again("weapon_spear"));
        arena.keepFrames = true;
        for (int t = 0; t < 45; t++) { arena.tick(1); clearOfTheEyes(arena, "the leap"); }
        assertTrue(arena.hero.at.getZ() > 5, "he stands where it stood: " + arena.hero.at);
        assertTrue(foe.taken() > first && foe.taken() - first <= spear * share + LITTLE, "once around: " + (foe.taken() - first));
        assertEquals(1, standing(arena), "it is in the ground again");
        assertFalse(arena.open("weapon_spear"), "one leap a throw");
        unharmed(arena);

        Arena slow = arena();
        use(slow, "weapon_spear", 14); assertTrue(slow.open("weapon_spear"));
        slow.tick(60); assertFalse(slow.open("weapon_spear"));
        Arena recalled = arena();
        use(recalled, "weapon_spear", 14); use(recalled, "weapon_recall", 3);
        assertFalse(recalled.open("weapon_spear"), "it flies home");
        Arena without = arena().without("weapon_spear_leap");
        use(without, "weapon_spear", 14); assertFalse(without.open("weapon_spear"));
    }

    @Test void theShieldGoesFromOneToTheNext() {
        double one = 0;
        for (int crowd : new int[]{0, 1, 5}) {
            Arena arena = arena();
            List<Fighter> foes = new ArrayList<>();
            for (int i = 0; i < crowd; i++) foes.add(boss(arena, (i % 2 == 0 ? 1 : -1) * i * .9, 7 + i * .7));
            use(arena, "weapon_shield", 15); assertTrue(arena.again("weapon_shield")); arena.tick(60);
            assertEquals(1, standing(arena), crowd + " enemies");
            double bounce = power(arena, "weapon_shield", 3) * value(arena, "weapon_shield_bounce", "share");
            long struck = foes.stream().filter(foe -> foe.hits.stream().anyMatch(hit -> Math.abs(hit.k() - bounce) < LITTLE)).count();
            assertEquals(Math.min(crowd, (int) value(arena, "weapon_shield_bounce", "times")), struck, crowd + " enemies");
            for (Fighter foe : foes) assertTrue(foe.hits.stream().filter(hit -> Math.abs(hit.k() - bounce) < LITTLE).count() <= 1, "nobody twice");
            if (crowd == 1) one = foes.getFirst().taken();
            unharmed(arena);
        }
        assertTrue(one <= power(arena(), "weapon_shield", 3) * 1.25 + LITTLE, "against one " + one);
    }

    @Test void crouchingLetsTheBladesOut() {
        double[] near = new double[2], far = new double[2];
        for (int i = 0; i < 2; i++) {
            Arena arena = arena();
            Fighter close = boss(arena, 0, 2), away = boss(arena, 4.4, 0);
            if (i == 1) arena.crouch(true);
            use(arena, "weapon_twin", 100);
            near[i] = close.taken(); far[i] = away.taken();
            unharmed(arena);
        }
        double twin = power(arena(), "weapon_twin", 3);
        assertEquals(0, far[0], LITTLE); assertTrue(far[1] > 0, "crouching reaches farther");
        assertTrue(near[0] > near[1], "standing turns faster: " + near[0] + " and " + near[1]);
        assertTrue(near[0] <= twin * 1.25 + LITTLE, near[0] + " of " + twin);
    }

    /** The great sword and the sickle have no place on the wheel. */
    @Test void theHostLeavesTheNewWeaponsStanding() {
        Arena arena = arena();
        use(arena, "weapon_chain", 40); arena.look(90, 0); use(arena, "weapon_spear", 20);
        host(arena);
        assertEquals(1, standing(arena));
        swing(arena, 1, 5);
        assertTrue(gauge(arena).contains("/6"), gauge(arena));
        unharmed(arena);
    }

    /** A woken hammer turns over; when it stands before its owner it must not do so through the eyes. */
    @Test void aWokenWeaponMindsTheEyes() {
        Arena arena = arena();
        Fighter foe = boss(arena, 0, 2.8);
        use(arena, "weapon_hammer", 36);
        arena.keepFrames = true;
        for (int t = 0; t < 40; t++) { arena.lookAt(foe); if (t % 20 == 0) arena.basic(foe); arena.tick(1); clearOfTheEyes(arena, "the hammer"); }
    }

    // ---- the host

    private static final double HOST = 5.6;
    private static final List<String> TURNS = List.of("長槍", "巨斧", "雙刃", "連弩", "戰錘", "塔盾");
    /** The six have risen and wait for the first swing. */
    private static Arena host(Arena arena) { use(arena, "weapon_host", 14); return arena; }
    private static void swing(Arena arena, int times, int gap) { for (int i = 0; i < times; i++) { arena.swing(); arena.tick(gap); } }
    private static Fighter boss(Arena arena, double x, double z) { Fighter foe = arena.foe(x, z); foe.boss = true; return foe; }

    @Test void sixWeaponsAnswerOneByOneAndThenAllAtOnce() {
        Arena arena = host(arena());
        Fighter foe = boss(arena, 0, 4);
        int[] blows = {1, 1, 2, 3, 1, 1};
        for (int i = 0; i < 6; i++) {
            assertTrue(gauge(arena).contains("下一把：" + TURNS.get(i) + " §7" + i + "/6"), gauge(arena));
            foe.hits.clear(); arena.lookAt(foe);
            arena.strike(foe); arena.tick(13);
            assertEquals(blows[i], foe.hits.size(), TURNS.get(i));
            // The first swing was saved up while they rose.
            assertEquals(HOST * (i == 0 ? 14 : 13) / 200 * .6, foe.taken(), LITTLE, TURNS.get(i));
        }
        assertTrue(gauge(arena).contains("合擊"), gauge(arena));
        foe.hits.clear();
        arena.strike(foe); arena.tick(13);
        assertEquals(1, foe.hits.size(), "one moment");
        assertEquals(HOST * (.4 * (14 + 5 * 13) + 13) / 200, foe.taken(), LITTLE);
        assertTrue(gauge(arena).contains("長槍 §70/6"), "the wheel begins again");
        unharmed(arena);
    }

    @Test void everyPaceEarnsTheSame() {
        for (int gap : new int[]{1, 8, 12, 25}) {
            Arena arena = arena();
            Fighter foe = boss(arena, 0, 4);
            use(arena, "weapon_host", 1);
            for (int t = 0; t < 280; t++) { arena.lookAt(foe); if (t % gap == 0) arena.strike(foe); arena.tick(1); }
            double taken = foe.taken(com.customrpg.balance.DamagePool.ULTIMATE);
            assertTrue(taken > HOST * .85 && taken < HOST * 1.1, "every " + gap + " ticks: " + taken);
        }
    }

    /** The straight way home leads through the eyes of the owner, and so would the shaft of the hammer, which is longer than a sword reaches. */
    @Test void theHostFliesAroundItsOwner() {
        for (double far : new double[]{2.5, 6, 14}) {
            Arena arena = host(arena());
            Fighter foe = boss(arena, 0, far);
            arena.keepFrames = true;
            var eye = arena.hero.at.toVector().setY(Arena.FLOOR + 1.62);
            for (int t = 0; t < 230; t++) {
                arena.lookAt(foe); if (t % 9 == 0) arena.strike(foe); arena.tick(1);
                for (var body : arena.frames.getLast().bodies()) for (double along = -.5; along <= .5; along += .125) {
                    var at = body.at().add(body.rotation().rotate(new com.customrpg.vfx.VfxMath.V(0, body.scale().y() * along, 0)));
                    var to = new org.bukkit.util.Vector(at.x(), at.y(), at.z()).subtract(eye);
                    if (to.length() < .9 && to.angle(arena.hero.at.getDirection()) < Math.toRadians(45)) fail("enemy at " + far + ", tick " + t + ": " + body.look().id() + " is " + to + " from the eye");
                }
            }
        }
    }

    @Test void aSwingAndItsHitAreOneBlowAndAnArrowIsOneToo() {
        Arena arena = host(arena());
        Fighter foe = boss(arena, 0, 4);
        arena.swing(); arena.basic(foe); arena.tick(3); arena.swing(); arena.tick(4);
        assertTrue(gauge(arena).contains("1/6"), gauge(arena));
        arena.tick(4);
        for (TalentRuntime runtime : arena.hub.all()) for (int i = 0; i < 3; i++) runtime.shot(arena.player, org.mockito.Mockito.mock(org.bukkit.entity.Arrow.class));
        arena.tick(1);
        assertTrue(gauge(arena).contains("2/6"), gauge(arena));
    }

    @Test void theCrosshairChoosesAndWithoutAnEnemyNothingIsLost() {
        Arena arena = host(arena());
        swing(arena, 4, 10);
        assertTrue(gauge(arena).contains("長槍 §70/6"), "the air takes no turn");
        Fighter near = arena.foe(2, 0), far = arena.foe(0, 12), away = arena.foe(0, -19);
        arena.lookAt(far); swing(arena, 1, 14);
        assertTrue(far.taken() > 0); assertEquals(0, near.taken(), LITTLE);
        arena.look(180, -60); swing(arena, 1, 14);
        assertTrue(near.taken() > 0, "nobody in sight, so the nearest"); assertEquals(0, away.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void theSpearPiercesALineAndTheBoltsSpread() {
        Arena arena = host(arena());
        Fighter first = arena.foe(0, 4), second = arena.foe(0, 7), third = arena.foe(0, 10), aside = arena.foe(5, 5);
        arena.lookAt(first); swing(arena, 1, 12);
        assertTrue(first.taken() > 0); assertEquals(first.taken(), second.taken(), LITTLE); assertEquals(first.taken(), third.taken(), LITTLE);
        assertEquals(0, aside.taken(), LITTLE);
        swing(arena, 2, 14);
        List.of(first, second, third, aside).forEach(foe -> foe.hits.clear());
        arena.lookAt(first); swing(arena, 1, 14);
        assertEquals(3, java.util.stream.Stream.of(first, second, third, aside).filter(foe -> foe.hits.size() == 1).count(), "three bolts, three enemies");
    }

    @Test void theShieldTakesHalfOfOneBlow() {
        Arena arena = arena(); host(arena);
        Fighter foe = boss(arena, 0, 4);
        swing(arena, 5, 12);
        assertEquals(10, blow(arena, foe), LITTLE, "it hangs on the wheel");
        swing(arena, 1, 12);
        assertTrue(gauge(arena).contains("盾"));
        assertEquals(5, blow(arena, foe), LITTLE);
        assertEquals(10, blow(arena, foe), LITTLE, "only once");

        Arena late = host(arena());
        Fighter slow = boss(late, 0, 4);
        swing(late, 6, 12); late.tick(60);
        assertEquals(10, blow(late, slow), LITTLE, "it does not wait for ever");
        unharmed(arena);
    }

    @Test void theKeyCallsForTheStrikeOfAllBeforeItsTime() {
        Arena arena = host(arena());
        Fighter foe = boss(arena, 0, 4);
        swing(arena, 1, 12); foe.hits.clear();
        assertTrue(arena.again("weapon_host")); arena.tick(13);
        assertEquals(0, foe.taken(), LITTLE, "one weapon is no company");
        assertTrue(arena.open("weapon_host"));
        swing(arena, 2, 12); foe.hits.clear();
        assertTrue(arena.again("weapon_host"));
        assertTrue(arena.open("weapon_host"), "the key stays taken"); arena.again("weapon_host");
        arena.tick(14);
        assertEquals(1, foe.hits.size());
        double saved = HOST * .4 * (14 + 25 + 12) / 200;
        assertEquals(saved * .66, foe.taken(), .02);
        assertTrue(gauge(arena).contains("長槍 §70/6"));
        unharmed(arena);
    }

    @Test void aKeyPressedWhileTheWeaponsAreBusyIsNotForgotten() {
        Arena arena = host(arena());
        Fighter foe = boss(arena, 0, 4);
        swing(arena, 2, 9); arena.swing(); arena.tick(2); foe.hits.clear();
        assertTrue(arena.again("weapon_host"));
        for (int i = 0; i < 20; i++) { arena.swing(); arena.tick(1); }
        assertTrue(foe.hits.stream().anyMatch(hit -> hit.k() > HOST * .4 * 20 / 200 * .66), String.valueOf(foe.hits));
        assertTrue(gauge(arena).contains("1/6"), gauge(arena));
        unharmed(arena);
    }

    @Test void aStrikeThatComesTooLateIsSavedForTheNextEnemy() {
        Arena arena = host(arena());
        Fighter foe = boss(arena, 0, 4);
        swing(arena, 2, 12); assertTrue(arena.again("weapon_host")); arena.tick(3);
        arena.kill(foe); arena.tick(12);
        Fighter next = boss(arena, 0, 4);
        swing(arena, 1, 12); next.hits.clear(); swing(arena, 1, 12); next.hits.clear();
        arena.again("weapon_host"); arena.tick(14);
        assertTrue(next.taken() > HOST * .4 * (12 + 12 + 24 * .66) / 200 * .66, "" + next.taken());
        unharmed(arena);
    }

    @Test void whatStandsJoinsAndInTheEndAllSixStand() {
        Arena arena = arena();
        Fighter foe = boss(arena, 0, 6);
        for (int i = 0; i < 3; i++) use(arena, "weapon_spear", 15);
        use(arena, "weapon_axe", 40);
        assertEquals(4, standing(arena));
        host(arena);
        assertEquals(0, standing(arena), "all of them came along");
        // What is planted meanwhile stands until the six need the room; the rack keeps one more.
        for (int i = 0; i < 3; i++) use(arena, "weapon_spear", 15);
        assertEquals(3, standing(arena));
        arena.tick(143); swing(arena, 3, 9);
        arena.tick(12);
        assertFalse(gauge(arena).contains("隨行")); assertFalse(arena.open("weapon_host"));
        foe.hits.clear(); arena.tick(6);
        arena.tick(30);
        assertEquals(7, standing(arena));
        arena.lookAt(foe); foe.hits.clear();
        use(arena, "weapon_recall", 80);
        assertEquals(0, standing(arena));
        assertTrue(foe.taken() > power(arena, "weapon_recall", 3) * .8, "they stood around it: " + foe.taken());
        unharmed(arena);
    }

    @Test void twoHostsServeTwoOwners() {
        Arena arena = host(arena());
        Player second = (Player) arena.friend(6, 0).body;
        arena.talents.getPlayerTalents(second).setTalentLevel("weapon_host", 1);
        assertTrue(arena.hub.cast(second, arena.tree.talent("weapon_host"), 1)); arena.tick(14);
        Fighter foe = boss(arena, 3, 4);
        swing(arena, 2, 12);
        assertTrue(gauge(arena).contains("2/6")); assertTrue(gauge(arena, second).contains("0/6"));
        arena.hub.cancel(arena.player); foe.hits.clear();
        swing(arena, 2, 12);
        assertEquals("null", gauge(arena)); assertEquals(0, foe.taken(), LITTLE);
        for (TalentRuntime runtime : arena.hub.all()) runtime.swung(second);
        arena.tick(12);
        assertTrue(foe.taken() > 0); assertTrue(gauge(arena, second).contains("1/6"));
        unharmed(arena);
    }

    @Test void twoPlayersKeepTheirOwnWeapons() {
        Arena arena = arena();
        Fighter other = arena.friend(6, 0);
        Player second = (Player) other.body;
        for (String id : List.of("weapon_spear", "weapon_recall")) arena.talents.getPlayerTalents(second).setTalentLevel(id, 1);
        use(arena, "weapon_spear", 15); use(arena, "weapon_spear", 15);
        assertTrue(arena.hub.cast(second, arena.tree.talent("weapon_spear"), 1)); arena.tick(15);
        assertEquals(2, standing(arena)); assertEquals(1, standing(arena, second));
        use(arena, "weapon_recall", 60);
        assertEquals(0, standing(arena)); assertEquals(1, standing(arena, second), "only one's own weapons come");
        Fighter foe = arena.foe(6, 4);
        arena.hub.cancel(arena.player);
        assertTrue(arena.hub.cast(second, arena.tree.talent("weapon_recall"), 1)); arena.tick(60);
        assertEquals(power(arena, "weapon_recall", 1) / 6, foe.taken(), LITTLE);
        assertEquals(0, other.taken() + arena.hero.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void friendsStayUnharmedAndNothingOutlivesItsOwner() {
        for (String id : arena().tree.talents().keySet()) for (int wait : new int[]{1, 9, 30, 120}) {
            Arena arena = arena();
            Fighter foe = arena.foe(0, 3), friend = arena.friend(.8, 3);
            if (arena.tree.talent(id).power(3) <= 0) continue;
            use(arena, "weapon_spear", 20); use(arena, "weapon_axe", 40);
            arena.lookAt(foe);
            arena.cast(id); for (int i = 0; i < wait; i++) { if (i % 9 == 8) arena.strike(foe); arena.tick(1); } arena.basic(foe); arena.tick(2);
            arena.hub.cancel(arena.player); arena.tick(1);
            double taken = foe.taken();
            arena.strike(foe); arena.tick(120);
            assertEquals(taken, foe.taken(), LITTLE, id + " goes on after " + wait);
            assertEquals(0, friend.taken() + arena.hero.taken(), LITTLE, id);
            assertEquals("null", gauge(arena));
            assertEquals(0, arena.vfx.stats().active(), id + " leaves a picture");
            unharmed(arena);
        }
    }
    // ---- what a review found

    /** Whatever flew to the end of its reach without meeting a wall comes down to the ground. */
    @Test void aMissedThrowDoesNotHangInTheAir() {
        for (String id : List.of("weapon_chain", "weapon_ride")) {
            Arena arena = arena();
            use(arena, id, 30); if (id.equals("weapon_ride")) { arena.again(id); arena.tick(30); }
            var stands = ((WeaponSeries) arena.hub.of(TalentBranch.WEAPON)).standing.of(arena.player);
            assertEquals(1, stands.size()); assertEquals(Arena.FLOOR, stands.getFirst().at.getY(), .1, id);
        }
    }

    @Test void beyondACliffTheSwordGlidesDownAndDoesNotPlunge() {
        Arena arena = arena();
        arena.wall(-4, -4, 4, 6, 40); arena.hero.at.setY(Arena.FLOOR + 40);
        assertTrue(arena.cast("weapon_ride"));
        double fastest = 0;
        for (int t = 0; t < 56; t++) { double before = high(arena); arena.tick(1); fastest = Math.max(fastest, before - high(arena)); }
        assertTrue(arena.hero.at.getZ() > 12, "out over the edge: " + arena.hero.at); assertTrue(high(arena) < 38, "and down: " + high(arena));
        assertTrue(fastest < .8, "blocks in one tick: " + fastest);
    }

    @Test void whoMountsOrIsStunnedLeavesTheSword() {
        Arena arena = arena();
        use(arena, "weapon_ride", 12);
        arena.foe(0, 3).body.addPassenger(arena.player); arena.tick(2);
        grounded(arena, "on a horse");
        Arena held = arena();
        Fighter foe = held.friend(20, 20);
        use(held, "weapon_ride", 12); held.hub.controls().stun((Player) foe.body, held.player, 30); held.tick(2);
        grounded(held, "stunned");
    }

    @Test void theLeapNeverTakesTheNextThrowAndARefusalCostsNothing() {
        Arena arena = arena();
        arena.look(0, 5); assertTrue(arena.cast("weapon_spear"));
        int cooldown = (int) (20 * arena.tree.talent("weapon_spear").cooldown());
        arena.tick(cooldown - 3); assertTrue(arena.open("weapon_spear")); arena.tick(3); assertFalse(arena.open("weapon_spear"), "the next spear is ready");

        Arena shut = arena();
        shut.look(0, 5); use(shut, "weapon_spear", 14);
        shut.wall(-9, 3, 9, 4, 9); assertTrue(shut.again("weapon_spear")); assertEquals(1, shut.messages.size());
        shut.walls.clear(); assertTrue(shut.again("weapon_spear"), "the way is free again"); shut.tick(20); assertTrue(shut.hero.at.getZ() > 5);
    }
}
