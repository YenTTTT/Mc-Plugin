package com.customrpg.players;

import net.kyori.adventure.text.format.TextColor;

import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

/** The six attributes points can go into. */
public enum Stat {
    STRENGTH("力量", "劍、斧、長槍靠它", "iron_sword", 0xE06C5B, PlayerStats::getStrength, PlayerStats::getRaceStrength, PlayerStats::getEquipmentStrength, PlayerStats::setStrength),
    MAGIC("魔法", "法杖靠它", "amethyst_shard", 0x6FB4F0, PlayerStats::getMagic, PlayerStats::getRaceMagic, PlayerStats::getEquipmentMagic, PlayerStats::setMagic),
    AGILITY("敏捷", "弓、火槍、鐮刀靠它，也比較容易暴擊", "feather", 0x8FD16A, PlayerStats::getAgility, PlayerStats::getRaceAgility, PlayerStats::getEquipmentAgility, PlayerStats::setAgility),
    VITALITY("體力", "多挨幾下", "apple", 0xF08CA0, PlayerStats::getVitality, PlayerStats::getRaceVitality, PlayerStats::getEquipmentVitality, PlayerStats::setVitality),
    DEFENSE("防禦", "每一下都少痛一點，越多越不划算", "shield", 0xB8BCC6, PlayerStats::getDefense, PlayerStats::getRaceDefense, PlayerStats::getEquipmentDefense, PlayerStats::setDefense),
    SPIRIT("精神", "魔力多、回得快，治療和護盾也比較強", "lapis_lazuli", 0x9C7BD8, PlayerStats::getSpirit, PlayerStats::getRaceSpirit, PlayerStats::getEquipmentSpirit, PlayerStats::setSpirit);

    public final String label, about, icon;
    public final TextColor color;
    private final ToIntFunction<PlayerStats> own, race, gear;
    private final ObjIntConsumer<PlayerStats> set;
    Stat(String label, String about, String icon, int rgb, ToIntFunction<PlayerStats> own, ToIntFunction<PlayerStats> race, ToIntFunction<PlayerStats> gear, ObjIntConsumer<PlayerStats> set) {
        this.label = label; this.about = about; this.icon = icon; color = TextColor.color(rgb);
        this.own = own; this.race = race; this.gear = gear; this.set = set;
    }
    /** Points the player has spent on it. */
    public int own(PlayerStats stats) { return own.applyAsInt(stats); }
    public int race(PlayerStats stats) { return race.applyAsInt(stats); }
    public int gear(PlayerStats stats) { return gear.applyAsInt(stats); }
    public int total(PlayerStats stats) { return own(stats) + race(stats) + gear(stats); }
    public void set(PlayerStats stats, int points) { set.accept(stats, points); }

    public static int spent(PlayerStats stats) { int sum = 0; for (Stat stat : values()) sum += stat.own(stats); return sum; }
    /** As they are written in files. */
    public static String names() { return java.util.Arrays.stream(values()).map(stat -> stat.name().toLowerCase(java.util.Locale.ROOT)).collect(java.util.stream.Collectors.joining("、")); }
    /** By name or label, null when there is none. */
    public static Stat find(String word) {
        for (Stat stat : values()) if (stat.name().equalsIgnoreCase(word) || stat.label.equals(word)) return stat;
        return null;
    }
}
