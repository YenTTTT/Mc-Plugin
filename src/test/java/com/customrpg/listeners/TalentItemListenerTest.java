package com.customrpg.listeners;

import com.customrpg.managers.*;
import com.customrpg.players.PlayerTalents;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.testing.TestItems;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.mockito.Mockito.*;

/** The focus item of a branch casts what is carried of that branch, and nothing else. */
class TalentItemListenerTest {
    final TalentTree fire = Arena.bundled(TalentBranch.FIRE);
    final PlayerTalents own = new PlayerTalents();
    TalentSkillManager skills; TalentItemListener listener; Player player;

    @BeforeEach void setup() {
        TalentManager talents = mock(TalentManager.class); skills = mock(TalentSkillManager.class); player = mock(Player.class);
        when(talents.getAllTalentTrees()).thenReturn(Map.of(TalentBranch.FIRE, fire, TalentBranch.DARK, TalentTree.empty(TalentBranch.DARK)));
        when(talents.getPlayerTalents(player)).thenReturn(own); when(talents.findTalent(any())).thenAnswer(call -> fire.talent(call.getArgument(0)));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.isOnline()).thenReturn(true); when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        own.setSelectedSkill(0, "fire_spark"); own.setSelectedSkill(3, "fire_wave");
        listener = new TalentItemListener(talents, skills);
    }
    private PlayerInteractEvent click(Material held, Action action, boolean refused) {
        PlayerInteractEvent event = mock(PlayerInteractEvent.class); ItemStack item = TestItems.of(held, 1);
        when(event.getHand()).thenReturn(EquipmentSlot.HAND); when(event.getItem()).thenReturn(item); when(event.getAction()).thenReturn(action); when(event.getPlayer()).thenReturn(player);
        when(event.useItemInHand()).thenReturn(refused ? Event.Result.DENY : Event.Result.DEFAULT); when(event.useInteractedBlock()).thenReturn(Event.Result.ALLOW);
        listener.onInteract(event);
        return event;
    }
    @Test void rightClickCastsAndSneakingChoosesTheNext() {
        Material focus = Material.matchMaterial(fire.focus());
        verify(click(focus, Action.RIGHT_CLICK_AIR, false)).setCancelled(true); verify(skills).castSkillDirectly(player, "fire_spark");
        when(player.isSneaking()).thenReturn(true); click(focus, Action.RIGHT_CLICK_BLOCK, false); verifyNoMoreInteractions(skills);
        when(player.isSneaking()).thenReturn(false); click(focus, Action.RIGHT_CLICK_BLOCK, false); verify(skills).castSkillDirectly(player, "fire_wave");
    }
    @Test void otherItemsClicksAndRefusedClicksAreLeftAlone() {
        Material focus = Material.matchMaterial(fire.focus());
        verify(click(Material.STICK, Action.RIGHT_CLICK_AIR, false), never()).setCancelled(anyBoolean()); verify(click(focus, Action.LEFT_CLICK_AIR, false), never()).setCancelled(anyBoolean());
        verify(click(focus, Action.RIGHT_CLICK_AIR, true), never()).setCancelled(anyBoolean());
        own.setSelectedSkill(0, null); own.setSelectedSkill(3, null); verify(click(focus, Action.RIGHT_CLICK_AIR, false), never()).setCancelled(anyBoolean());
        verifyNoInteractions(skills);
    }
}
