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
        learn("dark_rend", "dark_echo", "dark_eclipse");
        Fighter foe = arena.foe(0, 6);
        assertTrue(arena.cast("dark_echo")); arena.tick(5); assertTrue(gauge(arena.player).endsWith("回聲 2"));
        castAt(foe, "dark_rend", 40);
        assertEquals((1 + .60) * power("dark_rend"), foe.taken(DamagePool.TALENT), EPS);
        assertTrue(gauge(arena.player).endsWith("回聲 1"));
        castAt(foe, "dark_eclipse", 100);
        assertEquals(power("dark_eclipse"), foe.taken(DamagePool.ULTIMATE), EPS);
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
}
