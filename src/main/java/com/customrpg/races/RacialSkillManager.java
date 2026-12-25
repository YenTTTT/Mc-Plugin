package com.customrpg.races;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.races.people.*;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.TalentRuntime;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.function.LongSupplier;
import java.util.stream.*;

/**
 * The only way to use a racial skill. Of the skills of their race players carry two, on key 5 and on Shift and 5. Cooldown and mana
 * are charged only for a skill that really happened, and a second press is free. What the skills do is in the package people.
 */
public final class RacialSkillManager implements Listener {
    /** The keys in short for the skill bar and in words for everything else. Their places are the numbers below: 0 and 1. */
    public static final List<String> KEYS = List.of("5", "⇧5"), KEY_NAMES = List.of("數字鍵 5", "Shift＋5");
    /** Written on the player, one for every place in the list of a race: neither relogging nor a change of race brings a skill back sooner. */
    private static final List<NamespacedKey> READY_AT = Stream.of("", "_2", "_3").map(place -> new NamespacedKey("customrpg", "racial_skill_ready_at" + place)).toList();
    private static final NamespacedKey CARRIED = new NamespacedKey("customrpg", "racial_skills");
    private final CustomRPG plugin;
    private final LongSupplier clock;
    private final List<RaceRuntime> peoples;

    public RacialSkillManager(CustomRPG plugin) { this(plugin, System::currentTimeMillis); }
    RacialSkillManager(CustomRPG plugin, LongSupplier clock) {
        this.plugin = plugin; this.clock = clock;
        peoples = Peoples.all(plugin.getTalentRuntimes());
        peoples.forEach(plugin.getTalentRuntimes()::add);
    }
    private RaceRuntime of(String id) { for (RaceRuntime people : peoples) if (people.skills().contains(id)) return people; return null; }

    /** Refuses a skill or a trait from races.yml that this plugin cannot carry out. */
    public void check(Talent gift) {
        RaceRuntime people = of(gift.id());
        if (people == null) throw new IllegalArgumentException("插件裡沒有 " + gift.id());
        people.check(gift);
    }

    // ---- what a player carries

    private RaceData race(Player player) { return plugin.getRaceManager().getPlayerRaceData(player); }
    private List<Talent> unlocked(Player player) {
        RaceData race = race(player); int level = race == null ? 0 : plugin.getPlayerStatsManager().getStats(player).getLevel();
        return race == null ? List.of() : race.getSkills().stream().filter(skill -> skill.level() <= level).map(RaceData.Skill::talent).toList();
    }
    private static int find(List<Talent> skills, String id) { for (int i = 0; i < skills.size(); i++) if (skills.get(i) != null && skills.get(i).id().equals(id)) return i; return -1; }
    /** What lies on key 5, and after it what lies on Shift and 5. Where the player has not chosen, the first skills of the race lie there. */
    public List<Talent> carried(Player player) {
        List<Talent> unlocked = unlocked(player), carried = new ArrayList<>(Collections.nCopies(KEYS.size(), null));
        String[] chosen = player.getPersistentDataContainer().getOrDefault(CARRIED, PersistentDataType.STRING, "").split(",");
        for (int key = 0; key < Math.min(chosen.length, KEYS.size()); key++) { int place = find(unlocked, chosen[key]); if (place >= 0) carried.set(key, unlocked.get(place)); }
        for (Talent skill : unlocked) { int free = carried.indexOf(null); if (free >= 0 && find(carried, skill.id()) < 0) carried.set(free, skill); }
        carried.removeIf(Objects::isNull);
        return carried;
    }
    /** Puts a skill on one of the keys. If it lies on the other one already, the two change places. False when the player cannot use it yet. */
    public boolean carry(Player player, String id, int key) {
        List<Talent> unlocked = unlocked(player), carried = carried(player);
        int place = find(unlocked, id), from = find(carried, id);
        if (place < 0) return false;
        if (key >= carried.size()) return from >= 0;
        if (from >= 0) Collections.swap(carried, from, key); else carried.set(key, unlocked.get(place));
        player.getPersistentDataContainer().set(CARRIED, PersistentDataType.STRING, carried.stream().map(Talent::id).collect(Collectors.joining(",")));
        return true;
    }

    // ---- using it

    private NamespacedKey readyAt(Player player, Talent skill) {
        RaceData race = race(player); int place = race == null ? -1 : find(race.getSkills().stream().map(RaceData.Skill::talent).toList(), skill.id());
        return READY_AT.get(Math.clamp(place, 0, READY_AT.size() - 1));
    }
    public long remainingSeconds(Player player, Talent skill) {
        Long ready = player.getPersistentDataContainer().get(readyAt(player, skill), PersistentDataType.LONG);
        return ready == null ? 0 : Math.max(0, (ready - clock.getAsLong() + 999) / 1000);
    }
    /** Seconds the last use still lasts, for the skill bar. */
    public long activeSeconds(Player player, Talent skill) { return of(skill.id()).lasts(player, skill.id()); }
    /** Whether pressing the key again does something now, for free. */
    public boolean open(Player player, Talent skill) { return of(skill.id()).open(player, skill); }
    /** Null when there is nothing to see. */
    public TalentRuntime.Preview preview(Talent gift) { return of(gift.id()).preview(gift.id(), 42); }

    /** Uses what lies on a key. Whoever has only one skill reaches it with both. */
    public boolean cast(Player player, int key) {
        if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return false;
        List<Talent> carried = carried(player);
        if (carried.isEmpty()) { player.sendMessage(race(player) == null ? "§c你還沒有選種族。輸入 /race 看看。" : "§c你的種族目前沒有技能。"); return false; }
        Talent skill = carried.get(Math.min(key, carried.size() - 1)); RaceRuntime people = of(skill.id());
        var hub = plugin.getTalentRuntimes();
        if (hub.controls().stunned(player)) { player.sendMessage("§c你被暈住了。"); return false; }
        if (hub.again(people, player, skill)) return true;
        long wait = remainingSeconds(player, skill);
        if (wait > 0) { player.sendMessage("§c" + skill.name() + " 冷卻中，還要 " + wait + " 秒。"); return false; }
        var mana = plugin.getManaManager();
        if (!mana.hasMana(player, skill.mana())) { player.sendMessage("§c魔力不足，需要 " + (int) Math.ceil(skill.mana()) + "。"); return false; }
        if (!hub.cast(people, player, skill, 1)) return false;
        mana.consumeMana(player, skill.mana());
        player.getPersistentDataContainer().set(readyAt(player, skill), PersistentDataType.LONG, clock.getAsLong() + Math.round(skill.cooldown() * 1000));
        return true;
    }
    /** Brings a skill back sooner by a share of its cooldown. */
    public void hasten(Player player, Talent skill, double share) {
        NamespacedKey key = readyAt(player, skill); Long ready = player.getPersistentDataContainer().get(key, PersistentDataType.LONG);
        if (ready != null) player.getPersistentDataContainer().set(key, PersistentDataType.LONG, ready - Math.round(skill.cooldown() * share * 1000));
    }
    /** For administrators who try out skills. */
    public void resetCooldowns(Player player) { READY_AT.forEach(player.getPersistentDataContainer()::remove); }
    /** Ends what racial skills left running, for example because the race changed. */
    public void cancel(Player player) { for (RaceRuntime people : peoples) people.cancel(player); }

    /** After the weapon decided the hit and before the balance limits it. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || SkillDamageGuard.isTransfer(target)) return;
        Entity damager = event.getDamager();
        if (target instanceof Player victim) for (RaceRuntime people : peoples) if (people.dodges(victim, damager)) { event.setCancelled(true); return; }
        Player source = CombatBalance.playerSource(damager);
        if (source == null || !plugin.getTalentRuntimes().targeting().enemy(source, target)) return;
        // A bolt or a bullet strikes in the name of its owner. It is an ordinary attack, but from afar.
        boolean afar = plugin.getCombatBalance() != null && plugin.getCombatBalance().directBasic(source) != null;
        boolean skill = SkillDamageGuard.isSkillDamage(source) && !afar;
        double factor = 1;
        for (RaceRuntime people : peoples) factor *= skill ? people.skillFactor(source, target) : people.factor(source, target, damager instanceof Player && !afar);
        if (factor != 1) event.setDamage(event.getDamage() * factor);
    }
}
