package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.Armoury;
import com.customrpg.items.weapon.effect.*;
import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.WeaponData;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** An arena in which the hero, who has learned no talent, holds a bundled weapon and may use its skill as often as the test likes. */
final class ArtStage {
    final Arena arena = Arena.of(TalentBranch.FIRE);
    final WeaponManager weapons = Armoury.copy(arena.plugin);
    final WeaponEffects effects = new WeaponEffects(arena.hub);
    final WeaponArts arts;
    ArtStage() {
        arena.without(arena.tree.talents().keySet().toArray(String[]::new));
        arena.hub.add(effects);
        arts = new WeaponArts(arena.plugin, arena.hub, effects.wards);
        assertEquals(List.of(), arts.adopt(weapons));
        arena.hero.memory.put("Inventory", mock(org.bukkit.inventory.PlayerInventory.class));
    }
    /** The bundled weapons with a skill; -Dweapons=id,id keeps only those. */
    static List<String> armed() {
        ArtStage stage = new ArtStage(); String only = System.getProperty("weapons", "");
        return stage.weapons.getWeaponKeys().stream().filter(id -> stage.weapon(id).art() != null && (only.isBlank() || List.of(only.split(",")).contains(id))).sorted().toList();
    }
    WeaponData weapon(String id) { return weapons.getWeaponData(id); }
    boolean perform(String id) { return arts.perform(arena.player, weapon(id)); }
    /** The second press, and whether it would do something now. */
    boolean again(String id) { return arts.again(arena.player, weapon(id)); }
    boolean open(String id) { return arts.open(arena.player, weapon(id)); }
}
