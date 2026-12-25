package com.customrpg.crafting;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.Set;
import java.util.regex.*;

/** Things of the old workshop, with its ten themes, become what the alliances make today. Also brings the text of materials up to date, or they would no longer fit their recipe, and takes back a tool that has no use any more. */
final class OldCrafts implements Listener {
    private static final Pattern OLD = Pattern.compile("(?:forge_)?(plains|forest|desert|swamp|cave|ice|mountain|nether|ocean|end|monster_binding|boss_core)(?:_essence)?_t([1-7])(?:_([a-z]+))?");
    /** On the rod that once marked zones of monsters. Its command is gone, and the rod cannot do anything else. */
    static final NamespacedKey ZONE_TOOL = new NamespacedKey("customrpg", "mob_zone_wand");
    private static final NamespacedKey MERCHANT = new NamespacedKey("customrpg", "village_merchant");
    private final CraftingCatalog catalog;
    private final CraftingItems items;
    OldCrafts(CraftingCatalog catalog, CraftingItems items) { this.catalog = catalog; this.items = items; }

    /** The frozen village merchants of old sold what nobody makes any more, and could not be hurt. Shops took their place. */
    @EventHandler public void onLoad(EntitiesLoadEvent event) {
        event.getEntities().stream().filter(entity -> entity.getPersistentDataContainer().has(MERCHANT)).forEach(Entity::remove);
    }
    /** Today's id of an old material or piece of gear, or null when the id is not an old one. */
    static String today(String id) {
        Matcher old = OLD.matcher(id);
        if (!old.matches()) return null;
        int tier = Integer.parseInt(old.group(2));
        if (old.group(1).equals("monster_binding")) return "binding_t" + tier;
        if (old.group(1).equals("boss_core")) return "core_" + new String[]{"mill", "tree", "mine", "crypt", "forge", "marshal", "nameless"}[tier - 1];
        String line = tier == 7 ? "nameless" : tier >= 4 && old.group(1).equals("nether") ? "ember"
                : tier >= 3 && Set.of("cave", "swamp", "mountain", "end").contains(old.group(1)) ? "deep" : "dawn";
        return line + (old.group(3) == null ? "_essence_t" + tier : "_t" + tier + "_" + old.group(3));
    }
    /** The item as it should be now, or null when it is fine as it is. */
    ItemStack renew(ItemStack item) {
        if (CraftingItems.empty(item) || !item.hasItemMeta()) return null;
        var data = item.getItemMeta().getPersistentDataContainer();
        String material = data.get(CraftingItems.MATERIAL, PersistentDataType.STRING), product = data.get(CraftingItems.PRODUCT, PersistentDataType.STRING);
        if (material != null) {
            String id = catalog.materials().containsKey(material) ? material : today(material);
            if (id == null || !catalog.materials().containsKey(id)) return null;
            ItemStack fresh = items.material(id, item.getAmount());
            return fresh.isSimilar(item) ? null : fresh;
        }
        String id = product == null || catalog.gear().containsKey(product) ? null : today(product);
        if (id == null || !catalog.gear().containsKey(id)) return null;
        ItemStack fresh = items.product(id, CraftingItems.enhanced(item));
        item.getEnchantments().forEach(fresh::addUnsafeEnchantment);
        return fresh;
    }
    @EventHandler(priority = EventPriority.HIGH) public void onJoin(PlayerJoinEvent event) { renew(event.getPlayer()); }
    /** Chests keep their old things until somebody takes them out. */
    @EventHandler public void onClose(InventoryCloseEvent event) { if (event.getPlayer() instanceof Player player) renew(player); }
    private void renew(Player player) {
        ItemStack[] all = player.getInventory().getContents();
        for (int slot = 0; slot < all.length; slot++) {
            boolean gone = !CraftingItems.empty(all[slot]) && all[slot].hasItemMeta() && all[slot].getItemMeta().getPersistentDataContainer().has(ZONE_TOOL);
            ItemStack fresh = gone ? null : renew(all[slot]);
            if (gone || fresh != null) player.getInventory().setItem(slot, fresh);
        }
    }
}
