package com.customrpg.worldevent.bloodmoon;

import org.bukkit.configuration.ConfigurationSection;

public record BloodMoonSettings(boolean enabled, int start, int end, int waveSeconds, int perPlayer,
        int maxAlive, int maxSpawns, double empoweredChance, int survivalSeconds, int survivalReward,
        double minimumDamage, int eliteReward, int eliteCrystals) {
    public static BloodMoonSettings load(ConfigurationSection root) {
        var c=root.getConfigurationSection("blood-moon");
        if(c==null) c=new org.bukkit.configuration.file.YamlConfiguration();
        var s=new BloodMoonSettings(c.getBoolean("enabled",true),c.getInt("night.start-tick",13000),c.getInt("night.end-tick",23000),
                c.getInt("spawning.wave-seconds",12),c.getInt("spawning.per-player",2),c.getInt("spawning.max-alive",64),
                c.getInt("spawning.max-total",512),c.getDouble("spawning.empowered-chance",0.3),
                c.getInt("rewards.survival-seconds",180),c.getInt("rewards.survival-essence",8),
                c.getDouble("rewards.elite-minimum-damage",1),c.getInt("rewards.per-elite-essence",3),c.getInt("rewards.per-elite-crystals",1));
        if(s.start<12000||s.end>23999||s.start>=s.end||s.waveSeconds<3||s.waveSeconds>120||s.perPlayer<1||s.perPlayer>4
                ||s.maxAlive<1||s.maxAlive>128||s.maxSpawns<s.maxAlive||s.maxSpawns>2048||!Double.isFinite(s.empoweredChance)
                ||s.empoweredChance<0||s.empoweredChance>1||s.survivalSeconds<10||s.survivalSeconds>3600
                ||s.survivalReward<1||s.survivalReward>1000||!Double.isFinite(s.minimumDamage)||s.minimumDamage<=0
                ||s.eliteReward<1||s.eliteReward>1000||s.eliteCrystals<0||s.eliteCrystals>100) throw new IllegalArgumentException("Invalid blood moon settings");
        return s;
    }
    public boolean night(long time) { long t=Math.floorMod(time,24000); return t>=start&&t<end; }
    public int phase(long time) { return Math.clamp((int)((Math.floorMod(time,24000)-start)*3/(end-start)),0,2); }
}
