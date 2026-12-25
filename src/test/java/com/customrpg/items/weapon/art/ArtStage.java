package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.Armoury;
import com.customrpg.items.weapon.effect.*;
import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.WeaponData;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;

import static org.junit.jupiter.api.Assertions.*;

/** An arena in which the hero holds a bundled weapon and may use its skill as often as the test likes. */
final class ArtStage {
    final Arena arena = Arena.of(TalentBranch.FIRE);
    final WeaponManager weapons = Armoury.open(arena.plugin);
    final WeaponEffects effects = new WeaponEffects(arena.hub);
    final WeaponArts arts;
    ArtStage() {
        arena.hub.add(effects);
        arts = new WeaponArts(arena.plugin, arena.hub, effects.wards);
        assertEquals(java.util.List.of(), arts.adopt(weapons));
    }
    WeaponData weapon(String id) { return weapons.getWeaponData(id); }
    boolean perform(String id) { return arts.perform(arena.player, weapon(id)); }
}
