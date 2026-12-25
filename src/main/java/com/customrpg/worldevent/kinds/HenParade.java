package com.customrpg.worldevent.kinds;

import com.customrpg.gui.ActionBar;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.worldevent.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * A golden hen with an appointment runs across the land, her chicks behind her. Whoever touches her gets eggs and a look.
 * After a minute and a half she opens her wings and leaves towards the southeast, where a small island lies in the sea.
 */
public final class HenParade extends WorldEvent {
    private static final int CHICKS = 6, GAP = 9, REST = 70;
    private static final double SPEED = .3, TOUCH = 1.7;
    private static final Vector HOME = new Vector(1, 0, 1).normalize();
    private record Egg(Location at, Anchor anchor, int until) {}
    private final Deque<Location> trail = new ArrayDeque<>();
    private final List<Chicken> chicks = new ArrayList<>();
    private final List<Egg> eggs = new ArrayList<>();
    private Anchor regalia;
    private Chicken hen;
    private Location at = site().at();
    private double heading = random.nextDouble(Math.PI * 2);
    private int age, shy, laid, lost;
    private int leaving = -1;

    public HenParade(Start start) { super(start); }

    @Override protected void begin() {
        Location floor = Ground.near(site().at(), 8);
        if (floor != null) at = floor;
        hen = chicken(at, 2.1);
        regalia = new Anchor(VisualStage.v(at));
        show("regalia", at, new Vector(0, 0, 1), new HenVfx.Regalia(regalia, 20 * runSeconds() + HenVfx.LEAVE + 60));
        for (int i = 0; i < CHICKS; i++) chicks.add(chicken(at, .55 + .05 * (i % 3)));
        sound(at, "entity.chicken.ambient", 1.2f, .6f);
        sound(at, "item.goat_horn.sound.0", .6f, 1.7f);
    }
    private Chicken chicken(Location where, double size) {
        return actor(Chicken.class, where, body -> {
            body.setVariant(Chicken.Variant.WARM);
            body.setGravity(false);
            body.setEggLayTime(Integer.MAX_VALUE);
            if (size < 1) body.setBaby(); else body.setAdult();
            var scale = body.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(size < 1 ? size * 2 : size);
        });
    }
    private int runSeconds() { return Math.clamp(spec.number("run-seconds", 90), 20, 110); }
    @Override protected Location place() { return at; }
    @Override protected double arrive() { return 64; }

    @Override protected void tick() {
        if (hen == null || phase() == Phase.GONE) return;
        age++;
        if (leaving >= 0) { fly(); return; }
        if (!running()) return;
        if (shy > 0) shy--;
        run();
        if (age % 4 == 0) collect();
        if (shy == 0) for (Player player : near(at, TOUCH)) if (Math.abs(player.getLocation().getY() - at.getY()) < 2.5) { touched(player); break; }
    }
    private void run() {
        heading += .05 * Math.sin(age * .043) + .03 * Math.sin(age * .017);
        // She likes to be looked at: far from everybody she turns around.
        var people = near(120);
        if (!people.isEmpty() && shy == 0) {
            Location nearest = people.stream().map(Player::getLocation).min(Comparator.comparingDouble(where -> flat(where, at))).orElse(at);
            if (flat(nearest, at) > 26) turnTowards(Math.atan2(nearest.getX() - at.getX(), nearest.getZ() - at.getZ()), .06);
        }
        double speed = shy > REST - 25 ? SPEED * 1.7 : SPEED * (.85 + .25 * Math.sin(age * .02));
        for (int i = 0; i < 12; i++) {
            double bend = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * .5, way = heading + bend;
            Location next = Ground.near(at.clone().add(Math.sin(way) * speed, 0, Math.cos(way) * speed), 1), ahead = Ground.near(at.clone().add(Math.sin(way) * 1.6, 0, Math.cos(way) * 1.6), 2);
            if (next == null || ahead == null || plugin.getWorldZoneManager().isSafeZone(ahead)) continue;
            heading = way;
            next.setY(at.getY() + (next.getY() - at.getY()) * .4);
            at = next;
            lost = 0;
            break;
        }
        // Cornered by walls or water she hops over, hens do that.
        if (++lost > 30) { Location out = Ground.near(at.clone().add(random.nextDouble(-6, 6), 0, random.nextDouble(-6, 6)), 6); if (out != null && !plugin.getWorldZoneManager().isSafeZone(out)) at = out; lost = 0; }
        place(hen, at, heading);
        regalia.move(VisualStage.v(at)).turn(new V(Math.sin(heading), 0, Math.cos(heading)));
        Location mark = at.clone();
        mark.setYaw((float) -Math.toDegrees(heading));
        trail.addFirst(mark);
        while (trail.size() > GAP * (CHICKS + 1) + 4) trail.removeLast();
        var way = trail.toArray(Location[]::new);
        for (int i = 0; i < chicks.size(); i++) {
            int behind = 8 + GAP * i;
            if (behind >= way.length || !chicks.get(i).isValid()) continue;
            Location spot = way[behind].clone();
            spot.add(0, .28 * Math.abs(Math.sin(age * .4 + i)), 0);
            chicks.get(i).teleport(spot);
        }
        if (age % 34 == 0) sound(at, "entity.chicken.ambient", .9f, .7f);
        if (age % 21 == 0) sound(at, "entity.chicken.ambient", .4f, 1.9f);
    }
    private void turnTowards(double wanted, double most) {
        double off = Math.IEEEremainder(wanted - heading, Math.PI * 2);
        heading += Math.clamp(off, -most, most);
    }
    private static void place(Chicken body, Location where, double heading) {
        Location to = where.clone();
        to.setYaw((float) -Math.toDegrees(heading));
        if (body.isValid()) body.teleport(to);
    }
    @Override protected void struck(Player player, Entity actor) { if (actor == hen && running() && shy == 0 && leaving < 0) touched(player); }
    @Override protected void clicked(Player player, Entity actor) { struck(player, actor); }
    private void touched(Player player) {
        shy = REST;
        regalia.phase++;
        contribution.add(player.getUniqueId(), 2);
        ActionBar.say(player, Component.text(spec.line("caught"), NamedTextColor.GOLD));
        sound(at, "entity.chicken.hurt", 1.1f, .6f);
        sound(at, "entity.allay.item_thrown", .8f, 1.4f);
        // Away from the hand.
        heading = Math.atan2(at.getX() - player.getLocation().getX(), at.getZ() - player.getLocation().getZ()) + random.nextDouble(-.9, .9);
        int most = 6 + 5 * crowd();
        for (int i = 0; i < 2 && laid < most; i++) {
            double angle = random.nextDouble(Math.PI * 2), far = random.nextDouble(1.6, 3.6);
            Location spot = Ground.near(at.clone().add(Math.sin(angle) * far, 0, Math.cos(angle) * far), 3);
            if (spot == null) continue;
            laid++;
            Egg egg = new Egg(spot, new Anchor(VisualStage.v(spot)), age + HenVfx.EGG - 12);
            eggs.add(egg);
            show("egg", spot, new Vector(0, 0, 1), new HenVfx.Egg(egg.anchor, new V(spot.getX() - at.getX(), 0, spot.getZ() - at.getZ())));
        }
    }
    private void collect() {
        for (Egg egg : List.copyOf(eggs)) {
            if (age > egg.until) { eggs.remove(egg); continue; }
            var people = near(egg.at, 1.2);
            if (people.isEmpty() || age < egg.until - HenVfx.EGG + 30) continue;
            eggs.remove(egg);
            egg.anchor.end();
            Player finder = people.getFirst();
            plugin.getItemRefs().give(finder, "vanilla:emerald", 1);
            contribution.add(finder.getUniqueId(), 1);
            finder.playSound(egg.at, "entity.item.pickup", SoundCategory.AMBIENT, .8f, 1.5f);
        }
    }

    @Override protected void second(int second) {
        if (leaving < 0 && second >= runSeconds()) {
            leaving = 0;
            heading = Math.atan2(HOME.getX(), HOME.getZ());
            sound(at, "entity.chicken.ambient", 1.3f, .5f);
            sound(at, "item.elytra.flying", .5f, 1.6f);
        }
    }
    private void fly() {
        leaving++;
        double t = leaving / (double) HenVfx.LEAVE;
        regalia.value = Math.min(1, leaving / 14.0);
        at = at.clone().add(HOME.clone().multiply(.12 + .5 * t)).add(0, leaving < 12 ? 0 : .05 + .3 * t, 0);
        place(hen, at, heading);
        regalia.move(VisualStage.v(at)).turn(new V(HOME.getX(), 0, HOME.getZ()));
        // The chicks let go of the ground one after the other.
        for (int i = 0; i < chicks.size(); i++) if (leaving > 10 + i * 5 && chicks.get(i).isValid()) {
            Location own = chicks.get(i).getLocation(), goal = at.clone().subtract(HOME.clone().multiply(1.6 + 1.1 * i)).add(0, .4 * Math.sin(leaving * .3 + i), 0);
            place(chicks.get(i), own.add(goal.toVector().subtract(own.toVector()).multiply(.18)), heading);
        }
        if (leaving == HenVfx.LEAVE) { regalia.end(); finish(!contribution.players().isEmpty()); }
        if (leaving == HenVfx.LEAVE + 8) { dismiss(hen); chicks.forEach(this::dismiss); chicks.clear(); }
    }
    @Override protected void decided(boolean won) { eggs.forEach(egg -> egg.anchor.end()); }
    @Override protected int linger() { return 4; }

    @Override protected Component goal(Player player) {
        return Component.text(leaving >= 0 ? "牠要走了" : eggs.isEmpty() ? "摸得到就摸一下" : "地上有 " + eggs.size() + " 顆金蛋", NamedTextColor.WHITE);
    }
}
