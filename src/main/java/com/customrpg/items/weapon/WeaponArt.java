package com.customrpg.items.weapon;

import com.customrpg.talents.*;
import org.bukkit.configuration.*;

import java.util.List;

/** The one skill a special weapon has. The type names the code that performs it; everything else is in the file. */
public record WeaponArt(String type, Talent skill) {
    /** The shortest name, the longest text and the rest are checked by the talent catalogue; the numbers by the runtime of the type. */
    static WeaponArt parse(ConfigurationSection section, String material) {
        String type = section.getString("type", "");
        if (!type.matches("[a-z][a-z0-9_]{2,40}")) throw Fields.bad("art.type", "沒有寫，或有小寫英文、數字、底線以外的字");
        ConfigurationSection skill = new MemoryConfiguration().createSection("art");
        for (String key : section.getKeys(false)) if (!key.equals("type")) skill.set(key, section.get(key));
        skill.set("icon", material);
        try { return new WeaponArt(type, TalentCatalog.skill(type, skill)); }
        catch (IllegalArgumentException error) { throw Fields.bad("art", error.getMessage()); }
    }
    public double value(String key) {
        if (key.equals("power")) return skill.power(1);
        if (!skill.values().containsKey(key)) throw Fields.bad("art.text", "文字裡的 {" + key + "} 沒有數字，要寫在 values 底下");
        return skill.value(key, 1);
    }
    public List<String> text() { return skill.text().stream().map(line -> Pieces.plain(line, this::value)).toList(); }
}
