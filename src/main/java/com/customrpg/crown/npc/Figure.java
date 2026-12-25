package com.customrpg.crown.npc;

import com.customrpg.utils.Explain;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.EulerAngle;

import java.util.*;

/**
 * One look of a character. Somebody who changes in the course of the story has several.
 * @param trade profession of a villager; @param skin region of a villager, coat of a wolf or chicken
 * @param arms right and left arm of an armour stand, or empty
 */
public record Figure(StepRange seen, EntityType body, double scale, String trade, String skin, Map<EquipmentSlot, Wear> wears, List<Gear> gear, List<EulerAngle> arms) {
    /** Measures of a model at scale one. @param neck where the head turns; @param pixel size of one pixel of the skin */
    private record Build(double width, double height, double neck, double pixel) {}
    private static final Map<EntityType, Build> BUILDS = Map.of(
            EntityType.VILLAGER, new Build(.6, 1.95, 1.406, .0586), EntityType.WANDERING_TRADER, new Build(.6, 1.95, 1.406, .0586),
            EntityType.WITCH, new Build(.6, 2.45, 1.406, .0586), EntityType.IRON_GOLEM, new Build(1.4, 2.7, 1.9, .0625),
            EntityType.ALLAY, new Build(.5, .7, .4, .0625), EntityType.WOLF, new Build(.7, .95, .7, .0625), EntityType.CHICKEN, new Build(.5, .9, .6, .0625));
    private static final Build HUMAN = new Build(.6, 1.95, 1.5, .0625);
    private static final Map<String, EquipmentSlot> SLOTS = Map.of("head", EquipmentSlot.HEAD, "chest", EquipmentSlot.CHEST, "legs", EquipmentSlot.LEGS,
            "feet", EquipmentSlot.FEET, "hand", EquipmentSlot.HAND, "offhand", EquipmentSlot.OFF_HAND, "coat", EquipmentSlot.BODY);
    static final Figure PLAIN = new Figure(StepRange.ALWAYS, EntityType.VILLAGER, 1, "none", "plains", Map.of(), List.of(), List.of());

    static Figure read(ConfigurationSection row, Map<String, Gear> known) {
        EntityType body = Explain.word(EntityType.class, "body", row.getString("body", "villager"));
        if (body.getEntityClass() == null || !LivingEntity.class.isAssignableFrom(body.getEntityClass())) throw new IllegalArgumentException("body：「" + body.name().toLowerCase(Locale.ROOT) + "」不是生物，不能當人物");
        double scale = row.getDouble("scale", 1);
        Explain.within("scale", scale, .3, 4);
        Map<EquipmentSlot, Wear> wears = new EnumMap<>(EquipmentSlot.class);
        SLOTS.forEach((key, slot) -> { if (row.contains(key)) wears.put(slot, Wear.read(row, key)); });
        List<Gear> gear = new ArrayList<>();
        for (String name : row.getStringList("gear")) {
            if (!known.containsKey(name)) throw Explain.unknown("gear", name, known.keySet());
            gear.add(known.get(name));
        }
        var angles = row.getDoubleList("arms");
        if (!angles.isEmpty() && angles.size() != 6) throw new IllegalArgumentException("arms 要寫六個角度，現在有 " + angles.size() + " 個");
        return new Figure(row.contains("seen") ? StepRange.parse(String.valueOf(row.get("seen"))) : StepRange.ALWAYS, body, scale, row.getString("trade", "none"),
                row.getString("skin", "plains"), wears, gear, angles.isEmpty() ? List.of() : List.of(pose(angles, 0), pose(angles, 3)));
    }
    private static EulerAngle pose(List<Double> angles, int from) {
        return new EulerAngle(Math.toRadians(angles.get(from)), Math.toRadians(angles.get(from + 1)), Math.toRadians(angles.get(from + 2)));
    }

    private Build build() { return BUILDS.getOrDefault(body, HUMAN); }
    public double height() { return build().height * scale; }
    public double width() { return build().width * scale; }
    double neck() { return build().neck * scale; }
    float pixel() { return (float) (build().pixel * scale); }

    /** Makes a fresh entity look like this. */
    void dress(LivingEntity actor) {
        var size = actor.getAttribute(Attribute.SCALE);
        if (size != null) size.setBaseValue(scale);
        var equipment = actor.getEquipment();
        if (equipment != null) wears.forEach((slot, wear) -> { if (actor instanceof ArmorStand || actor.canUseEquipmentSlot(slot)) equipment.setItem(slot, wear.stack(), true); });
        switch (actor) {
            case Villager villager -> {
                villager.setVillagerType(Registry.VILLAGER_TYPE.getOrThrow(NamespacedKey.minecraft(skin)));
                villager.setProfession(Registry.VILLAGER_PROFESSION.getOrThrow(NamespacedKey.minecraft(trade)));
                villager.setVillagerLevel(2);
            }
            case Wolf wolf -> {
                wolf.setVariant(variant(io.papermc.paper.registry.RegistryKey.WOLF_VARIANT));
                wolf.setTamed(true);
                wolf.setCollarColor(DyeColor.ORANGE);
            }
            case Chicken chicken -> {
                chicken.setVariant(variant(io.papermc.paper.registry.RegistryKey.CHICKEN_VARIANT));
                chicken.setEggLayTime(Integer.MAX_VALUE);
            }
            case PiglinBrute brute -> brute.setImmuneToZombification(true);
            case Skeleton skeleton -> skeleton.setShouldBurnInDay(false);
            case ArmorStand stand -> {
                stand.setArms(true);
                stand.setBasePlate(false);
                if (!arms.isEmpty()) { stand.setRightArmPose(arms.get(0)); stand.setLeftArmPose(arms.get(1)); }
            }
            default -> {}
        }
    }
    private <T extends Keyed> T variant(io.papermc.paper.registry.RegistryKey<T> registry) {
        return io.papermc.paper.registry.RegistryAccess.registryAccess().getRegistry(registry).getOrThrow(NamespacedKey.minecraft(skin));
    }
}
