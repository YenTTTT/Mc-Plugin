package com.customrpg.crafting;

import com.customrpg.balance.BalanceItemRules;
import com.customrpg.equipment.*;
import com.customrpg.items.weapon.*;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.players.Stat;
import com.customrpg.utils.Explain;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;
import java.util.stream.Stream;

/** What the workshop knows, from config/crafting.yml: lines, tiers, materials and the sets it can make. Pure data. */
public final class CraftingCatalog {
    public enum Kind {
        SWORD(" M ", " M ", "MCB"), GREATSWORD("MM ", "MM ", "CB "), AXE("MM ", "MC ", " B "), GREATAXE("MMM", "MC ", " B "),
        SCYTHE("MMM", "  C", " B "), STAFF(" M ", "MCM", " B "), BOW(" MB", "M C", " M "), SPEAR(" MM", " CM", "B  "),
        HELMET("MMM", "B B"), CHESTPLATE("B B", "MCM", "MMM"), LEGGINGS("MMM", "B B", "M M"), BOOTS("M M", "B B"),
        RING(" M ", "B B", " M "), NECKLACE(" B ", "M M", " M ");
        /** M is essence, B binding, C the core of a boss, or one more binding in the lower tiers. */
        public final List<String> shape;
        Kind(String... shape) { this.shape = List.of(shape); }
        public boolean weapon() { return ordinal() < HELMET.ordinal(); }
        public String id() { return name().toLowerCase(Locale.ROOT); }
        public EquipmentSlot slot() { return this == RING ? EquipmentSlot.RING_1 : EquipmentSlot.valueOf(name()); }
        public WeaponCategory category() {
            return switch (this) { case GREATSWORD -> WeaponCategory.TWO_HAND_SWORD; case GREATAXE -> WeaponCategory.TWO_HAND_AXE; default -> WeaponCategory.valueOf(name()); };
        }
        /** The big pieces show which king one has met. */
        boolean wantsCore() { return weapon() || this == CHESTPLATE; }
    }
    public static final int CORE_FROM = 4;
    private static final List<String> CRAFTS = List.of("tool", "wear", "trim", "weapons", "wears", "names", "craft", "essence", "glint");

    public record Tier(int id, int level, int price) {}
    public record Lean(EquipmentAttribute from, EquipmentAttribute to, double share) {}
    /** @param stats what its works add to their owner besides the usual: one attribute or two */
    public record Line(String id, String name, WeaponTheme theme, WeaponEffect effect, Lean lean, Map<Kind, EquipmentAttribute> primary, List<Stat> stats) {}
    /** The people behind one tier of a line: how their work looks and what they call it. */
    public record Craft(Line line, Tier tier, String people, String tool, String wear, String trim, boolean glint, String onWeapons, String onWears, List<String> names) {
        public String id() { return line.id + "_t" + tier.id; }
    }
    public record Gear(String id, Craft craft, Kind kind, int price) {
        public String name() { return craft.names.get(kind.ordinal()); }
        public Tier tier() { return craft.tier; }
        public String essence() { return craft.line.id + "_essence_t" + craft.tier.id; }
        public String binding() { return "binding_t" + craft.tier.id; }
        public boolean needsCore() { return craft.tier.id >= CORE_FROM && kind.wantsCore(); }
    }
    /** @param look the vanilla item it looks like; the item itself is always the same harmless one */
    public record Ingredient(String id, String name, Material look, boolean glint, int tier, String from) {}
    /** Armour of config/equipment that the workshop can make. */
    public record Suit(String id, String name, int tier, List<String> cores, String stuff) {}
    public record Upgrade(double essence, int binding, int fluxAmount, double keep, Map<Integer, String> flux) {}

    private final Map<Integer, Tier> tiers = new TreeMap<>();
    private final Map<String, Line> lines = new LinkedHashMap<>();
    private final Map<String, Craft> crafts = new LinkedHashMap<>();
    private final Map<String, Gear> gear = new LinkedHashMap<>();
    private final Map<String, Ingredient> materials = new LinkedHashMap<>();
    private final Map<String, Integer> cores = new LinkedHashMap<>();
    private final Map<String, Suit> suits = new LinkedHashMap<>();
    private final Map<Kind, Double> shares = new EnumMap<>(Kind.class);
    private final List<String> problems = new ArrayList<>();
    private Upgrade upgrade;

    public CraftingCatalog(ConfigurationSection file) {
        each(file, "tiers", (id, s) -> { int tier = Integer.parseInt(id); tiers.put(tier, new Tier(tier, whole(s, "level", 1, 60), whole(s, "price", 1, 999))); });
        for (Kind kind : Kind.values()) shares.put(kind, Math.clamp(file.getDouble("shares." + (kind.weapon() ? "weapon" : kind.id()), 1), .1, 3));
        each(file, "bindings", (id, s) -> material("binding_t" + tier(id).id, s, tier(id).id, s.getString("from", ""), false));
        each(file, "cores", (id, s) -> { int tier = whole(s, "tier", 1, 7); material(id, s, tier, "打倒" + s.getString("from", ""), true); cores.put(id, tier); });
        each(file, "families", (id, s) -> material(id, s, whole(s, "tier", 1, 7), s.getString("from", ""), false));
        each(file, "lines", this::line);
        each(file, "sets", (id, s) -> suits.put(id, new Suit(id, text(s, "name"), tier(String.valueOf(s.getInt("tier"))).id, s.getStringList("core").stream().map(this::known).toList(), known(s.getString("stuff", "")))));
        upgrade(file.getConfigurationSection("upgrade"));
    }
    private interface Entry { void read(String id, ConfigurationSection section); }
    private void each(ConfigurationSection file, String part, Entry entry) {
        ConfigurationSection root = file.getConfigurationSection(part);
        if (root == null) { problems.add(part + "：整段不見了"); return; }
        for (String id : root.getKeys(false)) {
            try {
                ConfigurationSection section = root.getConfigurationSection(id);
                if (section == null) throw new IllegalArgumentException("要寫成 {…} 的樣子");
                entry.read(id, section);
            } catch (RuntimeException error) { problems.add(part + " 的 " + id + "，" + Explain.why(error)); }
        }
    }
    private void line(String id, ConfigurationSection s) {
        if (!id.matches("[a-z]{2,16}")) throw new IllegalArgumentException("代號只能用小寫英文");
        var theme = new WeaponTheme(color(s, "color"), color(s, "accent"), block(s));
        ConfigurationSection effect = s.getConfigurationSection("effect"), lean = s.getConfigurationSection("lean"), primary = s.getConfigurationSection("primary");
        if (effect == null || lean == null || primary == null) throw new IllegalArgumentException("effect、lean、primary 都要寫");
        Map<Kind, EquipmentAttribute> attributes = new EnumMap<>(Kind.class);
        for (Kind kind : Kind.values()) if (!kind.weapon()) attributes.put(kind, Explain.word(EquipmentAttribute.class, "primary." + kind.id(), primary.getString(kind.id())));
        double share = lean.getDouble("share");
        if (!(share >= 0 && share <= 1)) throw new IllegalArgumentException("lean.share 要在 0 到 1 之間");
        var line = new Line(id, text(s, "name"), theme, WeaponEffect.parse(effect),
                new Lean(attribute(lean, "from"), attribute(lean, "to"), share), attributes, s.contains("stats") ? WeaponCatalog.stats(s, 2) : List.of());
        lines.put(id, line);
        each(s, "tiers", (number, craft) -> craft(line, tier(number), craft));
    }
    private static EquipmentAttribute attribute(ConfigurationSection lean, String key) {
        List<String> names = Arrays.stream(EquipmentAttribute.values()).map(Enum::name).toList();
        String word = lean.getString(key, "");
        if (!names.contains(word)) throw Explain.unknown("lean." + key, word, names);
        return EquipmentAttribute.valueOf(word);
    }
    private void craft(Line line, Tier tier, ConfigurationSection s) {
        for (String key : s.getKeys(false)) if (!CRAFTS.contains(key)) throw new IllegalArgumentException(line.name + "：不認得「" + key + "」這一欄");
        List<String> names = s.getStringList("names");
        if (names.size() != Kind.values().length || names.stream().anyMatch(name -> name.isBlank() || name.length() > 16)) throw new IllegalArgumentException(line.name + "：names 要剛好十四個，每個最多 16 字");
        ConfigurationSection essence = s.getConfigurationSection("essence");
        if (essence == null) throw new IllegalArgumentException(line.name + "：沒有寫 essence");
        var craft = new Craft(line, tier, text(s, "craft"), text(s, "tool"), text(s, "wear"), text(s, "trim"), s.getBoolean("glint"), text(s, "weapons"), text(s, "wears"), List.copyOf(names));
        for (Kind kind : Kind.values()) base(craft, kind);
        material(line.id + "_essence_t" + tier.id, essence, tier.id, essence.getString("from", ""), false);
        crafts.put(craft.id(), craft);
        for (Kind kind : Kind.values()) {
            var piece = new Gear(craft.id() + "_" + kind.id(), craft, kind, (int) Math.ceil(tier.price * shares.get(kind)));
            gear.put(piece.id, piece);
        }
    }
    private void material(String id, ConfigurationSection s, int tier, String from, boolean glint) {
        if (!id.matches("[a-z][a-z0-9_]{1,40}")) throw new IllegalArgumentException("代號只能用小寫英文、數字和底線");
        Material look = Material.matchMaterial(s.getString("look", ""));
        if (look == null) throw new IllegalArgumentException("look：沒有「" + s.getString("look", "") + "」這種物品");
        if (from.isBlank()) throw new IllegalArgumentException("from：要寫從哪裡來");
        materials.put(id, new Ingredient(id, text(s, "name"), look, glint, tier, from));
    }
    private void upgrade(ConfigurationSection s) {
        Map<Integer, String> flux = new HashMap<>();
        if (s != null && s.isConfigurationSection("flux")) for (String tier : s.getConfigurationSection("flux").getKeys(false)) {
            try { flux.put(tier(tier).id, known(s.getString("flux." + tier, ""))); }
            catch (RuntimeException error) { problems.add("upgrade.flux 的 " + tier + "，" + Explain.why(error)); }
        }
        upgrade = new Upgrade(Math.clamp(s == null ? .5 : s.getDouble("essence", .5), .1, 1), Math.clamp(s == null ? 2 : s.getInt("binding", 2), 1, 16),
                Math.clamp(s == null ? 2 : s.getInt("flux-amount", 2), 1, 16), Math.clamp(s == null ? .5 : s.getDouble("keep", .5), 0, 1), flux);
    }
    private Tier tier(String id) {
        Tier tier = id.matches("\\d+") ? tiers.get(Integer.parseInt(id)) : null;
        if (tier == null) throw new IllegalArgumentException("沒有第 " + id + " 階");
        return tier;
    }
    private String known(String material) {
        if (!materials.containsKey(material)) throw new IllegalArgumentException("沒有「" + material + "」這種素材");
        return material;
    }
    private static String text(ConfigurationSection s, String key) {
        String text = s.getString(key, "");
        if (text.isBlank()) throw new IllegalArgumentException("沒有寫 " + key);
        return text;
    }
    private static int whole(ConfigurationSection s, String key, int min, int max) {
        if (!s.isInt(key) || s.getInt(key) < min || s.getInt(key) > max) throw new IllegalArgumentException(key + " 要是 " + min + " 到 " + max + " 的整數");
        return s.getInt(key);
    }
    private static int color(ConfigurationSection s, String key) {
        String text = s.getString(key, "");
        if (!text.matches("#[0-9A-Fa-f]{6}")) throw new IllegalArgumentException(key + " 要寫成 '#RRGGBB'");
        return Integer.parseInt(text.substring(1), 16);
    }
    private static String block(ConfigurationSection s) {
        Material block = Material.matchMaterial(s.getString("block", ""));
        if (block == null || !block.isBlock()) throw new IllegalArgumentException("block：沒有「" + s.getString("block", "") + "」這種方塊");
        return block.name().toLowerCase(Locale.ROOT);
    }

    public Map<Integer, Tier> tiers() { return Collections.unmodifiableMap(tiers); }
    public Map<String, Line> lines() { return Collections.unmodifiableMap(lines); }
    /** By line and tier, such as dawn_t2. */
    public Map<String, Craft> crafts() { return Collections.unmodifiableMap(crafts); }
    public Map<String, Gear> gear() { return Collections.unmodifiableMap(gear); }
    public Map<String, Ingredient> materials() { return Collections.unmodifiableMap(materials); }
    public Map<String, Suit> suits() { return Collections.unmodifiableMap(suits); }
    /** Cores and their tiers. */
    public Map<String, Integer> cores() { return Collections.unmodifiableMap(cores); }
    public List<String> cores(int tier) { return cores.entrySet().stream().filter(core -> core.getValue() == tier).map(Map.Entry::getKey).toList(); }
    public Upgrade upgrade() { return upgrade; }
    public List<String> problems() { return problems; }
    public void problem(String text) { problems.add(text); }

    private static Material base(Craft craft, Kind kind) {
        String name = switch (kind) {
            case SWORD, GREATSWORD -> craft.tool + "_sword";
            case AXE, GREATAXE -> craft.tool + "_axe";
            case SCYTHE -> craft.tool + "_hoe";
            case SPEAR -> craft.tool + "_spear";
            case STAFF -> craft.tier.id >= 5 ? "breeze_rod" : "blaze_rod";
            case BOW -> "bow";
            // Accessories all have the same body: it is what a right click puts on. The looks come on top.
            case RING, NECKLACE -> EquipmentItems.TRINKET.name().toLowerCase(Locale.ROOT);
            default -> craft.wear + "_" + kind.id();
        };
        Material material = Material.matchMaterial(name);
        if (material == null) throw new IllegalArgumentException(craft.line.name + "：沒有「" + name + "」這種物品，檢查 tool 和 wear");
        return material;
    }
    public Material base(Gear gear) { return base(gear.craft, gear.kind); }

    public EquipmentData equipment(Gear gear) {
        var data = new EquipmentData(gear.id, gear.name(), gear.kind.slot(), EquipmentRarity.valueOf(rarity(gear.tier().id).name()), base(gear));
        data.setLevel(gear.tier().level);
        data.setRequiredLevel(gear.tier().level);
        data.setDescription(gear.craft.onWears);
        data.setSource("工坊，或" + gear.craft.people + "的商人");
        if (!gear.kind.slot().isArmor()) data.setModel(gear.kind == Kind.RING ? "gold_nugget" : "nautilus_shell");
        data.setBaseAttributes(attributes(gear));
        if (gear.kind.slot().isArmor()) {
            String[] trim = gear.craft.trim.split("/");
            data.setArmorTrimPattern(trim[0]);
            data.setArmorTrimMaterial(trim.length > 1 ? trim[1] : "iron");
        }
        return data;
    }
    /** The budget of the balance. The line moves some of its points from one attribute to another and adds what is its own. */
    private static Map<EquipmentAttribute, Double> attributes(Gear gear) {
        var line = gear.craft.line;
        var stats = BalanceItemRules.equipment(gear.tier().level, gear.kind.slot(), line.primary.get(gear.kind));
        double moved = Math.round(stats.getOrDefault(line.lean.from, 0.0) * line.lean.share);
        stats.merge(line.lean.from, -moved, Double::sum);
        stats.merge(line.lean.to, moved, Double::sum);
        // Of two attributes helmet, leggings and ring have the first, the others the second.
        if (!line.stats.isEmpty()) stats.merge(EquipmentAttribute.of(line.stats.get(gear.kind.ordinal() % line.stats.size())),
                (double) BalanceItemRules.own(gear.tier().level, gear.kind.slot(), EquipmentRarity.valueOf(rarity(gear.tier().id).name())), Double::sum);
        stats.values().removeIf(value -> value <= 0);
        return stats;
    }
    /** What its kind feeds on, and the first attribute of the line that is another one. */
    private static List<Stat> gives(Gear gear) {
        Stat main = BalanceItemRules.main(gear.kind.category());
        return Stream.concat(Stream.of(main), gear.craft.line.stats.stream().filter(stat -> stat != main).limit(1)).toList();
    }
    public WeaponData weapon(Gear gear) {
        var craft = gear.craft;
        return new WeaponData(gear.id, gear.name(), base(gear), List.of(craft.onWeapons), craft.tier.level, rarity(craft.tier.id), gear.kind.category(),
                craft.line.theme, trait(craft.line.effect, BalanceItemRules.weapon(gear.kind.category()).attacksPerSecond), null, craft.people + "・" + craft.line.name + "的手藝", craft.glint).giving(gives(gear));
    }
    /** The file speaks of a weapon that strikes once a second. A faster one does less with every blow, so that none is better. */
    private static WeaponEffect trait(WeaponEffect written, double perSecond) {
        if (written.kind() == EffectKind.BURN) return written;
        Map<String, Double> values = new HashMap<>(written.values());
        for (var key : written.kind().keys) if ((key.name().equals("power") || key.name().equals("heal")) && values.containsKey(key.name()))
            values.computeIfPresent(key.name(), (name, value) -> Math.clamp(value / perSecond, key.min(), key.max()));
        return new WeaponEffect(written.kind(), values, written.prey());
    }
    static WeaponRarity rarity(int tier) {
        return tier <= 1 ? WeaponRarity.COMMON : tier <= 3 ? WeaponRarity.UNCOMMON : tier <= 5 ? WeaponRarity.RARE : WeaponRarity.EPIC;
    }
}
