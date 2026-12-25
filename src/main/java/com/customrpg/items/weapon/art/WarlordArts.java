package com.customrpg.items.weapon.art;

import com.customrpg.gui.ActionBar;
import com.customrpg.items.weapon.ArtKey;
import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The skills of the weapons that the later bosses drop, from the arena to the nameless city. */
final class WarlordArts extends ArtRuntime {
    WarlordArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("arena_leap", this::arenaLeap).value("range", 3, 12).value("radius", 2, 5);
        second("arena_leap").value("radius", 2, 5);
        active("full_house", this::fullHouse).value("radius", 4, 6).value("seconds", 3, 8).value("stamps", 2, 8);
        second("full_house").value("heal", 0, .06);
        active("molten_crest", this::moltenCrest).value("range", 5, 16).value("width", 2, 7).value("burn", 0, .7);
        second("molten_crest").value("seconds", 2, 6).value("root", 0, 2);
        active("tipped_crucible", this::tippedCrucible).value("radius", 2, 5).value("seconds", 2, 6);
        second("tipped_crucible");
        active("truce", this::truce).value("seconds", 2, 8).value("less", 0, .4).value("radius", 3, 6);
        second("truce");
        active("three_volleys", this::threeVolleys).value("radius", 2, 5).value("slow", 0, .6);
        second("three_volleys").value("root", 0, 2);
        active("broken_crown", this::brokenCrown).value("radius", 4, 9);
        second("broken_crown").value("seconds", 3, 12).value("hits", 3, 8);
        active("thirteen_lamps", this::thirteenLamps).value("radius", 3, 7).value("seconds", 4, 10).value("less", 0, .4).value("heal", 0, .03);
        second("thirteen_lamps").value("range", 6, 20);
    }
    private boolean arenaLeap(Cast cast) {
        Location aimed = targeting.aimGround(cast.source, cast.value("range")), goal = aimed == null ? null : targeting.landing(cast.source, aimed);
        if (goal == null) return noGround(cast.source);
        double radius = cast.value("radius"); Vector way = Targeting.flat(cast.source); Location stuck = beside(goal, way, ArenaVfx.STUCK, 0);
        show(cast, goal, way, ArenaVfx.leap(theme(cast), 13, radius));
        leap(cast, goal, 12, 2.2, () -> {
            for (LivingEntity target : strikeAround(cast, goal, radius, cast.power())) shove(cast, target, goal, .55, .35);
            Anchor axe = new Anchor(v(goal));
            show(cast, goal, way, ArenaVfx.stuckAxe(axe, theme(cast), 60));
            then(cast, 60, rest -> { axe.end(); pullAxe(rest, stuck); });
        });
        return true;
    }
    /** Out it comes, with a piece of the arena on it, and all of it goes where the holder looks. */
    private void pullAxe(Cast cast, Location stuck) {
        Vector way = Targeting.flat(cast.source); double radius = cast.value("radius");
        show(cast, stuck, way, ArenaVfx.pullAxe(theme(cast), 4, radius));
        later(cast, 4, () -> { for (LivingEntity target : strikeAround(cast, stuck, radius, cast.power())) controls.hurl(target, way, 4, .75); });
    }
    /** The people around the ring, and how often they will still stamp. */
    private static final class Audience {
        final Cast cast; final Location middle; final LivingEntity star; final Anchor seats; int left; long stamped;
        final Set<UUID> inside = new HashSet<>();
        Audience(Cast cast, Location middle, LivingEntity star, int left) { this.cast = cast; this.middle = middle; this.star = star; this.left = left; seats = new Anchor(v(middle)); }
    }
    private final Map<UUID, Audience> houses = new HashMap<>();
    private boolean fullHouse(Cast cast) {
        Player player = cast.source; double radius = cast.value("radius"), near = radius - 1.9; int ticks = cast.ticks("seconds"), stamps = cast.count("stamps");
        LivingEntity star = targeting.aim(player, radius + 1); Location from = player.getLocation();
        // The holder is always inside, with some room behind him.
        Location middle = star == null ? ahead(cast, near) : beside(from, flat(from, star.getLocation()), Math.min(near, Math.hypot(star.getLocation().getX() - from.getX(), star.getLocation().getZ() - from.getZ())), 0);
        Audience house = new Audience(cast, middle, star, stamps); houses.put(player.getUniqueId(), house);
        show(cast, middle, Targeting.flat(player), ArenaVfx.fullHouse(house.seats, follow(cast, player, 0), theme(cast), ticks, radius));
        int pace = Math.max(6, (ticks - 20) / stamps);
        every(cast, 14, 2, (ticks - 14) / 2, i -> {
            if (house.left > 0 && (i == 0 || now() - house.stamped >= pace)) stamp(house);
            keepIn(house, radius);
        });
        later(cast, 14, () -> then(cast, ticks - 14, rest -> { cast.stop(); house.seats.end(); curtainCall(rest, house, radius, (stamps - house.left) / (double) stamps); }));
        later(cast, ticks, () -> houses.remove(player.getUniqueId(), house));
        return true;
    }
    private void stamp(Audience house) {
        house.left--; house.stamped = now(); house.seats.phase++;
        for (LivingEntity target : applaud(house, house.cast, house.cast.power() / house.cast.count("stamps"))) controls.slow(house.cast.source, target, .3, 20);
    }
    /** Everybody in the ring is struck; the one the holder came for takes the full share. */
    private List<LivingEntity> applaud(Audience house, Cast cast, double k) {
        List<LivingEntity> ring = new ArrayList<>(targeting.around(cast.source, house.middle, house.cast.value("radius"), 3));
        if (ring.remove(house.star)) ring.addFirst(house.star);
        return hitAll(cast, ring, k);
    }
    /** Whoever has been inside and comes to the edge is handed back by the front row. */
    private void keepIn(Audience house, double radius) {
        for (LivingEntity target : targeting.around(house.cast.source, house.middle, radius + 1.5, 3)) {
            double far = Math.hypot(target.getLocation().getX() - house.middle.getX(), target.getLocation().getZ() - house.middle.getZ());
            if (far < radius - .6) house.inside.add(target.getUniqueId());
            else if (house.inside.contains(target.getUniqueId()) && !controls.boss(target)) { shove(house.cast, target, house.middle, -.4, .1); house.seats.value = now(); }
        }
    }
    private void curtainCall(Cast cast, Audience house, double radius, double seen) {
        houses.remove(cast.source.getUniqueId(), house);
        show(cast, house.middle, Targeting.flat(cast.source), ArenaVfx.curtainCall(follow(cast, cast.source, 0), theme(cast), 11, radius, seen));
        later(cast, 11, () -> { applaud(house, cast, cast.power() * (.7 + .3 * seen)); heal(cast, cast.source, cast.value("heal")); });
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        Reign reign = reigns.get(source.getUniqueId()); if (reign != null && now() >= reign.next) tine(reign, target);
        Audience house = houses.get(source.getUniqueId());
        if (house != null && house.left > 0 && house.stamped > 0 && now() - house.stamped >= 5 && house.inside.contains(target.getUniqueId())) stamp(house);
    }
    @Override protected void onCancel(Player player) { houses.remove(player.getUniqueId()); reigns.remove(player.getUniqueId()); }
    @Override protected void onForget(LivingEntity target) { for (Audience house : houses.values()) house.inside.remove(target.getUniqueId()); }
    @Override protected void onClear() { houses.clear(); reigns.clear(); }
    private boolean moltenCrest(Cast cast) {
        int ticks = 18, rest = 16; double range = cast.value("range"), width = cast.value("width"), burn = cast.value("burn");
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source);
        Anchor wave = new Anchor(v(start)); show(cast, GoldVfx.moltenCrest(wave, theme(cast), ticks, range, width));
        Set<UUID> met = new HashSet<>(); long begun = now();
        every(cast, 1, 1, ticks, i -> {
            if (wave.ended()) return;
            Location crest = beside(start, way, GoldVfx.crest(i + 1, ticks, range), 0);
            for (LivingEntity target : targeting.around(cast.source, crest, width / 2 + .6, 2.5)) {
                if (Math.abs(across(crest, way, target)) > 1.3 || Math.abs(off(crest, way, target)) > width / 2 + .4 || !met.add(target.getUniqueId())) continue;
                hit(cast, target, (cast.power() - burn) * (met.size() == 1 ? 1 : SECONDARY));
                dot(cast, target, burn * (met.size() == 1 ? 1 : SECONDARY), 60); controls.slow(cast.source, target, .4, 50);
            }
        });
        later(cast, 3, () -> then(cast, ticks + rest, glass -> {
            wave.end();
            glassWall(glass, beside(start, way, GoldVfx.crest(now() - begun, ticks, range), 0), way, width);
        }));
        return true;
    }
    /** How far in front of a wall somebody stands, and how far from its middle. */
    private static double across(Location wall, Vector way, LivingEntity target) { return target.getLocation().toVector().subtract(wall.toVector()).setY(0).dot(way); }
    private static double off(Location wall, Vector way, LivingEntity target) { return target.getLocation().toVector().subtract(wall.toVector()).dot(new Vector(way.getZ(), 0, -way.getX())); }
    private void glassWall(Cast cast, Location at, Vector way, double width) {
        int ticks = cast.ticks("seconds"), root = cast.ticks("root"); double half = width / 2 + .4;
        show(cast, at, way, GoldVfx.glassWall(theme(cast), ticks, width));
        List<LivingEntity> caught = targeting.around(cast.source, at, half + 1.5, 2.5).stream().filter(target -> Math.abs(across(at, way, target)) <= GoldVfx.CAUGHT && Math.abs(off(at, way, target)) <= half).toList();
        hitAll(cast, caught, cast.power()); for (LivingEntity target : caught) controls.root(cast.source, target, root);
        // Three blocks deep, because an arrow crosses nearly as much in one tick.
        wards.screen(cast, at.clone().add(0, 1, 0), half + 2, ticks, place -> {
            Vector to = place.toVector().subtract(at.toVector());
            return Math.abs(to.dot(way)) < 1.5 && Math.abs(to.dot(new Vector(way.getZ(), 0, -way.getX()))) < half && to.getY() < GoldVfx.HIGH + .4;
        });
        every(cast, 2, 2, ticks / 2 - 1, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, half + 1, 2)) {
                double side = across(at, way, target);
                if (Math.abs(side) < .8 && Math.abs(off(at, way, target)) < half && !controls.boss(target)) controls.push(target, way.clone().multiply(side < 0 ? -.3 : .3).setY(.05));
            }
        });
    }
    private boolean tippedCrucible(Cast cast) {
        Location at = targeting.aimGround(cast.source, 16);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"), sip = cast.power() * .6 / cast.count("seconds"); int seconds = cast.count("seconds"); int[] sips = {seconds};
        Anchor pool = new Anchor(v(at)); Vector way = Targeting.flat(cast.source);
        show(cast, at, way, GoldVfx.tippedCrucible(pool, theme(cast), 20, seconds * 20, radius));
        later(cast, 20, () -> {
            strikeAround(cast, at, radius, cast.power() * .4);
            then(cast, seconds * 20 + 10, water -> { cast.stop(); coldWater(water, pool, at, way, radius, sips[0] * sip); });
        });
        every(cast, 35, 20, seconds, i -> { sips[0]--; for (LivingEntity target : strikeAround(cast, at, radius, sip)) controls.slow(cast.source, target, .35, 25); });
        return true;
    }
    /** Water on liquid gold. What the pool would still have done comes up all at once. */
    private void coldWater(Cast cast, Anchor pool, Location at, Vector way, double radius, double heat) {
        show(cast, at, way, GoldVfx.coldWater(v(cast.source.getLocation()), theme(cast), 7, radius));
        later(cast, 7, () -> {
            pool.end();
            for (LivingEntity target : strikeAround(cast, at, radius, cast.power() + heat)) if (!controls.boss(target)) controls.push(target, new Vector(0, .8, 0));
        });
    }
    private boolean truce(Cast cast) {
        Location at = cast.source.getLocation(); Vector way = Targeting.flat(cast.source); int ticks = cast.ticks("seconds"); double radius = cast.value("radius"); long begun = now();
        Anchor shields = new Anchor(v(at)); show(cast, at, way, MarshalVfx.truce(shields, theme(cast), ticks, radius));
        wards.screen(cast, at.clone().add(0, 1, 0), 3.3, ticks, place -> true);
        every(cast, 4, 10, ticks / 10, i -> { for (Player friend : targeting.allies(cast.source, at, 3.2)) wards.ward(friend, cast.value("less"), 14); });
        later(cast, ticks, () -> { shields.end(); for (LivingEntity target : strikeAround(cast, at, radius, cast.power())) shove(cast, target, at, .7, .3); });
        later(cast, 14, () -> then(cast, ticks - 16, rest -> { cast.stop(); throwShields(rest, shields, new VfxPlace(at, way), begun, cast.power() + rest.power()); }));
        return true;
    }
    /** One after the other they leave the ring, each to what the holder looks at in that moment. */
    private void throwShields(Cast cast, Anchor shields, VfxPlace ring, long begun, double power) {
        int flight = 6;
        every(cast, 1, 2, MarshalVfx.SHIELDS, i -> {
            Player player = cast.source; shields.phase = i + 1; if (i == MarshalVfx.SHIELDS - 1) shields.end();
            LivingEntity aimed = targeting.aim(player, 24); Location eye = player.getEyeLocation(), from = ring.at(MarshalVfx.shieldAt(i, now() - begun));
            Location goal = aimed != null ? Targeting.chest(aimed) : eye.clone().add(eye.getDirection().multiply(targeting.reach(eye, eye.getDirection(), 24)));
            show(cast, from, flat(from, goal), MarshalVfx.flyingShield(theme(cast), v(goal).sub(v(from)), flight, i));
            later(cast, flight, () -> {
                LivingEntity struck = aimed != null ? aimed : targeting.around(cast.source, goal, 1.2, 2).stream().findFirst().orElse(null);
                if (struck == null) return;
                hit(cast, struck, power / MarshalVfx.SHIELDS); if (i == MarshalVfx.SHIELDS - 1) shove(cast, struck, cast.source.getLocation(), .8, .35);
            });
        });
    }
    private boolean threeVolleys(Cast cast) {
        Location at = targeting.aimGround(cast.source, 22);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); Vector way = Targeting.flat(cast.source); int first = 10, apart = 8;
        show(cast, at, way, MarshalVfx.threeVolleys(theme(cast), first, apart, radius));
        every(cast, first, apart, 3, i -> {
            for (LivingEntity target : strikeAround(cast, at, radius, cast.power() / 3)) {
                if (i == 0) controls.slow(cast.source, target, cast.value("slow"), 40); else if (i == 1) controls.expose(cast.source, target, .1, 40); else burn(cast, target, 60);
            }
        });
        later(cast, first + apart * 2 + 1, () -> {
            Anchor flags = new Anchor(v(at)); long begun = now(); int ticks = MarshalVfx.TURN * 6;
            show(cast, at, way, MarshalVfx.quarrel(flags, follow(cast, cast.source, 0), ticks, radius));
            every(cast, 1, MarshalVfx.TURN, 6, i -> announce(cast, i % 3));
            then(cast, ticks, rest -> { long age = now() - begun; cast.stop(); flags.end(); ActionBar.forget(rest.source); oneMoreVolley(rest, at, (int) age, radius); });
        });
        return true;
    }
    private static final String[] TURNS = {"藍隊舉旗　釘住", "紫隊舉旗　更怕痛", "紅隊舉旗　點火"};
    /** Instead of the name of the second press the line above the hotbar says whose turn it is. */
    private void announce(Cast cast, int army) {
        var weapon = plugin.getWeaponManager() == null ? null : plugin.getWeaponManager().held(cast.source);
        if (weapon != null && weapon.art() != null && weapon.art().skill() == cast.talent) ActionBar.say(cast.source, Component.text("▶ " + ArtKey.of(weapon).text + "　" + TURNS[army], TextColor.color(MarshalVfx.ARMY_COLORS[army]), TextDecoration.BOLD), MarshalVfx.TURN * 50L);
    }
    private void oneMoreVolley(Cast cast, Location before, int age, double radius) {
        Location wanted = targeting.aimGround(cast.source, 22), at = wanted == null ? before : wanted; Vector way = Targeting.flat(cast.source); int land = 9;
        // Right when the flags change both armies feel addressed.
        int turn = age / MarshalVfx.TURN % 3, in = age % MarshalVfx.TURN; Set<Integer> armies = new TreeSet<>(Set.of(turn));
        if (in < 4 && age >= MarshalVfx.TURN) armies.add((turn + 2) % 3); else if (in >= MarshalVfx.TURN - 3) armies.add((turn + 1) % 3);
        for (int army : armies) show(cast, at, way, MarshalVfx.volley(army, land, radius));
        later(cast, land, () -> {
            for (LivingEntity target : strikeAround(cast, at, radius, cast.power())) {
                if (armies.contains(0)) controls.root(cast.source, target, cast.ticks("root"));
                if (armies.contains(1)) controls.expose(cast.source, target, .15, 80);
                if (armies.contains(2)) burn(cast, target, 80);
            }
        });
    }
    private boolean brokenCrown(Cast cast) {
        double radius = cast.value("radius"); Location at = cast.source.getLocation(); int out = WarlordVfx.CROWN_OUT, rise = WarlordVfx.CROWN_RISE;
        show(cast, WarlordVfx.brokenCrown(theme(cast), radius));
        List<Set<UUID>> met = List.of(new HashSet<>(), new HashSet<>());
        every(cast, rise + 1, 1, out * 2, i -> {
            double far = .95 + (radius - .95) * WarlordVfx.pieces(rise + 1 + i); int way = i < out ? 0 : 1; Set<UUID> seen = met.get(way);
            for (LivingEntity target : targeting.around(cast.source, at, radius + .5, 3)) {
                // On the way out they take everything they have passed; coming home, everything they still have to pass.
                double distance = Math.sqrt(Math.pow(target.getLocation().getX() - at.getX(), 2) + Math.pow(target.getLocation().getZ() - at.getZ(), 2));
                if ((way == 0 ? distance > far + .5 : distance < far - .5) || !seen.add(target.getUniqueId())) continue;
                hit(cast, target, cast.power() * (way == 0 ? .6 : .4) * (seen.size() == 1 ? 1 : SECONDARY));
            }
        });
        later(cast, rise + out * 2, () -> {
            Anchor waiting = new Anchor(v(at)); show(cast, at, Targeting.flat(cast.source), WarlordVfx.waitingCrown(waiting, theme(cast), 100));
            then(cast, 100, rest -> { cast.stop(); waiting.end(); reign(rest, at); });
        });
        return true;
    }
    /** Somebody wears the crown. Every hit costs it a tine. */
    private static final class Reign {
        final Cast cast; final Anchor head; int left; long next;
        Reign(Cast cast, Anchor head, int left, long next) { this.cast = cast; this.head = head; this.left = left; this.next = next; }
    }
    private final Map<UUID, Reign> reigns = new HashMap<>();
    private void reign(Cast cast, Location from) {
        Player player = cast.source; int hits = cast.count("hits"), seat = WarlordVfx.CROWN_SEAT; Anchor head = follow(cast, player, 0); head.value = 1;
        Reign reign = new Reign(cast, head, hits, now() + seat); reigns.put(player.getUniqueId(), reign);
        show(cast, WarlordVfx.wornCrown(head, theme(cast), v(from), seat + cast.ticks("seconds")));
        later(cast, seat + cast.ticks("seconds"), () -> { head.end(); reigns.remove(player.getUniqueId(), reign); });
    }
    private void tine(Reign reign, LivingEntity target) {
        Cast cast = reign.cast; int hits = cast.count("hits"); reign.left--; reign.next = now() + 4; reign.head.value = reign.left / (double) hits;
        if (reign.left == 0) { reigns.remove(cast.source.getUniqueId(), reign); reign.head.end(); coronation(cast, target); return; }
        Location from = cast.source.getLocation().add(0, WarlordVfx.CROWN_HIGH, 0), chest = Targeting.chest(target);
        show(cast, from, flat(from, chest), WarlordVfx.tine(theme(cast), v(chest).sub(v(from)), 3, hits - reign.left));
        later(cast, 3, () -> hit(cast, target, cast.power() * 2 / 3 / (hits - 1)));
    }
    /** Now he may be king. */
    private void coronation(Cast cast, LivingEntity target) {
        Location last = target.getLocation(); int land = 11;
        show(cast, last, Targeting.flat(cast.source), WarlordVfx.coronation(follow(cast, target, 0), theme(cast), land));
        controls.slow(cast.source, target, .5, land + 20);
        later(cast, land, () -> {
            List<LivingEntity> under = new ArrayList<>(targeting.around(cast.source, target.isDead() ? last : target.getLocation(), WarlordVfx.CROWN_WIDE, 3));
            if (under.remove(target)) under.addFirst(target);
            hitAll(cast, under, cast.power() / 3);
        });
    }
    private boolean thirteenLamps(Cast cast) {
        double radius = cast.value("radius"); int ticks = cast.ticks("seconds"), rays = 8, lit = 39;
        Location at = cast.source.getLocation(); Vector way = Targeting.flat(cast.source); VfxPlace place = new VfxPlace(at, way);
        Anchor circle = new Anchor(v(at)); Location[] middle = {at}; long begun = now(); long[] called = {0};
        show(cast, at, way, WarlordVfx.thirteenLamps(circle, theme(cast), radius, 3, ticks));
        every(cast, 6, 10, (ticks - 10) / 10, i -> {
            for (Player friend : targeting.allies(cast.source, middle[0], radius)) {
                wards.ward(friend, cast.value("less"), 15);
                if (i % 2 == 0) heal(cast, friend, cast.value("heal"));
            }
        });
        int apart = Math.max(4, (ticks - lit - 4) / rays);
        every(cast, lit, apart, rays, i -> {
            List<LivingEntity> near = targeting.around(cast.source, middle[0], radius + 4.5, 4);
            if (near.isEmpty()) return;
            LivingEntity target = near.getFirst();
            // The lamp nearest to the enemy shines.
            Location best = null; V goal = VfxMath.Frame.facing(v(at), v(way), 0).local(circle.at()); double since = circle.phase == 0 ? -1 : now() - called[0];
            for (int n = 0; n < 13; n++) { Location lamp = place.at(WarlordVfx.lampAt(n, radius, now() - begun, since, goal)); if (best == null || lamp.distanceSquared(target.getLocation()) < best.distanceSquared(target.getLocation())) best = lamp; }
            Location chest = Targeting.chest(target);
            show(cast, best, flat(best, chest), WarlordVfx.lampRay(theme(cast), v(chest).sub(v(best))));
            for (int n = 0; n < near.size() && n < 4; n++) hit(cast, near.get(n), cast.power() / rays * (n == 0 ? 1 : SECONDARY));
        });
        later(cast, lit, () -> then(cast, ticks - lit - 30, rest -> {
            Location aimed = targeting.aimGround(rest.source, rest.value("range")), goal = aimed == null ? rest.source.getLocation() : aimed;
            called[0] = now(); circle.move(v(goal)); circle.phase = 1; int here = WarlordVfx.LAMPS_HERE;
            later(rest, here - 4, () -> middle[0] = goal);
            later(rest, here, () -> { show(rest, goal, way, WarlordVfx.together(theme(rest), radius)); strikeAround(rest, goal, radius, rest.power()); });
        }));
        return true;
    }
}
