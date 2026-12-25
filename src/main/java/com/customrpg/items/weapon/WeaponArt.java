package com.customrpg.items.weapon;

import com.customrpg.players.Scaling;
import com.customrpg.talents.*;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/**
 * The skill of a special weapon, and what a second press of the same click does while the skill still offers it. The type
 * names the code that performs both; everything else is in the file. A weapon of the owner may go without the second part.
 */
public record WeaponArt(String type, Talent skill, Talent again) {
    /** The second press is declared and shown under the name of the skill with this behind it. */
    public static final String AGAIN = "_again";

    /**
     * The shortest name, the longest text and the rest are checked by the talent catalogue; the numbers by the runtime of the type.
     * @param usual the attributes it grows with unless it names others: those of its weapon
     */
    static WeaponArt parse(ConfigurationSection section, String material, Scaling usual) {
        String type = section.getString("type", "");
        if (!type.matches("[a-z][a-z0-9_]{2,40}")) throw Fields.bad("art.type", "沒有寫，或有小寫英文、數字、底線以外的字");
        ConfigurationSection skill = TalentCatalog.copy(section, "art", "type", "again"), more = section.getConfigurationSection("again");
        if (section.contains("again") && more == null) throw Fields.bad("art.again", "底下要寫 name、kind、power、text、values，沒有接招就整段拿掉");
        skill.set("icon", material);
        Talent first, second;
        try { first = TalentCatalog.skill(type, skill, usual); }
        catch (IllegalArgumentException error) { throw Fields.bad("art", error.getMessage()); }
        try { second = more == null ? null : TalentCatalog.part(type + AGAIN, material, TalentCatalog.copy(more, "again"), first.scaling()); }
        catch (IllegalArgumentException error) { throw Fields.bad("art.again", error.getMessage()); }
        text(first, "art.text");
        if (second != null) text(second, "art.again.text");
        return new WeaponArt(type, first, second);
    }
    /** The number a text means with {key}. */
    static double value(Talent skill, String key, String where) {
        if (key.equals("power")) return skill.power(1);
        if (!skill.values().containsKey(key)) throw Fields.bad(where, "文字裡的 {" + key + "} 沒有數字，要寫在 values 底下");
        return skill.value(key, 1);
    }
    private static List<String> text(Talent skill, String where) { return skill.text().stream().map(line -> Pieces.plain(line, key -> value(skill, key, where))).toList(); }
    /** The sentences with their numbers filled in. */
    public List<String> text() { return text(skill, "art.text"); }
    public List<String> againText() { return again == null ? List.of() : text(again, "art.again.text"); }
    /** The same skill without its second press. */
    public WeaponArt alone() { return new WeaponArt(type, skill, null); }
}
