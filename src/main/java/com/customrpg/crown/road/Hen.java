package com.customrpg.crown.road;

import com.customrpg.rewards.Reward;
import com.customrpg.vfx.VfxMath.V;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The three trials of the golden hen: to be looked at, to catch what falls, and to know when to say nothing. */
final class Hen extends Encounter {
    private static final String WHO = "hen", PLUME = "road.plume";
    private static final int STARE = 200, EGGS = 12, ENOUGH = 7, EVERY = 24, FALL = 46, ANSWER = 64;
    static final int[] CLUCKS = {2, 4, 0};
    enum Trial { TALK, STARE, EGGS, CLUCK, DONE }
    record Egg(V ground, int born) {}

    final List<Egg> eggs = new ArrayList<>();
    Trial trial = Trial.TALK;
    private int stared, caught, fallen, dropped;
    int round, sneaks;
    boolean counting;
    private boolean talked;
    private Location stood;

    Hen(RoadsideEvents road, Place place, Player player) { super(road, place, player); }

    private void tells(String key, Runnable then) {
        trial = Trial.TALK;
        talked = false;
        road.crown().npcs().say(player, WHO, List.of(text("hen." + key), text("hen." + key + "2")), () -> { talked = true; if (!over()) then.run(); });
    }
    @Override void start(String box) {
        live("eggs", place.middle(), (age, canvas) -> {
            for (int i = 0; i < eggs.size(); i++) PlaceVfx.egg(canvas, (eggs.get(i).born / EVERY % 8) * 2, eggs.get(i).ground, 1 - Math.min(1, Math.pow((this.age - eggs.get(i).born) / (double) FALL, 1.7)), age);
        });
        tells("stare", () -> { trial = Trial.STARE; stood = player.getLocation(); });
    }
    @Override void tick() {
        switch (trial) {
            case TALK -> { if (!talked && age > 4 && !road.crown().npcs().talking(player)) road.end(this, ""); }
            case STARE -> stare();
            case EGGS -> eggs();
            case CLUCK, DONE -> {}
        }
    }

    // ---- one: look at the hen, and do not move
    private void stare() {
        Location now = player.getLocation(), hen = place.person();
        double yaw = Math.toDegrees(Math.atan2(now.getX() - hen.getX(), hen.getZ() - now.getZ()));
        if (stood.distance(now) > .2 || aside(yaw) > 18) {
            if (stared > 20) { hint("hen.blinked"); sound(hen, "entity.chicken.hurt", .7, .6); }
            stared = 0;
            stood = now;
            return;
        }
        stared += 2;
        if (stared % 50 == 0) sound(player.getLocation().add(player.getLocation().getDirection().multiply(-2)), List.of("entity.chicken.egg", "entity.creeper.primed", "entity.item.pickup", "block.chest.open").get(stared / 50 % 4), .5, 1);
        bar("hen.staring", stared, STARE);
        if (stared >= STARE) tells("eggs", () -> trial = Trial.EGGS);
    }
    private void bar(String key, int done, int all) {
        int full = Math.min(12, done * 12 / all);
        hint(player, Component.text(text(key) + "　").append(Component.text("■".repeat(full), RoadsideEvents.GOLD)).append(Component.text("□".repeat(12 - full), NamedTextColor.DARK_GRAY)));
    }

    // ---- two: stand where the eggs come down
    private void eggs() {
        if (fallen < EGGS && age % EVERY == 0) {
            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2), far = 1 + ThreadLocalRandom.current().nextDouble(3.2);
            eggs.add(new Egg(new V(Math.cos(angle) * far, 0, 5 + Math.sin(angle) * far * .6), age));
            fallen++;
        }
        V me = place.local(player.getLocation());
        for (Egg egg : List.copyOf(eggs)) {
            if (age - egg.born < FALL) continue;
            eggs.remove(egg);
            boolean mine = Math.hypot(me.x() - egg.ground.x(), me.z() - egg.ground.z()) < 1.35;
            if (mine) caught++; else dropped++;
            show("splat", PlaceVfx.splat(egg.ground, mine));
            hint("hen.caught", caught, ENOUGH);
        }
        if (caught >= ENOUGH) { eggs.clear(); tells("cluck", this::cluck); }
        else if (dropped > EGGS - ENOUGH) { eggs.clear(); fallen = dropped = caught = 0; tells("omelette", () -> trial = Trial.EGGS); }
    }

    // ---- three: answer as often as the hen asks, and not at all when it does not ask
    private void cluck() {
        trial = Trial.CLUCK;
        counting = false;
        sneaks = 0;
        int wanted = CLUCKS[round];
        hint("hen.listen");
        for (int i = 0; i < wanted; i++) after(14 + i * 16, () -> sound(place.person(), "entity.chicken.ambient", 1, .7));
        if (wanted == 0) after(20, () -> say("hen.nothing"));
        after(20 + wanted * 16, () -> { counting = true; hint("hen.answer"); });
        after(20 + wanted * 16 + ANSWER, () -> {
            counting = false;
            if (sneaks != wanted) { say("hen.wrong"); round = 0; after(30, this::cluck); }
            else if (++round < CLUCKS.length) { hint("hen.right"); after(24, this::cluck); }
            else tells("done", this::crowned);
        });
    }
    @Override void sneak(boolean down) {
        if (!down || !counting) return;
        sneaks++;
        sound(player.getLocation(), "entity.chicken.ambient", .8, 1.5);
    }
    private void crowned() {
        trial = Trial.DONE;
        finale("golden", place.middle(), PlaceVfx.golden(new V(2.2, 0, 2.2), place.local(player.getLocation())));
        after(108, () -> {
            if (road.crown().progress().of(player).mark(PLUME)) road.give(player, List.of(Reward.Entry.parse("accessory:golden_plume")));
            road.bless(player, "hen");
            win();
        });
    }
    @Override int limit() { return 4800; }
}
