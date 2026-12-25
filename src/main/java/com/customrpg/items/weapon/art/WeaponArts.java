package com.customrpg.items.weapon.art;

import com.customrpg.CustomRPG;
import com.customrpg.gui.ActionBar;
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

/**
 * The skills of special weapons: who can perform them, and what they cost. Mana and cooldown are charged only for one that
 * really happened; the second press of one that is still going on is free.
 */
public final class WeaponArts implements Listener {
    /** A click on a block arrives twice, and a button held down clicks every four ticks. Both are one press: the hand has to let go in between. */
    private static final int HELD = 5;
    private static final TextColor OPEN = TextColor.color(0x7FE08A), REST = TextColor.color(0x8A8A8A);
    private final CustomRPG plugin;
    private final TalentRuntimes hub;
    private final List<ArtRuntime> runtimes;
    private final Map<UUID, Map<String, Long>> ready = new HashMap<>();
    private final Map<UUID, Long> pressed = new HashMap<>();

    public WeaponArts(CustomRPG plugin, TalentRuntimes hub, Wards wards) {
        this.plugin = plugin; this.hub = hub;
        runtimes = List.of(new StarArts(hub, wards), new VillageArts(hub, wards), new EliteArts(hub, wards), new CaptainArts(hub, wards), new BossArts(hub, wards), new WarlordArts(hub, wards),
                new RelicArts(hub, wards), new EmberRelicArts(hub, wards), new GunArts(hub, wards), new EventArts(hub, wards));
        runtimes.forEach(hub::add);
    }
    /** For administrators who try out skills. */
    public void resetCooldowns(Player player) { ready.remove(player.getUniqueId()); }
    /** Every kind of skill that a weapon file may name. */
    public Set<String> types() {
        Set<String> types = new TreeSet<>();
        for (ArtRuntime runtime : runtimes) types.addAll(runtime.types());
        return types;
    }
    private ArtRuntime of(String type) { return runtimes.stream().filter(runtime -> runtime.skills().contains(type)).findFirst().orElse(null); }

    /** Looks at the skills of all weapons after the files were read. What cannot be performed is taken off its weapon, which then says nothing about it. */
    public List<String> adopt(WeaponManager weapons) {
        List<String> problems = new ArrayList<>();
        runtimes.forEach(ArtRuntime::forgetAll);
        for (String id : weapons.getWeaponKeys()) {
            var art = weapons.getWeaponData(id).art();
            if (art == null) continue;
            ArtRuntime runtime = of(art.type());
            try {
                if (runtime == null) throw new IllegalArgumentException("沒有「" + art.type() + "」這種絕招。可以寫的是 " + String.join("、", types()));
                runtime.check(art.skill());
            } catch (IllegalArgumentException error) {
                weapons.rearm(id, null);
                problems.add("config/weapons 的 " + id + "，art：" + Explain.why(error) + "。這把武器先當作沒有絕招");
                continue;
            }
            if (art.again() != null) try { runtime.check(art.again()); }
            catch (IllegalArgumentException error) {
                art = art.alone(); weapons.rearm(id, art);
                problems.add("config/weapons 的 " + id + "，art.again：" + Explain.why(error) + "。這把武器先當作沒有接招");
            }
            runtime.adopt(art, weapons.getWeaponData(id).theme());
        }
        return problems;
    }

    // ---- performing

    /** Performs the skill without asking for mana or cooldown. */
    public boolean perform(Player player, WeaponData weapon) { return hub.cast(of(weapon.art().type()), player, weapon.art().skill(), 1); }
    /** The second press. False when the skill of this weapon offers nothing now. */
    public boolean again(Player player, WeaponData weapon) { return hub.again(of(weapon.art().type()), player, weapon.art().skill()); }
    /** Whether a second press would do something now. */
    public boolean open(Player player, WeaponData weapon) { return of(weapon.art().type()).open(player, weapon.art().skill()); }
    /** The same for whatever weapon it was; asked very often. */
    public boolean offering(Player player) { return runtimes.stream().anyMatch(runtime -> runtime.offering(player)); }

    private long seconds(Player player, String weapon) { return (Math.max(0, ready.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(weapon, 0L) - hub.now()) + 19) / 20; }
    /** One click of the player with this weapon in hand. */
    public boolean use(Player player, WeaponData weapon) {
        Long last = pressed.put(player.getUniqueId(), hub.now());
        if (last != null && hub.now() - last <= HELD) return false;
        if (again(player, weapon)) return true;
        Talent skill = weapon.art().skill();
        long wait = seconds(player, weapon.getKey());
        if (wait > 0) return say(player, skill.name() + "　還要 " + wait + " 秒", NamedTextColor.GRAY);
        var mana = plugin.getManaManager();
        if (!mana.hasMana(player, skill.mana())) return say(player, skill.name() + "　魔力不足，需要 " + (int) Math.ceil(skill.mana()), NamedTextColor.RED);
        if (hub.targeting().protectedAt(player.getLocation())) return say(player, "這裡不能放絕招。會嚇到雞。", NamedTextColor.GRAY);
        if (!perform(player, weapon)) return false;
        mana.consumeMana(player, skill.mana());
        ready.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(weapon.getKey(), hub.now() + Math.round(skill.cooldown() * 20));
        return true;
    }
    private static boolean say(Player player, String text, TextColor color) { ActionBar.say(player, Component.text(text, color), 1000); return false; }

    /** The skill of the weapon in hand for the line above the hotbar: which click, whether it is ready, and what a second press would do now. Null without one. */
    public Component line(Player player) {
        WeaponData weapon = plugin.getWeaponManager().held(player);
        if (weapon == null || weapon.art() == null) return null;
        String key = ArtKey.of(weapon).text + "　";
        if (weapon.art().again() != null && open(player, weapon)) return Component.text("▶ " + key + weapon.art().again().name(), OPEN, TextDecoration.BOLD);
        long wait = seconds(player, weapon.getKey());
        return Component.text(key, REST).append(Component.text(weapon.art().skill().name() + (wait > 0 ? " " + wait : ""), wait > 0 ? REST : weapon.getRarity().color));
    }
    /** Leaving does not make a skill ready sooner; only what is over is forgotten. */
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        pressed.remove(event.getPlayer().getUniqueId());
        ready.values().forEach(times -> times.values().removeIf(at -> at <= hub.now()));
        ready.values().removeIf(Map::isEmpty);
    }
}
