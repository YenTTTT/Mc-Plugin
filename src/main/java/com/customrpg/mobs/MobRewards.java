package com.customrpg.mobs;

import com.customrpg.CustomRPG;
import com.customrpg.rewards.MobSlainEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** Pays for slain monsters: experience for everybody who fought, loot for the killer, and from elites for each of them. */
public final class MobRewards {
    /** Kills of one moment share a line in the chat. */
    private static final int MOMENT = 20, NAMES = 3;
    /** Ticks in which nobody but the killer can pick something up. */
    private static final int PROTECTED = 200;
    private static final int VANILLA = 5, VANILLA_BOSS = 100;
    private static final Set<String> TREASURES = Set.of("weapon", "armor", "accessory");
    private static final TextColor GREEN = TextColor.color(0x8FCB6B);
    private static final class Earned {
        double experience;
        /** How many shared it, at most. */
        int sharers = 1;
        final Map<String, Integer> kills = new LinkedHashMap<>();
    }
    private final CustomRPG plugin;
    private final Map<UUID, Earned> earned = new HashMap<>();
    private final Set<String> unknown = new HashSet<>();
    public MobRewards(CustomRPG plugin) { this.plugin = plugin; }
    public void shutdown() { List.copyOf(earned.keySet()).forEach(this::pay); }

    public void slain(MobKind kind, MobSlainEvent kill) {
        teach(kind, kill);
        if (kind.is("fight")) return;
        if (kind.tier() == MobKind.Tier.NORMAL) scatter(kind, kill);
        else for (Player player : kill.credited()) hand(player, kind, kill.level());
    }
    /** A creature without a kind. It is worth little and nobody talks about it. */
    public void vanilla(LivingEntity mob, Player killer) {
        if (!(mob instanceof Enemy)) return;
        List<Player> members = plugin.getParties().companions(killer);
        double each = MobExperience.pot(mob instanceof Wither || mob instanceof EnderDragon || mob instanceof Warden ? VANILLA_BOSS : VANILLA, 1, members.size()) / members.size();
        for (Player member : members) learn(member, each, null, members.size());
    }

    // ---- experience

    private void teach(MobKind kind, MobSlainEvent kill) {
        var dealt = plugin.getKillCredit().damage(kill.mob());
        double total = dealt.values().stream().mapToDouble(Double::doubleValue).sum(), worth = MobExperience.worth(kill.level(), kind.tier());
        Map<Object, List<Player>> units = new LinkedHashMap<>();
        for (Player player : kill.credited()) units.computeIfAbsent(unit(player.getUniqueId()), ignored -> new ArrayList<>()).add(player);
        units.forEach((unit, members) -> {
            double part = dealt.entrySet().stream().filter(entry -> unit(entry.getKey()).equals(unit)).mapToDouble(Map.Entry::getValue).sum();
            double each = MobExperience.pot(worth, total > 0 ? part / total : 1, members.size()) / members.size();
            for (Player member : members)
                learn(member, each * MobExperience.gap(kill.level(), plugin.getPlayerStatsManager().getStats(member).getLevel()), kind.name(), members.size());
        });
    }
    /** The party somebody belongs to, or just themselves. */
    private Object unit(UUID player) {
        var party = plugin.getParties().of(player);
        return party == null ? player : party;
    }
    private void learn(Player player, double experience, String name, int sharers) {
        if (experience <= 0) return;
        UUID id = player.getUniqueId();
        Earned mine = earned.computeIfAbsent(id, ignored -> {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> pay(id), MOMENT);
            return new Earned();
        });
        double gear = plugin.getGearEffects() == null ? 1 : plugin.getGearEffects().lesson(player), wish = plugin.getWorldEventManager() == null ? 1 : plugin.getWorldEventManager().blessings().lesson(player);
        mine.experience += experience * gear * wish;
        mine.sharers = Math.max(mine.sharers, sharers);
        if (name != null) mine.kills.merge(name, 1, Integer::sum);
    }
    /** Pays at once what is still open. */
    public void pay(UUID id) {
        Earned mine = earned.remove(id);
        Player player = plugin.getServer().getPlayer(id);
        if (mine == null || player == null) return;
        long experience = Math.max(1, Math.round(mine.experience));
        if (!mine.kills.isEmpty()) {
            var names = mine.kills.entrySet().stream().limit(NAMES).map(kill -> kill.getKey() + (kill.getValue() > 1 ? " ×" + kill.getValue() : "")).toList();
            player.sendMessage(Component.text("+" + experience + " 經驗", GREEN)
                    .append(Component.text("　" + String.join("、", names) + (mine.kills.size() > NAMES ? "…" : "") + (mine.sharers > 1 ? "　" + mine.sharers + " 人平分" : ""), MobBody.GREY)));
        }
        plugin.getPlayerStatsManager().addExp(player, experience);
    }

    // ---- loot

    private void scatter(MobKind kind, MobSlainEvent kill) {
        Location at = kill.mob().getLocation();
        for (var drop : MobLoot.roll(kind, kill.level())) {
            ItemStack item = item(kind, drop);
            if (item == null) continue;
            Item lying = at.getWorld().dropItemNaturally(at, item, fresh -> fresh.setOwner(kill.killer().getUniqueId()));
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (lying.isValid()) lying.setOwner(null); }, PROTECTED);
        }
    }
    private void hand(Player player, MobKind kind, int level) {
        List<Component> goods = new ArrayList<>(), treasures = new ArrayList<>();
        for (var drop : MobLoot.roll(kind, level)) {
            ItemStack item = item(kind, drop);
            if (item == null) continue;
            plugin.getItemRefs().give(player, drop.ref(), drop.amount());
            boolean treasure = TREASURES.contains(drop.ref().substring(0, drop.ref().indexOf(':')));
            (treasure ? treasures : goods).add(item.effectiveName().append(Component.text(drop.amount() > 1 ? " ×" + drop.amount() : "", MobBody.GREY)));
        }
        if (!goods.isEmpty()) player.sendMessage(Component.text("◆ ", MobBody.GOLD).append(Component.text(kind.name() + "留下了 ", MobBody.GREY))
                .append(Component.join(JoinConfiguration.separator(Component.text("、", MobBody.GREY)), goods)));
        for (Component treasure : treasures) player.sendMessage(Component.text("★ ", MobBody.GOLD).append(treasure));
        player.playSound(player.getLocation(), treasures.isEmpty() ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, .6f, 1.2f);
    }
    /** Null for something nobody has made yet. That is said once. */
    private ItemStack item(MobKind kind, MobLoot.Drop drop) {
        ItemStack item = plugin.getItemRefs().create(drop.ref(), drop.amount());
        if (item == null && unknown.add(drop.ref())) plugin.getLogger().warning("[Mobs] " + kind.id() + " 的掉落物不存在：" + drop.ref());
        return item;
    }
}
