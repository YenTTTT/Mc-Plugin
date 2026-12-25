package com.customrpg.worldevent.kinds;

import com.customrpg.gui.ActionBar;
import com.customrpg.mobs.combat.Act;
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
 * A merchant with a mule and a cart has to get along a stretch of road. He only goes on while somebody walks with him,
 * and twice the bushes turn out to be bandits. If the cart arrives, he opens its side and sells for a while.
 */
public final class Caravan extends WorldEvent {
    private static final double SPEED = .1, COMPANY = 16, GRASP = 3.4, MULE = 3.4;
    private static final double[] AMBUSHES = {.3, .7};
    private final List<Location> road = site().road();
    private final Anchor cart = new Anchor(VisualStage.v(site().at()));
    private final double length;
    private Mule mule;
    private WanderingTrader merchant;
    private Location at = site().at();
    private double walked = MULE, health = 1;
    private int ambush, waiting;
    private boolean fighting, arrived;

    public Caravan(Start start) {
        super(start);
        double sum = 0;
        for (int i = 1; i < road.size(); i++) sum += flat(road.get(i - 1), road.get(i));
        length = sum;
    }

    /** The point so many blocks along the road, on the ground where the ground is known. */
    private Location along(double distance) {
        double left = Math.clamp(distance, 0, length);
        for (int i = 1; i < road.size(); i++) {
            Location a = road.get(i - 1), b = road.get(i);
            double part = flat(a, b);
            if (left > part && i < road.size() - 1) { left -= part; continue; }
            double t = part == 0 ? 0 : Math.min(1, left / part);
            Location here = a.clone().add(b.clone().subtract(a).multiply(t)), floor = Ground.near(here, 4);
            return floor == null ? here : floor;
        }
        return road.getLast().clone();
    }
    @Override protected void begin() {
        cart.value = 1;
        at = along(walked);
        mule = actor(Mule.class, along(walked + MULE), body -> {
            body.setAdult();
            body.setTamed(true);
            body.setCarryingChest(true);
            body.setGravity(false);
        });
        merchant = actor(WanderingTrader.class, at, body -> {
            body.setGravity(false);
            body.setDespawnDelay(0);
            body.getEquipment().setItemInMainHand(new ItemStack(Material.LEAD));
        });
        place(0);
        keep("cart", site().at(), new Vector(0, 0, 1), fresh -> new CaravanVfx.Cart(cart, fresh));
        say("商人", spec.line("hello"));
    }
    @Override protected Location place() { return at; }
    private static double glide(double y, double wanted) { return Math.abs(wanted - y) > 3 ? wanted : y + (wanted - y) * .16; }
    /** Puts mule, cart and merchant where they belong. */
    private void place(double step) {
        walked = Math.min(length - MULE, walked + step);
        Location next = along(walked), ahead = along(walked + MULE);
        next.setY(step == 0 ? next.getY() : glide(at.getY(), next.getY()));
        Vector way = ahead.toVector().subtract(next.toVector());
        if (way.clone().setY(0).lengthSquared() < .01) return;
        at = next;
        Vector flat = way.clone().setY(0).normalize();
        cart.move(VisualStage.v(next)).turn(new V(flat.getX(), 0, flat.getZ()));
        if (mule != null && mule.isValid()) {
            ahead.setY(step == 0 ? ahead.getY() : glide(mule.getLocation().getY(), ahead.getY()));
            mule.teleport(ahead.setDirection(flat));
        }
        // He walks beside the front wheel, on the left.
        if (merchant != null && merchant.isValid()) {
            Location beside = next.clone().add(flat.clone().multiply(1.6)).add(new Vector(flat.getZ(), 0, -flat.getX()).multiply(1.9)), floor = Ground.near(beside, 3);
            if (floor != null) beside.setY(step == 0 ? floor.getY() : glide(merchant.getLocation().getY(), floor.getY()));
            merchant.teleport(beside.setDirection(flat));
        }
    }
    @Override protected void tick() {
        if (!running() || fighting || arrived || mule == null) return;
        if (near(COMPANY).isEmpty()) return;
        place(SPEED);
    }

    @Override protected void second(int second) {
        if (arrived) return;
        if (fighting) { hold(); return; }
        var company = near(COMPANY);
        company.forEach(player -> contribution.add(player.getUniqueId(), .15));
        if (company.isEmpty()) { if (++waiting % 20 == 8) say("商人", "我等你。元帥也等你，牠只是不說。"); return; }
        if (second % 9 == 0) sound(at, "entity.mule.ambient", .5f, 1);
        double done = (walked - MULE) / (length - 2 * MULE);
        if (ambush < AMBUSHES.length && done >= AMBUSHES[ambush]) strike();
        else if (walked >= length - MULE - .05) { arrived = true; finish(true); }
    }
    private void strike() {
        fighting = true;
        ambush++;
        say("商人", spec.line("ambush"));
        if (mule != null) sound(at, "entity.mule.angry", 1, 1);
        int crowd = crowd();
        List<String> gang = new ArrayList<>();
        for (int i = 0; i < 2 + ambush + (int) (1.5 * (crowd - 1)); i++) gang.add(i % 4 == 3 ? "bandit_bomber" : i % 2 == 1 ? "bandit_crossbow" : "bandit_cutter");
        if (ambush == AMBUSHES.length) gang.set(0, "bandit_quartermaster");
        wave(gang, at, 8, 13, CaravanVfx.AMBUSH, spot -> show("bush", spot, at.toVector().subtract(spot.toVector()).setY(0).add(new Vector(0, 0, 1e-3)), new CaravanVfx.Bush()));
    }
    /** Bandits nobody looks after help themselves to the cart. */
    private void hold() {
        if (foes() == 0) {
            fighting = false;
            say("商人", spec.line("onward"));
            return;
        }
        revealLast();
        int hands = 0;
        for (LivingEntity foe : foeBodies()) {
            if (foe.getLocation().distanceSquared(at) < GRASP * GRASP) hands++;
            else if (foe instanceof Mob mob && mob.getTarget() == null) mob.getPathfinder().moveTo(at, 1.1);
        }
        if (hands == 0) return;
        health -= .014 * Math.min(6, hands);
        cart.value = Math.max(0, health);
        sound(at, "block.wood.hit", .9f, .7f);
        if (health <= 0) finish(false);
    }
    @Override protected void decided(boolean won) {
        if (!won) {
            cart.phase = 2;
            later(linger() * 20 - 24, cart::end);
            return;
        }
        cart.phase = 1;
        if (merchant != null && merchant.isValid()) {
            Vector way = new Vector(cart.direction().x(), 0, cart.direction().z());
            // Behind the counter, which opens on the left side of the cart.
            Location behind = at.clone().add(new Vector(way.getZ(), 0, -way.getX()).multiply(2.9));
            Location floor = Ground.near(behind, 3);
            merchant.teleport((floor == null ? behind : floor).setDirection(new Vector(way.getZ(), 0, -way.getX())));
        }
        later(50, () -> say("商人", spec.line("open")));
        Act stall = scene();
        stall.later(linger() * 20 - 220, () -> say("商人", "要收攤了。再看一眼也可以。")).later(linger() * 20 - 24, cart::end);
    }
    @Override protected int linger() { return won() ? Math.max(20, spec.number("shop-seconds", 180)) : 10; }
    @Override protected void clicked(Player player, Entity actor) {
        if (actor == mule) { sound(at, "entity.mule.ambient", .8f, 1.2f); ActionBar.say(player, Component.text("元帥看了你一眼。", NamedTextColor.GRAY)); return; }
        if (!won()) { player.sendMessage(Component.text("商人：到了再說。我邊走邊賣會算錯錢。", spec.color())); return; }
        if (!plugin.getShops().open(player, "caravan")) player.sendMessage(Component.text("商人：貨……好像裝到另一輛車了。元帥，是你嗎。", spec.color()));
    }

    @Override protected Component farewell() { return Component.text(won() ? "商人在擺攤" : "車壞了", NamedTextColor.GRAY); }
    @Override protected Component goal(Player player) {
        String text = fighting ? "趕走強盜，剩 " + foes() : flat(player.getLocation(), at) > COMPANY ? "跟上，車在等你" : "還有 " + Math.round(Math.max(0, length - MULE - walked)) + " 格";
        return Component.text(text + "　車 " + Math.round(Math.max(0, health) * 100) + "%", health < .35 ? NamedTextColor.RED : NamedTextColor.WHITE);
    }
}
