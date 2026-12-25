package com.customrpg.races;

import com.customrpg.players.Scaling;
import com.customrpg.races.people.RaceRuntime;
import com.customrpg.talents.*;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;
import java.util.function.*;

/** Reads the races of config/races.yml. A wrong number refuses the whole file; a skill or a trait that cannot be used costs the race only that. */
final class RaceCatalog {
    /** Three skills, two keys: something to choose. */
    static final int MOST = 3;
    private static final String STATS = "skill-stats";
    private static final int HIGHEST = com.customrpg.balance.InitialBalanceModel.MAX_LEVEL;
    private final Function<String, ConfigurationSection> bundled;
    private final Consumer<Talent> check;
    private final Consumer<String> complain;

    /**
     * @param bundled what the jar says about a race, or null. A file from before the traits and the second skill takes what it lacks from there.
     * @param check   throws when the plugin cannot carry a skill or a trait out
     */
    RaceCatalog(Function<String, ConfigurationSection> bundled, Consumer<Talent> check, Consumer<String> complain) { this.bundled = bundled; this.check = check; this.complain = complain; }

    Map<String, RaceData> read(ConfigurationSection races) {
        if (races == null) throw new IllegalArgumentException("少了 races");
        Map<String, RaceData> read = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (String raw : races.getKeys(false)) {
            String id = raw.toLowerCase(Locale.ROOT);
            if (!seen.add(id)) throw new IllegalArgumentException("races." + raw + "，這個代號寫了兩次，大小寫算同一個");
            ConfigurationSection race = races.getConfigurationSection(raw);
            if (race == null) throw new IllegalArgumentException("races." + raw + "，底下沒有內容");
            if (!race.getBoolean("enabled", true)) continue;
            try { read.put(id, race(id, race)); }
            catch (IllegalArgumentException error) { throw new IllegalArgumentException("races." + id + "，" + Explain.why(error), error); }
        }
        if (read.isEmpty()) throw new IllegalArgumentException("一個能用的種族都沒有，至少要有一個 enabled: true");
        return read;
    }
    private RaceData race(String id, ConfigurationSection s) {
        Map<String, Double> weapons = new LinkedHashMap<>();
        ConfigurationSection bonuses = s.getConfigurationSection("weapon.bonuses");
        if (bonuses != null) for (String key : bonuses.getKeys(false)) weapons.put(key, bonuses.getDouble(key, 1));
        return new RaceData.Builder(id).displayName(s.getString("name", "§f" + id)).description(s.getString("description", "")).home(s.getString("home", "")).icon(s.getString("icon", "PLAYER_HEAD"))
                .trait(trait(id, s)).skills(skills(id, s))
                .baseStrength(s.getInt("base-stats.strength", 5)).baseMagic(s.getInt("base-stats.magic", 5)).baseAgility(s.getInt("base-stats.agility", 5))
                .baseVitality(s.getInt("base-stats.vitality", 5)).baseDefense(s.getInt("base-stats.defense", 5)).baseSpirit(s.getInt("base-stats.spirit", 5))
                .baseMana(s.getInt("base-stats.mana", 0)).baseManaRegen(s.getDouble("base-stats.mana-regen", 0))
                .growthStrength(s.getDouble("growth.strength", 1)).growthMagic(s.getDouble("growth.magic", 1)).growthAgility(s.getDouble("growth.agility", 1))
                .growthVitality(s.getDouble("growth.vitality", 1)).growthDefense(s.getDouble("growth.defense", 1)).growthSpirit(s.getDouble("growth.spirit", 1))
                .growthMana(s.getDouble("growth.mana", 0)).growthManaRegen(s.getDouble("growth.mana-regen", 0))
                .weaponBonuses(weapons).defaultWeaponBonus(s.getDouble("weapon.default", 1))
                .bonusCritChance(s.getDouble("passives.crit-chance", 0)).bonusCritDamage(s.getDouble("passives.crit-damage", 0))
                .bonusMoveSpeed(s.getDouble("passives.move-speed", 0)).bonusHealthRegen(s.getDouble("passives.health-regen", 0)).build();
    }
    /** The section of that name, from the jar when the file does not mention it. Whoever writes false wants none. */
    private ConfigurationSection part(String race, ConfigurationSection s, String name) {
        ConfigurationSection jar = s.contains(name) ? null : bundled.apply(race);
        return (jar == null ? s : jar).getConfigurationSection(name);
    }
    private Talent trait(String race, ConfigurationSection s) {
        ConfigurationSection section = part(race, s, "trait");
        if (section == null) return null;
        try {
            Talent trait = TalentCatalog.trait(section.getString("type", race) + RaceRuntime.TRAIT, TalentCatalog.copy(section, "trait", "type"));
            check.accept(trait);
            return trait;
        } catch (IllegalArgumentException error) { complain.accept("races." + race + " 的天性不能用：" + Explain.why(error)); return null; }
    }
    /** The two attributes the skills of this people grow with. Without any, or with false, it is the highest one, as with most talents. */
    private Scaling stats(String race, ConfigurationSection s) {
        ConfigurationSection jar = s.contains(STATS) ? null : bundled.apply(race), from = jar == null ? s : jar;
        if (!from.contains(STATS) || Boolean.FALSE.equals(from.get(STATS))) return Scaling.BEST;
        try { return TalentCatalog.scaling(from, STATS); }
        catch (IllegalArgumentException error) { complain.accept("races." + race + " 的 " + STATS + " 不能用，先看最高的屬性：" + Explain.why(error)); return Scaling.BEST; }
    }
    private List<RaceData.Skill> skills(String race, ConfigurationSection s) {
        ConfigurationSection list = part(race, s, "skills"), old = s.getConfigurationSection("skill");
        List<RaceData.Skill> skills = new ArrayList<>();
        Scaling usual = stats(race, s);
        if (list != null) for (String id : list.getKeys(false)) try {
            if (skills.size() == MOST) throw new IllegalArgumentException("一個種族最多 " + MOST + " 個技能");
            ConfigurationSection section = list.getConfigurationSection(id);
            if (section == null) throw new IllegalArgumentException("底下沒有內容");
            ConfigurationSection skill = TalentCatalog.copy(section, id, "level");
            // Races had one skill once. What the owner wrote about it is still true for the first.
            if (old != null && !s.contains("skills") && skills.isEmpty()) for (String key : old.getKeys(false)) skill.set(key, old.get(key));
            int level = section.getInt("level", 1);
            Explain.within("level", level, 1, HIGHEST);
            Talent talent = TalentCatalog.skill(id, skill, usual);
            check.accept(talent);
            skills.add(new RaceData.Skill(talent, level));
        } catch (IllegalArgumentException error) { complain.accept("races." + race + " 的技能 " + id + " 不能用：" + Explain.why(error)); }
        return skills;
    }
}
