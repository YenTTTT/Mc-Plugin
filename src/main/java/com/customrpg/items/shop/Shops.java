package com.customrpg.items.shop;

import com.customrpg.CustomRPG;
import com.customrpg.crafting.*;
import com.customrpg.items.*;
import com.customrpg.items.shop.ShopBook.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.time.LocalDate;
import java.util.*;
import java.util.function.*;

/** What characters sell, buy and swap, from config/shops.yml. The trade itself happens here; {@link ShopMenu} only shows it. */
public final class Shops {
    /** What one player has bought today of goods that run out: "day|shop:item=2;shop:item=1". */
    private static final NamespacedKey TODAY = new NamespacedKey("customrpg", "shop_today");
    private final CustomRPG plugin;
    private final LongSupplier day;
    private ShopBook book = new ShopBook(new YamlConfiguration(), null);
    public Shops(CustomRPG plugin) { this(plugin, () -> LocalDate.now().toEpochDay()); }
    Shops(CustomRPG plugin, LongSupplier day) { this.plugin = plugin; this.day = day; }

    /** Reads the file again and returns what is wrong with it. */
    public List<String> reload() {
        var yaml = CraftingModule.read(plugin, "shops.yml");
        var workshop = plugin.getCraftingModule();
        book = new ShopBook(yaml, workshop == null ? null : workshop.catalog());
        List<String> problems = new ArrayList<>(book.problems());
        Set<String> missing = new TreeSet<>();
        for (Shop shop : book.shops().values()) {
            for (Shelf shelf : shop.shelves()) for (Offer offer : shelf.offers()) {
                if (!plugin.getItemRefs().known(offer.item())) missing.add(offer.item());
                for (Need need : offer.needs()) if (!plugin.getItemRefs().known(need.refs().getFirst())) missing.add(need.refs().getFirst());
            }
            for (Buy buy : shop.buys()) if (!plugin.getItemRefs().known(buy.item())) missing.add(buy.item());
        }
        if (!missing.isEmpty()) problems.add("這些東西不存在，先不擺出來：" + String.join("、", missing));
        for (String problem : problems) plugin.getLogger().warning("[商店] config/shops.yml：" + problem);
        return problems;
    }

    /** The shop of a character of the story, or null when that one sells nothing. */
    public String of(String npc) { return book.shops().values().stream().filter(shop -> npc.equals(shop.npc())).map(Shop::id).findFirst().orElse(null); }
    /** What the shop is called in a menu, such as 托林的鍛造爐. */
    public String title(String shop) { return book.shops().containsKey(shop) ? book.shops().get(shop).title() : shop; }
    /** False when there is no such shop, or not yet for this player. */
    public boolean open(Player player, String id) {
        Shop shop = book.shops().get(id);
        return shop != null && reached(player, shop.step()) && inspect(player, id);
    }
    /** For the owner, who wants to see a counter before the story opens it. */
    public boolean inspect(Player player, String id) {
        if (!book.shops().containsKey(id)) return false;
        new ShopMenu(plugin, player, this, book.shops().get(id)).open();
        player.playSound(player.getLocation(), "block.barrel.open", .7f, 1.1f);
        return true;
    }
    public Set<String> ids() { return book.shops().keySet(); }
    ShopBook book() { return book; }
    List<Offer> out(Shop shop, Shelf shelf) { return ShopBook.out(shop, shelf, day.getAsLong()).stream().filter(offer -> plugin.getItemRefs().known(offer.item())).toList(); }

    /** Without the story world nobody has steps, and nobody is kept out. */
    private boolean reached(Player player, int step) {
        return step <= 0 || plugin.getCrownWorld() == null || !plugin.getCrownWorld().active() || plugin.getCrownModule() == null || plugin.getCrownModule().progress().of(player).done(step);
    }
    /** The level an offer asks for: its own, or what the weapon needs. */
    int level(Offer offer) {
        var weapon = offer.item().startsWith("weapon:") ? plugin.getWeaponManager().getWeaponData(offer.item().substring(7)) : null;
        return Math.max(offer.level(), weapon == null ? 0 : weapon.getMinLevel());
    }

    // ---- what is left today

    private Map<String, Integer> bought(Player player) {
        String text = player.getPersistentDataContainer().get(TODAY, PersistentDataType.STRING);
        Map<String, Integer> bought = new TreeMap<>();
        if (text == null || !text.startsWith(day.getAsLong() + "|")) return bought;
        for (String part : text.substring(text.indexOf('|') + 1).split(";")) {
            int at = part.lastIndexOf('=');
            if (at > 0 && part.substring(at + 1).matches("\\d{1,6}")) bought.put(part.substring(0, at), Integer.parseInt(part.substring(at + 1)));
        }
        return bought;
    }
    private static String entry(Shop shop, Offer offer) { return shop.id() + ":" + offer.item(); }
    int left(Player player, Shop shop, Offer offer) { return offer.perDay() == 0 ? Integer.MAX_VALUE : Math.max(0, offer.perDay() - bought(player).getOrDefault(entry(shop, offer), 0)); }
    private void count(Player player, Shop shop, Offer offer) {
        if (offer.perDay() == 0) return;
        var bought = bought(player);
        bought.merge(entry(shop, offer), 1, Integer::sum);
        player.getPersistentDataContainer().set(TODAY, PersistentDataType.STRING, day.getAsLong() + "|" + String.join(";", bought.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList()));
    }

    // ---- trade

    private Predicate<ItemStack> fits(String ref) {
        CraftingModule workshop = plugin.getCraftingModule();
        return workshop == null ? item -> false : item -> workshop.items().is(ref, item);
    }
    private boolean take(Bag bag, List<Need> needs) {
        for (Need need : needs) if (!bag.take(fits(need.refs().getFirst()), need.amount())) return false;
        return true;
    }
    int has(Player player, String ref) { return Bag.of(player).count(fits(ref)); }

    /** Why a player cannot have an offer at all, or null. */
    String locked(Player player, Shop shop, Offer offer) {
        if (!reached(player, offer.step())) return "主線再往前走一點，才會拿出來";
        if (plugin.getPlayerStatsManager().getStats(player).getLevel() < level(offer)) return "要 " + level(offer) + " 級";
        return left(player, shop, offer) == 0 ? "今天賣完了，明天再來" : null;
    }
    /** Null when the trade is done, otherwise the reason why nothing changed hands. */
    String buy(Player player, Shop shop, Offer offer) {
        String locked = locked(player, shop, offer);
        if (locked != null) return locked + "。";
        ItemStack item = plugin.getItemRefs().create(offer.item(), 1);
        if (item == null) return "這樣東西現在沒有貨。";
        var wallets = plugin.getWorldEventManager();
        for (var coin : offer.coins().entrySet()) if (wallets == null || wallets.balance(player, coin.getKey()) < coin.getValue()) return "星星和月亮不夠。這裡只收那種錢。";
        if (Purse.of(player) < offer.price()) return "綠寶石不夠，還差 " + (offer.price() - Purse.of(player)) + " 顆。";
        Bag trial = Bag.of(player);
        if (!take(trial, offer.needs())) return "要交的材料不夠。";
        if (!trial.add(item, offer.amount())) return "背包滿了。先清出位置再來，錢還是你的。";

        if (!offer.coins().isEmpty() && !wallets.spend(player, offer.coins())) return "錢包打不開。等一下再試，什麼都沒有扣。";
        Purse.pay(player, offer.price());
        count(player, shop, offer);
        Bag bag = Bag.of(player);
        take(bag, offer.needs());
        if (!bag.add(item, offer.amount())) {
            // The change for an emerald block took the last place: the goods lie at the buyer's feet and stay theirs.
            bag = Bag.of(player);
            take(bag, offer.needs());
            bag.commit();
            plugin.getItemRefs().give(player, offer.item(), offer.amount());
            return null;
        }
        bag.commit();
        plugin.getItemRefs().reach(player, item);
        // The wallet is on the disk within seconds, the bag only at the next autosave. A crash must not keep just the coins.
        if (!offer.coins().isEmpty()) player.saveData();
        return null;
    }
    /** How many emeralds somebody got, 0 when they had too little, -1 when there is no room for the money. */
    int sell(Player player, Buy buy, boolean all) {
        Bag bag = Bag.of(player);
        int times = Math.min(all ? Integer.MAX_VALUE : 1, bag.count(fits(buy.item())) / buy.amount());
        if (times == 0) return 0;
        bag.take(fits(buy.item()), times * buy.amount());
        if (!bag.add(new ItemStack(Material.EMERALD), times * buy.pay())) return -1;
        bag.commit();
        return times * buy.pay();
    }
}
