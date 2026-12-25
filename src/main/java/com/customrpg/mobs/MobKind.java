package com.customrpg.mobs;

import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.balance.InitialBalanceModel.Role;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.rewards.Reward;
import com.customrpg.utils.Explain;
import io.papermc.paper.registry.*;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.trim.*;

import java.util.*;

/**
 * One kind of monster as config/mobs/*.yml describes it: who it is, where it lives, how it looks, what it can do and
 * what it leaves behind. Pure data; the spawner turns it into a creature.
 *
 * @param areas crown map area id to how often it appears there, compared to the others of that area
 * @param wild  how it appears in worlds without the story map, or null
 * @param lines crafting lines whose essence it drops: dawn, deep, ember or nameless
 * @param drops on top of the ordinary loot of its tier and level
 */
public record MobKind(String id, String name, String about, Family family, Tier tier, int minLevel, int maxLevel,
                      Map<String, Integer> areas, Wild wild, Body body, Stats stats, Map<Slot, Piece> look, Theme theme, Voice voice,
                      List<AbilitySpec> abilities, List<String> lines, List<Reward.Entry> drops, Set<String> tags) {
    /** Tag of those who never begin a fight. They strike back, and let it be when nobody has struck them for a while. */
    public static final String PATIENT = "patient";
    private static final Registry<Sound> SOUNDS = Registry.SOUND_EVENT;
    static final Registry<TrimPattern> TRIM_PATTERNS = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN);
    static final Registry<TrimMaterial> TRIM_MATERIALS = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_MATERIAL);
    public enum Tier {
        NORMAL(Role.NORMAL, 1), ELITE(Role.ELITE, 3), BOSS(Role.GROUP_BOSS, 10);
        public final Role role;
        /** Experience compared with a normal monster. */
        public final int worth;
        Tier(Role role, int worth) { this.role = role; this.worth = worth; }
    }
    /** What it is made of. Talents, weapons and quests may ask for it. */
    public enum Family { FACELESS, BEAST, INSECT, PLANT, SLIME, UNDEAD, SPIRIT, CONSTRUCT, DEMON, HUMAN, STAR }
    public enum Slot {
        HEAD(EquipmentSlot.HEAD), CHEST(EquipmentSlot.CHEST), LEGS(EquipmentSlot.LEGS), FEET(EquipmentSlot.FEET), HAND(EquipmentSlot.HAND), OFFHAND(EquipmentSlot.OFF_HAND);
        public final EquipmentSlot place;
        Slot(EquipmentSlot place) { this.place = place; }
    }
    public record Wild(int weight, String when, Set<String> where) {
        public static final Set<String> PLACES = Set.of("plains", "forest", "desert", "snow", "swamp", "jungle", "mountain", "ocean", "cave", "nether", "end");
        private static final List<String> WHEN = List.of("day", "night", "any");
        public Wild {
            Explain.within("wild.weight", weight, 1, 100);
            if (!WHEN.contains(when)) throw Explain.unknown("wild.when", when, WHEN);
            where = Set.copyOf(where);
            for (String place : where) if (!PLACES.contains(place)) throw Explain.unknown("wild.where", place, new TreeSet<>(PLACES));
        }
    }
    /** @param size of slimes and magma cubes, 0 for the rest */
    public record Body(EntityType entity, double scale, boolean invisible, boolean silent, boolean baby, int size) {
        public Body {
            if (entity.getEntityClass() == null || !Mob.class.isAssignableFrom(entity.getEntityClass())) throw new IllegalArgumentException("body.entity：「" + entity.name().toLowerCase(Locale.ROOT) + "」不是生物");
            Explain.within("body.scale", scale, .3, 4);
            Explain.within("body.size", size, 0, 8);
            if (Slime.class.isAssignableFrom(entity.getEntityClass()) != size > 0) 
                throw new IllegalArgumentException(size > 0 ? "body.size：只有 slime 和 magma_cube 有大小，別的不要寫" : "少了 body.size，slime 和 magma_cube 要寫 1 到 8");
        }
        /** Creatures of the water may be put into it, all others need dry ground under their feet. */
        public boolean swims() {
            var type = entity.getEntityClass();
            return entity == EntityType.DROWNED || Guardian.class.isAssignableFrom(type) || WaterMob.class.isAssignableFrom(type);
        }
    }
    /** Factors on what level and tier give; speed is added as a share. */
    public record Stats(double health, double damage, double speed, double knockback, double follow) {
        public Stats {
            Explain.within("stats.health", health, .2, 3);
            Explain.within("stats.damage", damage, .2, 2);
            Explain.within("stats.speed", speed, -.6, 1);
            Explain.within("stats.knockback", knockback, 0, 1);
            Explain.within("stats.follow", follow, 8, 48);
        }
    }
    /** @param color RGB of leather, or -1; @param trim "pattern/material" or empty; @param texture base64 of a player head or empty */
    public record Piece(String item, int color, String trim, boolean glint, String texture) {
        public Piece {
            if (item == null || !item.matches("[a-z_]+") || Material.matchMaterial(item) == null) throw new IllegalArgumentException(item == null ? "look 裡有一件少了 item" : "look：沒有「" + item + "」這種物品");
            if (color >= 0 && !item.startsWith("leather_")) throw new IllegalArgumentException("look：只有皮革能染色，" + item + " 不行");
            if (!trim.isEmpty()) {
                if (!trim.matches("[a-z]+/[a-z]+")) throw new IllegalArgumentException("look：trim 要寫成 sentry/lapis 的樣子，現在是「" + trim + "」");
                if (!item.matches(".+_(helmet|chestplate|leggings|boots)")) throw new IllegalArgumentException("look：只有盔甲能加 trim，" + item + " 不行");
                known(TRIM_PATTERNS, "look 的 trim", trim.substring(0, trim.indexOf('/')));
                known(TRIM_MATERIALS, "look 的 trim", trim.substring(trim.indexOf('/') + 1));
            }
        }
    }
    /** Sound ids, empty for the sound of the entity type. */
    public record Voice(String ambient, String hurt, String death, float pitch) {
        public static final Voice NONE = new Voice("", "", "", 1);
        public Voice {
            Explain.within("voice.pitch", pitch, .5, 2);
            for (String sound : List.of(ambient, hurt, death)) if (!sound.isEmpty()) known(SOUNDS, "voice", sound);
        }
    }

    public MobKind {
        if (!id.matches("[a-z][a-z0-9_]*")) throw new IllegalArgumentException("代號只能用小寫英文、數字和底線，第一個字要是英文");
        if (name == null || name.isBlank() || name.length() > 12) 
            throw name == null || name.isBlank() ? Explain.missing("name") : new IllegalArgumentException("name 最多 12 個字，現在有 " + name.length() + " 個");
        if (minLevel < 1 || maxLevel > 60 || minLevel > maxLevel) throw new IllegalArgumentException("levels 要寫成 [最低, 最高]，都在 1 到 60 之間，現在是 [" + minLevel + ", " + maxLevel + "]");
        if (abilities.size() > 6) throw new IllegalArgumentException("abilities 最多六個，現在有 " + abilities.size() + " 個");
        for (String line : lines) if (!MobLoot.LINES.containsKey(line)) throw Explain.unknown("lines", line, new TreeSet<>(MobLoot.LINES.keySet()));
        if (Material.matchMaterial(theme.block().replaceAll("\\[.*", "")) == null) throw new IllegalArgumentException("theme.block：沒有「" + theme.block() + "」這種方塊");
        areas = Map.copyOf(areas);
        look = Map.copyOf(look);
        abilities = List.copyOf(abilities);
        lines = List.copyOf(lines);
        drops = List.copyOf(drops);
        tags = Set.copyOf(tags);
    }
    public boolean is(String tag) { return tags.contains(tag); }
    public int clamp(int level) { return Math.clamp(level, minLevel, maxLevel); }
    /** @param fighters only group bosses grow with them */
    public double health(int level, int fighters) { return InitialBalanceModel.mobHealth(level, tier.role, fighters) * stats.health; }
    /** One ordinary hit before the victim's defence. Abilities are written in this unit. */
    public double hit(int level) { return InitialBalanceModel.mobRawDamage(level, tier.role) * stats.damage; }

    /** A name the game does not know would do nothing and tell nobody. */
    private static void known(Registry<?> registry, String what, String id) {
        var key = NamespacedKey.fromString(id);
        if (key == null || registry.get(key) == null) throw Explain.unknown(what, id, List.of());
    }

    private static final Set<String> KEYS = Set.of("name", "about", "family", "tier", "levels", "areas", "wild", "body", "stats", "look", "theme", "voice",
            "abilities", "lines", "drops", "tags");
    /** @param file defaults of the whole file: area, lines, family */
    public static MobKind parse(String id, ConfigurationSection s, ConfigurationSection file) {
        Explain.only(s, "", KEYS);
        List<Integer> levels = s.getIntegerList("levels");
        if (levels.size() != 2) throw new IllegalArgumentException("levels 要寫成 [最低, 最高]");
        Map<String, Integer> areas = new LinkedHashMap<>();
        if (s.isConfigurationSection("areas")) for (String area : s.getConfigurationSection("areas").getKeys(false)) areas.put(area, s.getInt("areas." + area));
        else if (file.isString("area")) areas.put(file.getString("area"), s.getInt("areas", 1));
        areas.values().removeIf(weight -> weight <= 0);
        return new MobKind(id, s.getString("name"), s.getString("about", ""), Explain.word(Family.class, "family", s.getString("family", file.getString("family"))),
                Explain.word(Tier.class, "tier", s.getString("tier", "NORMAL")), levels.get(0), levels.get(1), areas, wild(s.getConfigurationSection("wild")), body(s.getConfigurationSection("body")),
                stats(s.getConfigurationSection("stats")), look(s.getConfigurationSection("look")), Theme.parse(s.getConfigurationSection("theme")), voice(s.getConfigurationSection("voice")),
                s.getMapList("abilities").stream().map(AbilitySpec::parse).toList(), s.isList("lines") ? s.getStringList("lines") : file.getStringList("lines"),
                s.getStringList("drops").stream().map(Reward.Entry::parse).toList(), new LinkedHashSet<>(s.getStringList("tags")));
    }
    /** @param where path in front of the key, for the complaint */
    private static double number(ConfigurationSection s, String where, String key, double fallback) {
        Object value = s.get(key, fallback);
        if (value instanceof Number number) return number.doubleValue();
        throw new IllegalArgumentException(where + key + " 要寫數字，現在是「" + value + "」");
    }
    private static boolean flag(ConfigurationSection s, String where, String key) {
        if (s.get(key, false) instanceof Boolean flag) return flag;
        throw new IllegalArgumentException(where + key + " 要寫 true 或 false，現在是「" + s.get(key) + "」");
    }
    private static Wild wild(ConfigurationSection s) {
        if (s == null) return null;
        Explain.only(s, "wild.", Set.of("weight", "when", "where"));
        return new Wild((int) number(s, "wild.", "weight", 1), s.getString("when", "any"), new LinkedHashSet<>(s.getStringList("where")));
    }
    private static Body body(ConfigurationSection s) {
        if (s == null) throw Explain.missing("body");
        Explain.only(s, "body.", Set.of("entity", "scale", "invisible", "silent", "baby", "size"));
        return new Body(Explain.word(EntityType.class, "body.entity", s.getString("entity")), number(s, "body.", "scale", 1), flag(s, "body.", "invisible"), flag(s, "body.", "silent"), flag(s, "body.", "baby"), (int) number(s, "body.", "size", 0));
    }
    private static Stats stats(ConfigurationSection s) {
        if (s == null) return new Stats(1, 1, 0, 0, 20);
        Explain.only(s, "stats.", Set.of("health", "damage", "speed", "knockback", "follow"));
        return new Stats(number(s, "stats.", "health", 1), number(s, "stats.", "damage", 1), number(s, "stats.", "speed", 0), number(s, "stats.", "knockback", 0), number(s, "stats.", "follow", 20));
    }
    private static Voice voice(ConfigurationSection s) {
        if (s == null) return Voice.NONE;
        Explain.only(s, "voice.", Set.of("ambient", "hurt", "death", "pitch"));
        return new Voice(s.getString("ambient", ""), s.getString("hurt", ""), s.getString("death", ""), (float) number(s, "voice.", "pitch", 1));
    }
    private static Map<Slot, Piece> look(ConfigurationSection s) {
        Map<Slot, Piece> result = new EnumMap<>(Slot.class);
        if (s != null) for (String key : s.getKeys(false)) {
            Slot slot = Explain.word(Slot.class, "look", key);
            if (s.isString(key)) { result.put(slot, new Piece(s.getString(key), -1, "", false, "")); continue; }
            var piece = s.getConfigurationSection(key);
            if (piece == null) throw new IllegalArgumentException("look." + key + " 要寫物品的代號，或 {item, color, trim, glint, texture}");
            Explain.only(piece, "look." + key + ".", Set.of("item", "color", "trim", "glint", "texture"));
            result.put(slot, new Piece(piece.getString("item"), piece.isString("color") ? Theme.rgb("look." + key + ".color", piece.getString("color")) : -1, piece.getString("trim", ""),
                    flag(piece, "look." + key + ".", "glint"), piece.getString("texture", "")));
        }
        return result;
    }
}
