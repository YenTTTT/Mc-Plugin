package com.customrpg.worldevent.kinds;

import com.customrpg.gui.ActionBar;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.worldevent.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * The lamps along a road have gone out. Somebody takes the flame from the first one and carries it to the next, where it
 * has to catch. It burns down on the way, running fans it away, wind blows it out unless one crouches over it, and a
 * friend who touches the carrier takes it over.
 */
public final class LampRun extends WorldEvent {
    private static final int LAMPS = 6, CATCH = 5, TIRED = 160;
    private static final double TAKE = 2.4, HAND = 1.7, WALK = .075, RUN = .15, BLOWN = .5;
    private final List<Location> posts = new ArrayList<>();
    private final List<Anchor> lights = new ArrayList<>();
    private final Map<UUID, Integer> rested = new HashMap<>();
    private Player carrier;
    private Anchor flame;
    private double left, caught;
    private int lit = 1, age, gust = 200;
    private boolean caughtWind;

    public LampRun(Start start) { super(start); }

    @Override protected void begin() {
        double length = 0;
        List<Location> road = site().road();
        for (int i = 1; i < road.size(); i++) length += flat(road.get(i - 1), road.get(i));
        double gap = Math.min(19, length / (LAMPS - 1)), due = 0, walked = 0;
        for (int i = 1; i < road.size() && posts.size() < LAMPS; i++) {
            Location a = road.get(i - 1), b = road.get(i);
            double part = flat(a, b);
            while (posts.size() < LAMPS && due <= walked + part + .01) {
                double t = part == 0 ? 0 : Math.min(1, (due - walked) / part);
                Vector side = b.toVector().subtract(a.toVector()).setY(0);
                side = side.lengthSquared() < 1e-6 ? new Vector(1, 0, 0) : new Vector(side.getZ(), 0, -side.getX()).normalize().multiply(posts.size() % 2 == 0 ? 2.2 : -2.2);
                Location at = a.clone().add(b.clone().subtract(a).multiply(t)), edge = Ground.near(at.clone().add(side), 3), floor = Ground.near(at, 5);
                posts.add(edge != null ? edge : floor != null ? floor : at);
                due += gap;
            }
            walked += part;
        }
        for (int i = 0; i < posts.size(); i++) {
            Anchor light = new Anchor(VisualStage.v(posts.get(i)));
            lights.add(light);
            show("post", posts.get(i), new Vector(0, 0, 1), new LampVfx.Post(light, i == posts.size() - 1));
        }
        lights.getFirst().value = 1;
        lights.getFirst().phase = 1;
        Location keeper = Ground.near(posts.getFirst().clone().add(1.8, 0, 1), 3);
        if (keeper != null) actor(Villager.class, keeper.setDirection(posts.getFirst().toVector().subtract(keeper.toVector())), body -> {
            body.setVillagerType(Villager.Type.PLAINS);
            body.setProfession(Villager.Profession.NONE);
            body.setAge(0);
            body.getEquipment().setItemInMainHand(new ItemStack(Material.LANTERN));
        });
        say("送燈的人", spec.lines("hello").isEmpty() ? "" : spec.lines("hello").getFirst());
        later(70, () -> say("送燈的人", spec.lines("hello").size() > 1 ? spec.lines("hello").get(1) : ""));
    }
    private Location last() { return posts.get(lit - 1); }
    private Location goal() { return posts.get(Math.min(lit, posts.size() - 1)); }
    @Override protected Location place() { return posts.isEmpty() ? site().at() : carrier != null ? carrier.getLocation() : last(); }
    @Override protected double arrive() { return 36; }

    @Override protected void tick() {
        if (!running() || posts.isEmpty()) return;
        age++;
        if (age == gust - LampVfx.GUST) blow();
        if (age == gust) strike();
        if (carrier == null) {
            for (Player player : near(last(), TAKE)) if (rested(player)) { take(player, 1); ActionBar.say(player, Component.text("火在你手上。去下一盞。", NamedTextColor.GOLD)); break; }
            return;
        }
        if (!playing(carrier) || !carrier.getWorld().equals(site().world())) { drop(); return; }
        Location at = carrier.getLocation();
        double yaw = Math.toRadians(at.getYaw());
        flame.move(VisualStage.v(at)).turn(new V(-Math.sin(yaw), 0, Math.cos(yaw)));
        flame.value = left;
        if (flat(at, goal()) <= TAKE + .4) { kindle(); return; }
        if (caught > 0) { caught = Math.max(0, caught - .05); lights.get(lit).value = caught * .7; }
        left -= (carrier.isSprinting() ? RUN : WALK) / 20;
        if (left <= 0) { drop(); return; }
        if (left < .75) for (Player friend : near(at, HAND)) if (friend != carrier && rested(friend)) {
            contribution.add(carrier.getUniqueId(), 1);
            contribution.add(friend.getUniqueId(), 1);
            sound(at, "item.firecharge.use", .5f, 1.7f);
            ActionBar.say(friend, Component.text("換你拿。", NamedTextColor.GOLD));
            take(friend, Math.min(1, left + .45));
            break;
        }
    }
    private boolean rested(Player player) { return rested.getOrDefault(player.getUniqueId(), 0) <= age; }
    private void take(Player player, double amount) {
        if (carrier != null) rested.put(carrier.getUniqueId(), age + TIRED);
        if (flame != null) flame.end();
        carrier = player;
        left = amount;
        flame = new Anchor(VisualStage.v(player.getLocation()));
        flame.value = amount;
        show("flame", player.getLocation(), new Vector(0, 0, 1), new LampVfx.Carried(flame));
    }
    /** At the lamp the flame has to catch, and wants to be shielded while it does. */
    private void kindle() {
        caught += 1.0 / (CATCH * 20) * (1 + .35 * (Math.min(4, near(goal(), TAKE + .4).size()) - 1));
        left = Math.max(left, .35);
        lights.get(lit).value = Math.min(1, caught) * .7;
        if (age % 14 == 0) sound(goal(), "block.campfire.crackle", 1, 1.2f);
        if (caught < 1) return;
        caught = 0;
        lights.get(lit).value = 1;
        lights.get(lit).phase = 1;
        contribution.add(carrier.getUniqueId(), 3);
        near(goal(), 8).forEach(player -> { if (player != carrier) contribution.add(player.getUniqueId(), 1.2); });
        lit++;
        rested.clear();
        left = 1;
        if (lit >= posts.size()) { flame.end(); carrier = null; finish(true); }
        else tell("亮了 " + lit + " 盞，還有 " + (posts.size() - lit) + " 盞。");
    }
    private void drop() {
        flame.end();
        flame = null;
        carrier = null;
        caught = 0;
        if (lit < lights.size()) lights.get(lit).value = 0;
        sound(last(), "entity.generic.extinguish_fire", .8f, 1.1f);
        tell(spec.line("out"));
    }
    private void blow() {
        Location at = place();
        Vector along = goal().toVector().subtract(last().toVector()).setY(0);
        Vector across = along.lengthSquared() < .01 ? new Vector(1, 0, 0) : new Vector(along.getZ(), 0, -along.getX()).normalize();
        show("wind", at, across, new LampVfx.Wind());
        caughtWind = carrier != null;
        near(at, 20).forEach(player -> ActionBar.say(player, Component.text(spec.line("wind"), NamedTextColor.AQUA)));
    }
    private void strike() {
        gust = age + random.nextInt(130, 220);
        if (carrier == null || !caughtWind) return;
        // Whoever crouches close enough shields the flame, also for somebody else.
        boolean shielded = near(carrier.getLocation(), 2.2).stream().filter(Player::isSneaking).peek(player -> contribution.add(player.getUniqueId(), 1)).count() > 0;
        if (shielded) { ActionBar.say(carrier, Component.text("擋住了。", NamedTextColor.GREEN)); return; }
        left -= BLOWN;
        caught = Math.max(0, caught - .5);
        if (left <= 0) drop();
        else ActionBar.say(carrier, Component.text("火差點沒了。下次蹲下來。", NamedTextColor.RED));
    }
    @Override protected void second(int second) { for (Player player : near(24)) contribution.add(player.getUniqueId(), .02); }
    @Override protected void left(Player player) { if (player.equals(carrier)) drop(); }
    @Override protected void clicked(Player player, Entity actor) {
        player.sendMessage(Component.text("送燈的人：", spec.color()).append(Component.text("燈伯說，亮著的燈不用解釋。所以我也不多說。", NamedTextColor.WHITE)));
    }
    @Override protected void decided(boolean won) {
        if (flame != null) flame.end();
        carrier = null;
        if (!won) return;
        // One lantern after the other leaves, from the first lamp to the last.
        for (int i = 0; i < lights.size(); i++) { Anchor light = lights.get(i); later(20 + i * 9, () -> light.phase = 2); }
        sound(posts.getLast(), "block.beacon.activate", .8f, 1.5f);
        later(linger() * 20 - 20, () -> lights.forEach(Anchor::end));
    }
    @Override protected int linger() { return 12; }

    @Override protected Component goal(Player player) {
        String text = carrier == null ? "去亮著的燈拿火" : player.equals(carrier) ? "送到下一盞　火 " + Math.round(left * 100) + "%" : carrier.getName() + " 拿著火";
        return Component.text(text, player.equals(carrier) && left < .35 ? NamedTextColor.RED : NamedTextColor.WHITE);
    }
}
