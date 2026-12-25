package com.customrpg.worldevent.kinds;

import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.worldevent.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * One whole night under a red moon. In the wild the dead come in waves to wherever people are; towns and dungeons are
 * spared. Towards morning the count gets up once for somebody. The sun ends it, for everyone who is still out.
 */
public final class BloodMoon extends WorldEvent {
    private static final long DUSK = 13000, LATE = 21300, DAWN = 23000, DAY = 24000;
    /** Monsters hunt in a group of this size together. */
    private static final double TOGETHER = 28;
    private boolean night, count;
    private int sinceWave = 1000, waves;
    private final Map<UUID, Integer> outside = new HashMap<>();

    public BloodMoon(Start start) { super(start); }

    private long time() { return Math.floorMod(site().world().getTime(), DAY); }
    private boolean dark() { return time() >= DUSK && time() < DAWN; }
    @Override protected void begin() { if (!dark()) tell("天一黑就開始。"); }

    /** Out in the open, where the moon can see them. */
    private List<Player> wild() {
        return site().world().getPlayers().stream().filter(player -> plugin.getMonsterCombat().fair(player) && open(player)).toList();
    }
    private boolean open(Player player) {
        if (plugin.getProtectionAreaManager().isInProtectedArea2D(player.getLocation())) return false;
        Location at = player.getLocation();
        if (plugin.getCrownWorld() != null && plugin.getCrownWorld().is(at.getWorld()) && !plugin.getCrownWorld().map().open(at.getX(), at.getY(), at.getZ(), 2)) return false;
        Location sky = Ground.surface(at.getWorld(), at.getX(), at.getZ());
        return sky == null || at.getY() > sky.getY() - 6;
    }

    @Override protected boolean around(Player player) { return night && playing(player) && open(player); }

    @Override protected void second(int second) {
        if (!night) {
            if (!dark()) return;
            night = true;
            title("血月", "待在一起，等天亮", 1e6);
            for (Player player : site().world().getPlayers()) player.playSound(player.getLocation(), "entity.wolf_big.ambient", SoundCategory.AMBIENT, .8f, .5f);
            tell(spec.line("dusk"));
        }
        if (plugin.getWorldEventManager().sky() != null) plugin.getWorldEventManager().sky().update(Set.of(site().world().getUID()));
        if (!dark()) { sunrise(); return; }
        var wild = wild();
        for (Player player : wild) {
            contribution.add(player.getUniqueId(), .04);
            outside.merge(player.getUniqueId(), 1, Integer::sum);
            if (second % 2 == 0) player.spawnParticle(Particle.CRIMSON_SPORE, player.getLocation().add(0, 3, 0), 14, 9, 4, 9, 0);
        }
        if (time() > LATE - 20 && !count && !wild.isEmpty()) { count = true; rise(wild.get(random.nextInt(wild.size()))); }
        // Who runs away is not followed across half the map.
        for (LivingEntity foe : List.copyOf(foeBodies())) if (wild.stream().noneMatch(player -> flat(player.getLocation(), foe.getLocation()) < 72)) vanish(foe);
        if (++sinceWave < Math.max(8, spec.number("wave-seconds", 26))) return;
        sinceWave = 0;
        waves++;
        List<Player> left = new ArrayList<>(wild);
        while (!left.isEmpty()) {
            Player first = left.getFirst();
            List<Player> group = left.stream().filter(player -> flat(player.getLocation(), first.getLocation()) <= TOGETHER).toList();
            left.removeAll(group);
            hunt(group);
        }
    }
    private void hunt(List<Player> group) {
        Location at = group.get(random.nextInt(group.size())).getLocation();
        long around = foeBodies().stream().filter(foe -> flat(foe.getLocation(), at) < 40).count();
        int size = (int) Math.min(Math.min(2 + group.size(), 12 - around), spec.number("most-alive", 48) - foes());
        if (size <= 0) return;
        List<String> kinds = new ArrayList<>();
        for (int i = 0; i < size; i++) kinds.add(random.nextDouble() < .15 + .03 * waves ? "blood_moon_empowered" : "blood_moon_thrall");
        if (waves % 5 == 0) kinds.set(0, "blood_moon_elite");
        wave(kinds, at, 11, 18, strength(at, group), BloodMoonVfx.RISE, spot -> show("rise", spot, at.toVector().subtract(spot.toVector()).setY(0).add(new Vector(0, 0, 1e-3)), new BloodMoonVfx.Rise()));
    }
    /** As strong as the land, or as the people when the land is far beneath them. */
    private int strength(Location at, List<Player> group) {
        var zone = plugin.getWorldZoneManager().getZone(at);
        double people = group.stream().mapToInt(player -> plugin.getPlayerStatsManager().getStats(player).getLevel()).average().orElse(1);
        // The moon is for everybody: it does not send more than a group can take, wherever they stand.
        return (int) Math.clamp(people, Math.min(zone.minLevel(), people + 2), 60);
    }
    private void rise(Player host) {
        Location at = host.getLocation(), spot = null;
        for (int i = 0; i < 12 && spot == null; i++) {
            double angle = random.nextDouble(Math.PI * 2);
            spot = Ground.near(at.clone().add(Math.sin(angle) * 8, 0, Math.cos(angle) * 8), 5);
        }
        if (spot == null) return;
        Location stage = spot;
        int level = Math.min(60, strength(at, List.of(host)) + 2);
        tell(spec.line("count"));
        show("count", stage, at.toVector().subtract(stage.toVector()).setY(0).add(new Vector(0, 0, 1e-3)), new BloodMoonVfx.Entrance());
        later(BloodMoonVfx.COUNT - 4, () -> {
            if (!running()) return;
            LivingEntity lord = foe("blood_moon_elite", stage, level, 60);
            if (lord != null) lord.setGlowing(true);
        });
    }
    @Override protected void slain(MobSlainEvent event) { credit(event); }

    private void sunrise() {
        if (!night) return;
        for (LivingEntity foe : List.copyOf(foeBodies())) { show("ashes", foe.getLocation(), new Vector(0, 0, 1), new BloodMoonVfx.Ashes()); vanish(foe); }
        for (Player player : site().world().getPlayers()) {
            player.playSound(player.getLocation(), "entity.chicken.ambient", SoundCategory.AMBIENT, .7f, .8f);
            int minutes = outside.getOrDefault(player.getUniqueId(), 0) / 60;
            if (minutes > 0) player.sendMessage(Component.text("你在外面待了 " + minutes + " 分鐘。", NamedTextColor.GRAY));
        }
        finish(true);
    }
    /** A world whose clock stands still: the night is over when its time is. */
    @Override protected void timeout() { if (night) sunrise(); else finish(false); }
    @Override protected int linger() { return 3; }
    @Override protected void cleanUp() { if (plugin.getWorldEventManager().sky() != null) plugin.getWorldEventManager().sky().close(); }

    @Override protected Component goal(Player player) {
        if (!dark()) return Component.text("天黑之後開始", NamedTextColor.GRAY);
        long left = (DAWN - time()) / 20;
        return Component.text((plugin.getMonsterCombat().sheltered(player.getLocation()) ? "這裡安全。" : "撐到天亮 ") + left / 60 + ":" + (left % 60 < 10 ? "0" : "") + left % 60, NamedTextColor.WHITE);
    }
}
