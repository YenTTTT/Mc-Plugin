package com.customrpg.crafting;

import com.customrpg.CustomRPG;
import com.customrpg.crafting.CraftingCatalog.Gear;
import com.customrpg.items.Bag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** Makes things straight from the bag. Everything is tried on a copy first: either all of it happens or nothing. */
public final class Workshop {
    public enum Answer { DONE, MISSING, FULL, GONE }
    private final CustomRPG plugin;
    private final CraftingCatalog catalog;
    private final CraftingItems items;
    private final Formulas formulas;
    Workshop(CustomRPG plugin, CraftingCatalog catalog, CraftingItems items, Formulas formulas) { this.plugin = plugin; this.catalog = catalog; this.items = items; this.formulas = formulas; }

    public int has(Bag bag, Need need) { return bag.count(item -> fits(need, item)); }
    private boolean fits(Need need, ItemStack item) { return need.refs().stream().anyMatch(ref -> items.is(ref, item)); }
    public boolean affords(Bag bag, List<Need> needs) { return needs.stream().allMatch(need -> has(bag, need) >= need.amount()); }
    private boolean pay(Bag bag, List<Need> needs) {
        for (Need need : needs) if (!bag.take(item -> fits(need, item), need.amount())) return false;
        return true;
    }

    public Answer make(Player player, Formula formula) {
        Bag bag = Bag.of(player);
        if (!pay(bag, formula.needs())) return Answer.MISSING;
        ItemStack result = plugin.getItemRefs().create(formula.result(), formula.amount());
        if (result == null) return Answer.GONE;
        if (!bag.add(result, formula.amount())) return Answer.FULL;
        bag.commit();
        plugin.getItemRefs().reach(player, result);
        return Answer.DONE;
    }

    // ---- upgrading

    /** What a piece can become: the next tier of its own people, and after the sixth the nameless one. Null at the end. */
    public Gear next(Gear gear) {
        String kind = "_" + gear.kind().id();
        Gear same = catalog.gear().get(gear.craft().line().id() + "_t" + (gear.tier().id() + 1) + kind);
        return same != null ? same : catalog.gear().get("nameless_t" + (gear.tier().id() + 1) + kind);
    }
    public List<Need> price(Gear next) {
        var rule = catalog.upgrade();
        int tier = next.tier().id();
        int essence = formulas.get(next.id()).needs().stream().filter(need -> need.refs().contains("material:" + next.essence())).mapToInt(Need::amount).sum();
        List<Need> price = new ArrayList<>(List.of(Need.of("material:" + next.essence(), (int) Math.ceil(essence * rule.essence())), Need.of("material:" + next.binding(), rule.binding())));
        if (rule.flux().containsKey(tier)) price.add(Need.of("material:" + rule.flux().get(tier), rule.fluxAmount()));
        return price;
    }
    public int kept(int enhanced) { return (int) Math.ceil(enhanced * catalog.upgrade().keep()); }
    /** The piece as it would be afterwards. */
    public ItemStack raised(ItemStack old, Gear next) {
        ItemStack fresh = items.product(next.id(), kept(CraftingItems.enhanced(old)));
        old.getEnchantments().forEach(fresh::addUnsafeEnchantment);
        return fresh;
    }
    /** @param expected the piece the player saw in that slot when they decided */
    public Answer upgrade(Player player, int slot, String expected) {
        Bag bag = Bag.of(player);
        ItemStack old = bag.at(slot);
        if (!expected.equals(items.productId(old))) return Answer.GONE;
        Gear next = next(catalog.gear().get(expected));
        if (next == null) return Answer.GONE;
        if (!pay(bag, price(next))) return Answer.MISSING;
        bag.replace(slot, raised(old, next));
        bag.commit();
        return Answer.DONE;
    }
    /** Crafted pieces in the bag that can still become something better, by slot. */
    public Map<Integer, Gear> pieces(Player player) {
        Map<Integer, Gear> found = new LinkedHashMap<>();
        Bag bag = Bag.of(player);
        for (int slot = 0; slot < bag.size(); slot++) {
            String id = items.productId(bag.at(slot));
            if (id != null && next(catalog.gear().get(id)) != null) found.put(slot, catalog.gear().get(id));
        }
        return found;
    }
}
