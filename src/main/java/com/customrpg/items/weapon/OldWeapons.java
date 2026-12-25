package com.customrpg.items.weapon;

import com.customrpg.balance.*;
import com.customrpg.managers.WeaponManager.*;
import org.bukkit.Material;

import java.util.*;
import java.util.regex.*;

/**
 * Weapons from the time before the crown broke carry an id nobody knows any more. Their text still says what they
 * were, and that decides what they become: the same category, then the nearest level. What has to be earned
 * from a king or a people is never given away like this.
 */
public final class OldWeapons {
    record Trace(WeaponCategory category, double level) {}
    private static final Pattern CATEGORY = Pattern.compile("✦ \\S+ \\| (\\S+)"), NEEDED = Pattern.compile("等級需求\\s*[:：]\\s*(\\d+)"), DAMAGE = Pattern.compile("基礎傷害\\s*[:：]\\s*(\\d+(?:\\.\\d+)?)");
    private OldWeapons() {}

    /** @param lore the old text without colours */
    static Trace read(Material type, List<String> lore) {
        WeaponCategory category = null;
        double level = -1, damage = -1;
        boolean twoHanded = false;
        for (String line : lore) {
            Matcher match = CATEGORY.matcher(line);
            if (match.find()) category = WeaponCategory.fromName(match.group(1));
            match = NEEDED.matcher(line);
            if (match.find()) level = Integer.parseInt(match.group(1));
            match = DAMAGE.matcher(line);
            if (match.find()) damage = Double.parseDouble(match.group(1));
            twoHanded |= line.contains("雙手武器");
        }
        if (category == null || category == WeaponCategory.UNKNOWN) category = WeaponCategory.detectFromMaterial(type, twoHanded);
        if (category == WeaponCategory.UNKNOWN) category = WeaponCategory.SWORD;
        // Whoever was strong enough never saw the needed level, but the damage was always made from it.
        if (level < 0 && damage > 0) {
            var model = BalanceItemRules.weapon(category);
            level = (damage * model.attacksPerSecond / 1.6 / model.dpsBudget - 8) / .45 + 1;
        }
        return new Trace(category, Math.clamp(level, 1, 60));
    }
    static WeaponData closest(Trace old, Collection<WeaponData> all) {
        return all.stream().filter(weapon -> weapon.getRarity().compareTo(WeaponRarity.EPIC) <= 0)
                .min(Comparator.comparingInt((WeaponData weapon) -> distance(old.category, weapon.getCategory()))
                        .thenComparingDouble(weapon -> Math.abs(weapon.getMinLevel() - old.level))
                        .thenComparing(WeaponData::getRarity).thenComparing(WeaponData::getKey)).orElse(null);
    }
    private static int distance(WeaponCategory a, WeaponCategory b) {
        return a == b ? 0 : BalanceItemRules.weapon(a) == BalanceItemRules.weapon(b) ? 1 : BalanceItemRules.weapon(a).primary == BalanceItemRules.weapon(b).primary ? 2 : 3;
    }
    public static WeaponData replacement(Material type, List<String> lore, Collection<WeaponData> all) { return closest(read(type, lore), all); }
}
