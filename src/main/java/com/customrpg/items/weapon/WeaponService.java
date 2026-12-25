package com.customrpg.items.weapon;

import com.customrpg.CustomRPG;
import com.customrpg.items.weapon.art.WeaponArts;
import com.customrpg.items.weapon.attack.*;
import com.customrpg.items.weapon.effect.WeaponEffects;
import com.customrpg.managers.WeaponManager;
import org.bukkit.event.Listener;

import java.util.List;

/** Puts together what makes weapons fight: what they do by themselves, their skills, and the attacks that fly. */
public final class WeaponService {
    private final CustomRPG plugin;
    private final WeaponManager weapons;
    private final WeaponEffects effects;
    private final WeaponArts arts;
    private final Shots shots;

    public WeaponService(CustomRPG plugin, WeaponManager weapons) {
        this.plugin = plugin; this.weapons = weapons;
        var hub = plugin.getTalentRuntimes();
        effects = hub.add(new WeaponEffects(hub));
        shots = hub.add(new Shots(hub, effects));
        arts = new WeaponArts(plugin, hub, effects.wards);
        adopt();
    }
    public WeaponArts arts() { return arts; }
    private void adopt() { arts.adopt(weapons).forEach(plugin.getLogger()::warning); }
    /** Reads the weapon files again. */
    public void reload() { weapons.reloadWeapons(); adopt(); }
    /** In the order they have to be registered. */
    public List<Listener> listeners() { return List.of(new WeaponHits(plugin, weapons, effects), new WeaponClicks(plugin, weapons, shots, arts), arts); }
}
