package com.customrpg.balance;

import com.customrpg.equipment.*;
import com.customrpg.managers.WeaponManager;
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

    private static int index(EquipmentSlot slot) {
        return switch (slot) {
            case HELMET -> 0; case CHESTPLATE -> 1; case LEGGINGS -> 2; case BOOTS -> 3;
            case RING_1, RING_2 -> 4; case NECKLACE -> 5; default -> -1;
        };
    }

    /** Armour, one ring and a necklace make a complete kit with exactly the totals of the model, also at low levels. Nothing else carries attributes. */
    public static Map<EquipmentAttribute,Double> equipment(int level, EquipmentSlot slot, EquipmentAttribute primary) {
        var budget = InitialBalanceModel.referenceGear(BalanceMigration.level(level));
        int i = index(slot);
        if (i < 0) return new EnumMap<>(EquipmentAttribute.class);
        int attack = BalanceMigration.redistribute(new long[]{1,1,1,1,1,1}, (int) budget.primary())[i];
        int vitality = BalanceMigration.redistribute(new long[]{15,30,25,15,5,10}, (int) budget.vitality())[i];
        int defense = 1 + BalanceMigration.redistribute(new long[]{15,30,25,15,5,10}, (int) budget.defense()-6)[i];
        var result = new EnumMap<EquipmentAttribute,Double>(EquipmentAttribute.class);
        if (attack > 0) result.put(primary, (double) attack);
        if (vitality > 0) result.merge(EquipmentAttribute.VITALITY, (double) vitality, Double::sum);
        if (defense > 0) result.merge(EquipmentAttribute.DEFENSE, (double) defense, Double::sum);
        return result;
    }
}
