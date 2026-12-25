package com.customrpg.crafting;

import com.customrpg.crafting.CraftingCatalog.*;
import com.customrpg.crown.CrownFiles;
import com.customrpg.crown.quest.QuestScript;
import com.customrpg.items.shop.ShopBook;
import com.customrpg.mobs.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Walks the main road with the arithmetic of the real files: quest rewards, the monsters a player has to beat for the
 * experience the quests leave open, and one fight with each boss. Nobody sells anything, opens a chest or helps a stranger.
 */
class EconomyTest {
    private static final double ESSENCE = .35, BINDING = .35, EMERALD = .25;
    private final CraftingCatalog catalog = new CraftingCatalog(YamlConfiguration.loadConfiguration(new File("src/main/resources/config/crafting.yml")));
    private final PotionCatalog potions = new PotionCatalog(YamlConfiguration.loadConfiguration(new File("src/main/resources/config/potions.yml")), ref -> true);
    private final Formulas formulas = new Formulas(catalog, potions);
    private final QuestScript script = new QuestScript(CrownFiles.yaml("quests.yml"), 40);

    /** Tier by level. */
    private int tier(int level) { return catalog.tiers().values().stream().filter(tier -> tier.level() <= level).mapToInt(Tier::id).max().orElseThrow(); }
    private static String slot(String id) {
        String kind = id.substring(id.lastIndexOf('_') + 1);
        return Set.of("helmet", "chestplate", "leggings", "boots", "ring", "necklace").contains(kind) ? kind : "weapon";
    }
    /** How a tier ends: what is covered by gifts, what was crafted, what was bought, how much money is left and how many monsters that took. */
    record Season(int tier, Set<String> gifts, Set<String> made, Set<String> bought, Set<String> missing, int kills, double money) {}

    private List<Season> walk() {
        List<Season> seasons = new ArrayList<>();
        Map<Integer, Integer> xp = new TreeMap<>(), steps = new TreeMap<>();
        Map<Integer, Set<String>> gifts = new TreeMap<>();
        Map<String, Double> bag = new HashMap<>();
        Map<Integer, Map<String, Double>> given = new TreeMap<>();
        for (int step = 1; step <= 40; step++) {
            int tier = tier(script.level(step));
            var reward = script.step(step).reward();
            xp.merge(tier, reward.xp(), Integer::sum);
            List<String> items = new ArrayList<>();
            for (var item : reward.items()) {
                if (item.ref().startsWith("gear:")) items.add(item.ref());
                else given.computeIfAbsent(tier, key -> new HashMap<>()).merge(item.ref(), (double) item.min(), Double::sum);
            }
            if (!script.step(step).choose().isEmpty()) items.add(script.step(step).choose().getFirst());
            for (String item : items) if (item.startsWith("gear:")) gifts.computeIfAbsent(catalog.gear().get(item.substring(5)).tier().id(), key -> new TreeSet<>()).add(slot(item));
        }
        for (Tier tier : catalog.tiers().values()) {
            int t = tier.id(), from = tier.level(), to = t < 7 ? catalog.tiers().get(t + 1).level() : 60;
            double sum = 0;
            for (int level = from; level < to; level++) sum += .35 * 100 * level / (8 + 4.5 * level);
            double kills = sum;
            var income = given.getOrDefault(t, Map.of());
            income.forEach((ref, amount) -> bag.merge(ref, amount, Double::sum));
            bag.merge("vanilla:emerald", kills * EMERALD, Double::sum);
            bag.merge("material:binding_t" + t, kills * BINDING, Double::sum);
            lines(from, to).forEach((line, share) -> bag.merge("material:" + line + "_essence_t" + t, kills * ESSENCE * share, Double::sum));

            Set<String> got = new TreeSet<>(gifts.getOrDefault(t, Set.of())), made = new TreeSet<>(), bought = new TreeSet<>(), missing = new TreeSet<>(), presents = Set.copyOf(got);
            // Dear things first: what cannot be made has to be paid for.
            for (String slot : List.of("chestplate", "weapon", "leggings", "helmet", "necklace", "ring", "boots")) if (!got.contains(slot)) {
                String kind = slot.equals("weapon") ? "sword" : slot;
                if (catalog.lines().keySet().stream().map(line -> formulas.get(line + "_t" + t + "_" + kind)).filter(Objects::nonNull).anyMatch(formula -> craft(bag, formula))) made.add(slot);
                else {
                    double price = catalog.gear().values().stream().filter(gear -> gear.tier() == tier && gear.kind().id().equals(kind)).findFirst().orElseThrow().price();
                    if (bag.getOrDefault("vanilla:emerald", 0.0) >= price) { bag.merge("vanilla:emerald", -price, Double::sum); bought.add(slot); } else missing.add(slot);
                }
            }
            seasons.add(new Season(t, presents, made, bought, missing, (int) kills, bag.getOrDefault("vanilla:emerald", 0.0)));
        }
        return seasons;
    }
    private static boolean craft(Map<String, Double> bag, Formula formula) {
        for (Need need : formula.needs()) if (need.refs().stream().noneMatch(ref -> bag.getOrDefault(ref, 0.0) >= need.amount())) return false;
        for (Need need : formula.needs()) bag.merge(need.refs().stream().filter(ref -> bag.getOrDefault(ref, 0.0) >= need.amount()).findFirst().orElseThrow(), -(double) need.amount(), Double::sum);
        return true;
    }
    /** Which people's essence the common monsters of these levels carry, as shares of one. */
    private static Map<String, Double> lines(int from, int to) {
        Map<String, Double> shares = new TreeMap<>();
        int kinds = 0;
        for (MobKind kind : TestKinds.bundled().all()) if (kind.tier() == MobKind.Tier.NORMAL && !kind.areas().isEmpty() && kind.minLevel() < to && kind.maxLevel() >= from) {
            kinds++;
            for (String line : kind.lines()) shares.merge(line, 1.0 / kind.lines().size(), Double::sum);
        }
        for (String line : shares.keySet()) shares.put(line, shares.get(line) / Math.max(1, kinds));
        return shares;
    }

    @Test void theMainRoadPaysForAWholeOutfitOfEveryTier() {
        var seasons = walk();
        String table = String.join("\n", seasons.stream().map(Season::toString).toList());
        for (Season season : seasons) assertEquals(Set.of(), season.missing(), table);
    }
    @Test void everyTierIsOnSaleBeforeItIsNeeded() {
        var book = new ShopBook(YamlConfiguration.loadConfiguration(new File("src/main/resources/config/shops.yml")), catalog);
        // Somebody is met when a step of the main quest leads close to them, whether or not it asks to talk.
        Map<String, Integer> met = new HashMap<>();
        var world = CrownFiles.yaml("crown-era-data.yml");
        for (var npc : world.getMapList("npcs")) for (var step : world.getMapList("quests")) if (npc.get("pos") instanceof Map<?, ?> home && step.get("target") instanceof Map<?, ?> target
                && Math.hypot(number(home, "x") - number(target, "x"), number(home, "z") - number(target, "z")) < 80)
            met.putIfAbsent(String.valueOf(npc.get("id")), script.level((int) number(step, "step")));
        for (Craft craft : catalog.crafts().values()) {
            int level = book.shops().values().stream().filter(shop -> met.containsKey(shop.npc()))
                    .filter(shop -> Arrays.stream(Kind.values()).allMatch(kind -> shop.shelves().stream().flatMap(shelf -> shelf.offers().stream()).anyMatch(offer -> offer.item().equals("gear:" + craft.id() + "_" + kind.id()))))
                    .mapToInt(shop -> met.get(shop.npc())).min().orElse(99);
            int end = craft.tier().id() < 7 ? catalog.tiers().get(craft.tier().id() + 1).level() : 61;
            assertTrue(level < end, craft.id() + " is first sold to somebody of level " + level);
        }
    }
    private static double number(Map<?, ?> map, String key) { return ((Number) map.get(key)).doubleValue(); }
}
