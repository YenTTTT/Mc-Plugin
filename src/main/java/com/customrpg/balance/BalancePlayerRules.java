package com.customrpg.balance;

import com.customrpg.equipment.*;
import com.customrpg.managers.WeaponManager;
import com.customrpg.players.*;
import java.util.*;

/** Source budgets shared by login, equipment, talent and race recalculation. */
public final class BalancePlayerRules {
    private BalancePlayerRules() {}

    public static int[] bounded(long[] values, int budget) {
        long sum = Arrays.stream(values).sum();
        return BalanceMigration.redistribute(values, (int) Math.min(Math.max(0, sum), budget));
    }

    public static int raceBudget(int level) { return 18 + 18 * (BalanceMigration.level(level) - 1) / 59; }
    /** Servers refuse a maximum health above this. */
    private static final double HEALTH_LIMIT = 1024;
    public static double maxHealth(PlayerStats stats) { return Math.min(HEALTH_LIMIT, earnedHealth(stats)); }
    /** How many times the health a player has earned fits into what the server allows. Blows hurt less by this, so no point of vitality is wasted. */
    public static double beyondLimit(PlayerStats stats) { return Math.max(1, earnedHealth(stats) / HEALTH_LIMIT); }
    private static double earnedHealth(PlayerStats stats) {
        return InitialBalanceModel.playerHealth(stats.getLevel(), stats.getTotalVitality(), stats.getBonusMaxHealth());
    }
    public static boolean advanceLevel(PlayerStats stats) {
        if (stats.getLevel()>=60 || stats.getExp()<stats.getLevel()*100L) return false;
        stats.setExp(stats.getExp()-stats.getLevel()*100L);
        stats.setLevel(stats.getLevel()+1);
        stats.setStatPoints(stats.getStatPoints()+InitialBalanceModel.POINTS_PER_LEVEL);
        stats.addTalentPoints(1);
        return true;
    }

    /** How far enhancing can lift the best kit there is. An ordinary one gets about half as much again. */
    private static final double ENHANCED = 1.3;
    /** All attributes from equipment and from the weapon in hand together never count for more than this. */
    public static int equipmentCap(int level) {
        var kit = BalanceItemRules.kit(level);
        double pieces = 4 * BalanceItemRules.own(level, EquipmentSlot.HELMET, EquipmentRarity.MYTHIC), accessories = 7.5 * BalanceItemRules.own(level, EquipmentSlot.CHARM, EquipmentRarity.MYTHIC);
        int weapon = BalanceItemRules.held(level, WeaponManager.WeaponRarity.MYTHIC, List.of(Stat.MAGIC, Stat.SPIRIT)).values().stream().mapToInt(Integer::intValue).sum();
        return (int) Math.ceil((kit.primary() + kit.vitality() + kit.defense() + pieces + accessories) * ENHANCED) + weapon;
    }
    public static void limitEquipment(PlayerStats stats) {
        int cap = equipmentCap(stats.getLevel());
        int[] adjusted = bounded(new long[]{stats.getEquipmentStrength(), stats.getEquipmentMagic(), stats.getEquipmentAgility(),
                stats.getEquipmentVitality(), stats.getEquipmentDefense(), stats.getEquipmentSpirit()}, cap);
        stats.setEquipmentStrength(adjusted[0]); stats.setEquipmentMagic(adjusted[1]); stats.setEquipmentAgility(adjusted[2]);
        stats.setEquipmentVitality(adjusted[3]); stats.setEquipmentDefense(adjusted[4]); stats.setEquipmentSpirit(adjusted[5]);
        stats.setBonusMaxHealth(Math.clamp(stats.getBonusMaxHealth(), 0, (100 + 8 * (stats.getLevel() - 1)) * .05));
        stats.setBonusMaxMana(Math.clamp(stats.getBonusMaxMana(), 0, 10));
        stats.setBonusManaRegen(Math.clamp(stats.getBonusManaRegen(), 0, .5));
        stats.setBonusCritChance(Math.clamp(stats.getBonusCritChance(), 0, 5));
        stats.setBonusCritDamage(Math.clamp(stats.getBonusCritDamage(), 0, 10));
        stats.setBonusDefenseValue(Math.clamp(stats.getBonusDefenseValue(), 0, 5));
        stats.setBonusAttackDamage(Math.clamp(stats.getBonusAttackDamage(), 0, 3));
    }
}
