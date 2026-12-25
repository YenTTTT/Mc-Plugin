package com.customrpg.crown.boss;

import com.customrpg.rewards.Reward;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * What a victory is worth. Everybody who fought rolls alone.
 *
 * @param core    always one
 * @param weapons the two weapons of the boss; one of them now and then, and one to choose after the first victory
 * @param set     armour set, one piece now and then
 * @param items   emeralds, essences and the rest, written like any other reward
 */
public record Loot(String core, List<String> weapons, double weaponChance, String set, double setChance, String accessory, double accessoryChance, List<Reward.Entry> items) {
    private static final List<String> PIECES = List.of("helmet", "chestplate", "leggings", "boots");
    public Loot {
        if (weapons.size() != 2) throw new IllegalArgumentException("loot.weapons 要剛好兩把武器，現在有 " + weapons.size() + " 把");
        Explain.within("chances.weapon", weaponChance, 0, 1);
        Explain.within("chances.set", setChance, 0, 1);
        Explain.within("chances.accessory", accessoryChance, 0, 1);
        weapons = List.copyOf(weapons);
        items = List.copyOf(items);
    }
    /** @param chances the chances every boss shares; a boss may have its own */
    static Loot parse(ConfigurationSection loot, ConfigurationSection chances) {
        if (loot == null) throw Explain.missing("loot");
        return new Loot("material:" + need(loot, "core"), loot.getStringList("weapons").stream().map(id -> "weapon:" + id).toList(), chance(loot, chances, "weapon"),
                "armor:" + need(loot, "set"), chance(loot, chances, "set"), "accessory:" + need(loot, "accessory"), chance(loot, chances, "accessory"),
                loot.getStringList("items").stream().map(Reward.Entry::parse).toList());
    }
    private static double chance(ConfigurationSection loot, ConfigurationSection shared, String what) {
        double common = shared == null ? 0 : shared.getDouble(what);
        return loot.getDouble("chances." + what, common);
    }
    private static String need(ConfigurationSection section, String key) {
        String value = section.getString(key);
        if (value == null || value.isBlank()) throw Explain.missing("loot." + key);
        return value;
    }
    /** Every item this boss can give, as references. */
    public List<String> all() {
        List<String> all = new ArrayList<>(List.of(core, accessory));
        all.addAll(weapons);
        PIECES.forEach(piece -> all.add(set + "_" + piece));
        items.forEach(entry -> all.add(entry.ref()));
        return all;
    }
    /** @param luck what came with luck, worth a fanfare */
    public record Haul(List<Reward.Entry> sure, List<Reward.Entry> luck) {
        Reward reward() {
            List<Reward.Entry> all = new ArrayList<>(luck);
            all.addAll(sure);
            return new Reward(0, 0, all);
        }
    }
    public Haul roll(RandomGenerator random) {
        List<Reward.Entry> sure = new ArrayList<>(), luck = new ArrayList<>();
        sure.add(one(core));
        if (random.nextDouble() < weaponChance) luck.add(one(weapons.get(random.nextInt(weapons.size()))));
        if (random.nextDouble() < setChance) luck.add(one(set + "_" + PIECES.get(random.nextInt(PIECES.size()))));
        if (random.nextDouble() < accessoryChance) luck.add(one(accessory));
        sure.addAll(items);
        return new Haul(sure, luck);
    }
    private static Reward.Entry one(String ref) { return new Reward.Entry(ref, 1, 1, 1); }
}
