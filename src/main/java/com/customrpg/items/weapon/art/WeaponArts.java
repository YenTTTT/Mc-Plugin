package com.customrpg.items.weapon.art;

import com.customrpg.CustomRPG;
import com.customrpg.items.weapon.ArtKey;
import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.WeaponData;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.TalentRuntimes;
import com.customrpg.utils.Explain;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

import java.util.*;

/** The skills of special weapons: who can perform them, and what they cost. Mana and cooldown are charged only for one that really happened. */
public final class WeaponArts implements Listener {
    /** A click on a block arrives twice. */
    private static final int GATE = 4;
    private final CustomRPG plugin;
    private final TalentRuntimes hub;
    private final List<ArtRuntime> runtimes;
    private final Map<UUID, Map<String, Long>> ready = new HashMap<>();
    private final Map<UUID, Long> tried = new HashMap<>();

    public WeaponArts(CustomRPG plugin, TalentRuntimes hub, Wards wards) {
        this.plugin = plugin; this.hub = hub;
        runtimes = List.of(new BossArts(hub, wards), new RelicArts(hub, wards), new EliteArts(hub, wards), new GunArts(hub, wards), new EventArts(hub, wards));
        runtimes.forEach(hub::add);
    }
    /** Every kind of skill that a weapon file may name. */
    public Set<String> types() {
        Set<String> types = new TreeSet<>();
        for (ArtRuntime runtime : runtimes) types.addAll(runtime.skills());
        return types;
    }
    private ArtRuntime of(String type) { return runtimes.stream().filter(runtime -> runtime.skills().contains(type)).findFirst().orElse(null); }

    /** Looks at the skills of all weapons after the files were read. One that cannot be performed is taken off its weapon, which then says nothing about it. */
    public List<String> adopt(WeaponManager weapons) {
        List<String> problems = new ArrayList<>();
        runtimes.forEach(ArtRuntime::forgetAll);
        for (String id : weapons.getWeaponKeys()) {
            WeaponData weapon = weapons.getWeaponData(id);
            if (weapon.art() == null) continue;
            try {
                ArtRuntime runtime = of(weapon.art().type());
                if (runtime == null) throw new IllegalArgumentException("沒有「" + weapon.art().type() + "」這種絕招。可以寫的是 " + String.join("、", types()));
                runtime.check(weapon.art().skill());
                runtime.adopt(weapon.art().skill(), weapon.theme());
            } catch (IllegalArgumentException error) {
                weapons.dropArt(id);
                problems.add("config/weapons 的 " + id + "，art：" + Explain.why(error) + "。這把武器先當作沒有絕招");
            }
        }
        return problems;
    }
    /** Performs the skill without asking for mana or cooldown. */
    public boolean perform(Player player, WeaponData weapon) { return hub.cast(of(weapon.art().type()), player, weapon.art().skill(), 1); }

    private long seconds(Player player, String weapon) { return (Math.max(0, ready.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(weapon, 0L) - hub.now()) + 19) / 20; }
    public boolean use(Player player, WeaponData weapon) {
        if (tried.getOrDefault(player.getUniqueId(), 0L) > hub.now()) return false;
        tried.put(player.getUniqueId(), hub.now() + GATE);
        Talent skill = weapon.art().skill();
        long wait = seconds(player, weapon.getKey());
        if (wait > 0) return say(player, skill.name() + "　還要 " + wait + " 秒", NamedTextColor.GRAY);
        var mana = plugin.getManaManager();
        if (!mana.hasMana(player, skill.mana())) return say(player, skill.name() + "　魔力不足，需要 " + (int) Math.ceil(skill.mana()), NamedTextColor.RED);
        if (hub.targeting().protectedAt(player.getLocation())) return say(player, "這裡不能放絕招。會嚇到雞。", NamedTextColor.GRAY);
        if (!perform(player, weapon)) return false;
        mana.consumeMana(player, skill.mana());
        ready.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(weapon.getKey(), hub.now() + Math.round(skill.cooldown() * 20));
        player.sendActionBar(Component.text(skill.name(), weapon.getRarity().color).append(Component.text("　" + Math.round(skill.cooldown()) + " 秒後再來", NamedTextColor.GRAY)));
        return true;
    }
    private static boolean say(Player player, String text, TextColor color) { player.sendActionBar(Component.text(text, color)); return false; }

    /** Taking a weapon in hand says which click releases its skill, and whether it is ready. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        WeaponData weapon = plugin.getWeaponManager().weapon(event.getPlayer().getInventory().getItem(event.getNewSlot()));
        if (weapon == null || weapon.art() == null) return;
        long wait = seconds(event.getPlayer(), weapon.getKey());
        event.getPlayer().sendActionBar(Component.text(ArtKey.of(weapon).text + "：", NamedTextColor.GRAY).append(Component.text(weapon.art().skill().name(), weapon.getRarity().color))
                .append(Component.text(wait > 0 ? "　還要 " + wait + " 秒" : "", NamedTextColor.GRAY)));
    }
    /** Leaving does not make a skill ready sooner; only what is over is forgotten. */
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        tried.remove(event.getPlayer().getUniqueId());
        ready.values().forEach(times -> times.values().removeIf(at -> at <= hub.now()));
        ready.values().removeIf(Map::isEmpty);
    }
}
