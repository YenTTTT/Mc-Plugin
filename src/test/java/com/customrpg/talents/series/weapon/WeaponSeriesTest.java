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
        for (int crowd : new int[]{1, 4}) {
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
                if (t >= next) for (String id : List.of("weapon_host", "weapon_recall", "weapon_hammer", "weapon_twin", "weapon_shield", "weapon_bolts", "weapon_axe", "weapon_spear")) {
                    if (ready.getOrDefault(id, id.equals("weapon_host") ? 300 : 0) > t || id.equals("weapon_recall") && out < 4 || !arena.cast(id)) continue;
                    used.merge(id, 1, Integer::sum);
                    ready.put(id, t + (int) (arena.tree.talent(id).cooldown() * 20)); next = t + 15;
                    break;
                }
                int before = arena.rejectedModels;
                arena.tick(1);
                if (arena.rejectedModels > before) missing.put(t, arena.rejectedModels - before);
            }
            assertEquals(0, arena.refused, "every effect finds its place");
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
        Arena arena = arena();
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
        Arena arena = arena();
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
}
