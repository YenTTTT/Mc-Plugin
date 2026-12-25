package com.customrpg.listeners;

import com.customrpg.managers.*;
import com.customrpg.talents.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;

import java.util.*;

/**
 * Casting with an item in hand instead of hotkeys. Every branch has one focus item: right-click casts the chosen
 * skill of that branch, sneaking and right-clicking chooses the next one.
 */
public final class TalentItemListener implements Listener {
    private final TalentManager talents;
    private final TalentSkillManager skills;
    private final Map<UUID, Map<TalentBranch, String>> chosen = new HashMap<>();

    public TalentItemListener(TalentManager talents, TalentSkillManager skills) { this.talents = talents; this.skills = skills; }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getItem() == null) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        // Vanilla denies only the block use when the air is clicked; a denied item use means another plugin took the click.
        if (event.useItemInHand() == Event.Result.DENY || action == Action.RIGHT_CLICK_BLOCK && event.useInteractedBlock() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return;
        TalentBranch branch = focus(event.getItem().getType());
        if (branch == null) return;
        List<Talent> carried = talents.getPlayerTalents(player).equippedSkills().stream().map(talents::findTalent)
                .filter(talent -> talent != null && talent.branch() == branch).toList();
        if (carried.isEmpty()) return;
        var own = chosen.computeIfAbsent(player.getUniqueId(), key -> new EnumMap<>(TalentBranch.class));
        int index = 0;
        for (int i = 0; i < carried.size(); i++) if (carried.get(i).id().equals(own.get(branch))) index = i;
        event.setCancelled(true);
        if (player.isSneaking()) {
            Talent next = carried.get((index + 1) % carried.size());
            own.put(branch, next.id());
            player.sendMessage("§7右鍵施放：§e" + next.name());
            return;
        }
        skills.castSkillDirectly(player, carried.get(index).id());
    }
    private TalentBranch focus(Material held) {
        for (TalentTree tree : talents.getAllTalentTrees().values()) if (!tree.talents().isEmpty() && held.name().equals(tree.focus())) return tree.branch();
        return null;
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { chosen.remove(event.getPlayer().getUniqueId()); }
}
