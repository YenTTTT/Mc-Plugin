package com.customrpg.mobs;

import com.customrpg.managers.MobManager;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What happens to a monster between its first and its last second. */
class HerdTest {
    private final Field field = new Field();

    private List<Field.Creature> labels() { return field.all(TextDisplay.class); }

    @Test void everyMonsterHasABrainAsLongAsItLives() {
        var rat = field.spawn("mill_rat", 0, 0, 3);
        var scout = field.spawn("faceless_scout", 4, 0, 3);
        verify(field.brains).attach(rat.mob(), field.mobs.getMobData("mill_rat"));
        field.wild(Zombie.class, 8, 0);
        verify(field.brains, times(2)).attach(any(), any());
        field.kill(rat, null);
        verify(field.brains).detach(rat.id);
        field.unload(scout);
        verify(field.brains).detach(scout.id);
        assertTrue(field.herd.near(field.at(0, 0), 50).isEmpty());
    }
    /** A server that was updated, or a file that has just been broken. */
    @Test void whatNobodyKnowsAnyMoreIsTakenAway() {
        var rat = field.spawn("mill_rat", 0, 0, 3);
        var scout = field.spawn("faceless_scout", 4, 0, 3);
        field.kinds = TestKinds.kinds(Map.of("mill_rat", "name: 新老鼠"));
        field.mobs.reload();
        field.herd.renew();
        field.tick(2);
        assertTrue(scout.removed);
        assertFalse(rat.removed);
        verify(field.brains, times(2)).attach(eq(rat.mob()), any());
        verify(field.brains).attach(rat.mob(), field.mobs.getMobData("mill_rat"));
        assertTrue(field.experience.isEmpty());
    }
    @Test void theSunAndTheSmellOfMeatDoNotDistractThem() {
        var goals = field.server.getMobGoals();
        var wolf = field.spawn("hollow_wolf", 0, 0, 36).mob();
        verify(goals).removeGoal((Wolf) wolf, VanillaGoal.WOLF_BEG);
        var drowned = (Drowned) field.spawn("bog_drowned", 4, 0, 27).mob();
        verify(goals).removeGoal(drowned, VanillaGoal.DROWNED_ATTACK);
        verify(goals).addGoal(eq(drowned), anyInt(), any(AshoreGoal.class));
        verify(goals).removeGoal((Creature) drowned, VanillaGoal.FLEE_SUN);
    }

    /** Vanilla wolves never attack by themselves, and spiders not by day. */
    @Test void theyAttackWhoComesNear() {
        var wolf = field.spawn("hollow_wolf", 0, 0, 36);
        field.tick(20);
        assertNull(wolf.memory.get("Target"));
        assertEquals(false, wolf.memory.get("Angry"));
        var hero = field.join(6, 0);
        field.tick(20);
        assertEquals(hero.player(), wolf.memory.get("Target"));
        assertEquals(true, wolf.memory.get("Angry"));
        hero.health = 0;
        field.tick(20);
        assertEquals(false, wolf.memory.get("Angry"));
    }
    /** The straw dummies stand around the trainer, who has something to say. */
    @Test void aStrawDummyOnlyStrikesBack() {
        var dummy = field.spawn("straw_dummy", 0, 0, 1);
        var other = field.spawn("straw_dummy", 3, 3, 1);
        var captain = field.spawn("straw_captain", 40, 40, 2);
        var hero = field.join(4, 0);
        field.tick(200);
        assertNull(dummy.memory.get("Target"));
        field.hit(hero.body, dummy, 1);
        assertEquals(hero.player(), dummy.memory.get("Target"));
        field.tick(100);
        assertEquals(hero.player(), dummy.memory.get("Target"), "It does not forget at once");
        assertNull(other.memory.get("Target"), "The others mind their own business");
        field.tick(120);
        assertNull(dummy.memory.get("Target"), "Nobody has struck it for ten seconds");
        hero.at = field.at(38, 38);
        field.tick(20);
        assertEquals(hero.player(), captain.memory.get("Target"), "The captain takes it more seriously");
    }
    @Test void whoeverIsLeftAloneIsNotHuntedAnyMore() {
        var wolf = field.spawn("hollow_wolf", 0, 0, 36);
        var hero = field.join(6, 0);
        field.tick(20);
        assertEquals(hero.player(), wolf.memory.get("Target"));
        when(field.combat.spares(hero.player())).thenReturn(true);
        when(field.combat.fair(hero.player())).thenReturn(false);
        field.tick(20);
        assertNull(wolf.memory.get("Target"));
        assertTrue(field.plugin.getMobLeashManager().shouldCancelTarget(wolf.mob(), hero.player()));
        when(field.combat.spares(hero.player())).thenReturn(false);
        when(field.combat.fair(hero.player())).thenReturn(true);
        field.tick(20);
        assertEquals(hero.player(), wolf.memory.get("Target"));
    }
    @Test void bossesOfTheStoryAreLeftToTheirFight() {
        field.join(6, 0);
        var boss = field.spawn("boss_mill", 0, 0, 7);
        boss.health = 5;
        field.tick(400);
        assertNull(boss.memory.get("Target"));
        assertEquals(5, boss.health, 1e-9);
    }

    @Test void whoIsLeftAloneRecovers() {
        var rat = field.spawn("mill_rat", 0, 0, 3);
        double full = rat.mob().getMaxHealth();
        var hero = field.join(100, 100);
        field.credit.record(rat.mob(), hero.player(), full * .9);
        field.hit(hero.body, rat, full * .9);
        field.tick(190);
        assertEquals(full * .1, rat.health, 1e-6);
        field.tick(60);
        assertTrue(rat.health > full * .1 && rat.health < full);
        field.tick(80);
        assertEquals(full, rat.health, 1e-6);
        assertTrue(field.credit.damage(rat.mob()).isEmpty(), "The wound has healed, the claim is gone");
        rat.health = full / 2;
        field.join(3, 3);
        field.tick(400);
        assertEquals(full / 2, rat.health, 1e-6);
    }
    @Test void healthBeyondTheLimitRecoversToo() {
        var elite = field.spawn("nameless_gatekeeper", 0, 0, 58);
        double full = MobManager.getVirtualMaxHP(elite.mob());
        assertTrue(full > 1024);
        MobManager.setVirtualCurrentHP(elite.mob(), 1);
        field.tick(340);
        assertEquals(full, MobManager.getVirtualCurrentHP(elite.mob()), 1e-6);
        assertEquals(1024, elite.health, 1e-6);
    }

    @Test void aNameFollowsTheBodyNobodySees() {
        var scout = field.spawn("faceless_scout", 4, 0, 5);
        field.spawn("mill_rat", 8, 0, 5);
        field.tick(20);
        assertEquals(1, labels().size(), "Everybody can read the name of the rat as it is");
        var label = labels().getFirst();
        assertEquals("[Lv.5] 無面斥候", Field.plain((net.kyori.adventure.text.Component) label.memory.get("text")));
        assertEquals(false, label.memory.get("Persistent"));
        scout.memory.put("CustomNameVisible", false);
        field.tick(20);
        assertTrue(labels().isEmpty(), "Somebody who fades takes the name along");
        scout.memory.put("CustomNameVisible", true);
        field.tick(20);
        label = labels().getFirst();
        scout.at = field.at(9, 3);
        field.tick(2);
        assertEquals(9, label.at.getX(), 1e-9);
        assertTrue(label.at.getY() > scout.at.getY() + scout.mob().getHeight());
        field.kill(scout, null);
        field.tick(2);
        assertTrue(labels().isEmpty());
    }
    @Test void nothingIsLeftBehindWhenTheServerStops() {
        field.spawn("faceless_scout", 4, 0, 5);
        field.tick(20);
        assertEquals(1, labels().size());
        field.herd.shutdown();
        assertTrue(labels().isEmpty());
        assertEquals(1, field.monsters().size(), "Who takes the monsters away is up to whoever brought them");
    }
    @Test void theyHaveTheirOwnVoiceAndDoNotShoutOverEachOther() {
        var ghost = field.spawn("bell_ghost", 0, 0, 23);
        var hero = field.join(100, 100);
        field.tick(10);
        field.sounds.clear();
        field.hit(hero.body, ghost, 1);
        field.hit(hero.body, ghost, 1);
        assertEquals(List.of("block.bell.use"), field.sounds);
        field.tick(10);
        field.hit(hero.body, ghost, 1);
        assertEquals(2, field.sounds.size());
        field.kill(ghost, null);
        assertEquals("block.bell.resonate", field.sounds.getLast());
        field.sounds.clear();
        for (int i = 0; i < 12; i++) field.spawn("bell_ghost", i * 2, 0, 23);
        field.tick(600);
        assertTrue(field.sounds.size() > 5 && field.sounds.size() < 60, field.sounds.size() + " cries of twelve ghosts in half a minute");
    }
}
