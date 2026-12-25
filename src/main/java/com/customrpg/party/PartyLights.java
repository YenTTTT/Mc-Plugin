package com.customrpg.party;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/** A small glowing star above each member, seen through walls, and only by those of the party who asked for it. */
final class PartyLights {
    private static final float SIZE = .17f;
    private static final class Star {
        private final BlockDisplay body;
        private final Set<UUID> seenBy = new HashSet<>();
        private Star(BlockDisplay body) { this.body = body; }
    }
    private final CustomRPG plugin;
    private final PartyService parties;
    private final Set<UUID> watching = new HashSet<>();
    private final Map<UUID, Star> stars = new HashMap<>();
    private int age;

    PartyLights(CustomRPG plugin, PartyService parties) { this.plugin = plugin; this.parties = parties; }

    boolean on(Player player) { return watching.contains(player.getUniqueId()); }
    boolean toggle(Player player) { return !watching.remove(player.getUniqueId()) && watching.add(player.getUniqueId()); }
    void forget(UUID player) { watching.remove(player); remove(player); }
    void clear() { List.copyOf(stars.keySet()).forEach(this::remove); watching.clear(); }
    private void remove(UUID carrier) {
        Star star = stars.remove(carrier);
        if (star != null) star.body.remove();
    }

    void tick() {
        if (watching.isEmpty() && stars.isEmpty()) return;
        age += 2;
        Map<UUID, Set<UUID>> wanted = new HashMap<>();
        for (UUID id : watching) {
            Player watcher = plugin.getServer().getPlayer(id);
            if (watcher == null) continue;
            for (Player member : parties.members(watcher))
                if (member != watcher && member.getWorld().equals(watcher.getWorld()) && !member.isDead() && member.getGameMode() != GameMode.SPECTATOR)
                    wanted.computeIfAbsent(member.getUniqueId(), carrier -> new HashSet<>()).add(id);
        }
        for (UUID carrier : List.copyOf(stars.keySet())) {
            var body = stars.get(carrier).body;
            if (!wanted.containsKey(carrier) || !body.isValid() || !body.getWorld().equals(plugin.getServer().getPlayer(carrier).getWorld())) remove(carrier);
        }
        wanted.forEach((carrier, watchers) -> follow(plugin.getServer().getPlayer(carrier), watchers));
    }
    private void follow(Player member, Set<UUID> watchers) {
        Location at = member.getLocation().add(0, member.getHeight() + .75 + .06 * Math.sin(age * .12), 0);
        at.setYaw(age * 3 % 360);
        at.setPitch(0);
        Star star = stars.computeIfAbsent(member.getUniqueId(), id -> new Star(make(at)));
        star.body.teleport(at);
        for (UUID id : watchers) if (star.seenBy.add(id)) plugin.getServer().getPlayer(id).showEntity(plugin, star.body);
        star.seenBy.removeIf(id -> {
            if (watchers.contains(id)) return false;
            Player before = plugin.getServer().getPlayer(id);
            if (before != null) before.hideEntity(plugin, star.body);
            return true;
        });
    }
    private BlockDisplay make(Location at) {
        return at.getWorld().spawn(at, BlockDisplay.class, star -> {
            star.setPersistent(false);
            CrownTags.own(star, "party");
            star.setVisibleByDefault(false);
            star.setBlock(plugin.getServer().createBlockData("minecraft:shroomlight"));
            star.setGlowing(true);
            star.setGlowColorOverride(Color.fromRGB(0x9BD3FF));
            star.setTeleportDuration(3);
            // A cube standing on its corner, turned around its middle.
            var tilt = new Quaternionf().rotateX((float) Math.atan(Math.sqrt(.5))).rotateZ((float) (Math.PI / 4));
            star.setTransformation(new Transformation(tilt.transform(new Vector3f(-SIZE / 2)), tilt, new Vector3f(SIZE), new Quaternionf()));
        });
    }
}
