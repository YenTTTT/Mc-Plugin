package com.customrpg.listeners;

import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.Map;

/**
 * Names the killer when someone dies to a skill. The game has no sentence for magic from a weapon with a name, and
 * would show the bare key in the chat.
 */
public final class DeathMessageListener implements Listener {
    private static final Map<String, String> BETTER = Map.of(
            "death.attack.magic", "death.attack.indirectMagic", "death.attack.magic.item", "death.attack.indirectMagic.item",
            "death.attack.generic", "death.attack.mob", "death.attack.generic.item", "death.attack.mob.item");

    @EventHandler(priority = EventPriority.LOW) public void onDeath(PlayerDeathEvent event) {
        if (!(event.deathMessage() instanceof TranslatableComponent text) || text.arguments().size() < 2) return;
        String better = BETTER.get(text.key());
        if (better != null) event.deathMessage(text.key(better));
    }
}
