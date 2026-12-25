package com.customrpg.worldevent.bloodmoon;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import com.customrpg.worldevent.Wallets;

/** 1.21.11 native environment timelines; no biome edits, resource pack, or NMS packets. */
public final class BloodMoonSky implements AutoCloseable {
    public static final long MOON_CYCLE=192000, PERIOD=MOON_CYCLE*2;
    private static final String PACK="customrpg_blood_moon";
    private record Saved(long offset,boolean relative) {}
    private final JavaPlugin plugin;
    /** Players whose clock belongs to somebody else for the moment. */
    private final Predicate<Player> taken;
    private final Map<UUID,Saved> saved=new HashMap<>();
    private final boolean available;
    public BloodMoonSky(JavaPlugin plugin, Predicate<Player> taken) {
        this.plugin=plugin; this.taken=taken;
        var manager=plugin.getServer().getDatapackManager();
        available=manager!=null&&manager.getEnabledPacks().stream().anyMatch(p->p.getName().equals("file/"+PACK));
        if(!available) plugin.getLogger().warning("[BloodMoon] 紅色天空的資料包還沒載入，重開一次伺服器就有。血月的怪物照常。");
    }
    /** Best-effort installation; already loaded dynamic registries require a full restart. */
    public static void install(JavaPlugin plugin) throws IOException {
        Path container=plugin.getServer().getWorldContainer().toPath().toAbsolutePath().normalize();
        Properties properties=new Properties();
        Path settings=container.resolve("server.properties");
        if(Files.exists(settings)) try(var in=Files.newInputStream(settings)) { properties.load(in); }
        Path world=container.resolve(properties.getProperty("level-name","world")).normalize();
        Path directory=world.resolve("datapacks").resolve(PACK);
        for(String file:List.of("pack.mcmeta","data/minecraft/tags/timeline/in_overworld.json","data/customrpg/timeline/blood_moon.json")) {
            try(var in=plugin.getResource("bloodmoon-pack/"+file)) {
                if(in==null) throw new IOException("插件裡少了 bloodmoon-pack/"+file);
                Wallets.replace(directory.resolve(file),new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
            }
        }
    }
    public boolean available() { return available; }
    /** Two banks retain the same time of day and all eight native moon phases. */
    public static long mappedTime(long fullTime,boolean blood) { return Math.floorMod(fullTime,MOON_CYCLE)+(blood?MOON_CYCLE:0); }
    public void update(Set<UUID> worlds) {
        if(!available) return;
        for(Player player:plugin.getServer().getOnlinePlayers()) {
            if(taken.test(player)) continue;
            if(player.getWorld().getEnvironment()!=World.Environment.NORMAL) { restore(player); continue; }
            var original=saved.computeIfAbsent(player.getUniqueId(),id->new Saved(player.getPlayerTimeOffset(),player.isPlayerTimeRelative()));
            long full=player.getWorld().getFullTime();
            long displayed=original.relative?full+original.offset:full-Math.floorMod(full,24000)+original.offset;
            boolean blood=worlds.contains(player.getWorld().getUID());
            long mapped=mappedTime(displayed,blood);
            // Relative offsets keep the clock running, fixed player time stays fixed.
            long offset=original.relative?mapped-full:mapped-(full-Math.floorMod(full,24000));
            if(player.getPlayerTimeOffset()!=offset||player.isPlayerTimeRelative()!=original.relative) player.setPlayerTime(offset,original.relative);
        }
    }
    public void restore(Player player) {
        Saved value=saved.remove(player.getUniqueId());
        if(value!=null) player.setPlayerTime(value.offset,value.relative);
    }
    @Override public void close() { for(Player p:plugin.getServer().getOnlinePlayers()) restore(p); saved.clear(); }
}
