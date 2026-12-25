package com.customrpg.crown.boss;

import com.customrpg.talents.runtime.Arena;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.entity.*;

import java.util.ArrayList;
import java.util.List;

/** Bodies for a fight without a server. */
final class StageCast implements Cast {
    private final Arena arena;
    final List<String> bubbles = new ArrayList<>();
    Arena.Fighter boss;
    /** No room for a body. */
    boolean full;

    StageCast(Arena arena) { this.arena = arena; }
    @Override public LivingEntity boss(String kind, Location at, int level) {
        if (full) return null;
        boss = arena.monster(Husk.class, EntityType.HUSK, at.getX(), at.getZ());
        boss.rgb = 0x6C7680;
        // As big as in config/mobs/bosses.yml, where that matters for the pictures.
        double scale = switch (kind) { case "boss_arena" -> 1.8; case "boss_forge" -> 2.5; default -> 1; };
        boss.width *= scale;
        boss.height *= scale;
        return boss.body;
    }
    @Override public LivingEntity add(String kind, Location at, int level) {
        var made = arena.monster(Zombie.class, EntityType.ZOMBIE, at.getX(), at.getZ());
        made.health(1000).rgb = 0x7A5A34;
        return made.body;
    }
    @Override public LivingEntity spot(Location at, double width, double height) {
        var made = arena.monster(Slime.class, EntityType.SLIME, at.getX(), at.getZ());
        made.at.setY(at.getY());
        made.width = width;
        made.height = height;
        made.rgb = 0xD8B04A;
        made.body.setGravity(false);
        return made.body;
    }
    @Override public void bubble(LivingEntity who, Component line, int ticks) { bubbles.add(PlainTextComponentSerializer.plainText().serialize(line)); }
    @Override public void turn(LivingEntity who, float yaw) { arena.fighters.stream().filter(fighter -> fighter.body == who).forEach(fighter -> fighter.at.setYaw(yaw)); }
}
