package com.customrpg.equipment;

import java.util.List;

/** Four pieces that belong together. {@code members} are the ids of the pieces from head to foot. */
public record GearSet(String id, String name, int level, EquipmentRarity rarity, String source, GearEffect two, GearEffect four, List<String> members) {}
