package com.customrpg.items.shop;

import com.customrpg.crafting.*;
import com.customrpg.crown.CrownFiles;
import com.customrpg.items.Purse;
import com.customrpg.items.shop.ShopBook.*;
import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShopsTest {
    @TempDir Path folder;
    private CraftStage stage;
    private Shops shops;
    private long now = 1_000, day = 20_000;

    @BeforeEach void build() {
        stage = new CraftStage(folder);
        shops = new Shops(stage.plugin, () -> day);
        when(stage.plugin.getShops()).thenReturn(shops);
        shops.reload();
        ShopMenu.clock = () -> now;
    }
    @AfterEach void reset() { ShopMenu.clock = System::currentTimeMillis; }
    private Map<String, Shop> all() { return shops.book().shops(); }
    private Stream<Offer> offers() { return all().values().stream().flatMap(shop -> shop.shelves().stream()).flatMap(shelf -> shelf.offers().stream()); }

    // ---- the file

    @Test void theFileHasNoMistakes() {
        assertEquals(List.of(), shops.reload());
        assertEquals(List.of(), stage.warnings);
        var people = CrownFiles.yaml("crown-era-data.yml").getMapList("npcs").stream().map(one -> String.valueOf(one.get("id"))).collect(Collectors.toSet());
        Set<String> owners = new HashSet<>();
        for (Shop shop : all().values()) {
            if (shop.npc() == null) { assertTrue(Set.of("caravan", "events").contains(shop.id()), shop.id()); continue; }
            assertTrue(people.contains(shop.npc()), shop.id() + " belongs to " + shop.npc());
            assertTrue(owners.add(shop.npc()), shop.npc() + " has two shops");
            assertEquals(shop.id(), shops.of(shop.npc()));
        }
        assertNull(shops.of("nobody"));
        for (Shop shop : all().values()) assertTrue(shop.shelves().size() + (shop.buys().isEmpty() ? 0 : 1) + (shop.exchange().isEmpty() ? 0 : 1) <= 9, shop.id());
    }
    @Test void whatPotionsNeedIsSoldInEarlyShops() {
        for (var potion : stage.module.potions().catalog().potions().values()) for (Need need : potion.needs()) {
            String ref = need.refs().getFirst();
            if (ref.startsWith("vanilla:")) assertTrue(all().get("kitchen").shelves().stream().flatMap(shelf -> shelf.offers().stream()).anyMatch(offer -> offer.item().equals(ref)), potion.id() + " needs " + ref);
        }
    }
    /** The cheapest way to any item, through shelves, swaps and the workshop, must cost more than anybody pays for it. */
    @Test void nobodyGetsRichByWalkingInCircles() {
        Map<String, Double> cost = new HashMap<>();
        List<Offer> deals = new ArrayList<>(offers().filter(offer -> offer.coins().isEmpty()).toList());
        for (Shop shop : all().values()) deals.addAll(shops.book().swaps(shop));
        boolean changed = true;
        for (int round = 0; changed; round++) {
            assertTrue(round < 60, "Something can be made out of itself ever cheaper");
            changed = false;
            for (Offer deal : deals) changed |= cheaper(cost, deal.item(), (deal.price() + sum(cost, deal.needs())) / deal.amount());
            for (Formula formula : stage.module.formulas().all().values()) changed |= cheaper(cost, formula.result(), sum(cost, formula.needs()) / formula.amount());
        }
        for (Shop shop : all().values()) for (Buy buy : shop.buys()) {
            double worth = buy.pay() / (double) buy.amount(), price = cost.getOrDefault(buy.item(), Double.MAX_VALUE);
            assertTrue(worth < price, shop.id() + " pays " + worth + " for " + buy.item() + ", which costs " + price);
        }
    }
    private static boolean cheaper(Map<String, Double> cost, String ref, double price) {
        if (price >= cost.getOrDefault(ref, Double.MAX_VALUE) - 1e-9) return false;
        cost.put(ref, price);
        return true;
    }
    private static double sum(Map<String, Double> cost, List<Need> needs) {
        return needs.stream().mapToDouble(need -> need.amount() * need.refs().stream().mapToDouble(ref -> cost.getOrDefault(ref, 1e9)).min().orElseThrow()).sum();
    }
    @Test void aMistakeCostsOneOfferOnly() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("""
                shops:
                  a:
                    shelves:
                      - name: x
                        icon: nothing_like_it
                        goods: ['vanilla:bread = 1', 'vanilla:bread = 0', 'bread', {item: 'vanilla:bread'}, {item: 'vanilla:bread', price: 1, coins: {gold: 3}}, {item: 'vanilla:bread', price: 1, colour: red}, {item: 'vanilla:egg', price: 2}]
                      - {name: y, icon: bread, gear: elves_t3}
                    buys: ['vanilla:egg = 1', 'vanilla:egg']
                  b: oops
                """);
        var book = new ShopBook(yaml, stage.module.catalog());
        assertEquals(2, book.shops().get("a").shelves().getFirst().offers().size());
        assertEquals(1, book.shops().get("a").buys().size());
        assertEquals(9, book.problems().size(), String.join("\n", book.problems()));
    }

    // ---- trade

    private Offer offer(String shop, String item) { return all().get(shop).shelves().stream().flatMap(shelf -> shelf.offers().stream()).filter(offer -> offer.item().equals(item)).findFirst().orElseThrow(); }
    private String buy(String shop, String item) { return shops.buy(stage.player, all().get(shop), offer(shop, item)); }

    /** After /reload nobody listens to these windows any more, and what lies in them is real. */
    @Test void noWindowOfOursOutlivesThePlugin() {
        doReturn(List.of(stage.player)).when(stage.server).getOnlinePlayers();
        assertTrue(new com.customrpg.crown.quest.PickMenu(stage.plugin).open(stage.player, "挑一件帶走", List.of("weapon:bell_hammer"), ref -> {}));
        assertNotNull(stage.open);
        com.customrpg.items.Menu.closeAll(stage.plugin);
        assertNull(stage.open);
    }
    @Test void everyShopSellsEverythingItShows() {
        stage.level(60);
        for (Shop shop : all().values()) for (Shelf shelf : shop.shelves()) for (Offer offer : shelf.offers()) {
            Arrays.fill(stage.bag, null);
            stage.give("vanilla:emerald", offer.price());
            offer.coins().forEach(stage.wallet::put);
            offer.needs().forEach(need -> stage.give(need.refs().getFirst(), need.amount()));
            assertNull(shops.buy(stage.player, shop, offer), shop.id() + " " + offer.item());
            assertEquals(0, Purse.of(stage.player));
            verify(stage.player, offer.coins().isEmpty() ? never() : atLeastOnce()).saveData();
            clearInvocations(stage.player);
            assertEquals(offer.amount(), Arrays.stream(stage.bag).filter(Objects::nonNull).mapToInt(ItemStack::getAmount).sum(), shop.id() + " " + offer.item());
            assertTrue(stage.wallet.values().stream().allMatch(left -> left == 0));
        }
        assertEquals(List.of(), stage.ground);
    }
    @Test void aFullBagTooLittleMoneyAndTooFewYearsChangeNothing() {
        stage.level(1).give("vanilla:emerald", 64);
        String before = stage.content();
        assertTrue(buy("barracks", "gear:dawn_t2_sword").startsWith("要 8 級"));
        stage.level(60);
        assertTrue(buy("echoes", "weapon:gun_silent").contains("還差 34"));
        assertTrue(buy("events", "armor:moon_boots").startsWith("星星和月亮不夠"));
        assertTrue(buy("contracts", "material:core_forge").startsWith("要交的材料不夠"));
        assertEquals(before, stage.content());
        for (int i = 1; i < stage.bag.length; i++) stage.bag[i] = TestItems.of(Material.BONE, 64);
        before = stage.content();
        assertTrue(buy("barracks", "gear:dawn_t2_sword").startsWith("背包滿了"));
        assertEquals(before, stage.content());
        assertEquals(-1, shops.sell(stage.player, new Buy("vanilla:bone", 1, 2), false), "One bone less makes no room for two emeralds");
        assertEquals(before, stage.content());
    }
    @Test void someThingsAreSoldOutUntilTomorrow() {
        stage.level(60).give("vanilla:emerald", 60);
        for (int i = 0; i < 6; i++) assertNull(buy("coop", "material:slime_gel"));
        assertTrue(buy("coop", "material:slime_gel").startsWith("今天賣完了"));
        assertNull(buy("kitchen", "material:binding_t1"), "Another shop has its own");
        day++;
        assertNull(buy("coop", "material:slime_gel"));
    }
    @Test void theDailyShelfIsTheSameForEverybodyAndChanges() {
        Shop shop = all().get("whispers");
        Shelf shelf = shop.shelves().getFirst();
        Set<List<Offer>> seen = new HashSet<>();
        Set<Offer> shown = new HashSet<>();
        for (long d = 0; d < 60; d++) {
            var out = ShopBook.out(shop, shelf, d);
            assertEquals(4, out.size());
            assertEquals(out, ShopBook.out(shop, shelf, d));
            seen.add(out); shown.addAll(out);
        }
        assertTrue(seen.size() > 30);
        assertEquals(shelf.offers().size(), shown.size());
    }
    @Test void sellingEverythingPaysForWholeLotsOnly() {
        stage.give("material:slime_gel", 13);
        assertEquals(2, shops.sell(stage.player, all().get("coop").buys().getFirst(), true));
        assertEquals(3, stage.count("material:slime_gel"));
        assertEquals(2, Purse.of(stage.player));
        assertEquals(0, shops.sell(stage.player, all().get("coop").buys().getFirst(), true));
    }

    // ---- the counter

    @Test void expensiveThingsAskTwice() {
        stage.level(60).give("vanilla:emerald", 100);
        assertTrue(shops.open(stage.player, "anvil"));
        stage.click(2, ClickType.LEFT);
        int bell = IntStream.range(9, 45).filter(slot -> stage.open.getItem(slot) != null).skip(2).findFirst().orElseThrow();
        stage.click(bell, ClickType.LEFT);
        stage.click(bell, ClickType.LEFT);
        assertEquals(100, Purse.of(stage.player), "A double click is not a decision");
        now += 600;
        stage.click(bell, ClickType.LEFT);
        assertEquals(60, Purse.of(stage.player));
    }
    @Test void theCounterOpensAndAnUnknownOneDoesNot() {
        for (String id : all().keySet()) assertTrue(shops.open(stage.player, id), id);
        assertFalse(shops.open(stage.player, "nowhere"));
        assertFalse(shops.inspect(stage.player, "nowhere"));
        assertTrue(shops.inspect(stage.player, "anvil"));
    }
    /** Clicks everywhere in every shop: at the end everything in the bag was paid for with what was in it. */
    @Test void whateverIsClickedNothingAppearsAndNothingIsLost() {
        var dice = new Random(5);
        ClickType[] types = ClickType.values();
        for (String id : all().keySet()) {
            Arrays.fill(stage.bag, null);
            stage.ground.clear(); stage.told.clear();
            stage.level(60).give("vanilla:emerald", 900);
            for (Buy buy : all().get(id).buys().stream().limit(8).toList()) stage.give(buy.item(), 40);
            shops.open(stage.player, id);
            for (int i = 0; i < 400; i++) {
                if (stage.open == null) shops.open(stage.player, id);
                now += 400;
                Map<String, Integer> before = pile();
                int money = Purse.of(stage.player), slot = dice.nextInt(95) - 2;
                var event = stage.click(slot, types[dice.nextInt(types.length)]);
                verify(event).setCancelled(true);
                settle(id, before, pile(), Purse.of(stage.player) - money);
            }
        }
    }
    private Map<String, Integer> pile() {
        Map<String, Integer> pile = new TreeMap<>();
        Stream.concat(Arrays.stream(stage.bag), stage.ground.stream()).filter(Objects::nonNull).filter(item -> item.getType() != Material.EMERALD).forEach(item -> pile.merge(id(item), item.getAmount(), Integer::sum));
        return pile;
    }
    private String id(ItemStack item) {
        var workshop = stage.module.items();
        String made = workshop.productId(item), stuff = workshop.materialId(item);
        var potion = stage.module.potions().items().identify(item);
        return made != null ? "gear:" + made : stuff != null ? "material:" + stuff : potion != null ? "potion:" + potion.id() : item.getType().name() + net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(item.effectiveName());
    }
    private void settle(String shop, Map<String, Integer> before, Map<String, Integer> after, int money) {
        Map<String, Integer> gained = new TreeMap<>(), lost = new TreeMap<>();
        Set<String> keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        for (String key : keys) {
            int change = after.getOrDefault(key, 0) - before.getOrDefault(key, 0);
            if (change > 0) gained.put(key, change); else if (change < 0) lost.put(key, -change);
        }
        if (money > 0) { assertTrue(gained.isEmpty() && lost.size() == 1, shop + " sold " + lost + " for " + money + " and gave " + gained); return; }
        if (gained.isEmpty()) { assertTrue(lost.isEmpty() && money == 0, shop + " ate " + lost + " and " + -money); return; }
        assertEquals(1, gained.size(), shop + " gave " + gained);
        String item = gained.keySet().iterator().next();
        int amount = gained.get(item);
        Stream<Offer> possible = Stream.concat(all().get(shop).shelves().stream().flatMap(shelf -> shelf.offers().stream()), shops.book().swaps(all().get(shop)).stream());
        assertTrue(possible.anyMatch(offer -> {
            int times = amount / offer.amount();
            if (amount % offer.amount() != 0 || times < 1 || times > 5 || -money != times * offer.price()) return false;
            Map<String, Integer> paid = new TreeMap<>();
            offer.needs().forEach(need -> paid.put(need.refs().getFirst(), need.amount() * times));
            return paid.equals(lost) && (!item.contains(":") || offer.item().equals(item));
        }), shop + " gave " + gained + " for " + -money + " and " + lost);
    }
}
