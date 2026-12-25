package com.customrpg.items.weapon;

import com.customrpg.balance.*;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.players.Stat;
import com.customrpg.talents.Talent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;

import java.util.*;

/** What the tooltip of a weapon says. Every number comes from the data the fight uses, so it cannot lie. */
public final class WeaponText {
    private static final TextColor GOOD = TextColor.color(0x7FD77F), KEY = TextColor.color(0x7FD4E8), WARM = TextColor.color(0xE8B84B), MANA = TextColor.color(0x6FB4F0);
    private WeaponText() {}

    public static Component name(WeaponData weapon) {
        return plain(weapon.getDisplayName(), weapon.getRarity().color).decoration(TextDecoration.BOLD, true);
    }
    /** @param level the level of the one who looks at it, or a negative number for an item nobody owns yet */
    public static List<Component> lore(WeaponData weapon, int level) {
        var model = BalanceItemRules.weapon(weapon.getCategory());
        List<Component> lines = new ArrayList<>();
        for (String line : weapon.getLore()) for (Component part : Pieces.lines(line.replaceAll("[&§][0-9a-fk-orA-FK-OR]", ""), key -> 0.0, NamedTextColor.GRAY, NamedTextColor.GRAY))
            lines.add(part.decoration(TextDecoration.ITALIC, true));
        lines.add(Component.empty());
        lines.add(plain(weapon.getRarity().displayName, weapon.getRarity().color).append(plain("・" + weapon.getCategory().displayName + "・Lv." + weapon.getMinLevel(), NamedTextColor.GRAY)));
        lines.add(pair("傷害 ", Pieces.number(Math.round(weapon.getDoubleExtra("base-damage", 0) * 10) / 10.0)).append(pair("　每秒 ", Pieces.number(model.attacksPerSecond))).append(plain(" 下　隨" + grows(model) + "成長", NamedTextColor.GRAY)));
        lines.add(plain("拿在手上　", NamedTextColor.GRAY).append(stats(weapon.stats())));
        String shot = shot(weapon.getCategory());
        if (shot != null) lines.add(plain(shot, NamedTextColor.GRAY));
        if (weapon.effect() != null) {
            lines.add(Component.empty());
            lines.add(plain(weapon.effect().kind().label, GOOD));
            lines.addAll(weapon.effect().lines(NamedTextColor.GRAY, NamedTextColor.WHITE));
        }
        if (weapon.art() != null) {
            var skill = weapon.art().skill(); var again = weapon.art().again();
            lines.add(Component.empty());
            lines.addAll(told(skill, "", ArtKey.of(weapon).text));
            lines.add(pair("魔力 ", Pieces.number(skill.mana()), MANA).append(pair("　冷卻 ", Pieces.number(skill.cooldown()))).append(plain(" 秒", NamedTextColor.GRAY)));
            if (again != null) lines.addAll(told(again, "接招・", "再按一次，免費"));
        }
        lines.add(Component.empty());
        if (weapon.effect() != null && weapon.effect().deals()) lines.add(plain("特效的 100% 就是你打一秒的份量", NamedTextColor.DARK_GRAY));
        if (weapon.art() != null && weapon.art().skill().power(1) > 0) {
            lines.add(plain("絕招看" + weapon.art().skill().scaling().label(), NamedTextColor.DARK_GRAY));
            lines.add(plain("實際打多少：拿著它打 /stats", NamedTextColor.DARK_GRAY));
        }
        if (weapon.getSource() != null) lines.add(plain("來自：" + weapon.getSource(), NamedTextColor.DARK_GRAY));
        if (level < weapon.getMinLevel()) lines.add(plain("要到 " + weapon.getMinLevel() + " 級才揮得動", NamedTextColor.RED));
        return lines;
    }
    /** 「魔法 +5　精神 +3」 */
    public static Component stats(Map<Stat, Integer> stats) {
        Component line = Component.empty();
        for (var one : stats.entrySet()) line = line.append(pair((line.children().isEmpty() ? "" : "　") + one.getKey().label + " ", "+" + one.getValue()));
        return line;
    }
    private static List<Component> told(Talent skill, String before, String key) {
        List<Component> lines = new ArrayList<>(List.of(plain(before + skill.name(), WARM).append(plain("　［" + key + "］", KEY)).append(plain(skill.kind().isEmpty() ? "" : "　" + skill.kind(), NamedTextColor.GRAY))));
        for (String line : skill.text()) lines.addAll(Pieces.lines(line, value -> WeaponArt.value(skill, value, "art.text"), NamedTextColor.GRAY, NamedTextColor.WHITE));
        return lines;
    }
    /** How the three that do not hit by swinging are used; null for all others. */
    private static String shot(WeaponCategory category) {
        return switch (category) {
            case STAFF -> "右鍵射出光彈";
            case BOW -> "拉弓射箭，身上要有箭";
            case FIREARM -> "左鍵開槍，不用彈藥";
            default -> null;
        };
    }
    private static String grows(InitialBalanceModel.Weapon model) {
        return switch (model.primary) { case STRENGTH -> "力量"; case MAGIC -> "魔法"; case AGILITY -> "敏捷"; };
    }
    private static Component pair(String label, String value) { return pair(label, value, NamedTextColor.WHITE); }
    private static Component pair(String label, String value, TextColor color) { return plain(label, NamedTextColor.GRAY).append(plain(value, color)); }
    /** Names and tooltips are italic unless somebody says otherwise. */
    static Component plain(String text, TextColor color) { return Component.text(text, color).decoration(TextDecoration.ITALIC, false); }
}
