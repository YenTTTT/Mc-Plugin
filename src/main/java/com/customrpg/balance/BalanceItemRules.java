package com.customrpg.balance;

import com.customrpg.equipment.*;
import com.customrpg.managers.WeaponManager;
import com.customrpg.players.*;
import java.util.*;

/** Canonical template budgets; old item IDs retain identity but cannot retain old combat numbers. */
public final class BalanceItemRules {
    private BalanceItemRules() {}

    public static InitialBalanceModel.Weapon weapon(WeaponManager.WeaponCategory category) {
        if (category == null) return InitialBalanceModel.Weapon.SWORD;
        return switch (category) {
            case TWO_HAND_SWORD -> InitialBalanceModel.Weapon.GREATSWORD;
            case AXE -> InitialBalanceModel.Weapon.AXE;
            case TWO_HAND_AXE -> InitialBalanceModel.Weapon.GREATAXE;
            case SCYTHE, TWO_HAND_SCYTHE -> InitialBalanceModel.Weapon.SCYTHE;
            case STAFF -> InitialBalanceModel.Weapon.STAFF;
            case BOW -> InitialBalanceModel.Weapon.BOW;
            case FIREARM -> InitialBalanceModel.Weapon.FIREARM;
            case SPEAR, TWO_HAND_STAFF -> InitialBalanceModel.Weapon.SPEAR;
            default -> InitialBalanceModel.Weapon.SWORD;
        };
    }

    public static int vanillaLevel(String material) {
        if (material.contains("NETHERITE")) return 58;
        if (material.contains("DIAMOND") || material.equals("MACE")) return 38;
        if (material.equals("TRIDENT")) return 28;
        if (material.contains("IRON")) return 18;
        if (material.contains("STONE") || material.contains("GOLD") || material.contains("CHAINMAIL")) return 8;
        return 1;
    }

    /** Damage and speed always follow from category and level, whatever a file or a recipe says. */
    public static WeaponManager.WeaponData normalize(WeaponManager.WeaponData data) {
        int level = BalanceMigration.level(data.getMinLevel());
        var model = weapon(data.getCategory());
        Map<String,Object> extra = new HashMap<>(data.getExtra());
        extra.put("base-damage", InitialBalanceModel.weaponAttack(level, model));
        extra.put("attack-speed", model.attacksPerSecond - 4);
        extra.put("armor-pierce", data.effect() == null ? 0.0 : data.effect().value("armor") * 100);
        return data.balanced(level, extra);
    }

    /** Every step of rarity makes the attributes a thing has of its own a tenth stronger. Damage and armour know nothing of it. */
    private static double rarity(int step) { return 1 + .1 * step; }
    /** The attribute the ordinary attacks of a category grow with. */
    public static Stat main(WeaponManager.WeaponCategory category) { return PointAdvice.of(weapon(category).primary); }
    /** What a weapon adds to its holder: the first attribute in full, the second half as much. */
    public static Map<Stat,Integer> held(int level, WeaponManager.WeaponRarity rarity, List<Stat> gives) {
        double main = (3 + .25 * (BalanceMigration.level(level) - 1)) * rarity(rarity.ordinal());
        Map<Stat,Integer> result = new LinkedHashMap<>();
        for (Stat stat : gives) result.put(stat, (int) Math.round(result.isEmpty() ? main : main / 2));
        return result;
    }

    private static int index(EquipmentSlot slot) {
        return switch (slot) {
            case HELMET -> 0; case CHESTPLATE -> 1; case LEGGINGS -> 2; case BOOTS -> 3;
            case RING_1, RING_2 -> 4; case NECKLACE -> 5; default -> -1;
        };
    }

    /**
     * What armour, one ring and a necklace of one level come to together. It lies above the gear all monsters are measured by,
     * and from the first level every piece has a share of it, so whoever wears something always feels it.
     */
    public static InitialBalanceModel.Gear kit(int level) {
        int n = BalanceMigration.level(level) - 1;
        return new InitialBalanceModel.Gear(6 + Math.floor(.4 * n), 4 + Math.floor(.2 * n), 10 + Math.floor(.5 * n));
    }
    /** What one piece of a set or one accessory adds of the attribute it has of its own. An accessory has nothing else to give, so it gives a little more. */
    public static int own(int level, EquipmentSlot slot, EquipmentRarity rarity) {
        double plain = slot.isArmor() ? 1 + .045 * (BalanceMigration.level(level) - 1) : 1.6 + .055 * (BalanceMigration.level(level) - 1);
        return (int) Math.round(plain * rarity(rarity.ordinal()));
    }
    private static final long[] SHARES = {15,30,25,15,5,10};
    /** The part of one piece in the {@link #kit}. Everything but armour, rings and necklaces has only what is its {@link #own}. */
    public static Map<EquipmentAttribute,Double> equipment(int level, EquipmentSlot slot, EquipmentAttribute primary) {
        var budget = kit(level);
        int i = index(slot);
        if (i < 0) return new EnumMap<>(EquipmentAttribute.class);
        int attack = BalanceMigration.redistribute(new long[]{1,1,1,1,1,1}, (int) budget.primary())[i];
        int vitality = BalanceMigration.redistribute(SHARES, (int) budget.vitality())[i];
        int defense = 1 + BalanceMigration.redistribute(SHARES, (int) budget.defense()-6)[i];
        var result = new EnumMap<EquipmentAttribute,Double>(EquipmentAttribute.class);
        if (attack > 0) result.put(primary, (double) attack);
        if (vitality > 0) result.merge(EquipmentAttribute.VITALITY, (double) vitality, Double::sum);
        if (defense > 0) result.merge(EquipmentAttribute.DEFENSE, (double) defense, Double::sum);
        return result;
    }
}
