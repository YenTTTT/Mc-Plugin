package com.customrpg.crafting;

import com.customrpg.CustomRPG;
import com.customrpg.equipment.*;
import com.customrpg.items.*;
import com.customrpg.items.shop.Shops;
import com.customrpg.managers.*;
import com.customrpg.mobs.WorldIds;
import com.customrpg.players.PlayerStats;
import com.customrpg.testing.TestItems;
import com.customrpg.worldevent.WorldEventManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitScheduler;

import java.nio.file.*;
import java.util.*;
import java.util.logging.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The workshop and the shops with one customer, without a server. Items of other hands exist when the world's list of names knows them. */
public final class CraftStage {
    public final CustomRPG plugin = mock(CustomRPG.class);
    public final Server server = mock(Server.class);
    public final Player player = mock(Player.class);
    public final ItemStack[] bag;
    public final PlayerStats stats = new PlayerStats();
    public final Map<String, Long> wallet = new HashMap<>();
    public final List<String> warnings = new ArrayList<>(), told = new ArrayList<>();
    public final List<ItemStack> ground = new ArrayList<>();
    public final CraftingModule module;
    public final Shops shops;
    public Inventory open;
    private final Map<String, ItemStack> others = new HashMap<>();
    private final Menu.Clicks clicks = new Menu.Clicks();

    public CraftStage(Path folder) {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord entry) { if (entry.getLevel().intValue() >= Level.WARNING.intValue()) warnings.add(entry.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        when(plugin.getLogger()).thenReturn(logger);
        when(plugin.getName()).thenReturn("CustomRPG");
        when(plugin.getServer()).thenReturn(server);
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getResource(anyString())).thenAnswer(call -> Files.newInputStream(Path.of("src/main/resources", call.<String>getArgument(0))));
        doAnswer(call -> {
            Path to = folder.resolve(call.<String>getArgument(0));
            Files.createDirectories(to.getParent());
            return Files.copy(Path.of("src/main/resources", call.<String>getArgument(0)), to);
        }).when(plugin).saveResource(anyString(), anyBoolean());
        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        when(scheduler.runTask(any(), any(Runnable.class))).thenAnswer(call -> { call.<Runnable>getArgument(1).run(); return null; });
        when(server.getScheduler()).thenReturn(scheduler);
        when(server.addRecipe(any(), anyBoolean())).thenReturn(true);
        when(server.getPluginManager()).thenReturn(mock(org.bukkit.plugin.PluginManager.class));
        when(server.createInventory(any(), anyInt(), any(Component.class))).thenAnswer(call -> chest(call.getArgument(0), call.getArgument(1)));

        var weapons = mock(WeaponManager.class);
        Map<String, WeaponManager.WeaponData> known = new HashMap<>(com.customrpg.items.weapon.WeaponCatalog.load(Path.of("src/main/resources/config/weapons")).weapons());
        doAnswer(call -> { var data = call.<WeaponManager.WeaponData>getArgument(0); known.put(data.getKey(), com.customrpg.balance.BalanceItemRules.normalize(data)); return null; }).when(weapons).registerSupplemental(any());
        when(weapons.getWeaponData(anyString())).thenAnswer(call -> known.get(call.<String>getArgument(0)));
        when(weapons.createWeapon(anyString())).thenAnswer(call -> known.containsKey(call.<String>getArgument(0)) ? weapon(known.get(call.<String>getArgument(0))) : null);
        when(plugin.getWeaponManager()).thenReturn(weapons);
        var equipment = mock(EquipmentManager.class);
        Map<String, EquipmentData> worn = new HashMap<>();
        doAnswer(call -> worn.put(call.<EquipmentData>getArgument(0).getId(), call.getArgument(0))).when(equipment).registerSupplemental(any());
        when(equipment.createEquipment(anyString())).thenAnswer(call -> {
            EquipmentData old = worn.get(call.<String>getArgument(0));
            if (old == null) return null;
            var fresh = new EquipmentData(old.getId(), old.getName(), old.getSlot(), old.getRarity(), old.getMaterial());
            fresh.setBaseAttributes(new HashMap<>(old.getBaseAttributes()));
            return fresh;
        });
        when(plugin.getEquipmentManager()).thenReturn(equipment);

        bag = TestItems.bag(player);
        when(player.isOnline()).thenReturn(true);
        when(player.getName()).thenReturn("阿星");
        when(player.getLocation()).thenReturn(new Location(null, 0, 64, 0));
        var data = TestItems.container();
        when(player.getPersistentDataContainer()).thenReturn(data);
        doAnswer(call -> told.add(PlainTextComponentSerializer.plainText().serialize(call.getArgument(0)))).when(player).sendMessage(any(Component.class));
        doAnswer(call -> told.add(PlainTextComponentSerializer.plainText().serialize(call.getArgument(0)))).when(player).sendActionBar(any(Component.class));
        when(player.openInventory(any(Inventory.class))).thenAnswer(call -> { open = call.getArgument(0); return null; });
        doAnswer(call -> { open = null; return null; }).when(player).closeInventory();
        InventoryView view = mock(InventoryView.class);
        Inventory own = chest(null, 5);
        when(view.getTopInventory()).thenAnswer(call -> open == null ? own : open);
        when(player.getOpenInventory()).thenReturn(view);
        var statsManager = mock(PlayerStatsManager.class);
        when(statsManager.getStats(any(Player.class))).thenReturn(stats);
        when(statsManager.isDataAvailable(player)).thenReturn(true);
        when(plugin.getPlayerStatsManager()).thenReturn(statsManager);
        var events = mock(WorldEventManager.class);
        when(events.balance(any(Player.class), anyString())).thenAnswer(call -> wallet.getOrDefault(call.<String>getArgument(1), 0L));
        when(events.balance(any(Player.class))).thenReturn(wallet);
        when(events.spend(any(), any())).thenAnswer(call -> {
            Map<String, Long> price = call.getArgument(1);
            if (price.entrySet().stream().anyMatch(part -> wallet.getOrDefault(part.getKey(), 0L) < part.getValue())) return false;
            price.forEach((coin, amount) -> wallet.merge(coin, -amount, Long::sum));
            return true;
        });
        when(plugin.getWorldEventManager()).thenReturn(events);
        ItemRefs refs = spy(new ItemRefs(plugin));
        doAnswer(call -> {
            String ref = call.getArgument(0);
            return (ref.startsWith("armor:") || ref.startsWith("accessory:")) ? WorldIds.ITEMS.contains(ref) ? others.computeIfAbsent(ref, key -> TestItems.of(Material.LEATHER, 1)).clone() : null : call.callRealMethod();
        }).when(refs).create(anyString(), anyInt());
        doAnswer(call -> ground.add(call.getArgument(1))).when(refs).give(any(), any(ItemStack.class));
        when(plugin.getItemRefs()).thenReturn(refs);

        module = new CraftingModule(plugin);
        when(plugin.getCraftingModule()).thenReturn(module);
        shops = new Shops(plugin);
        when(plugin.getShops()).thenReturn(shops);
    }
    private final Map<String, ItemStack> blades = new HashMap<>();
    private ItemStack weapon(WeaponManager.WeaponData data) {
        ItemStack item = TestItems.of(data.getMaterial(), 1);
        item.editMeta(meta -> {
            meta.displayName(Component.text(data.getDisplayName()));
            meta.getPersistentDataContainer().set(CraftingItems.WEAPON, PersistentDataType.STRING, data.getKey());
        });
        return blades.computeIfAbsent(data.getKey() + (data.getKey().matches(".*_t\\d_.*") ? UUID.randomUUID() : ""), key -> item).clone();
    }
    private static Inventory chest(InventoryHolder holder, int size) {
        ItemStack[] content = new ItemStack[size];
        Inventory chest = mock(Inventory.class, withSettings().stubOnly());
        when(chest.getHolder()).thenReturn(holder);
        when(chest.getSize()).thenReturn(size);
        when(chest.getItem(anyInt())).thenAnswer(call -> content[call.<Integer>getArgument(0)]);
        doAnswer(call -> { content[call.<Integer>getArgument(0)] = call.getArgument(1); return null; }).when(chest).setItem(anyInt(), any());
        doAnswer(call -> { Arrays.fill(content, null); return null; }).when(chest).clear();
        return chest;
    }

    public CraftStage level(int level) { stats.setLevel(level); return this; }
    /** Puts something into the first free slots. */
    public CraftStage give(String ref, int amount) {
        for (int left = amount, slot = 0; left > 0; slot++) if (bag[slot] == null) {
            ItemStack item = plugin.getItemRefs().create(ref, Math.min(64, left));
            if (item.getAmount() <= 0) throw new AssertionError(ref);
            bag[slot] = item;
            left -= item.getAmount();
        }
        return this;
    }
    public int count(String ref) { return Bag.of(player).count(item -> module.items().is(ref, item) || ref.equals("gear:" + module.items().productId(item)) || ref.startsWith("potion:") && potion(ref, item)); }
    private boolean potion(String ref, ItemStack item) { var potion = module.potions().items().identify(item); return potion != null && ref.equals("potion:" + potion.id()); }
    /** Everything in the bag, as text, to compare before and after. */
    public String content() {
        Map<String, Integer> all = new TreeMap<>();
        for (ItemStack item : bag) if (item != null) all.merge(item.getType() + ":" + Objects.toString(module.items().materialId(item), "") + Objects.toString(module.items().productId(item), ""), item.getAmount(), Integer::sum);
        return all.toString();
    }
    public InventoryClickEvent click(int slot, ClickType type) {
        var event = mock(InventoryClickEvent.class);
        InventoryView view = player.getOpenInventory();
        when(event.getView()).thenReturn(view); when(event.getWhoClicked()).thenReturn(player); when(event.getRawSlot()).thenReturn(slot);
        when(event.getClick()).thenReturn(type); when(event.isShiftClick()).thenReturn(type.isShiftClick());
        clicks.onClick(event);
        return event;
    }
    public InventoryDragEvent drag() {
        var event = mock(InventoryDragEvent.class);
        InventoryView view = player.getOpenInventory();
        when(event.getView()).thenReturn(view);
        clicks.onDrag(event);
        return event;
    }
    public String name(int slot) { return open.getItem(slot) == null ? "" : PlainTextComponentSerializer.plainText().serialize(open.getItem(slot).effectiveName()); }
    public int find(String name) {
        for (int slot = 0; slot < open.getSize(); slot++) if (name(slot).contains(name)) return slot;
        throw new AssertionError("No " + name + " in the menu");
    }
}
