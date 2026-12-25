package com.customrpg.crafting;

import com.customrpg.CustomRPG;
import org.bukkit.*;
import org.bukkit.block.Crafter;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

import java.util.*;

/** The same recipes at an ordinary workbench. The game takes the ingredients; this class only keeps the two worlds apart. */
public final class CraftingRecipes implements Listener {
    private final CustomRPG plugin;
    private final CraftingItems items;
    private final Formulas formulas;
    private final Map<NamespacedKey, Formula> registered = new LinkedHashMap<>();
    public CraftingRecipes(CustomRPG plugin, CraftingItems items, Formulas formulas) { this.plugin = plugin; this.items = items; this.formulas = formulas; }

    static NamespacedKey key(Formula formula) { return new NamespacedKey("customrpg", formula.id()); }

    /** All at once; clients hear of it a single time. Things nobody has written yet, such as a missing set, are left out. */
    public void register() {
        var server = plugin.getServer();
        List<String> missing = new ArrayList<>();
        for (Formula formula : formulas.all().values()) {
            NamespacedKey key = key(formula);
            ItemStack result = plugin.getItemRefs().create(formula.result(), formula.amount());
            if (result == null) { missing.add(formula.result()); continue; }
            server.removeRecipe(key, false);
            if (server.addRecipe(recipe(key, formula, result), false)) registered.put(key, formula);
            else missing.add(formula.result());
        }
        server.updateRecipes();
        if (!missing.isEmpty()) plugin.getLogger().warning("[工坊] " + missing.size() + " 個配方沒有登記，因為成品不存在：" + String.join("、", missing.subList(0, Math.min(6, missing.size()))) + (missing.size() > 6 ? "…" : ""));
    }
    private Recipe recipe(NamespacedKey key, Formula formula, ItemStack result) {
        if (formula.shape().isEmpty()) {
            var recipe = new ShapelessRecipe(key, result);
            for (Need need : formula.grid()) if (need != null) recipe.addIngredient(choice(need));
            return recipe;
        }
        var recipe = new ShapedRecipe(key, result);
        recipe.shape(formula.shape().toArray(String[]::new));
        formula.letters().forEach((letter, need) -> recipe.setIngredient(letter, choice(need)));
        recipe.setGroup(formula.result().replaceAll("_[a-z]+$", ""));
        return recipe;
    }
    private RecipeChoice choice(Need need) {
        if (need.refs().getFirst().startsWith("vanilla:")) return new RecipeChoice.MaterialChoice(Material.matchMaterial(need.refs().getFirst().substring(8)));
        return new RecipeChoice.ExactChoice(need.refs().stream().map(ref -> items.material(ref.substring(9), 1)).toList());
    }
    public int count() { return registered.size(); }
    public void shutdown() {
        for (NamespacedKey key : registered.keySet()) plugin.getServer().removeRecipe(key, false);
        registered.clear();
    }

    /** Vanilla recipes look at the kind of an item only. They must not swallow anything of ours, and ours take materials, not weapons. */
    private boolean allowed(Recipe recipe, ItemStack[] grid) {
        boolean ours = recipe instanceof Keyed keyed && registered.containsKey(keyed.getKey());
        return Arrays.stream(grid).noneMatch(item -> items.custom(item) && !(ours && items.materialId(item) != null));
    }
    @EventHandler(priority = EventPriority.HIGHEST) public void onPrepare(PrepareItemCraftEvent event) {
        if (!allowed(event.getRecipe(), event.getInventory().getMatrix())) event.getInventory().setResult(null);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void onCraft(CraftItemEvent event) {
        if (!allowed(event.getRecipe(), event.getInventory().getMatrix())) event.setCancelled(true);
    }
    /** The block that crafts by itself asks none of the above. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState() instanceof Crafter crafter && !allowed(event.getRecipe(), crafter.getInventory().getContents())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST) public void onSmith(PrepareSmithingEvent event) {
        ItemStack result = event.getInventory().getResult();
        for (ItemStack item : event.getInventory().getContents())
            if (items.custom(item) && (items.materialId(item) != null || result != null && item != result && result.getType() != item.getType() && items.custom(result))) { event.getInventory().setResult(null); return; }
    }
    /** A renamed material would no longer fit its recipe. */
    @EventHandler(priority = EventPriority.HIGHEST) public void onAnvil(PrepareAnvilEvent event) {
        for (ItemStack item : event.getInventory().getContents()) if (items.materialId(item) != null) { event.setResult(null); return; }
    }

    /** The recipe book learns what one carries the ingredients of. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onOpen(InventoryOpenEvent event) {
        if (event.getInventory().getType() == InventoryType.WORKBENCH && event.getPlayer() instanceof Player player) learn(player);
    }
    void learn(Player player) {
        Set<String> own = new HashSet<>();
        for (ItemStack item : player.getInventory().getStorageContents()) { String id = items.materialId(item); if (id != null) own.add("material:" + id); }
        if (own.isEmpty()) return;
        player.discoverRecipes(registered.entrySet().stream().filter(entry -> entry.getValue().needs().stream()
                .filter(need -> need.refs().getFirst().startsWith("material:")).allMatch(need -> need.refs().stream().anyMatch(own::contains))).map(Map.Entry::getKey).toList());
    }
}
