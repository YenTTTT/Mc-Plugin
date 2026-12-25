package com.customrpg.talents.series.dark;

import com.customrpg.balance.DamagePool;
import com.customrpg.managers.TalentSkillManager;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Dark sews enemies to one thread and lets them share their pain. These tests hold what its texts promise. */
class DarkSeriesTest {
    private static final double PASSED = .30, SECONDARY = .6, EPS = 1e-6;
    /** What the ultimate passes on, what the dawn does, and how long the night and its dawn last. */
    private static final double SHARED = .75, TORN = 1.5; private static final int DUSK = 160, DAWN = 30;
    private Arena arena;

    /** A tailor who knows only these talents, each at its highest rank. */
    private void learn(String... ids) {
        arena = Arena.of(TalentBranch.DARK);
        for (Talent talent : arena.tree.talents().values()) if (!List.of(ids).contains(talent.id())) level(talent.id(), 0);
    }
    private void level(String id, int rank) { arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, rank); }
    private void sew(Fighter... targets) { for (Fighter target : targets) arena.basic(target); arena.tick(1); }
    private double power(String id) { return arena.tree.talent(id).power(arena.talents.getPlayerTalents(arena.player).getTalentLevel(id)); }
    private void castAt(Fighter target, String id, int ticks) { arena.lookAt(target); assertTrue(arena.cast(id), arena.messages::toString); arena.tick(ticks); }
    private String gauge(Player player) { return String.join(" ", arena.hub.gauges(player)); }
    private static double spread(List<Fighter> fighters) {
        double far = 0;
        for (Fighter a : fighters) for (Fighter b : fighters) far = Math.max(far, a.at.distance(b.at));
        return far;
    }
    private static EntityDamageEvent blow(double amount) {
        double[] left = {amount};
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        when(event.getDamage()).thenAnswer(call -> left[0]);
        doAnswer(call -> { left[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        return event;
    }

    @Test void whatHurtsOneHurtsTheOtherOnceAndGoesNoFurther() {
        learn("dark_rend");
        Fighter struck = arena.foe(0, 5), beside = arena.foe(4, 5), stranger = arena.foe(-4, 5);
        sew(struck, beside);
        castAt(struck, "dark_rend", 150);
        assertEquals(power("dark_rend"), struck.taken(), EPS); assertEquals(1, struck.hits.size());
        assertEquals(PASSED * power("dark_rend"), beside.taken(), EPS); assertEquals(1, beside.hits.size());
        assertTrue(beside.hits.getFirst().tick() > struck.hits.getFirst().tick());
        assertEquals(0, stranger.taken());
    }
    @Test void moreEnemiesOnTheThreadMeanMoreVictimsButNotMorePainForEach() {
        learn("dark_rend");
        Fighter first = arena.foe(0, 4), second = arena.foe(0, 7);
        List<Fighter> beside = List.of(arena.foe(4, 4), arena.foe(4, 7), arena.foe(-4, 4), arena.foe(-4, 7));
        sew(first, second); beside.forEach(this::sew);
        castAt(first, "dark_rend", 60);
        double k = power("dark_rend");
        assertEquals(k, first.taken(DamagePool.TALENT), EPS); assertEquals(PASSED * SECONDARY * k, first.taken(DamagePool.PROC), EPS);
        assertEquals(SECONDARY * k, second.taken(DamagePool.TALENT), EPS); assertEquals(PASSED * k, second.taken(DamagePool.PROC), EPS);
        // Only the worst wound counts, not the sum of both.
        for (Fighter fighter : beside) assertEquals(PASSED * k, fighter.taken(), EPS);
    }
    @Test void aLoneEnemyIsHurtByItsOwnShadow() {
        learn("dark_rend");
        Fighter boss = arena.foe(0, 5); boss.boss = true; boss.height = 3.4; boss.width = 1.4;
        castAt(boss, "dark_rend", 40);
        assertEquals(power("dark_rend"), boss.taken(), EPS, "it was not sewn before the first cut");
        boss.hits.clear();
        castAt(boss, "dark_rend", 40);
        assertEquals((1 + PASSED) * power("dark_rend"), boss.taken(), EPS); assertEquals(2, boss.hits.size());
    }
    @Test void theOldestSeamGivesWayToTheNewest() {
        learn("dark_rend");
        Fighter[] foes = new Fighter[8];
        for (int i = 0; i < foes.length; i++) foes[i] = arena.foe(i * 2 - 14, 6);
        sew(foes);
        assertEquals("§5縫影 6", gauge(arena.player));
        castAt(foes[7], "dark_rend", 40);
        assertEquals(0, foes[0].taken()); assertEquals(0, foes[1].taken());
        for (int i = 2; i < 7; i++) assertEquals(PASSED * power("dark_rend"), foes[i].taken(), EPS);
        level("dark_thread", 3); for (Fighter foe : foes) foe.hits.clear();
        sew(foes);
        assertEquals("§5縫影 8", gauge(arena.player));
        castAt(foes[7], "dark_rend", 40);
        for (int i = 0; i < 7; i++) assertEquals(.40 * power("dark_rend"), foes[i].taken(), EPS);
    }
    @Test void pullingTightDragsEverybodyTogetherAndTearsTheSeamsOut() {
        learn("dark_stitch");
        List<Fighter> foes = List.of(arena.foe(0, 6), arena.foe(3.5, 8), arena.foe(-3, 9));
        castAt(foes.getFirst(), "dark_stitch", 45);
        assertEquals("§5縫影 3", gauge(arena.player));
        double before = spread(foes); foes.forEach(foe -> foe.hits.clear());
        assertTrue(arena.again("dark_stitch")); arena.tick(30);
        assertTrue(spread(foes) < before / 2, before + " to " + spread(foes));
        for (Fighter foe : foes) assertEquals(1, foe.hits.size());
        assertEquals("", gauge(arena.player)); assertFalse(arena.open("dark_stitch"));
    }
    @Test void pullingEarlyStopsTheNeedle() {
        learn("dark_stitch");
        Fighter first = arena.foe(0, 5), second = arena.foe(0, 9), third = arena.foe(0, 13);
        castAt(first, "dark_stitch", 1);
        while (first.hits.isEmpty()) arena.tick(1);
        assertTrue(arena.again("dark_stitch")); arena.tick(80);
        assertEquals(0, second.taken()); assertEquals(0, third.taken());
        assertFalse(arena.open("dark_stitch")); assertEquals(0, arena.recorder.models());
    }
    @Test void theDeadLeaveTheirShadowsOnTheThread() {
        learn("dark_rend", "dark_remnant");
        Fighter struck = arena.foe(0, 5), beside = arena.foe(4, 5), dying = arena.foe(-4, 5);
        sew(struck, beside, dying);
        arena.kill(dying); arena.tick(1);
        assertEquals("§5縫影 2§8+1", gauge(arena.player));
        castAt(struck, "dark_rend", 40);
        assertEquals((PASSED + .06) * power("dark_rend"), beside.taken(), EPS); assertEquals(0, dying.taken());
        arena.tick(160); assertEquals("", gauge(arena.player));
        level("dark_remnant", 0); sew(struck, beside); arena.kill(beside); arena.tick(1);
        assertEquals("§5縫影 1", gauge(arena.player));
    }
    @Test void theEchoRepeatsSkillsMoreWeaklyButNotTheUltimate() {
        learn("dark_rend", "dark_echo", "dark_night");
        Fighter foe = arena.foe(0, 6);
        assertTrue(arena.cast("dark_echo")); arena.tick(5); assertTrue(gauge(arena.player).endsWith("回聲 2"));
        castAt(foe, "dark_rend", 40);
        assertEquals((1 + .60) * power("dark_rend"), foe.taken(DamagePool.TALENT), EPS);
        assertTrue(gauge(arena.player).endsWith("回聲 1"));
        castAt(foe, "dark_night", 35); assertTrue(arena.again("dark_night")); arena.tick(DAWN);
        assertEquals(TORN, foe.taken(DamagePool.ULTIMATE), EPS);
        assertTrue(gauge(arena.player).endsWith("回聲 1"));
    }
    @Test void anEchoNobodyNeededGivesHalfOfItsCooldownBack() {
        learn("dark_rend", "dark_echo");
        TalentSkillManager cooldowns = mock(TalentSkillManager.class);
        when(arena.plugin.getTalentSkillManager()).thenReturn(cooldowns);
        assertTrue(arena.cast("dark_echo")); arena.tick(260);
        verify(cooldowns).reduceCooldown(arena.player, "dark_echo", arena.tree.talent("dark_echo").cooldown() / 2);
        assertTrue(arena.cast("dark_echo")); arena.tick(5); castAt(arena.foe(0, 6), "dark_rend", 260);
        verify(cooldowns, times(1)).reduceCooldown(any(), eq("dark_echo"), anyDouble());
    }
    @Test void theScreenSewsItsAttackersAndItsShardsFollowTheThread() {
        learn("dark_fracture");
        Fighter attacker = arena.foe(0, 3), sewn = arena.foe(5, 6), stranger = arena.foe(-3, 3);
        sew(sewn);
        assertTrue(arena.cast("dark_fracture")); assertEquals(12, arena.hero.absorption, EPS);
        arena.hub.mitigate(blow(5), arena.player, attacker.body, 5); arena.tick(3);
        assertEquals("§5縫影 2", gauge(arena.player));
        // Breaking it by hand gives up the rest of it.
        assertTrue(arena.again("dark_fracture")); arena.tick(2); assertEquals(0, arena.hero.absorption, 1e-3);
        arena.tick(40);
        double k = power("dark_fracture");
        assertEquals((1 + SECONDARY) * k, attacker.taken(DamagePool.TALENT) + sewn.taken(DamagePool.TALENT), EPS);
        assertEquals(0, stranger.taken()); assertFalse(arena.open("dark_fracture"));
    }
    @Test void changingPlacesTwiceBringsTheTailorBack() {
        learn("dark_step");
        Fighter near = arena.foe(1.2, -.8);
        arena.look(0, 0); assertTrue(arena.cast("dark_step")); arena.tick(20);
        assertEquals(0, arena.hero.at.getZ(), EPS, "only the shadow runs"); assertEquals(0, near.taken());
        assertTrue(arena.again("dark_step")); arena.tick(6);
        assertTrue(arena.hero.at.getZ() > 8); assertTrue(near.taken() > 0); assertTrue(arena.hub.controls().held(near.body));
        near.hits.clear();
        assertTrue(arena.again("dark_step")); arena.tick(6);
        assertTrue(arena.hero.at.toVector().length() - Arena.FLOOR < 1); assertEquals(0, near.taken());
        assertFalse(arena.open("dark_step"));
    }
    @Test void theThreadStaysInThePictureWhenItsTailorIsHurt() {
        learn("dark_pain");
        Fighter only = arena.foe(0, 5);
        sew(only); arena.tick(10);
        int drawn = arena.vfx.stats().models();
        arena.hub.mitigate(blow(50), arena.player, only.body, 50);
        for (int i = 0; i < 12; i++) { arena.tick(1); assertTrue(arena.vfx.stats().models() >= drawn, "tick " + i); }
    }
    @Test void theWaitOfTheShadowCoversBothChangesOfPlace() {
        learn("dark_step");
        arena.look(0, 0); assertTrue(arena.cast("dark_step")); arena.tick(100);
        assertTrue(arena.again("dark_step")); arena.tick(5); assertTrue(arena.open("dark_step"));
        // Six seconds in all, not six more after the first change.
        arena.tick(40); assertFalse(arena.open("dark_step"));
    }
    @Test void theCurtainHurtsWhoLingersThreeMoreTimes() {
        learn("dark_curtain");
        Fighter foe = arena.foe(0, 6);
        castAt(foe, "dark_curtain", 180);
        assertEquals(4, foe.hits.stream().filter(hit -> hit.pool() == DamagePool.TALENT).count());
    }
    @Test void aBlowRunsOnAlongTheThreadButTwoTailorsNeverHandItBackAndForth() {
        learn("dark_rend", "dark_pain");
        Fighter sewn = arena.foe(0, 5), other = arena.foe(4, 5), rival = arena.friend(3, 0);
        arena.basic(sewn); arena.hub.basicHit((Player) rival.body, other.body, 20); arena.tick(1);
        // Every tailor has an own thread.
        assertEquals("§5縫影 1", gauge(arena.player)); castAt(other, "dark_rend", 40); assertEquals(0, sewn.taken());
        sewn.hits.clear(); other.hits.clear();
        for (DamagePool pool : new DamagePool[]{DamagePool.TALENT, DamagePool.PROC}) {
            EntityDamageEvent event = blow(50); LivingEntity struck = mock(LivingEntity.class);
            doAnswer(call -> { arena.hub.mitigate(event, arena.player, rival.body, 50); return null; }).when(struck).damage(anyDouble(), any(Entity.class));
            SkillDamageGuard.strike(struck, 50, (Player) rival.body, pool); arena.tick(10);
            assertEquals(pool == DamagePool.PROC ? 50 : 45, event.getDamage(), EPS);
        }
        assertEquals(50 * .10 / Arena.DPS, sewn.taken() + other.taken(), EPS);
        assertTrue(rival.hits.isEmpty()); assertTrue(arena.hero.hits.isEmpty());
        arena.hub.cancel(arena.player); arena.tick(1);
        assertEquals("", gauge(arena.player));
    }

    // ---- the ultimate

    private boolean dark(Player player) { return arena.hub.nights().holds(player); }
    private void fallNight(Fighter target) { castAt(target, "dark_night", 20); for (Fighter fighter : arena.fighters) fighter.hits.clear(); }

    @Test void theNightSewsTwelveAndAWeaponHitHurtsThemAllOnce() {
        learn("dark_night");
        List<Fighter> foes = new ArrayList<>();
        for (int i = 0; i < 14; i++) foes.add(arena.foe(i - 6.5, 4 + i % 4 * 2));
        Fighter far = arena.foe(0, 20);
        fallNight(foes.getFirst());
        assertTrue(gauge(arena.player).endsWith("縫影 12"), gauge(arena.player));
        Fighter struck = foes.get(6); arena.basic(struck); arena.tick(10);
        List<Fighter> felt = foes.stream().filter(foe -> foe.taken(DamagePool.ULTIMATE) > 0).toList();
        assertEquals(11, felt.size()); assertFalse(felt.contains(struck), "its own pain does not come back"); assertEquals(0, far.taken());
        for (Fighter foe : felt) { assertEquals(1, foe.hits.size(), "what was passed on goes no further"); assertEquals(SHARED * .2, foe.taken(), EPS); }
    }
    @Test void darkSkillsArePassedOnFromThePoolOfTheUltimate() {
        learn("dark_night", "dark_rend", "dark_thread", "dark_remnant");
        Fighter struck = arena.foe(0, 5), beside = arena.foe(5, 5);
        fallNight(struck); castAt(struck, "dark_rend", 30);
        assertEquals(power("dark_rend"), struck.taken(DamagePool.TALENT), EPS); assertEquals(0, struck.taken(DamagePool.ULTIMATE));
        assertEquals(SHARED * power("dark_rend"), beside.taken(DamagePool.ULTIMATE), EPS); assertEquals(0, beside.taken(DamagePool.PROC));
    }
    @Test void oneEnemyNeverTakesMoreThanThePowerSays() {
        for (int foes : new int[]{1, 3}) for (boolean skills : new boolean[]{false, true}) {
            arena = Arena.of(TalentBranch.DARK);
            Fighter first = arena.foe(0, 5); first.boss = foes == 1;
            for (int i = 1; i < foes; i++) arena.foe(i * 3 - 4.5, 6);
            fallNight(first);
            // One second of a weapon is worth 1, and every skill is used once.
            Iterator<String> order = List.of("dark_rend", "dark_servant", "dark_curtain", "dark_stitch", "dark_fracture").iterator();
            for (int t = 20; t < DUSK; t++) {
                arena.lookAt(first);
                if (t % 10 == 0) arena.hub.basicHit(arena.player, first.body, Arena.DPS / 2);
                if (skills && t % 20 == 5 && order.hasNext()) arena.cast(order.next());
                arena.tick(1);
            }
            double night = first.taken(DamagePool.ULTIMATE); arena.tick(DAWN);
            for (Fighter foe : arena.fighters) if (foe != arena.hero) {
                double taken = foe.taken(DamagePool.ULTIMATE);
                assertTrue(taken <= power("dark_night") + EPS && taken > (foe == first && foes > 1 ? TORN : 4.4), foes + " enemies, skills " + skills + ": " + taken);
            }
            assertEquals(TORN, first.taken(DamagePool.ULTIMATE) - night, EPS);
        }
    }
    @Test void dawnCutsEveryThreadAndTheWebIsItsOldSizeAgain() {
        learn("dark_night");
        Fighter near = arena.foe(0, 3), away = arena.foe(0, 13);
        fallNight(near); arena.tick(DUSK - 21); assertEquals(0, near.taken() + away.taken());
        arena.tick(DAWN);
        assertEquals(TORN, near.taken(), EPS); assertEquals(TORN, away.taken(), EPS);
        assertTrue(away.hits.getFirst().tick() < near.hits.getFirst().tick(), "the light comes from where the sun goes down");
        assertEquals("", gauge(arena.player));
        for (int i = 0; i < 8; i++) sew(arena.foe(i * 2 - 7, 8));
        assertEquals("§5縫影 6", gauge(arena.player));
        near.hits.clear(); arena.basic(near); arena.tick(10); assertEquals(0, arena.fighters.stream().mapToDouble(Fighter::taken).sum() - TORN, EPS, "weapon hits stay where they are");
    }
    @Test void theNightCanBeEndedEarly() {
        learn("dark_night");
        Fighter foe = arena.foe(0, 5);
        fallNight(foe); assertFalse(arena.open("dark_night")); arena.tick(15);
        assertTrue(arena.again("dark_night")); arena.tick(DAWN);
        assertEquals(TORN, foe.taken(), EPS); assertEquals("", gauge(arena.player)); assertFalse(dark(arena.player));
        arena.tick(DUSK); assertEquals(TORN, foe.taken(), EPS); assertEquals(0, arena.recorder.models());
    }
    @Test void aBrokenNightHurtsNobodyAndGivesTheDayBack() {
        learn("dark_night");
        Fighter foe = arena.foe(0, 5), friend = arena.friend(6, 0), stranger = arena.friend(40, 0);
        fallNight(foe);
        assertTrue(dark(arena.player)); assertTrue(dark((Player) friend.body)); assertFalse(dark((Player) stranger.body));
        assertEquals(0, friend.taken()); assertTrue(arena.hub.of(TalentBranch.DARK).overlooked(foe.body, (Player) friend.body));
        arena.hub.cancel(arena.player); assertFalse(dark(arena.player));
        arena.tick(20); assertFalse(dark((Player) friend.body));
        assertFalse(arena.hub.of(TalentBranch.DARK).overlooked(foe.body, (Player) friend.body));
        arena.tick(DUSK); assertEquals(0, foe.taken()); assertEquals("", gauge(arena.player)); assertEquals(0, arena.recorder.models());
    }
    @Test void monstersLoseSightOfTheTailorAndBossesGrowWeak() {
        learn("dark_night");
        Fighter near = arena.monster(Zombie.class, EntityType.ZOMBIE, 0, 3), away = arena.monster(Zombie.class, EntityType.ZOMBIE, 3, 10), boss = arena.monster(Wither.class, EntityType.WITHER, -4, 9);
        fallNight(near);
        assertSame(arena.player, near.memory.get("Target")); assertNull(away.memory.get("Target")); assertSame(arena.player, boss.memory.get("Target"));
        assertTrue(arena.hub.overlooked(away.body, arena.player)); assertFalse(arena.hub.overlooked(near.body, arena.player)); assertFalse(arena.hub.overlooked(boss.body, arena.player));
        assertEquals(.8, arena.hub.controls().outgoing(boss.body), EPS); assertEquals(1, arena.hub.controls().outgoing(near.body), EPS);
        arena.tick(DUSK + DAWN);
        assertFalse(arena.hub.overlooked(away.body, arena.player)); assertEquals(1, arena.hub.controls().outgoing(boss.body), EPS);
    }
    @Test void aNeedlePulledTightAtNightTearsNoSeam() {
        learn("dark_night", "dark_stitch");
        Fighter first = arena.foe(0, 5), second = arena.foe(4, 6);
        fallNight(first); castAt(first, "dark_stitch", 30);
        assertTrue(arena.again("dark_stitch")); arena.tick(30);
        assertTrue(gauge(arena.player).endsWith("縫影 2"), gauge(arena.player));
        assertTrue(second.taken(DamagePool.ULTIMATE) > SHARED * .5 * power("dark_stitch"));
    }
    @Test void twoTailorsMayMakeNightAtOnce() {
        learn("dark_night");
        Fighter foe = arena.foe(0, 5), beside = arena.foe(4, 5), other = arena.friend(2, 0);
        arena.talents.getPlayerTalents((Player) other.body).setTalentLevel("dark_night", 1);
        fallNight(foe); arena.tick(80);
        assertTrue(arena.hub.cast((Player) other.body, arena.tree.talent("dark_night"), 1)); arena.tick(DUSK - 101 + DAWN);
        assertEquals(TORN, foe.taken(), EPS); assertTrue(dark(arena.player), "the other night still lasts");
        arena.hub.basicHit((Player) other.body, foe.body, 20); arena.tick(10);
        assertEquals(TORN + SHARED * .2, beside.taken(), EPS);
        arena.tick(DUSK); assertEquals(TORN * 2, foe.taken(), EPS); assertFalse(dark(arena.player));
    }

    // ---- a nail in the shadow

    private static List<Long> ticks(Fighter fighter) { return fighter.hits.stream().filter(hit -> hit.pool() == DamagePool.TALENT).map(Arena.Hit::tick).toList(); }
    @Test void whoeverWalksOffIsYankedBackFourTimes() {
        learn("dark_pin");
        Fighter foe = arena.foe(0, 6).walking(.18, .05);
        castAt(foe, "dark_pin", 8);
        double farthest = 0; org.bukkit.Location at = foe.at.clone();
        for (int i = 0; i < 100; i++) { arena.tick(1); if (foe.hits.stream().filter(h -> h.pool() == DamagePool.TALENT).count() < 5) farthest = Math.max(farthest, foe.at.distance(at)); }
        List<Long> ticks = ticks(foe);
        assertEquals(5, ticks.size()); for (int i = 2; i < 5; i++) assertTrue(ticks.get(i) - ticks.get(i - 1) >= 10, ticks.toString());
        assertEquals(power("dark_pin"), foe.taken(DamagePool.TALENT), EPS); assertTrue(foe.taken() <= power("dark_pin") * (1 + PASSED) + EPS, "" + foe.taken());
        assertTrue(farthest < 5, "it got " + farthest + " away");
    }
    @Test void whoeverStaysOrStrainsAtTheLeashIsNotHurtAgain() {
        learn("dark_pin");
        Fighter calm = arena.foe(0, 6);
        castAt(calm, "dark_pin", 110); assertEquals(1, ticks(calm).size());
        // Pressed against the end of the leash all the time, it is held and not torn.
        Fighter other = arena.foe(6, 6); castAt(other, "dark_pin", 12);
        for (int i = 0; i < 80; i++) { other.velocity = new org.bukkit.util.Vector(.3, 0, 0); arena.tick(1); }
        assertTrue(ticks(other).size() <= 4, ticks(other).toString());
    }
    @Test void aThrowTearsTwiceAsHard() {
        learn("dark_pin");
        Fighter foe = arena.foe(0, 6);
        castAt(foe, "dark_pin", 15); foe.hits.clear();
        arena.hub.controls().push(foe.body, new org.bukkit.util.Vector(1.6, .1, 0)); arena.tick(30);
        assertEquals(1, ticks(foe).size()); assertEquals(power("dark_pin") * .7 / 2, foe.taken(DamagePool.TALENT), EPS);
        assertTrue(foe.at.getX() < 3, "it comes back: " + foe.at);
    }
    @Test void aBossPullsTheNeedleOutAtTheSecondTime() {
        learn("dark_pin");
        Fighter boss = arena.foe(0, 8).walking(.12, 0); boss.boss = true; boss.height = 3.4; boss.width = 1.4;
        castAt(boss, "dark_pin", 105);
        assertEquals(3, ticks(boss).size()); assertEquals(power("dark_pin"), boss.taken(DamagePool.TALENT), EPS); assertTrue(boss.at.getX() > 5, "nothing holds it");
        assertTrue(boss.taken() <= power("dark_pin") * 1.31);
    }
    @Test void theEchoThrowsANeedleOfItsOwn() {
        learn("dark_pin", "dark_echo");
        Fighter foe = arena.foe(0, 6).walking(.15, 0);
        assertTrue(arena.cast("dark_echo")); arena.tick(5); castAt(foe, "dark_pin", 130);
        double k = foe.taken(DamagePool.TALENT) / power("dark_pin");
        assertTrue(k > 1.18 && k <= 1.6 + EPS, "" + k); assertEquals(0, arena.fighters.stream().filter(f -> f.dead()).count());
    }

    // ---- a sewn wound

    @Test void everySewnShadowGivesAThreadForTheWound() {
        for (int sewn : new int[]{0, 3, 6}) {
            learn("dark_mend"); arena.hero.health = 20;
            for (int i = 0; i < sewn; i++) sew(arena.foe(i * 2 - 5, 8));
            arena.look(180, 0); assertTrue(arena.cast("dark_mend")); arena.tick(20);
            assertEquals(5 + 1.5 * Math.min(5, sewn), arena.hero.healed, EPS);
        }
    }
    @Test void theSeamTakesOneBlowAndIsGone() {
        learn("dark_mend");
        Fighter foe = arena.foe(0, 8), friend = arena.friend(0, 4); friend.health = 50; Player patient = (Player) friend.body;
        castAt(friend, "dark_mend", 20); assertEquals(5, friend.healed, EPS); assertEquals(0, arena.hero.healed);
        double[] left = new double[3];
        EntityDamageEvent fire = blow(50); arena.hub.mitigate(fire, patient, null, 50); assertEquals(50, fire.getDamage(), EPS, "only an attack splits it");
        for (int i = 0; i < 2; i++) { EntityDamageEvent event = blow(50); arena.hub.mitigate(event, patient, foe.body, 50); left[i] = event.getDamage(); arena.tick(12); }
        assertArrayEquals(new double[]{30, 50, 0}, left, EPS); assertEquals(0, arena.recorder.models());
        castAt(friend, "dark_mend", 150); EntityDamageEvent late = blow(50); arena.hub.mitigate(late, patient, foe.body, 50); assertEquals(50, late.getDamage(), EPS);
        castAt(friend, "dark_mend", 20); arena.hub.cancel(arena.player); EntityDamageEvent after = blow(50); arena.hub.mitigate(after, patient, foe.body, 50); assertEquals(50, after.getDamage(), EPS);
    }
    @Test void theEchoSewsASecondWeakerSeam() {
        learn("dark_mend", "dark_echo");
        Fighter foe = arena.foe(0, 8); arena.hero.health = 40;
        assertTrue(arena.cast("dark_echo")); arena.tick(5); arena.look(180, 0); assertTrue(arena.cast("dark_mend")); arena.tick(30);
        assertEquals(5 * 1.6, arena.hero.healed, EPS);
        for (double expected : new double[]{60, 76, 100}) { EntityDamageEvent event = blow(100); arena.hub.mitigate(event, arena.player, foe.body, 100); assertEquals(expected, event.getDamage(), EPS); }
    }

    // ---- a puppet

    private Fighter zombie(double x, double z) { return arena.monster(Zombie.class, EntityType.ZOMBIE, x, z); }
    @Test void aPuppetStrikesItsNeighboursAndThreatensNobody() {
        learn("dark_puppet");
        Fighter puppet = zombie(0, 6), victim = zombie(1.8, 6.6), far = zombie(-9, 9);
        castAt(puppet, "dark_puppet", 30);
        assertNull(puppet.memory.get("Target")); assertTrue(arena.hub.overlooked(puppet.body, arena.player)); assertFalse(arena.hub.overlooked(victim.body, arena.player));
        assertSame(puppet.body, victim.memory.get("Target")); assertSame(arena.player, far.memory.get("Target"));
        EntityDamageEvent event = blow(50); arena.hub.mitigate(event, arena.player, puppet.body, 50); assertEquals(0, event.getDamage()); verify(event).setCancelled(true);
        arena.lookAt(victim); arena.tick(100);
        assertEquals(6, ticks(victim).size()); assertEquals(power("dark_puppet") * 2 / 3, victim.taken(DamagePool.TALENT), EPS);
        assertEquals(0, puppet.taken(DamagePool.TALENT)); assertTrue(puppet.taken() <= power("dark_puppet") * 2 / 3 * PASSED + EPS, "it only feels what runs along the thread");
        assertSame(arena.player, puppet.memory.get("Target"), "it has its own mind again"); assertFalse(arena.hub.overlooked(puppet.body, arena.player)); assertEquals(0, far.taken());
    }
    @Test void whatAnotherPlayerCalledKeepsItsMaster() {
        learn("dark_puppet");
        Fighter rival = arena.friend(-6, 6), wolf = zombie(0, 6); arena.hub.targeting().party((a, b) -> false);
        org.mockito.Mockito.doReturn(true).when(arena.world).getPVP();
        wolf.body.getPersistentDataContainer().set(com.customrpg.talents.runtime.Summons.OWNER, org.bukkit.persistence.PersistentDataType.STRING, rival.body.getUniqueId().toString());
        castAt(wolf, "dark_puppet", 20);
        assertFalse(arena.hub.overlooked(wolf.body, arena.player), "it is weakened like a heavy one, not led"); assertTrue(arena.hub.controls().outgoing(wolf.body) < 1);
        assertEquals(6, wolf.at.getZ(), .3);
    }
    @Test void aPuppetGoesWhereItsMasterLooks() {
        learn("dark_puppet");
        Fighter puppet = zombie(0, 6);
        castAt(puppet, "dark_puppet", 9);
        for (int i = 0; i < 60; i++) { arena.look(-45, 12); arena.tick(1); }
        assertTrue(puppet.at.getX() > 3.5, "it stands at " + puppet.at);
        assertTrue(ticks(puppet).size() >= 3, "alone it slaps itself");
    }
    @Test void aJerkedCrossThrowsThePuppetAtTheOthers() {
        learn("dark_puppet");
        Fighter puppet = zombie(0, 5), met = zombie(.3, 9), beside = zombie(5, 9);
        castAt(puppet, "dark_puppet", 9); assertTrue(arena.open("dark_puppet"));
        arena.lookAt(met); assertTrue(arena.again("dark_puppet")); arena.tick(20);
        double k = power("dark_puppet") * 2 / 3;
        assertEquals(k, puppet.taken(DamagePool.TALENT), EPS, "an early throw is worth less"); assertEquals(k * SECONDARY, met.taken(DamagePool.TALENT), EPS); assertEquals(0, beside.taken());
        assertTrue(puppet.at.getZ() > 8, "" + puppet.at); assertTrue(puppet.at.getZ() < 13, "" + puppet.at);
        assertFalse(arena.open("dark_puppet")); assertFalse(arena.hub.overlooked(puppet.body, arena.player)); assertSame(arena.player, puppet.memory.get("Target"));
    }
    @Test void aPuppetAloneTakesThePowerAndNoMore() {
        for (boolean boss : new boolean[]{false, true}) {
            learn("dark_puppet", "dark_thread", "dark_remnant", "dark_rend_cut");
            Fighter foe = boss ? arena.monster(Wither.class, EntityType.WITHER, 0, 6) : zombie(0, 6);
            castAt(foe, "dark_puppet", boss ? 60 : 100);
            if (boss) { assertSame(arena.player, foe.memory.get("Target")); assertFalse(arena.hub.overlooked(foe.body, arena.player)); assertEquals(.75, arena.hub.controls().outgoing(foe.body), EPS); }
            assertTrue(arena.again("dark_puppet")); arena.tick(30);
            assertEquals(power("dark_puppet"), foe.taken(DamagePool.TALENT), EPS); assertTrue(foe.taken() <= power("dark_puppet") * 1.41, "" + foe.taken());
            assertTrue(!boss || Math.hypot(foe.at.getX(), foe.at.getZ() - 6) < 1);
        }
    }
    @Test void aPuppetGetsItsMindBackHoweverItEnds() {
        for (int way = 0; way < 4; way++) {
            learn("dark_puppet");
            Fighter puppet = zombie(0, 6); castAt(puppet, "dark_puppet", 20); assertNull(puppet.memory.get("Target"));
            if (way == 0) arena.hub.cancel(arena.player); if (way == 1) { arena.hero.health = 0; arena.tick(1); } if (way == 2) arena.hub.clear();
            if (way == 3) { assertTrue(arena.again("dark_puppet")); arena.tick(3); arena.hub.cancel(arena.player); }
            // A dead master is nobody's prey any more.
            assertSame(way == 1 ? null : arena.player, puppet.memory.get("Target"), "way " + way); assertFalse(arena.hub.overlooked(puppet.body, arena.player));
            puppet.hits.clear(); arena.tick(60); assertTrue(puppet.hits.isEmpty());
        }
        learn("dark_puppet");
        Fighter puppet = zombie(0, 6); castAt(puppet, "dark_puppet", 20); arena.kill(puppet); arena.tick(20);
        assertFalse(arena.open("dark_puppet")); assertFalse(arena.hub.overlooked(puppet.body, arena.player));
    }
    @Test void theEchoHasNoHandsForStrings() {
        learn("dark_puppet", "dark_echo");
        assertTrue(arena.cast("dark_echo")); arena.tick(5); Fighter foe = zombie(0, 6); castAt(foe, "dark_puppet", 30);
        assertTrue(gauge(arena.player).endsWith("回聲 2"), gauge(arena.player));
    }
    @Test void onePuppetHasOneMaster() {
        learn("dark_puppet");
        Fighter puppet = zombie(0, 6), rival = arena.friend(1, 0); rival.at.setYaw(0);
        arena.talents.getPlayerTalents((Player) rival.body).setTalentLevel("dark_puppet", 3);
        castAt(puppet, "dark_puppet", 5); rival.at.setYaw((float) Math.toDegrees(Math.atan2(1, 6)));
        assertFalse(arena.hub.cast((Player) rival.body, arena.tree.talent("dark_puppet"), 3)); assertTrue(arena.messages.getLast().contains("別人的線"), arena.messages::toString);
        arena.hub.cancel((Player) rival.body); assertTrue(arena.hub.overlooked(puppet.body, arena.player));
    }
    @Test void newSkillsDoNotMultiplyThemselvesAlongTheThread() {
        for (String id : List.of("dark_pin", "dark_puppet")) for (boolean night : new boolean[]{false, true}) {
            arena = Arena.of(TalentBranch.DARK);
            Fighter first = arena.foe(0, 6).walking(.15, 0); List<Fighter> others = new ArrayList<>();
            for (int i = 0; i < 7; i++) others.add(arena.foe(i * 1.3 - 4, 8));
            if (night) fallNight(first); else others.forEach(this::sew);
            for (Fighter fighter : arena.fighters) fighter.hits.clear();
            castAt(first, id, 110);
            for (Fighter foe : arena.fighters) if (foe != arena.hero) assertTrue(foe.taken() <= power(id) * 1.6, id + (night ? " at night: " : ": ") + foe.taken());
        }
    }

    // ---- variants

    @Test void theCutShadowStaysAndPassesMoreOn() {
        learn("dark_rend", "dark_rend_cut");
        Fighter foe = arena.foe(0, 5);
        castAt(foe, "dark_rend", 20); assertEquals("§5縫影 1§8+1", gauge(arena.player));
        foe.at.add(3, 0, 0); arena.tick(5); foe.hits.clear();
        castAt(foe, "dark_rend", 30); assertEquals((1 + PASSED + .08) * power("dark_rend"), foe.taken(), EPS);
        assertEquals("§5縫影 1§8+1", gauge(arena.player), "nobody has two of them");
        arena.tick(125); assertEquals("§5縫影 1", gauge(arena.player));
        level("dark_rend_cut", 0); castAt(foe, "dark_rend", 20); assertEquals("§5縫影 1", gauge(arena.player));
    }
    @Test void allShadowsTogetherStayWithinThePower() {
        learn("dark_rend", "dark_rend_cut", "dark_thread", "dark_remnant");
        Fighter foe = arena.foe(0, 5); List<Fighter> dying = List.of(arena.foe(-5, 5), arena.foe(-5, 7), arena.foe(-5, 9));
        sew(foe); dying.forEach(this::sew); dying.forEach(arena::kill); arena.tick(1);
        castAt(foe, "dark_rend", 30); foe.hits.clear(); castAt(foe, "dark_rend", 30);
        assertEquals((1 + .40 + 2 * .06 + .08) * power("dark_rend"), foe.taken(), EPS); assertTrue(foe.taken() <= power("dark_rend") * 1.6 + EPS);
    }
    @Test void theRolledCurtainTakesEverybodyAlongAndPaysAtOnce() {
        learn("dark_curtain", "dark_curtain_wrap");
        List<Fighter> foes = List.of(arena.foe(0, 6), arena.foe(3.2, 6.4), arena.foe(-3, 5.4)); Fighter away = arena.foe(0, 11);
        castAt(foes.getFirst(), "dark_curtain", 15); double before = spread(foes);
        assertTrue(arena.again("dark_curtain")); arena.tick(12);
        assertTrue(spread(foes) < before / 2, before + " to " + spread(foes)); assertEquals(0, away.taken());
        for (Fighter foe : foes) { assertTrue(arena.hub.controls().held(foe.body)); assertEquals(2, ticks(foe).size()); }
        assertEquals(power("dark_curtain"), foes.getFirst().taken(DamagePool.TALENT), EPS);
        arena.tick(150); for (Fighter foe : foes) { assertEquals(2, ticks(foe).size(), "nothing is left hanging"); assertFalse(arena.hub.controls().held(foe.body)); }
        assertFalse(arena.open("dark_curtain")); assertTrue(foes.getFirst().taken() <= power("dark_curtain") * 1.5);
    }
    @Test void anEmptyCurtainKeepsHanging() {
        learn("dark_curtain", "dark_curtain_wrap");
        arena.look(0, 20); assertTrue(arena.cast("dark_curtain")); arena.tick(15);
        assertTrue(arena.again("dark_curtain")); assertTrue(arena.messages.getLast().contains("沒有人")); assertTrue(arena.open("dark_curtain"));
    }
    @Test void theShadowOfAFriendStrikesWhateverTheyStrike() {
        learn("dark_servant", "dark_servant_friend");
        Fighter friend = arena.friend(0, 4), foe = arena.foe(4, 6), other = arena.foe(-4, 6);
        castAt(friend, "dark_servant", 12); arena.basic(other); arena.tick(10); assertEquals(0, other.taken(DamagePool.TALENT), "only the friend's own blows count");
        for (int i = 0; i < 9; i++) { arena.basic(friend, foe); arena.tick(10); }
        assertEquals(6, ticks(foe).size()); assertEquals(power("dark_servant"), foe.taken(DamagePool.TALENT), EPS); assertTrue(gauge(arena.player).contains("縫影 2"));
        arena.tick(20); assertTrue(friend.hits.isEmpty());
        // An enemy who stands before the friend is meant as always.
        Fighter near = arena.foe(0, 2.5); castAt(near, "dark_servant", 80); assertTrue(near.taken() > 0);
    }
    @Test void aBorrowedShadowGoesWhenItsTailorOrItsOwnerGoes() {
        for (boolean tailor : new boolean[]{true, false}) {
            learn("dark_servant", "dark_servant_friend");
            Fighter friend = arena.friend(0, 4), foe = arena.foe(3, 6);
            castAt(friend, "dark_servant", 12);
            if (tailor) arena.hub.cancel(arena.player); else arena.fall(friend);
            arena.tick(1); arena.basic(friend, foe); arena.tick(20);
            assertEquals(0, foe.taken()); assertEquals(0, arena.recorder.models());
        }
    }
}
