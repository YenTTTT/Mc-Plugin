package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.talents.Talent;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * The only way to cast a talent. Hotkeys and focus items both come through here, so learning, loadout, stun,
 * cooldown and mana are checked once and charged only for a cast that really happened.
 */
public class TalentSkillManager {
    private final CustomRPG plugin;
    private final LongSupplier clock;
    private final Map<UUID, Map<String, Long>> ready = new HashMap<>();

    public TalentSkillManager(CustomRPG plugin) { this(plugin, System::currentTimeMillis); }
    TalentSkillManager(CustomRPG plugin, LongSupplier clock) { this.plugin = plugin; this.clock = clock; }

    public boolean castSkillDirectly(Player player, String id) {
        Talent talent = plugin.getTalentManager().findTalent(id);
        var talents = plugin.getTalentManager().getPlayerTalents(player);
        int rank = talents.getTalentLevel(id);
        if (talent == null || !talent.type().castable() || rank <= 0) { player.sendMessage("§c你還沒有學會這個技能。"); return false; }
        if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return false;
        if (!talents.carries(id)) { player.sendMessage("§c請先把這個技能放進技能槽。"); return false; }
        var runtimes = plugin.getTalentRuntimes();
        if (runtimes == null) return false;
        if (runtimes.controls().stunned(player)) { player.sendMessage("§c你被暈住了。"); return false; }
        if (runtimes.targeting().protectedAt(player.getLocation())) { player.sendMessage("§c安全區裡不能施放天賦。"); return false; }
        int key = Arrays.asList(talents.getSelectedSkills()).indexOf(id);
        if (key >= 0 && key < 4 && runtimes.keys(player) != null) return runtimes.press(player, key);
        if (runtimes.again(player, talent)) return true;
        long wait = remaining(player, id);
        if (wait > 0) { player.sendMessage("§c" + talent.name() + " 冷卻中，還要 " + (wait + 999) / 1000 + " 秒。"); return false; }
        var mana = plugin.getManaManager();
        double price = talent.mana() * runtimes.price(player, talent), pace = runtimes.cooling(player, talent);
        if (!mana.hasMana(player, price)) { player.sendMessage("§c魔力不足，需要 " + (int) Math.ceil(price) + "。"); return false; }
        if (!runtimes.cast(player, talent, rank)) return false;
        mana.consumeMana(player, price);
        ready.computeIfAbsent(player.getUniqueId(), one -> new HashMap<>()).put(id, clock.getAsLong() + Math.round(talent.cooldown() * pace * 1000));
        return true;
    }
    /** Milliseconds until a skill can be used again. */
    public long remaining(Player player, String id) {
        return Math.max(0, ready.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(id, 0L) - clock.getAsLong());
    }
    /** Shortens a running cooldown; a branch may reward good play with it. Negative seconds make it longer. One that is over or was reset stays that way. */
    public void reduceCooldown(Player player, String id, double seconds) {
        var own = ready.get(player.getUniqueId());
        if (own != null) own.computeIfPresent(id, (key, at) -> at <= clock.getAsLong() ? at : at - Math.round(seconds * 1000));
    }
    /** Cooldowns survive relogging; only finished ones are dropped. */
    public void prune() {
        long now = clock.getAsLong();
        ready.values().forEach(own -> own.values().removeIf(at -> at <= now));
        ready.values().removeIf(Map::isEmpty);
    }
    public void resetCooldowns(Player player) { ready.remove(player.getUniqueId()); }
}
