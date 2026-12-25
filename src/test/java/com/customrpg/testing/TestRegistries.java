package com.customrpg.testing;

import io.papermc.paper.registry.*;
import io.papermc.paper.registry.tag.Tag;
import io.papermc.paper.registry.tag.TagKey;
import org.bukkit.*;
import org.bukkit.inventory.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * Registries without a server: every key yields a mock of the right type, always the same one. It lets classes
 * such as Attribute, Enchantment or ItemStack load in a unit test. Found through META-INF/services.
 */
public final class TestRegistries implements RegistryAccess {
    private static final Map<RegistryKey<?>, Class<?>> TYPES = new HashMap<>();
    static {
        TYPES.put(RegistryKey.ATTRIBUTE, org.bukkit.attribute.Attribute.class);
        TYPES.put(RegistryKey.MOB_EFFECT, org.bukkit.potion.PotionEffectType.class);
        TYPES.put(RegistryKey.ENCHANTMENT, org.bukkit.enchantments.Enchantment.class);
        TYPES.put(RegistryKey.SOUND_EVENT, Sound.class);
        TYPES.put(RegistryKey.BIOME, org.bukkit.block.Biome.class);
        TYPES.put(RegistryKey.DAMAGE_TYPE, org.bukkit.damage.DamageType.class);
        TYPES.put(RegistryKey.ITEM, ItemType.Typed.class);
        TYPES.put(RegistryKey.BLOCK, org.bukkit.block.BlockType.Typed.class);
        TYPES.put(RegistryKey.TRIM_MATERIAL, org.bukkit.inventory.meta.trim.TrimMaterial.class);
        TYPES.put(RegistryKey.TRIM_PATTERN, org.bukkit.inventory.meta.trim.TrimPattern.class);
        TYPES.put(RegistryKey.WOLF_VARIANT, org.bukkit.entity.Wolf.Variant.class);
        TYPES.put(RegistryKey.WOLF_SOUND_VARIANT, org.bukkit.entity.Wolf.SoundVariant.class);
        TYPES.put(RegistryKey.CAT_VARIANT, org.bukkit.entity.Cat.Type.class);
        TYPES.put(RegistryKey.FROG_VARIANT, org.bukkit.entity.Frog.Variant.class);
        TYPES.put(RegistryKey.CHICKEN_VARIANT, org.bukkit.entity.Chicken.Variant.class);
        TYPES.put(RegistryKey.COW_VARIANT, org.bukkit.entity.Cow.Variant.class);
        TYPES.put(RegistryKey.PIG_VARIANT, org.bukkit.entity.Pig.Variant.class);
        TYPES.put(RegistryKey.VILLAGER_TYPE, org.bukkit.entity.Villager.Type.class);
        TYPES.put(RegistryKey.VILLAGER_PROFESSION, org.bukkit.entity.Villager.Profession.class);
        TYPES.put(RegistryKey.BANNER_PATTERN, org.bukkit.block.banner.PatternType.class);
        TYPES.put(RegistryKey.GAME_EVENT, GameEvent.class);
        TYPES.put(RegistryKey.GAME_RULE, GameRule.class);
        TYPES.put(RegistryKey.FLUID, Fluid.class);
        TYPES.put(RegistryKey.MENU, org.bukkit.inventory.MenuType.Typed.class);
        TYPES.put(RegistryKey.DATA_COMPONENT_TYPE, io.papermc.paper.datacomponent.DataComponentType.Valued.class);
    }
    private static final Map<RegistryKey<?>, Registry<?>> REGISTRIES = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Registry<?>> LEGACY = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    @Override public <T extends Keyed> Registry<T> getRegistry(RegistryKey<T> key) { return (Registry<T>) REGISTRIES.computeIfAbsent(key, k -> new Fake<>((Class<T>) TYPES.getOrDefault(k, Keyed.class))); }
    @SuppressWarnings("unchecked")
    @Override public <T extends Keyed> Registry<T> getRegistry(Class<T> type) { return (Registry<T>) LEGACY.computeIfAbsent(type, k -> new Fake<>(type)); }

    private static final class Fake<T extends Keyed> implements Registry<T> {
        private final Class<T> type;
        private final Map<NamespacedKey, T> entries = new ConcurrentHashMap<>();
        Fake(Class<T> type) { this.type = type; }
        @Override public T get(NamespacedKey key) {
            T known = entries.get(key);
            if (known != null) return known;
            T made = mock(type, withSettings().defaultAnswer(call -> switch (call.getMethod().getName()) {
                case "getKey", "key" -> key;
                case "name", "toString" -> key.getKey().toUpperCase(Locale.ROOT);
                case "createItemStack" -> TestItems.of(Material.matchMaterial(key.getKey()), call.getArguments().length > 0 && call.getArgument(0) instanceof Integer n ? n : 1);
                case "asMaterial" -> Material.matchMaterial(key.getKey());
                default -> RETURNS_DEFAULTS.answer(call);
            }));
            entries.putIfAbsent(key, made);
            return entries.get(key);
        }
        @Override public NamespacedKey getKey(T value) { for (var entry : entries.entrySet()) if (entry.getValue() == value) return entry.getKey(); return null; }
        @Override public boolean hasTag(TagKey<T> key) { return false; }
        @Override public Tag<T> getTag(TagKey<T> key) { throw new NoSuchElementException("No tags in tests"); }
        @Override public Collection<Tag<T>> getTags() { return List.of(); }
        @Override public Stream<T> stream() { return entries.values().stream(); }
        @Override public Stream<NamespacedKey> keyStream() { return entries.keySet().stream(); }
        @Override public int size() { return entries.size(); }
        @Override public Iterator<T> iterator() { return entries.values().iterator(); }
    }
}
