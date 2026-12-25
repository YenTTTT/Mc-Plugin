package com.customrpg.crafting;

import com.customrpg.crafting.CraftingCatalog.*;

import java.util.*;
import java.util.stream.Collectors;

/** All recipes, worked out from the two catalogues. */
public final class Formulas {
    /** So many of one tier make one of the next. */
    public static final int TWIST = 3;
    /** What is left of a core when one takes it apart. */
    public static final int SPLIT = 6;
    private static final Map<Kind, List<String>> SUIT_SHAPES = Map.of(Kind.HELMET, List.of("MMM", "BCB"), Kind.CHESTPLATE, List.of("M M", "MCM", "BMB"),
            Kind.LEGGINGS, List.of("MMM", "BCB", "M M"), Kind.BOOTS, List.of("BCB", "M M"));
    private final Map<String, Formula> all = new LinkedHashMap<>();
    private final Map<String, List<String>> uses = new TreeMap<>();

    public Formulas(CraftingCatalog catalog, PotionCatalog potions) {
        for (Gear gear : catalog.gear().values()) {
            Need binding = material(gear.binding());
            Need core = gear.needsCore() ? new Need(catalog.cores(gear.tier().id()).stream().map(id -> "material:" + id).toList(), 1) : binding;
            add(Formula.shaped(gear.id(), "gear:" + gear.id(), gear.kind().shape, Map.of('M', material(gear.essence()), 'B', binding, 'C', core)));
        }
        for (Suit suit : catalog.suits().values()) SUIT_SHAPES.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(shape -> {
            Need core = new Need(suit.cores().stream().map(id -> "material:" + id).toList(), 1);
            String piece = suit.id() + "_" + shape.getKey().id();
            add(Formula.shaped("suit_" + piece, "armor:" + piece, shape.getValue(), Map.of('M', material(suit.stuff()), 'B', material("binding_t" + suit.tier()), 'C', core)));
        });
        for (int tier : catalog.tiers().keySet()) if (catalog.materials().containsKey("binding_t" + (tier + 1)))
            add(Formula.loose("twist_binding_t" + (tier + 1), "material:binding_t" + (tier + 1), 1, List.of(Need.of("material:binding_t" + tier, TWIST))));
        catalog.cores().forEach((core, tier) -> add(Formula.loose("split_" + core, "material:binding_t" + tier, SPLIT, List.of(material(core)))));
        for (var potion : potions.potions().values()) add(Formula.loose("potion_" + potion.id(), "potion:" + potion.id(), potion.makes(), potion.needs()));
        uses(catalog, potions);
    }
    private static Need material(String id) { return Need.of("material:" + id, 1); }
    private void add(Formula formula) { all.put(formula.id(), formula); }
    private void uses(CraftingCatalog catalog, PotionCatalog potions) {
        Map<String, Set<String>> found = new TreeMap<>();
        for (Formula formula : all.values()) for (String material : formula.materials()) {
            String kind = formula.result().substring(0, formula.result().indexOf(':'));
            found.computeIfAbsent(material, id -> new LinkedHashSet<>()).add(switch (kind) {
                case "gear" -> "做裝備";
                case "armor" -> "做套裝";
                case "potion" -> potions.potions().get(formula.result().substring(7)).type() == PotionCatalog.Type.DRINK ? "調飲料" : "泡藥水";
                default -> formula.id().startsWith("split_") ? "拆成綁材" : "搓成高一階";
            });
        }
        for (var id : catalog.materials().keySet()) {
            boolean bound = id.startsWith("binding_t") && !id.equals("binding_t1");
            if (bound || id.contains("_essence_t") && !id.endsWith("_t1") || catalog.upgrade().flux().containsValue(id)) found.computeIfAbsent(id, key -> new LinkedHashSet<>()).add("升階");
            if (id.matches("(dawn|deep|ember)_essence_t[3-6]")) found.computeIfAbsent(id, key -> new LinkedHashSet<>()).add("換別族的精華");
        }
        found.forEach((id, list) -> uses.put(id, List.copyOf(list)));
    }
    public Map<String, Formula> all() { return Collections.unmodifiableMap(all); }
    public Formula get(String id) { return all.get(id); }
    public List<Formula> making(String kind) { return all.values().stream().filter(formula -> formula.result().startsWith(kind + ":")).collect(Collectors.toList()); }
    /** What a material is good for, in words. */
    public List<String> uses(String material) { return uses.getOrDefault(material, List.of()); }
}
