package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.players.PlayerTalents;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The one gate every cast passes: a skill costs mana and time only when it really happened. */
class TalentSkillManagerTest {
    final AtomicLong clock = new AtomicLong(1_000_000);
    final PlayerTalents own = new PlayerTalents();
    CustomRPG plugin; ManaManager mana; TalentRuntimes hub; Controls controls; Targeting targeting; Player player; TalentSkillManager skills;

    private static Talent talent(String id, TalentType type) {
        return new Talent(id, "火種", List.of("說明"), type, "", TalentBranch.FIRE, 3, 10, "BOOK", 0, List.of(), 6, 12, new double[]{1}, Map.of());
    }
    @BeforeEach void setup() {
        plugin = mock(CustomRPG.class); mana = mock(ManaManager.class); hub = mock(TalentRuntimes.class); controls = mock(Controls.class); targeting = mock(Targeting.class);
        TalentManager talents = mock(TalentManager.class);
        when(plugin.getTalentManager()).thenReturn(talents); when(plugin.getManaManager()).thenReturn(mana); when(plugin.getTalentRuntimes()).thenReturn(hub);
        when(hub.controls()).thenReturn(controls); when(hub.targeting()).thenReturn(targeting);
        Talent bolt = talent("fire_bolt", TalentType.ACTIVE), aura = talent("fire_aura", TalentType.PASSIVE);
        when(talents.findTalent("fire_bolt")).thenReturn(bolt); when(talents.findTalent("fire_aura")).thenReturn(aura);
        player = mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.isOnline()).thenReturn(true); when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(talents.getPlayerTalents(player)).thenReturn(own);
        when(hub.price(any(), any())).thenReturn(1.0); when(hub.cooling(any(), any())).thenReturn(1.0); when(hub.keys(any())).thenReturn(null);
        when(mana.hasMana(player, 12)).thenReturn(true); when(hub.cast(any(), any(), anyInt())).thenReturn(true);
        own.setTalentLevel("fire_bolt", 2); own.setTalentLevel("fire_aura", 1); own.setSelectedSkill(0, "fire_bolt");
        skills = new TalentSkillManager(plugin, clock::get);
    }
    private void refused() {
        assertFalse(skills.castSkillDirectly(player, "fire_bolt"));
        verify(hub, never()).cast(any(), any(), anyInt()); verify(mana, never()).consumeMana(any(), anyDouble()); assertEquals(0, skills.remaining(player, "fire_bolt"));
    }
    @Test void aCastCostsManaAndTime() {
        assertTrue(skills.castSkillDirectly(player, "fire_bolt"));
        verify(hub).cast(eq(player), argThat(t -> t.id().equals("fire_bolt")), eq(2)); verify(mana).consumeMana(player, 12);
        assertEquals(6000, skills.remaining(player, "fire_bolt")); assertFalse(skills.castSkillDirectly(player, "fire_bolt"));
        clock.addAndGet(5999); assertFalse(skills.castSkillDirectly(player, "fire_bolt")); clock.addAndGet(1); assertTrue(skills.castSkillDirectly(player, "fire_bolt"));
    }
    @Test void aCastWithoutTargetCostsNothing() {
        when(hub.cast(any(), any(), anyInt())).thenReturn(false);
        assertFalse(skills.castSkillDirectly(player, "fire_bolt")); verify(mana, never()).consumeMana(any(), anyDouble()); assertEquals(0, skills.remaining(player, "fire_bolt"));
    }
    @Test void whatIsNotLearnedOrNotCarriedStaysInTheBook() {
        own.setSelectedSkill(0, null); refused(); own.setSelectedSkill(0, "fire_bolt"); own.setTalentLevel("fire_bolt", 0); refused();
        own.setSelectedSkill(1, "fire_aura"); assertFalse(skills.castSkillDirectly(player, "fire_aura")); assertFalse(skills.castSkillDirectly(player, "unknown"));
    }
    @Test void stunnedDeadAndSpectatingPlayersDoNothing() {
        when(controls.stunned(player)).thenReturn(true); refused(); when(controls.stunned(player)).thenReturn(false);
        when(player.isDead()).thenReturn(true); refused(); when(player.isDead()).thenReturn(false);
        when(player.getGameMode()).thenReturn(GameMode.SPECTATOR); refused();
    }
    @Test void townsAreQuiet() { when(targeting.protectedAt(any())).thenReturn(true); refused(); }
    @Test void withoutManaNothingHappens() { when(mana.hasMana(player, 12)).thenReturn(false); refused(); }
    @Test void theSecondPressOfAnOpenSkillIsFree() {
        assertTrue(skills.castSkillDirectly(player, "fire_bolt")); when(hub.again(eq(player), any())).thenReturn(true);
        assertTrue(skills.castSkillDirectly(player, "fire_bolt")); verify(hub, times(1)).cast(any(), any(), anyInt()); verify(mana, times(1)).consumeMana(any(), anyDouble());
    }
    @Test void aFrenzyMakesSkillsCheaperAndFaster() {
        when(hub.price(any(), any())).thenReturn(0.0); when(hub.cooling(any(), any())).thenReturn(.5); when(mana.hasMana(player, 0)).thenReturn(true);
        assertTrue(skills.castSkillDirectly(player, "fire_bolt")); verify(mana).consumeMana(player, 0); assertEquals(3000, skills.remaining(player, "fire_bolt"));
    }
    @Test void keysThatWereTakenOverNoLongerCastThePlayersOwnSkills() {
        when(hub.keys(player)).thenReturn(List.of(new TalentRuntime.Key("飛彈", 0))); when(hub.press(player, 0)).thenReturn(true);
        assertTrue(skills.castSkillDirectly(player, "fire_bolt")); verify(hub).press(player, 0); verify(hub, never()).cast(any(), any(), anyInt());
        own.setSelectedSkill(0, null); own.setSelectedSkill(4, "fire_bolt"); assertTrue(skills.castSkillDirectly(player, "fire_bolt")); verify(hub).cast(any(), any(), anyInt());
    }
    @Test void cooldownsCanBeShortenedButSurviveEverythingElse() {
        skills.castSkillDirectly(player, "fire_bolt"); skills.reduceCooldown(player, "fire_bolt", 2.5); assertEquals(3500, skills.remaining(player, "fire_bolt"));
        skills.reduceCooldown(player, "never_cast", 5); skills.prune(); assertEquals(3500, skills.remaining(player, "fire_bolt"));
        skills.reduceCooldown(player, "fire_bolt", -2); assertEquals(5500, skills.remaining(player, "fire_bolt"), "held back while the skill lasts"); skills.reduceCooldown(player, "fire_bolt", 100); skills.reduceCooldown(player, "fire_bolt", -200); assertEquals(0, skills.remaining(player, "fire_bolt"), "what is over stays over"); skills.prune(); assertEquals(0, skills.remaining(player, "fire_bolt")); assertTrue(skills.castSkillDirectly(player, "fire_bolt"));
        skills.resetCooldowns(player); assertEquals(0, skills.remaining(player, "fire_bolt"));
    }
}
