package com.customrpg.worldevent.core;

import java.util.Locale;

public enum EventRarity {
    COMMON("普通事件", "§f", 60), RARE("稀有事件", "§b", 25),
    EPIC("史詩事件", "§5", 12), LEGENDARY("傳說事件", "§6", 3);
    public final String label, color;
    public final int defaultWeight;
    EventRarity(String label, String color, int weight) { this.label=label; this.color=color; this.defaultWeight=weight; }
    public String display() { return color+label+" ("+name()+")"; }
    public static EventRarity parse(String value) { return valueOf(value.trim().toUpperCase(Locale.ROOT)); }
    public static EventRarity forType(String type) {
        return switch(type) { case "meteor" -> LEGENDARY; case "blood_moon" -> EPIC; default -> COMMON; };
    }
}
