package com.customrpg.items.shop;

import com.customrpg.CustomRPG;
import com.customrpg.crafting.Need;
import com.customrpg.items.*;
import com.customrpg.items.shop.ShopBook.*;
import com.customrpg.worldevent.Wallets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.function.LongSupplier;

/** One counter: shelves on top, goods below, the purse at the bottom. A click buys one, shift buys a few, expensive things ask twice. */
final class ShopMenu extends Menu {
    private static final int FEW = 5;
    /** Two clicks faster than this are one nervous finger, not a decision. */
    private static final long THOUGHT = 500;
    static LongSupplier clock = System::currentTimeMillis;
    private final Shops shops;
    private final Shop shop;
    private int tab;
    private Offer asked;
    private long askedAt;

    ShopMenu(CustomRPG plugin, Player player, Shops shops, Shop shop) { super(plugin, player, 6, shop.title()); this.shops = shops; this.shop = shop; }

    @Override protected void draw() {
        List<Offer> swaps = shops.book().swaps(shop);
        int shelves = shop.shelves().size(), buying = shop.buys().isEmpty() ? -1 : shelves, swapping = swaps.isEmpty() ? -1 : shelves + (buying < 0 ? 0 : 1);
        for (int i = 0; i < shelves; i++) tab(i, shop.shelves().get(i).icon(), shop.shelves().get(i).name(), shop.shelves().get(i).today() > 0 ? "每天換貨" : "");
        if (buying >= 0) tab(buying, Material.EMERALD, "賣東西", "這裡收什麼、給多少");
        if (swapping >= 0) tab(swapping, Material.AMETHYST_CLUSTER, "換精華", ShopBook.SWAP + " 份換 1 份別族的");
        if (tab < shelves) goods(shops.out(shop, shop.shelves().get(tab)));
        else if (tab == buying) buys();
        else goods(swaps);
        if (!shop.line().isEmpty()) icon(45, picture(Material.WRITABLE_BOOK, "「" + shop.line() + "」", GOLD));
        icon(49, purse());
        button(53, picture(Material.BARRIER, "走了", HINT), shift -> player.closeInventory());
    }
    private void tab(int slot, Material icon, String name, String hint) {
        button(slot, picture(icon, name + (slot == tab ? "　◀" : ""), GOLD, hint.isEmpty() ? new String[0] : new String[]{hint}), shift -> { tab = slot; asked = null; });
    }
    private ItemStack purse() {
        List<Component> lines = new ArrayList<>();
        if (plugin.getWorldEventManager() != null && shop.shelves().stream().flatMap(shelf -> shelf.offers().stream()).anyMatch(offer -> !offer.coins().isEmpty()))
            plugin.getWorldEventManager().balance(player).forEach((coin, amount) -> lines.add(Component.text(Wallets.NAMES.get(coin) + "　" + amount, HINT)));
        return picture(Material.EMERALD, Component.text("你有 " + Purse.of(player) + " 顆綠寶石", GOOD), lines);
    }

    private void goods(List<Offer> offers) {
        for (int i = 0; i < Math.min(ShopBook.PLACES, offers.size()); i++) {
            Offer offer = offers.get(i);
            ItemStack item = plugin.getItemRefs().create(offer.item(), offer.amount());
            if (item != null) button(9 + i, noted(item, label(offer)), shift -> buy(offer, shift));
        }
        if (offers.isEmpty()) icon(22, picture(Material.COBWEB, "今天什麼都沒有", HINT));
    }
    private List<Component> label(Offer offer) {
        List<Component> lines = new ArrayList<>();
        if (!offer.text().isEmpty()) lines.add(Component.text("「" + offer.text() + "」", GOLD));
        if (offer.amount() > 1) lines.add(Component.text("一次 " + offer.amount() + " 個", HINT));
        if (offer.price() > 0) lines.add(Component.text(offer.price() + " 顆綠寶石", Purse.of(player) >= offer.price() ? GOOD : BAD));
        offer.coins().forEach((coin, amount) -> lines.add(Component.text(Wallets.NAMES.get(coin) + " " + amount, plugin.getWorldEventManager() != null && plugin.getWorldEventManager().balance(player, coin) >= amount ? GOOD : BAD)));
        for (Need need : offer.needs()) {
            int own = shops.has(player, need.refs().getFirst());
            lines.add(Component.text("交出 " + name(need.refs().getFirst()) + "　" + own + " / " + need.amount(), own >= need.amount() ? GOOD : BAD));
        }
        String locked = shops.locked(player, shop, offer);
        if (locked != null) { lines.add(Component.text(locked, BAD)); return lines; }
        if (offer.perDay() > 0) lines.add(Component.text("今天還剩 " + shops.left(player, shop, offer) + " 次", HINT));
        lines.add(offer == asked ? Component.text("▶ 真的要嗎？再點一次就成交", GOLD) : Component.text(offer.costly() ? "點一下，會再問你一次" : "點一下買一次，Shift 買 " + FEW + " 次", HINT));
        return lines;
    }
    private String name(String ref) {
        ItemStack item = plugin.getItemRefs().create(ref, 1);
        return item == null ? ref : PlainTextComponentSerializer.plainText().serialize(item.effectiveName());
    }
    private void buy(Offer offer, boolean few) {
        if (offer.costly() && shops.locked(player, shop, offer) == null) {
            if (asked != offer) {
                asked = offer;
                askedAt = clock.getAsLong();
                sound("block.note_block.hat", 1.4f);
                return;
            }
            if (clock.getAsLong() - askedAt < THOUGHT) return;
        }
        asked = null;
        int done = 0;
        String refusal = null;
        for (int i = 0; i < (few && !offer.costly() ? FEW : 1) && refusal == null; i++) if ((refusal = shops.buy(player, shop, offer)) == null) done++;
        if (done == 0) { refuse(refusal); return; }
        sound("entity.villager.yes", 1.2f);
        player.sendMessage(Component.text("到手：", GOOD).append(plugin.getItemRefs().create(offer.item(), 1).effectiveName()).append(Component.text(done * offer.amount() > 1 ? " ×" + done * offer.amount() : "", HINT)));
    }
    private void buys() {
        int slot = 9;
        for (Buy buy : shop.buys()) {
            ItemStack item = plugin.getItemRefs().create(buy.item(), buy.amount());
            if (item == null) continue;
            int own = shops.has(player, buy.item());
            button(slot++, noted(item, List.of(Component.text(buy.amount() + " 個換 " + buy.pay() + " 顆綠寶石", GOLD), Component.text("你有 " + own + " 個", own >= buy.amount() ? GOOD : BAD),
                    Component.text("點一下賣一份，Shift 全部賣掉", HINT))), shift -> sell(buy, shift));
        }
    }
    private void sell(Buy buy, boolean all) {
        int got = shops.sell(player, buy, all);
        if (got <= 0) { refuse(got == 0 ? "不夠一份。這裡只收整份的。" : "背包滿了，錢沒地方放。東西還在你身上。"); return; }
        sound("entity.experience_orb.pickup", 1.1f);
        say("收到 " + got + " 顆綠寶石。", GOOD);
    }
}
