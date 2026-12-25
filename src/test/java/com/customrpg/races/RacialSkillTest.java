package com.customrpg.races;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The gate in front of the racial skills: keys, cooldowns, mana, and which hits they change. */
class RacialSkillTest {
    /** A people with three skills of others, so that this test does not depend on the bundled ones: 1, 10 and 25. */
    private static final RaceData MIXED = new RaceData.Builder("mixed").skills(List.of(new RaceData.Skill(RaceStage.skill("human_resolve"), 1), new RaceData.Skill(RaceStage.skill("elf_wind"), 10), new RaceData.Skill(RaceStage.skill("orc_roar"), 25))).build();
    final RaceStage stage = new RaceStage("human"); final Arena arena = stage.arena; final RacialSkillManager skills = stage.skills;
    { when(stage.races.getPlayerRaceData(arena.player)).thenReturn(MIXED); }
    private List<String> carried() { return skills.carried(arena.player).stream().map(Talent::id).toList(); }

    @Test void everyBundledSkillAndTraitIsKnown() {
        for (RaceData race : RaceStage.RACES.values()) { race.getSkills().forEach(skill -> skills.check(skill.talent())); if (race.getTrait() != null) skills.check(race.getTrait()); }
        Talent human = RaceStage.skill("human_resolve");
        assertThrows(IllegalArgumentException.class, () -> skills.check(new Talent("pirate", "海盜", List.of("海盜"), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, List.of(), 5, 5, new double[]{0}, Map.of())));
        assertThrows(IllegalArgumentException.class, () -> skills.check(new Talent(human.id(), human.name(), human.text(), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, List.of(), 5, 5, new double[]{0}, Map.of("seconds", new double[]{900}))));
    }
    @Test void theSecondAndTheThirdComeWithTheLevel() {
        stage.level(9); assertEquals(List.of("human_resolve"), carried()); assertFalse(skills.carry(arena.player, "elf_wind", 1), "not learned yet");
        stage.level(10); assertEquals(List.of("human_resolve", "elf_wind"), carried());
        stage.level(25); assertEquals(List.of("human_resolve", "elf_wind"), carried(), "what lies on the keys stays there"); assertTrue(skills.carry(arena.player, "orc_roar", 0)); assertEquals(List.of("orc_roar", "elf_wind"), carried());
    }
    @Test void aSkillOnTheOtherKeyChangesPlaces() {
        assertTrue(skills.carry(arena.player, "elf_wind", 0)); assertEquals(List.of("elf_wind", "human_resolve"), carried());
        assertTrue(skills.carry(arena.player, "orc_roar", 1)); assertEquals(List.of("elf_wind", "orc_roar"), carried()); assertTrue(skills.carry(arena.player, "orc_roar", 1)); assertEquals(List.of("elf_wind", "orc_roar"), carried());
        assertFalse(skills.carry(arena.player, "golem_quake", 0), "somebody else's"); assertEquals(List.of("elf_wind", "orc_roar"), new RacialSkillManager(arena.plugin, stage.clock::get).carried(arena.player).stream().map(Talent::id).toList(), "it is written on the player");
        stage.become("elf"); assertEquals("elf_wind", carried().getFirst(), "after a change of race what still fits stays");
        stage.become("golem"); assertEquals("golem_quake", carried().getFirst());
    }
    @Test void everyKeyHasItsOwnSkillAndItsOwnCooldown() {
        assertTrue(skills.cast(arena.player, 0)); assertEquals(45, stage.waits("human_resolve")); assertEquals(0, stage.waits("elf_wind")); assertEquals(10, stage.lasts("human_resolve"));
        assertTrue(skills.cast(arena.player, 1)); assertEquals(40, stage.waits("elf_wind")); assertEquals(10, stage.lasts("human_resolve"), "both go on"); assertEquals(1.3, stage.walk(), 1e-9);
        assertFalse(skills.cast(arena.player, 0)); assertFalse(skills.cast(arena.player, 1)); verify(stage.mana, times(2)).consumeMana(any(), anyDouble());
    }
    @Test void whoHasOnlyOneReachesItWithBothKeys() { stage.level(1); assertTrue(skills.cast(arena.player, 1)); assertEquals(45, stage.waits("human_resolve")); }
    @Test void cooldownSurvivesARestartAndAChangeOfRace() {
        skills.cast(arena.player, 0); stage.become("orc"); assertFalse(skills.cast(arena.player, 0)); verify(stage.mana, times(1)).consumeMana(any(), anyDouble());
        var restarted = new RacialSkillManager(arena.plugin, stage.clock::get); assertEquals(45, restarted.remainingSeconds(arena.player, RaceStage.skill("orc_roar")));
        stage.clock.addAndGet(45_000); assertTrue(restarted.cast(arena.player, 0));
        assertFalse(restarted.cast(arena.player, 0)); restarted.resetCooldowns(arena.player); assertTrue(restarted.cast(arena.player, 0), "an administrator tries it out");
    }
    @Test void nothingIsChargedForASkillThatDidNotHappen() {
        when(stage.mana.hasMana(any(), anyDouble())).thenReturn(false); assertFalse(skills.cast(arena.player, 1)); assertEquals(0, stage.waits("elf_wind")); assertEquals(0, stage.lasts("elf_wind"));
        when(stage.mana.hasMana(any(), anyDouble())).thenReturn(true); arena.hub.controls().stun(arena.player, arena.player, 20); assertFalse(skills.cast(arena.player, 0));
        stage.become(null); assertFalse(skills.cast(arena.player, 0)); assertTrue(String.join("", arena.messages).contains("暈"));
        verify(stage.mana, never()).consumeMana(any(), anyDouble());
    }
    @Test void harmStaysOutOfTownsAndShowingOffDoesNot() {
        stage.become("golem"); stage.town(); assertFalse(skills.cast(arena.player, 0)); assertTrue(arena.messages.getLast().contains("城鎮")); assertEquals(0, stage.waits("golem_quake"));
        stage.become("dragonkin"); assertTrue(skills.cast(arena.player, 0)); arena.tick(30); assertTrue(stage.lasts("dragonkin_wings") > 0);
    }
    /** Guns and staffs strike in the name of the player: that is a shot, not a blow. */
    @Test void boltsAndBulletsAreShots() {
        Fighter foe = arena.foe(0, 8).health(1000); foe.health = 900;
        when(arena.balance.directBasic(arena.player)).thenReturn(new com.customrpg.balance.CombatBalance.Attack(1, 1, 1, 1, 0, 1, null, 0));
        stage.become("elf"); stage.use("elf_wind"); arena.tick(1); assertEquals(12.5, stage.swing(foe), 1e-9); arena.hub.cancel(arena.player);
        stage.become("orc"); stage.use("orc_roar"); arena.tick(1); assertEquals(10, stage.swing(foe), 1e-9); arena.hub.cancel(arena.player);
        stage.become("beastkin"); stage.use("beastkin_pounce"); arena.tick(1); assertEquals(10, stage.swing(foe), 1e-9);
        when(arena.balance.directBasic(arena.player)).thenReturn(null); assertTrue(stage.swing(foe) > 10, "the first real blow is still to come");
    }
    @Test void otherSkillsAreNotMultiplied() {
        Fighter foe = arena.foe(0, 3); stage.use("human_resolve");
        var event = RaceStage.attack(arena.player, foe, 10);
        Zombie target = mock(Zombie.class); doAnswer(i -> { skills.onDamage(event); return null; }).when(target).damage(anyDouble(), eq(arena.player));
        SkillDamageGuard.damage(target, 10, arena.player); verify(target).damage(anyDouble(), eq(arena.player)); assertEquals(10, event.getDamage());
    }
}
