package com.customrpg.worldevent.kinds;

import com.customrpg.gui.ActionBar;
import com.customrpg.vfx.*;
import com.customrpg.worldevent.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Nobody fights. Small stars come down near everybody who stands under the open sky, and whoever is in the circle before
 * a star goes out has caught it, no matter whom it fell for. Every seventh is a bad one. Enough of them make a wish.
 */
public final class StarNight extends WorldEvent {
    private static final int BAD = 7;
    private static final class Star {
        final Location at;
        final Anchor anchor;
        final boolean bad;
        int age;
        Star(Location at, boolean bad) { this.at = at; this.bad = bad; anchor = new Anchor(VisualStage.v(at)); }
    }
    private final List<Star> stars = new ArrayList<>();
    private final Map<UUID, Integer> caught = new HashMap<>(), next = new HashMap<>();
    private final Set<UUID> wished = new HashSet<>();
    private int fallen;

    public StarNight(Start start) { super(start); }

    @Override protected void begin() { title(spec.name(), spec.settings().getString("subtitle", ""), 1e6); }
    /** Under a roof or in a dungeon there is no sky to fall from. */
    private static boolean outside(Player player) {
        Location at = player.getLocation(), sky = Ground.surface(at.getWorld(), at.getX(), at.getZ());
        return playing(player) && sky != null && at.getY() > sky.getY() - 3;
    }
    @Override protected void second(int second) {
        if (secondsLeft() < 6) return;
        for (Player player : site().world().getPlayers()) {
            if (next.merge(player.getUniqueId(), -1, Integer::sum) > 0 || !outside(player)) continue;
            // They come quicker towards the end.
            next.put(player.getUniqueId(), second < 100 ? 7 : second < 200 ? 6 : 5);
            drop(player);
        }
    }
    private void drop(Player player) {
        if (stars.size() >= 18) return;
        for (int tries = 0; tries < 10; tries++) {
            double angle = random.nextDouble(Math.PI * 2), far = random.nextDouble(5, 11);
            Location at = Ground.near(player.getLocation().add(Math.sin(angle) * far, 0, Math.cos(angle) * far), 4);
            if (at == null || stars.stream().anyMatch(star -> star.at.distanceSquared(at) < 16)) continue;
            Star star = new Star(at, ++fallen % BAD == 0);
            stars.add(star);
            show("star", at, new Vector(Math.sin(angle), 0, Math.cos(angle)), new StarNightVfx.Star(star.anchor, star.bad));
            return;
        }
    }
    @Override protected void tick() {
        for (Star star : List.copyOf(stars)) {
            if (++star.age < StarNightVfx.FLY) continue;
            if (star.age > StarNightVfx.FLY + StarNightVfx.GLOW || !running()) { star.anchor.end(); stars.remove(star); continue; }
            for (Player player : near(star.at, StarNightVfx.CATCH)) if (Math.abs(player.getLocation().getY() - star.at.getY()) < 3) { touch(player, star); break; }
        }
    }
    private void touch(Player player, Star star) {
        stars.remove(star);
        star.anchor.phase = star.bad ? 2 : 1;
        star.anchor.end();
        int have = caught.getOrDefault(player.getUniqueId(), 0);
        if (star.bad) {
            caught.put(player.getUniqueId(), Math.max(0, have - 1));
            player.setVelocity(player.getLocation().toVector().subtract(star.at.toVector()).setY(0).add(new Vector(.01, 0, 0)).normalize().multiply(.5).setY(.35));
            ActionBar.say(player, Component.text(spec.line("bad"), NamedTextColor.LIGHT_PURPLE));
            return;
        }
        caught.put(player.getUniqueId(), ++have);
        contribution.add(player.getUniqueId(), 1);
        player.playSound(star.at, "entity.experience_orb.pickup", SoundCategory.AMBIENT, .7f, (float) Math.min(2, .8 + have * .08));
        ActionBar.say(player, Component.text(have == 1 ? spec.line("first") : "接到 " + have + " 顆", NamedTextColor.YELLOW));
        if (have == wishAt()) player.sendMessage(Component.text(spec.line("enough"), NamedTextColor.YELLOW));
    }
    private int wishAt() { return Math.max(1, spec.number("wish-at", 12)); }
    @Override protected void timeout() { finish(true); }
    /** Everybody gathers for themselves, so nobody's share depends on the others. */
    @Override protected double share(UUID player) { return caught.getOrDefault(player, 0) == 0 ? 0 : Math.clamp(caught.get(player) / (double) wishAt(), .3, 1.25); }
    @Override protected void decided(boolean won) {
        for (var entry : caught.entrySet()) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player == null || !player.isOnline() || entry.getValue() < wishAt()) continue;
            show("wish", player.getLocation(), new Vector(0, 0, 1), new StarNightVfx.Wish());
            var wishes = Blessings.Blessing.values();
            plugin.getWorldEventManager().choices().ask(player, Component.text("星星", spec.color()), "你可以許一個願。小聲一點，其他人會聽見。", Arrays.stream(wishes).map(wish -> wish.wish).toList(), number -> {
                if (wished.add(player.getUniqueId()) && player.isOnline()) plugin.getWorldEventManager().blessings().grant(player, wishes[number], Math.max(1, spec.number("wish-minutes", 15)));
            });
        }
    }
    @Override protected Component goal(Player player) {
        return Component.text("接到 " + caught.getOrDefault(player.getUniqueId(), 0) + "/" + wishAt() + " 顆　" + clock(), NamedTextColor.WHITE);
    }
}
