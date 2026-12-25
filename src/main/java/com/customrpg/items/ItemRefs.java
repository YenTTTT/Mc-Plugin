package com.customrpg.items;

import com.customrpg.CustomRPG;
import com.customrpg.gui.ActionBar;
import com.customrpg.managers.SkillBarManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.function.Predicate;

/**
 * One way to write down any item in data files: {@code kind:id}. Monsters, quests, shops and events all use it.
 * <pre>weapon:  armor:  accessory:  gear: (crafted)  material:  potion:  vanilla:</pre>
 */
public final class ItemRefs {
    private final CustomRPG plugin;
    /** Worlds in which the dead keep their bag. */
    private final Predicate<World> keeping;
    public ItemRefs(CustomRPG plugin) { this(plugin, world -> Boolean.TRUE.equals(world.getGameRuleValue(GameRules.KEEP_INVENTORY))); }
    ItemRefs(CustomRPG plugin, Predicate<World> keeping) { this.plugin = plugin; this.keeping = keeping; }

    /** A fresh stack, or null when nothing has that name. The amount may exceed one stack only for give(). */
    public ItemStack create(String ref, int amount) {
        int colon = ref.indexOf(':');
        if (colon < 1) return null;
        String kind = ref.substring(0, colon).toLowerCase(Locale.ROOT), id = ref.substring(colon + 1);
        var crafting = plugin.getCraftingModule();
        ItemStack item = switch (kind) {
            case "weapon" -> plugin.getWeaponManager().createWeapon(id);
            case "armor", "accessory" -> plugin.getEquipmentManager().item(id, 0);
            case "gear" -> crafting == null || !crafting.catalog().gear().containsKey(id) ? null : crafting.items().product(id);
            case "material" -> crafting == null || !crafting.catalog().materials().containsKey(id) ? null : crafting.items().material(id, 1);
            case "potion" -> crafting == null || !crafting.potions().catalog().potions().containsKey(id) ? null : crafting.potions().items().create(id, 1);
            case "vanilla" -> { var material = Material.matchMaterial(id); yield material == null || !material.isItem() || material.isAir() ? null : new ItemStack(material); }
            default -> null;
        };
        if (item != null) item.setAmount(Math.clamp(amount, 1, item.getMaxStackSize()));
        return item;
    }
    public boolean known(String ref) {
        try { return create(ref, 1) != null; }
        catch (RuntimeException broken) { return false; }
    }
    /** Hands an item over; whatever does not fit falls at the player's feet and belongs to them. */
    public boolean give(Player player, String ref, int amount) {
        for (int left = amount; left > 0; ) {
            ItemStack item = create(ref, left);
            if (item == null) { plugin.getLogger().warning("沒有這種東西，沒辦法給：" + ref); return false; }
            left -= item.getAmount();
            give(player, item);
        }
        return true;
    }
    public void give(Player player, ItemStack item) {
        // What goes into the bag of somebody dead is gone when they stand up again.
        if (player.isDead() && !keeping.test(player.getWorld())) { lay(player, item); return; }
        player.getInventory().addItem(item).values().forEach(rest -> lay(player, rest));
        reach(player, item);
    }
    private static void lay(Player player, ItemStack item) {
        var dropped = player.getWorld().dropItem(player.getLocation(), item);
        dropped.setOwner(player.getUniqueId());
        dropped.setPickupDelay(0);
    }
    /**
     * The first five places of the bar belong to the skill keys and cannot be held. Something one uses by hand that
     * landed there moves on to a free one of the other four, or a new player would never get hold of it.
     */
    public void reach(Player player, ItemStack item) {
        var bar = plugin.getSkillBarManager();
        if (bar == null || !bar.isEnabled(player) || !handy(item)) return;
        var bag = player.getInventory();
        for (int from = 0; from < SkillBarManager.RESERVED; from++) {
            ItemStack lying = bag.getItem(from);
            if (lying == null || !lying.isSimilar(item)) continue;
            for (int to = SkillBarManager.RESERVED; to < 9; to++) {
                ItemStack there = bag.getItem(to);
                if (there != null && !there.getType().isAir()) continue;
                bag.setItem(to, lying);
                bag.setItem(from, null);
                return;
            }
            ActionBar.say(player, Component.text("6～9 都滿了。打開背包，把新東西換過去才拿得到手上。", NamedTextColor.YELLOW));
            return;
        }
    }
    private static boolean handy(ItemStack item) {
        return item.getMaxStackSize() < 64 || item.getType() == Material.COMPASS || item.getType().isEdible();
    }
}
