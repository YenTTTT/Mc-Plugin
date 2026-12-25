package com.customrpg.races;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.TalentRuntime;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.function.LongSupplier;

/**
 * The only way to use a racial skill: one per player, chosen by the race, on key 5. Cooldown and mana are charged
 * only for a skill that really happened. The skills themselves are in {@link RaceSeries}.
 */
public final class RacialSkillManager implements Listener {
    /** Written on the player: neither relogging nor a change of race brings the skill back sooner. */
    static final NamespacedKey READY_AT = new NamespacedKey("customrpg", "racial_skill_ready_at");
    private final CustomRPG plugin;
    private final LongSupplier clock;
    private final LentFlight flight;
    private final RaceSeries series;

    public RacialSkillManager(CustomRPG plugin) { this(plugin, System::currentTimeMillis); }
    RacialSkillManager(CustomRPG plugin, LongSupplier clock) {
        this.plugin = plugin; this.clock = clock;
        flight = new LentFlight(plugin, clock);
        series = plugin.getTalentRuntimes().add(new RaceSeries(plugin.getTalentRuntimes(), flight));
    }
    public void start() {
        plugin.getServer().getPluginManager().registerEvents(flight, plugin);
        flight.start();
    }
    public void shutdown() { flight.shutdown(); }

    /** Refuses a skill from races.yml that this plugin cannot carry out. */
    public void check(Talent skill) { series.check(skill); }
    /** The skill of the player's race, or null. */
    public Talent getSkill(Player player) {
        RaceData race = plugin.getRaceManager().getPlayerRaceData(player);
        return race == null ? null : race.getSkill();
    }
    public long remainingSeconds(Player player) {
        Long ready = player.getPersistentDataContainer().get(READY_AT, PersistentDataType.LONG);
        return ready == null ? 0 : Math.max(0, (ready - clock.getAsLong() + 999) / 1000);
    }
    /** Seconds the last use still lasts, for the skill bar. */
    public long activeSeconds(Player player) { return series.lasts(player); }
    public TalentRuntime.Preview preview(Talent skill) { return series.preview(skill.id(), 42); }

    public boolean cast(Player player) {
        if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return false;
        Talent skill = getSkill(player);
        if (skill == null) {
            player.sendMessage(plugin.getRaceManager().getPlayerRaceData(player) == null ? "§c你還沒有選種族。輸入 /race 看看。" : "§c你的種族目前沒有技能。");
            return false;
        }
        var hub = plugin.getTalentRuntimes();
        if (hub.controls().stunned(player)) { player.sendMessage("§c你被暈住了。"); return false; }
        long wait = remainingSeconds(player);
        if (wait > 0) { player.sendMessage("§c" + skill.name() + " 冷卻中，還要 " + wait + " 秒。"); return false; }
        var mana = plugin.getManaManager();
        if (!mana.hasMana(player, skill.mana())) { player.sendMessage("§c魔力不足，需要 " + (int) Math.ceil(skill.mana()) + "。"); return false; }
        if (!hub.cast(series, player, skill, 1)) return false;
        mana.consumeMana(player, skill.mana());
        player.getPersistentDataContainer().set(READY_AT, PersistentDataType.LONG, clock.getAsLong() + Math.round(skill.cooldown() * 1000));
        return true;
    }
    /** Brings the skill back sooner by a share of its cooldown. */
    void hasten(Player player, double share) {
        Talent skill = getSkill(player);
        Long ready = player.getPersistentDataContainer().get(READY_AT, PersistentDataType.LONG);
        if (skill != null && ready != null) player.getPersistentDataContainer().set(READY_AT, PersistentDataType.LONG, ready - Math.round(skill.cooldown() * share * 1000));
    }
    /** Ends what a racial skill left running, for example because the race changed. */
    public void cancel(Player player) { series.cancel(player); }

    /** After the weapon decided the hit and before the balance limits it. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || SkillDamageGuard.isTransfer(target)) return;
        Entity damager = event.getDamager();
        if (target instanceof Player victim && series.dodge(victim, damager)) { event.setCancelled(true); return; }
        Player source = CombatBalance.playerSource(damager);
        if (source == null) return;
        // A bolt or a bullet strikes in the name of its owner. It is an ordinary attack, but from afar.
        boolean afar = plugin.getCombatBalance() != null && plugin.getCombatBalance().directBasic(source) != null;
        if (SkillDamageGuard.isSkillDamage(source) && !afar) return;
        double factor = series.basicFactor(source, target, damager instanceof Player && !afar);
        if (factor != 1) event.setDamage(event.getDamage() * factor);
    }
}
