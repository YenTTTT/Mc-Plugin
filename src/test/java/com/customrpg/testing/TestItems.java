package com.customrpg.testing;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.*;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import java.util.*;

import static org.mockito.Mockito.*;

/** Item stacks and data containers that remember what is put into them, without a server. */
public final class TestItems {
    private TestItems() {}

    /** A persistent data container backed by a map. */
    public static PersistentDataContainer container() {
        Map<NamespacedKey, Object> data = new LinkedHashMap<>();
        return mock(PersistentDataContainer.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
            case "set" -> { data.put(call.getArgument(0), call.getArgument(2)); yield null; }
            case "get" -> data.get((NamespacedKey) call.getArgument(0));
            case "getOrDefault" -> { Object value = data.get((NamespacedKey) call.getArgument(0)); yield value == null ? call.getArgument(2) : value; }
            case "has" -> data.containsKey((NamespacedKey) call.getArgument(0));
            case "remove" -> { data.remove((NamespacedKey) call.getArgument(0)); yield null; }
            case "getKeys" -> Set.copyOf(data.keySet());
            case "isEmpty" -> data.isEmpty();
            default -> RETURNS_DEFAULTS.answer(call);
        }));
    }
    private static final class Stack implements Answer<Object> {
        final Material type; int amount; ItemMeta meta;
        Stack(Material type, int amount, ItemMeta meta) { this.type = type; this.amount = amount; this.meta = meta; }
        private ItemMeta fresh() { return type == Material.POTION ? (ItemMeta) meta(org.bukkit.inventory.meta.PotionMeta.class) : meta(); }
        @Override public Object answer(InvocationOnMock call) throws Throwable {
            return switch (call.getMethod().getName()) {
                case "getType" -> type;
                case "getAmount" -> amount;
                case "setAmount" -> { amount = call.getArgument(0); yield null; }
                case "getMaxStackSize" -> meta != null && meta.hasMaxStackSize() ? meta.getMaxStackSize() : 64;
                case "isEmpty" -> type == Material.AIR || amount <= 0;
                case "hasItemMeta" -> meta != null;
                case "getItemMeta" -> meta == null ? meta = fresh() : meta;
                case "setItemMeta" -> { meta = call.getArgument(0); yield true; }
                case "editMeta" -> {
                    if (meta == null) meta = fresh();
                    if (call.getArguments().length == 1) { call.<java.util.function.Consumer<ItemMeta>>getArgument(0).accept(meta); yield true; }
                    Class<?> wanted = call.getArgument(0);
                    if (!wanted.isInstance(meta)) meta = (ItemMeta) meta(wanted);
                    call.<java.util.function.Consumer<Object>>getArgument(1).accept(meta);
                    yield true;
                }
                case "effectiveName" -> meta != null && meta.displayName() != null ? meta.displayName() : net.kyori.adventure.text.Component.text(type.name());
                case "clone" -> of(type, amount, meta);
                case "isSimilar" -> call.getArgument(0) instanceof ItemStack other && other.getType() == type && Objects.equals(other.hasItemMeta() ? other.getItemMeta() : null, meta);
                default -> RETURNS_DEFAULTS.answer(call);
            };
        }
    }
    private static ItemMeta meta() { return (ItemMeta) meta(ItemMeta.class); }
    private static Object meta(Class<?> type) {
        PersistentDataContainer data = container();
        Map<String, Object> values = new HashMap<>();
        return mock(type, withSettings().stubOnly().defaultAnswer(call -> {
            String name = call.getMethod().getName();
            if (name.equals("getPersistentDataContainer")) return data;
            if (name.startsWith("set") && call.getArguments().length == 1) { values.put(name.substring(3), call.getArgument(0)); return RETURNS_DEFAULTS.answer(call); }
            if (name.startsWith("get") && call.getArguments().length == 0 && values.containsKey(name.substring(3))) return values.get(name.substring(3));
            if (name.startsWith("has") && call.getArguments().length == 0 && values.containsKey(name.substring(3))) return values.get(name.substring(3)) != null;
            if (call.getArguments().length == 1 && call.getMethod().getReturnType() == void.class) { values.put(name, call.getArgument(0)); return null; }
            if (call.getArguments().length == 0 && values.containsKey(name)) return values.get(name);
            return RETURNS_DEFAULTS.answer(call);
        }));
    }
    public static ItemStack of(Material type, int amount) { return of(type, amount, null); }
    /** Gives a mocked player 36 slots. Whatever the code takes or puts back shows in the returned array. */
    public static ItemStack[] bag(org.bukkit.entity.Player player) {
        ItemStack[] content = new ItemStack[36];
        PlayerInventory inventory = mock(PlayerInventory.class, withSettings().stubOnly());
        when(inventory.getStorageContents()).thenAnswer(call -> content.clone());
        doAnswer(call -> { ItemStack[] all = call.getArgument(0); System.arraycopy(all, 0, content, 0, content.length); return null; }).when(inventory).setStorageContents(any());
        when(inventory.addItem(any(ItemStack[].class))).thenAnswer(call -> {
            HashMap<Integer, ItemStack> rest = new HashMap<>();
            for (Object item : call.getArguments()) {
                int slot = 0;
                while (slot < content.length && content[slot] != null) slot++;
                if (slot < content.length) content[slot] = (ItemStack) item; else rest.put(rest.size(), (ItemStack) item);
            }
            return rest;
        });
        when(player.getInventory()).thenReturn(inventory);
        return content;
    }
    private static ItemStack of(Material type, int amount, ItemMeta meta) { return mock(ItemStack.class, withSettings().stubOnly().defaultAnswer(new Stack(type == null ? Material.STONE : type, amount, meta))); }
}
