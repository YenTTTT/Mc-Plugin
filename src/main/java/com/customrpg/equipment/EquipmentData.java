package com.customrpg.equipment;

import com.customrpg.equipment.effect.GearEffects;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** One piece of armour or one accessory: either the template everybody's copies are made from, or such a copy with its enhancement. */
public class EquipmentData {
    public static final NamespacedKey PDC_EQUIPMENT_ID = new NamespacedKey("customrpg", "equipment_id");
    public static final NamespacedKey PDC_ENHANCE_LEVEL = new NamespacedKey("customrpg", "equipment_enhance_level");
    /** On old items the level they needed; new ones read it from the files. */
    public static final NamespacedKey PDC_REQUIRED_LEVEL = new NamespacedKey("customrpg", "equipment_required_level");
    /** What enhancing adds each time, as a share of the plain attributes. */
    public static final double PER_ENHANCEMENT = .1;

    private final String id, name;
    private final EquipmentSlot slot;
    private final EquipmentRarity rarity;
    private final Material material;
    private String description = "", source = "", setId = "", trimPattern = "", trimMaterial = "", model = "";
    private Integer dye;
    private GearEffect passive;
    private int level = 1, requiredLevel = 1, enhanceLevel;
    private Map<EquipmentAttribute, Double> baseAttributes = new EnumMap<>(EquipmentAttribute.class);

    public EquipmentData(String id, String name, EquipmentSlot slot, EquipmentRarity rarity, Material material) {
        this.id = id; this.name = name; this.slot = slot; this.rarity = rarity; this.material = material;
    }
    /** A copy of its own, worn in this slot and not enhanced yet. */
    EquipmentData copy(EquipmentSlot worn) {
        EquipmentData made = new EquipmentData(id, name, worn, rarity, material);
        made.description = description; made.source = source; made.setId = setId; made.trimPattern = trimPattern; made.trimMaterial = trimMaterial;
        made.model = model; made.dye = dye; made.passive = passive; made.level = level; made.requiredLevel = requiredLevel;
        made.baseAttributes.putAll(baseAttributes);
        return made;
    }

    /** With enhancement. */
    public double getTotalAttribute(EquipmentAttribute attribute) { return getAttribute(attribute) * (1 + enhanceLevel * PER_ENHANCEMENT); }
    public Map<EquipmentAttribute, Double> getAllAttributes() {
        Map<EquipmentAttribute, Double> all = new EnumMap<>(EquipmentAttribute.class);
        for (EquipmentAttribute attribute : baseAttributes.keySet()) if (getAttribute(attribute) != 0) all.put(attribute, getTotalAttribute(attribute));
        return all;
    }
    /** Only what carries attributes gains anything from it. */
    public boolean enhanceable() { return !baseAttributes.isEmpty() && enhanceLevel < rarity.getMaxEnhanceLevel(); }
    public boolean enhance() { if (!enhanceable()) return false; enhanceLevel++; return true; }

    /** The item as a template: it shows the level it needs. */
    public ItemStack toItemStack() { return toItemStack(0); }
    public ItemStack toItemStack(int playerLevel) { return EquipmentItems.make(this, null, playerLevel); }

    public String getId() { return id; }
    public String getName() { return name; }
    public EquipmentSlot getSlot() { return slot; }
    public EquipmentRarity getRarity() { return rarity; }
    public Material getMaterial() { return material; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description == null ? "" : description; }
    /** Where it comes from, in the words of the item. */
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source == null ? "" : source; }
    public String getSetId() { return setId; }
    public void setSetId(String setId) { this.setId = setId == null ? "" : setId; }
    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = level; }
    public int getRequiredLevel() { return requiredLevel; }
    public void setRequiredLevel(int requiredLevel) { this.requiredLevel = requiredLevel; }
    public int getEnhanceLevel() { return enhanceLevel; }
    public void setEnhanceLevel(int enhanceLevel) { this.enhanceLevel = Math.clamp(enhanceLevel, 0, rarity.getMaxEnhanceLevel()); }
    public Map<EquipmentAttribute, Double> getBaseAttributes() { return baseAttributes; }
    public void setBaseAttributes(Map<EquipmentAttribute, Double> attributes) { baseAttributes = new EnumMap<>(EquipmentAttribute.class); baseAttributes.putAll(attributes); }
    public double getAttribute(EquipmentAttribute attribute) { return baseAttributes.getOrDefault(attribute, 0.0); }
    public String getArmorTrimPattern() { return trimPattern; }
    public void setArmorTrimPattern(String pattern) { trimPattern = pattern == null ? "" : pattern; }
    public String getArmorTrimMaterial() { return trimMaterial; }
    public void setArmorTrimMaterial(String material) { trimMaterial = material == null ? "" : material; }
    /** The colour of leather, or null. */
    public Integer getDye() { return dye; }
    public void setDye(Integer rgb) { dye = rgb; }
    /** The vanilla item it looks like, or nothing when it looks like what it is. */
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model == null ? "" : model; }
    /** What it does by itself, carried out by {@link GearEffects}, or null. */
    public GearEffect getPassive() { return passive; }
    public void setPassive(GearEffect passive) { this.passive = passive; }
}
