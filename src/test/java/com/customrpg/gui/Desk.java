package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.equipment.EquipmentManager;
import com.customrpg.items.ItemRefs;
import com.customrpg.managers.*;
import com.customrpg.players.PlayerStats;
import com.customrpg.players.PlayerTalents;
import com.customrpg.testing.TestItems;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.scheduler.BukkitScheduler;

import java.nio.file.Path;
import java.util.*;
import java.util.logging.Logger;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** A player in front of the plugin's windows: real stats and formulas, a pretended server. */
public final class Desk {
    public final CustomRPG plugin = mock(CustomRPG.class);
    public final Server server = mock(Server.class);
    public final PlayerStatsManager stats;
    public final CombatBalance balance;
    public final TalentManager talents = mock(TalentManager.class);
    public final PlayerTalents learned = new PlayerTalents();
    public final Player player;
    public final ItemStack[] bag;
    public final List<String> said = new ArrayList<>(), ran = new ArrayList<>();
    public Inventory open;
    private final Map<Inventory, ItemStack[]> contents = new HashMap<>();
    private ItemStack held;
    public final WeaponManager weapons = mock(WeaponManager.class);

    public Desk(Path home) {
        Logger log = Logger.getAnonymousLogger(); log.setUseParentHandlers(false);
        when(plugin.getDataFolder()).thenReturn(home.toFile()); when(plugin.getLogger()).thenReturn(log); when(plugin.getServer()).thenReturn(server);
        when(server.getScheduler()).thenReturn(mock(BukkitScheduler.class));
        when(server.createInventory(any(), anyInt(), any(Component.class))).thenAnswer(call -> inventory(call.getArgument(0), call.getArgument(1)));
        var refs = mock(ItemRefs.class); when(plugin.getItemRefs()).thenReturn(refs);
        when(refs.create(anyString(), anyInt())).thenAnswer(call -> {
            Material material = Material.matchMaterial(call.<String>getArgument(0).substring("vanilla:".length()));
            if (material == null) throw new AssertionError("No such item: " + call.getArgument(0));
            ItemStack item = TestItems.of(material, call.getArgument(1));
            if (material == Material.PLAYER_HEAD) item.editMeta(org.bukkit.inventory.meta.SkullMeta.class, meta -> {});
            return item;
        });
        stats = new PlayerStatsManager(plugin); when(plugin.getPlayerStatsManager()).thenReturn(stats);
        when(plugin.getWeaponManager()).thenReturn(weapons); when(weapons.category(any())).thenAnswer(call -> WeaponManager.WeaponCategory.detectFromMaterial(call.<ItemStack>getArgument(0).getType(), false)); when(plugin.getTalentManager()).thenReturn(talents); when(plugin.getEquipmentManager()).thenReturn(mock(EquipmentManager.class));
        when(talents.getPlayerTalents(any(Player.class))).thenReturn(learned);
        balance = new CombatBalance(plugin, () -> 1); when(plugin.getCombatBalance()).thenReturn(balance);
        player = player("Mira", true);
        bag = TestItems.bag(player);
        var inventory = player.getInventory();
        when(inventory.getItemInMainHand()).thenAnswer(call -> held);
        when(inventory.getArmorContents()).thenReturn(new ItemStack[4]);
        when(player.openInventory(any(Inventory.class))).thenAnswer(call -> { open = call.getArgument(0); return null; });
        when(player.performCommand(anyString())).thenAnswer(call -> ran.add(call.getArgument(0)));
        hold(Material.AIR);
    }
    public Player player(String name, boolean admin) {
        Player made = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(made.getUniqueId()).thenReturn(id); when(made.getName()).thenReturn(name); when(made.hasPermission(anyString())).thenReturn(admin);
        when(server.getPlayerExact(name)).thenReturn(made); when(server.getPlayer(id)).thenReturn(made);
        var health = mock(AttributeInstance.class); when(health.getValue()).thenReturn(100.0); when(made.getAttribute(any())).thenReturn(health); when(made.getHealth()).thenReturn(100.0);
        var marks = TestItems.container(); when(made.getPersistentDataContainer()).thenReturn(marks);
        return listen(made);
    }
    public <T extends CommandSender> T listen(T sender) {
        doAnswer(call -> said.add(plain(call.getArgument(0)))).when(sender).sendMessage(any(Component.class));
        doAnswer(call -> said.add(call.getArgument(0))).when(sender).sendMessage(anyString());
        return sender;
    }
    public PlayerStats own() { return stats.getStats(player); }
    public void hold(Material material) { held = TestItems.of(material, 1); }

    private Inventory inventory(InventoryHolder holder, int size) {
        Inventory made = mock(Inventory.class);
        ItemStack[] items = new ItemStack[size];
        when(made.getHolder()).thenReturn(holder);
        doAnswer(call -> { items[call.<Integer>getArgument(0)] = call.getArgument(1); return null; }).when(made).setItem(anyInt(), any());
        contents.put(made, items);
        return made;
    }
    public static String plain(Component text) { return text == null ? "" : PlainTextComponentSerializer.plainText().serialize(text); }
    public ItemStack item(int slot) { return contents.get(open)[slot]; }
    public String name(int slot) { return plain(item(slot).getItemMeta().displayName()); }
    public String lore(int slot) { return String.join("\n", item(slot).getItemMeta().lore().stream().map(Desk::plain).toList()); }
    public int size() { return contents.get(open).length; }

    public InventoryClickEvent click(int slot) { return click(slot, ClickType.LEFT); }
    public InventoryClickEvent click(int slot, ClickType type) {
        var event = mock(InventoryClickEvent.class);
        var view = mock(InventoryView.class); when(view.getTopInventory()).thenReturn(open);
        when(event.getView()).thenReturn(view); when(event.getRawSlot()).thenReturn(slot); when(event.getClick()).thenReturn(type); when(event.getWhoClicked()).thenReturn(player);
        new Window.Guard().onClick(event);
        return event;
    }
}
