package com.customrpg.crown.road;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.gui.ActionBar;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.Canvas;
import com.customrpg.vfx.VfxRuntime.Effect;
import com.customrpg.vfx.VisualStage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * What one player is doing at one place. Everything it puts into the world, every effect and every delayed step belongs to it
 * and is gone when it closes, whatever the reason: won, lost, walked away, died, left, server stopped.
 */
abstract class Encounter {
    private record Later(int at, Runnable action) {}
    private static final int EFFECT = 400;

    protected final CustomRPG plugin;
    protected final RoadsideEvents road;
    protected final Place place;
    protected final Player player;
    /** Others who lend a hand and get their share. */
    final Set<Player> helpers = new LinkedHashSet<>();
    private final UUID stage = UUID.randomUUID();
    private final List<Entity> props = new ArrayList<>();
    private final List<LivingEntity> foes = new ArrayList<>();
    private final List<Later> steps = new ArrayList<>();
    /** In ticks, counted in twos. */
    protected int age;
    private boolean over;

    Encounter(RoadsideEvents road, Place place, Player player) {
        this.road = road; this.place = place; this.player = player;
        plugin = road.plugin();
    }

    // ---- what a kind of encounter decides
    /** @param box what the player touched first, or {@code person} */
    abstract void start(String box);
    /** A touch while this runs. */
    void touch(Player who, String box) {}
    /** Every other tick. */
    void tick() {}
    void sneak(boolean down) {}
    /** All foes of this encounter are beaten. */
    void cleared() {}
    /** Farther than this from the middle, and it is over. */
    double reach() { return 14; }
    /** Ticks until it ends by itself. */
    int limit() { return 1800; }

    // ---- the life of it
    final boolean over() { return over; }
    final void run() {
        age += 2;
        for (Later step : List.copyOf(steps)) if (!over && step.at <= age) { steps.remove(step); step.action.run(); }
        if (!over) tick();
        if (!over && place.away(player.getLocation()) > reach()) road.end(this, "left");
        if (!over && age > limit()) road.end(this, "left");
    }
    /** Removes every trace. */
    final void close() {
        if (over) return;
        over = true;
        steps.clear();
        props.forEach(Entity::remove);
        props.clear();
        foes.stream().filter(foe -> foe.isValid() && !foe.isDead()).forEach(Entity::remove);
        foes.clear();
        if (plugin.getVfxService() != null) plugin.getVfxService().cancel(stage);
    }
    protected final void after(int ticks, Runnable action) { steps.add(new Later(age + ticks, action)); }
    protected final void win() { road.win(this); }
    /** Nothing gained, and the place needs a little rest. */
    protected final void lose(String text) { road.end(this, text); }

    // ---- what the player notices
    protected final String text(String key, Object... values) { return road.book().text(key, values); }
    /** A line that tells what happens. */
    protected final void say(String key, Object... values) { player.sendMessage(Component.text("　" + text(key, values), NamedTextColor.GRAY, TextDecoration.ITALIC)); }
    protected final void hint(String key, Object... values) { hint(player, Component.text(text(key, values), NamedTextColor.WHITE)); }
    protected static void hint(Player player, Component line) { ActionBar.say(player, line); }
    protected final void sound(Location at, String sound, double volume, double pitch) {
        for (Player near : place.middle().getWorld().getNearbyPlayers(place.middle(), 24)) near.playSound(at, sound, (float) volume, (float) Math.clamp(pitch, .5, 2));
    }

    // ---- effects, all seen from the middle of the place unless said otherwise
    protected final void show(String id, Effect effect) { show(id, place.middle(), effect); }
    protected final void show(String id, Location at, Effect effect) {
        if (plugin.getVfxService() != null) plugin.getVfxService().show(stage, "road_" + id, at, place.forward(), effect, 0, VisualStage.STATUS);
    }
    /** The last picture of an encounter stays when the rest is cleaned up. */
    protected final void finale(String id, Location at, Effect effect) { road.show(place, id, at, effect, VisualStage.SKILL); }
    /** A picture that follows the state of the encounter for as long as it runs. */
    protected final void live(String id, Location at, Draw draw) {
        show(id, at, RoadVfx.live(EFFECT, () -> over, age, draw));
        after(EFFECT, () -> live(id, at, draw));
    }
    interface Draw { void frame(int age, Canvas canvas); }

    // ---- things only this player can touch, and foes
    protected final void box(String name, Location at, double width, double height) {
        Interaction box = at.getWorld().spawn(at, Interaction.class, made -> {
            made.setPersistent(false);
            CrownTags.own(made, "road");
            made.setInteractionWidth((float) width);
            made.setInteractionHeight((float) height);
            made.setResponsive(true);
            made.setVisibleByDefault(false);
        });
        player.showEntity(plugin, box);
        props.add(box);
        road.touchable(box, place, name);
    }
    /** @return false when there was no room for anybody */
    protected final boolean attack(List<String> kinds, List<Location> from) {
        for (int i = 0; i < kinds.size(); i++) {
            LivingEntity foe = plugin.getMobManager().spawnReservedMob(kinds.get(i), from.get(i % from.size()), place.level(), made -> { made.setPersistent(false); CrownTags.own(made, "road"); });
            if (foe == null) continue;
            foes.add(foe);
            if (foe instanceof Mob mob) mob.setTarget(player);
        }
        return !foes.isEmpty();
    }
    final void slain(LivingEntity foe) { if (foes.remove(foe) && foes.isEmpty()) cleared(); }
    /** Foes that vanished some other way count as beaten. */
    protected final int foes() {
        if (foes.removeIf(foe -> !foe.isValid()) && foes.isEmpty()) cleared();
        return foes.size();
    }
    /** The ground at a point beside the middle; the map is seldom flat. */
    protected final V ground(double x, double z) {
        for (int y = 2; y >= -4; y--) if (!place.at(x, y - 1, z).getBlock().isPassable()) return new V(x, y, z);
        return new V(x, 0, z);
    }
    /** Horizontal angle between where the player looks and a direction, in degrees. */
    protected final double aside(double yaw) {
        double turn = Math.abs(yaw - player.getLocation().getYaw()) % 360;
        return Math.min(turn, 360 - turn);
    }
}
