package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.Armoury;
import com.customrpg.items.weapon.effect.WeaponEffects;
import com.customrpg.managers.WeaponManager;
import com.customrpg.races.*;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Brawl.Toy;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * A player has a people, weapons and two branches of talents at the same time. One hero uses all of it at random, see {@link Brawl}.
 * More games than usual: -Dmixed.games=300, a certain one: -Dmixed.first=17 -Dmixed.games=1
 */
class MixedArtsTest {
    static IntStream games() { int first = Integer.getInteger("mixed.first", 1); return IntStream.range(first, first + Integer.getInteger("mixed.games", 12)); }

    @ParameterizedTest @MethodSource("games")
    void everythingGoesTogether(int game) {
        Random luck = new Random(game * 104729L);
        List<String> peoples = List.copyOf(RaceStage.RACES.keySet()); String race = peoples.get(game % peoples.size());
        RaceStage stage = new RaceStage(race); Arena arena = stage.arena.master(); arena.hero.memory.put("Inventory", mock(PlayerInventory.class));
        WeaponManager weapons = Armoury.copy(arena.plugin); WeaponEffects effects = new WeaponEffects(arena.hub); arena.hub.add(effects);
        WeaponArts arts = new WeaponArts(arena.plugin, arena.hub, effects.wards); assertEquals(List.of(), arts.adopt(weapons));

        // Four weapons to change between, the three skills of the people, two branches: about a third of the presses for each.
        List<String> armed = new ArrayList<>(weapons.getWeaponKeys().stream().filter(id -> weapons.getWeaponData(id).art() != null).sorted().toList()); Collections.shuffle(armed, luck);
        List<String> carried = armed.subList(0, 4); TalentBranch[] all = TalentBranch.values(); TalentBranch first = all[luck.nextInt(all.length)], second = all[luck.nextInt(all.length)];
        List<Toy> toys = new ArrayList<>(Brawl.talents(arena, List.of(first, second)));
        int share = toys.size();
        List<Toy> own = RaceStage.RACES.get(race).getSkills().stream().map(skill -> skill.talent().id()).map(id -> new Toy(id, () -> stage.open(id), () -> stage.cast(id), () -> stage.again(id))).toList();
        List<Toy> arms = carried.stream().map(weapons::getWeaponData).map(weapon -> new Toy(weapon.getKey(), () -> arts.open(arena.player, weapon), () -> arts.perform(arena.player, weapon), () -> arts.again(arena.player, weapon))).toList();
        for (List<Toy> some : List.of(own, arms)) for (int i = 0; i < share; i++) toys.add(some.get(i % some.size()));

        Brawl brawl = new Brawl(arena, luck, toys);
        brawl.strike = foe -> { if (!foe.dead()) stage.swing(foe); };
        brawl.blow = (foe, amount) -> { var event = RaceStage.attack(foe.body, arena.hero, amount); stage.skills.onDamage(event); if (!event.isCancelled()) arena.blow(foe, event.getDamage()); };
        brawl.farewell = () -> stage.become(null);
        brawl.run("game " + game + " of a " + race + " with " + carried + " and " + first + " and " + second);
    }
}
