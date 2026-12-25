package com.customrpg.equipment;

import com.customrpg.items.weapon.Pieces;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.*;

/** What the tooltip of equipment says. Every number comes from the data the fight uses, so it cannot lie. */
public final class EquipmentText {
    private static final TextColor SET = TextColor.color(0xE8B84B), GOOD = TextColor.color(0x7FD77F);
    private EquipmentText() {}
    /** A set as one player sees it: how many of its pieces count right now. */
    public record SetView(GearSet set, int worn) {}

    public static Component plain(String text, TextColor color) { return Component.text(text, color).decoration(TextDecoration.ITALIC, false); }

    public static Component name(EquipmentData data) {
        Component name = plain(data.getName(), data.getRarity().color).decoration(TextDecoration.BOLD, true);
        return data.getEnhanceLevel() == 0 ? name : name.append(Component.text(" +" + data.getEnhanceLevel(), NamedTextColor.WHITE));
    }
    /** @param playerLevel the level of the one who looks at it, or 0 for an item nobody owns yet */
    public static List<Component> lore(EquipmentData data, SetView set, int playerLevel) {
        List<Component> lines = new ArrayList<>();
        if (!data.getDescription().isEmpty()) for (Component part : Pieces.lines(data.getDescription().replaceAll("[\\[\\]{}]", ""), key -> 0.0, NamedTextColor.GRAY, NamedTextColor.GRAY))
            lines.add(part.decoration(TextDecoration.ITALIC, true));
        lines.add(Component.empty());
        lines.add(plain(data.getRarity().getDisplayName(), data.getRarity().color)
                .append(plain("・" + (data.getSlot().isRing() ? "戒指" : data.getSlot().getDisplayName()) + "・Lv." + data.getRequiredLevel(), NamedTextColor.GRAY)));
        if (!data.getAllAttributes().isEmpty()) lines.add(attributes(data.getAllAttributes()));
        if (data.getSlot().isRing()) lines.add(plain("兩隻手都戴的話，第二枚的屬性算一半", NamedTextColor.DARK_GRAY));
        boolean deals = false;
        if (data.getPassive() != null) {
            lines.add(Component.empty());
            lines.addAll(data.getPassive().lines(GOOD, NamedTextColor.WHITE));
            deals = data.getPassive().kind().deals();
        }
        if (set != null) {
            lines.add(Component.empty());
            lines.addAll(bonuses(set));
            deals = set.set.two().kind().deals() || set.set.four().kind().deals();
        }
        lines.add(Component.empty());
        if (data.getAllAttributes().containsKey(EquipmentAttribute.PRIMARY)) lines.add(plain("專長加在你點最多的屬性，都沒點就看手上的武器", NamedTextColor.DARK_GRAY));
        if (deals) lines.add(plain("傷害 100% 就是你打一秒的份量", NamedTextColor.DARK_GRAY));
        if (!data.getSource().isEmpty()) lines.add(plain("來自：" + data.getSource(), NamedTextColor.DARK_GRAY));
        if (playerLevel < data.getRequiredLevel()) lines.add(plain("要到 " + data.getRequiredLevel() + " 級，穿著才有用", NamedTextColor.RED));
        return lines;
    }
    /** The name of a set with what its wearer has of it. Bonuses that count are bright, the others wait in grey. */
    public static List<Component> bonuses(SetView view) {
        List<Component> lines = new ArrayList<>();
        lines.add(plain(view.set.name(), SET).append(plain("　" + view.worn + "/4 件", view.worn >= 2 ? NamedTextColor.WHITE : NamedTextColor.GRAY)));
        bonus(lines, "兩件：", view.set.two(), view.worn >= 2);
        bonus(lines, "四件：", view.set.four(), view.worn >= 4);
        return lines;
    }
    private static void bonus(List<Component> lines, String label, GearEffect effect, boolean active) {
        TextColor body = active ? GOOD : NamedTextColor.DARK_GRAY, number = active ? NamedTextColor.WHITE : NamedTextColor.GRAY;
        lines.addAll(Pieces.lines(label + effect.kind().text, effect::value, body, number));
    }
    public static Component attributes(Map<EquipmentAttribute, Double> values) {
        Component line = Component.empty();
        boolean first = true;
        for (var entry : new TreeMap<>(values).entrySet()) {
            line = line.append(plain((first ? "" : "　") + entry.getKey().getDisplayName() + " ", NamedTextColor.GRAY)).append(plain("+" + number(entry.getValue()), NamedTextColor.WHITE));
            first = false;
        }
        return line;
    }
    /** One digit at most: 3, 3.6. */
    public static String number(double value) { return Pieces.number(Math.round(value * 10) / 10.0); }
}
