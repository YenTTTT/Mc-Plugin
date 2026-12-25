package com.customrpg.items.shop;

import com.customrpg.crafting.*;
import com.customrpg.crafting.CraftingCatalog.Kind;
import com.customrpg.worldevent.Wallets;
import com.customrpg.utils.Explain;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;
import java.util.regex.Pattern;

/** config/shops.yml. An offer with a mistake is left out and reported; the shop stays open. */
public final class ShopBook {
    /** @param coins event currencies, instead of or besides emeralds @param perDay 0 means as often as one likes */
    public record Offer(String item, int amount, int price, Map<String, Long> coins, List<Need> needs, int level, int step, int perDay, String text) {
        public boolean costly() { return price >= 30 || !coins.isEmpty() || needs.stream().anyMatch(need -> need.refs().getFirst().startsWith("material:core_")); }
    }
    /** @param today how many of the offers lie out each day, 0 for all of them */
    public record Shelf(String name, Material icon, int today, List<Offer> offers) {}
    public record Buy(String item, int amount, int pay) {}
    public record Shop(String id, String npc, String title, String line, int step, List<Shelf> shelves, List<Buy> buys, List<Integer> exchange) {}

    public static final int PLACES = 36, SHELVES = 7, SWAP = 2;
    private static final Pattern DEAL = Pattern.compile("\\s*(\\S+)\\s*=\\s*(\\d{1,4})\\s*");
    private static final List<String> SHOP = List.of("npc", "title", "line", "from-step", "shelves", "buys", "exchange"), SHELF = List.of("name", "icon", "gear", "kinds", "goods", "today"),
            OFFER = List.of("item", "price", "coins", "needs", "level", "step", "per-day", "text"), GROUPS = List.of("weapons", "armour", "jewels");
    private final Map<String, Shop> shops = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();
    private final CraftingCatalog crafts;

    /** @param crafts may be null while the workshop is closed; then nobody sells its work */
    public ShopBook(ConfigurationSection file, CraftingCatalog crafts) {
        this.crafts = crafts;
        ConfigurationSection root = file.getConfigurationSection("shops");
        if (root == null) { problems.add("shops：整段不見了"); return; }
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) problems.add(id + "：是空的"); else shops.put(id, shop(id, s));
        }
    }
    private Shop shop(String id, ConfigurationSection s) {
        only(id, s.getKeys(false), SHOP);
        List<Shelf> shelves = new ArrayList<>();
        for (Map<?, ?> row : s.getMapList("shelves")) shelves.add(shelf(id, row));
        List<Buy> buys = new ArrayList<>();
        for (String text : s.getStringList("buys")) attempt(id + " 的 buys「" + text + "」", () -> {
            Need what = thing(text);
            buys.add(new Buy(what.refs().getFirst(), what.amount(), positive(price(text))));
        });
        return new Shop(id, s.getString("npc"), s.getString("title", id), s.getString("line", ""), s.getInt("from-step"),
                first(id + " 的 shelves", shelves, SHELVES), first(id + " 的 buys", buys, PLACES), List.copyOf(s.getIntegerList("exchange")));
    }
    private <T> List<T> first(String where, List<T> all, int most) {
        if (all.size() > most) problems.add(where + "：最多 " + most + " 個，後面的看不到");
        return List.copyOf(all.subList(0, Math.min(most, all.size())));
    }
    private void only(String where, Collection<?> keys, List<String> known) { for (Object key : keys) if (!known.contains(String.valueOf(key))) problems.add(where + "：不認得「" + key + "」這一欄"); }
    private void attempt(String where, Runnable reading) {
        try { reading.run(); }
        catch (RuntimeException error) { problems.add(where + "，" + Explain.why(error)); }
    }
    private Shelf shelf(String shop, Map<?, ?> row) {
        String name = row.get("name") instanceof String text ? text : "貨架", where = shop + " 的「" + name + "」";
        only(where, row.keySet(), SHELF);
        Material icon = Material.matchMaterial(String.valueOf(row.get("icon")));
        if (icon == null) { problems.add(where + "：icon 沒有「" + row.get("icon") + "」這種物品"); icon = Material.CHEST; }
        List<Offer> offers = new ArrayList<>();
        if (row.get("gear") instanceof String craft) attempt(where, () -> offers.addAll(gear(craft, row.get("kinds") instanceof List<?> kinds ? kinds : GROUPS)));
        if (row.get("goods") instanceof List<?> goods) for (Object good : goods) attempt(where + " 的「" + good + "」", () -> offers.add(offer(good)));
        return new Shelf(name, icon, row.get("today") instanceof Integer today ? Math.max(0, today) : 0, first(where, offers, PLACES));
    }
    private List<Offer> gear(String craft, List<?> kinds) {
        if (crafts == null) return List.of();
        if (!crafts.crafts().containsKey(craft)) throw new IllegalArgumentException("gear：沒有「" + craft + "」這種手藝");
        for (Object kind : kinds) if (!GROUPS.contains(kind) && Arrays.stream(Kind.values()).noneMatch(k -> k.id().equals(kind))) throw new IllegalArgumentException("kinds：沒有「" + kind + "」");
        return crafts.gear().values().stream().filter(gear -> gear.craft().id().equals(craft))
                .filter(gear -> kinds.contains(gear.kind().id()) || kinds.contains(gear.kind().weapon() ? "weapons" : gear.kind().slot().isArmor() ? "armour" : "jewels"))
                .map(gear -> new Offer("gear:" + gear.id(), 1, gear.price(), Map.of(), List.of(), gear.tier().level(), 0, 0, "")).toList();
    }
    private static Need thing(String text) {
        var match = DEAL.matcher(text);
        if (!match.matches()) throw new IllegalArgumentException("要寫成 種類:代號*數量 = 幾顆綠寶石");
        return Need.parse(match.group(1));
    }
    private static int price(String text) {
        var match = DEAL.matcher(text);
        return match.matches() ? Integer.parseInt(match.group(2)) : 0;
    }
    private static int positive(int price) {
        if (price < 1) throw new IllegalArgumentException("至少要一顆綠寶石，不然就是送");
        return price;
    }
    private static Offer offer(Object good) {
        if (good instanceof String text) {
            Need what = thing(text);
            return new Offer(what.refs().getFirst(), what.amount(), positive(price(text)), Map.of(), List.of(), 0, 0, 0, "");
        }
        if (!(good instanceof Map<?, ?> map)) throw new IllegalArgumentException("看不懂");
        // Through a section, so that numbers and lists are read the same way as everywhere else.
        ConfigurationSection s = new YamlConfiguration().createSection("offer", map);
        for (String key : s.getKeys(false)) if (!OFFER.contains(key)) throw new IllegalArgumentException("不認得「" + key + "」這一欄");
        Need what = Need.parse(s.getString("item", ""));
        Map<String, Long> coins = new LinkedHashMap<>();
        if (s.isConfigurationSection("coins")) for (String coin : s.getConfigurationSection("coins").getKeys(false)) {
            if (!Wallets.NAMES.containsKey(coin) || s.getLong("coins." + coin) < 1) throw new IllegalArgumentException("coins：沒有「" + coin + "」這種錢，或數量不對");
            coins.put(coin, s.getLong("coins." + coin));
        }
        List<Need> needs = Need.sum(s.getStringList("needs").stream().map(Need::parse).toList());
        int price = s.getInt("price");
        if (coins.isEmpty() && needs.isEmpty()) positive(price);
        if (price < 0) throw new IllegalArgumentException("price 不能是負的");
        return new Offer(what.refs().getFirst(), what.amount(), price, Collections.unmodifiableMap(coins), needs, s.getInt("level"), s.getInt("step"), Math.max(0, s.getInt("per-day")), s.getString("text", ""));
    }
    public Map<String, Shop> shops() { return Collections.unmodifiableMap(shops); }
    public List<String> problems() { return problems; }

    /** Essences of one tier for those of another people. */
    public List<Offer> swaps(Shop shop) {
        if (crafts == null) return List.of();
        List<Offer> swaps = new ArrayList<>();
        for (int tier : shop.exchange) {
            var lines = crafts.lines().keySet().stream().filter(line -> crafts.materials().containsKey(line + "_essence_t" + tier)).toList();
            for (String to : lines) for (String from : lines) if (!from.equals(to))
                swaps.add(new Offer("material:" + to + "_essence_t" + tier, 1, 0, Map.of(), List.of(Need.of("material:" + from + "_essence_t" + tier, SWAP)), 0, 0, 0, ""));
        }
        return swaps.subList(0, Math.min(PLACES, swaps.size()));
    }
    /** What lies on a shelf on one day: the same for everybody, another choice tomorrow. */
    public static List<Offer> out(Shop shop, Shelf shelf, long day) {
        if (shelf.today <= 0 || shelf.today >= shelf.offers.size()) return shelf.offers;
        List<Offer> order = new ArrayList<>(shelf.offers);
        Collections.shuffle(order, new Random(day * 31 + (shop.id + shelf.name).hashCode()));
        return order.subList(0, shelf.today);
    }
}
