package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The skills of the relics of the peoples on the side of 赤焰, of the undead, and of the thirteenth people. */
final class EmberRelicArts extends ArtRuntime {
    /** The phase of an anchor whose figure is drawn by the next effect from now on. */
    static final int HANDED_ON = -1;
    /** The song of the drums, in ticks: the first beat, the time from beat to beat, and how many beats follow the first. */
    static final int FIRST = 10, APART = 18, BEATS = 4;
    /** A press counts for a beat from a little before to a little after it. What one sees and does arrives late, so there is more room after it. */
    private static final int EARLY = 3, LATE = 5;

    EmberRelicArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("ferry", this::ferry).value("range", 4, 14);
        second("ferry").value("range", 4, 16);
        active("ancestor_wolf", this::ancestorWolf).value("range", 4, 14).value("antiheal", 0, .5);
        second("ancestor_wolf");
        active("war_drums", this::warDrums).value("radius", 3, 6);
        second("war_drums");
        active("dragon_breath", this::dragonBreath).value("range", 4, 12).value("burn", 0, .7);
        second("dragon_breath").value("range", 3, 8);
        active("binding_contract", this::bindingContract).value("cost", 0, .3).value("targets", 1, 4).value("range", 4, 14);
        second("binding_contract").value("back", 0, .02);
        active("old_lampman", this::oldLampman).value("radius", 4, 12).value("seconds", 2, 8).value("heal", 0, .04).value("weaken", 0, .3);
        second("old_lampman").value("range", 4, 20).value("seconds", 2, 8).value("radius", 4, 14).value("heal", 0, .02);
    }
    private static Location place(Cast cast, V at) { return new Location(cast.source.getWorld(), at.x(), at.y(), at.z()); }
    private Anchor chest(Cast cast, LivingEntity target) { return follow(cast, target, target.getHeight() * .55); }

    // ---- the ship

    private boolean ferry(Cast cast) {
        Player player = cast.source; Vector way = Targeting.flat(player); int ticks = 14, moored = 30; List<LivingEntity> aboard = new ArrayList<>(); Anchor boat = new Anchor(v(player.getLocation()));
        boolean moves = rush(cast, way, cast.value("range"), ticks, at -> {
            boat.move(v(at));
            for (LivingEntity target : targeting.around(player, at.clone().add(way), 1.9, 2.5)) {
                if (aboard.contains(target)) continue;
                aboard.add(target); hit(cast, target, cast.power() * (aboard.size() == 1 ? 1 : SECONDARY));
            }
            Vector along = way.clone().multiply(cast.value("range") / ticks * 1.05).setY(.06);
            for (LivingEntity target : aboard) if (!target.isDead()) controls.push(target, along);
        }, () -> boat.move(v(player.getLocation())));
        if (!moves) return refuse(player, "前面沒有路。船也不會爬牆。");
        wards.ward(player, .25, ticks);
        show(cast, EmberRelicVfx.ferry(theme(cast), boat, ticks, moored));
        later(cast, 2, () -> then(cast, ticks - 2 + moored, rest -> { cast.stop(); boat.phase = HANDED_ON; boat.end(); shipLeaves(rest, place(rest, boat.at())); }));
        return true;
    }
    private void shipLeaves(Cast cast, Location from) {
        Player player = cast.source; int ticks = 15; LivingEntity aimed = targeting.aim(player, cast.value("range"));
        Vector way = aimed == null ? Targeting.flat(player) : flat(from, aimed.getLocation());
        double far = Math.max(1, targeting.reach(from.clone().add(0, .8, 0), way, cast.value("range")) - 1); Anchor boat = new Anchor(v(from)); Set<UUID> met = new HashSet<>();
        player.setVelocity(way.clone().multiply(-.3).setY(.34)); player.setFallDistance(0);
        show(cast, from, way, EmberRelicVfx.shipLeaves(theme(cast), boat, ticks));
        every(cast, 1, 1, ticks, i -> {
            double t = (i + 1.0) / ticks, before = i / (double) ticks, step = far * (EmberRelicVfx.sail(t) - EmberRelicVfx.sail(before));
            Location at = from.clone().add(way.clone().multiply(far * EmberRelicVfx.sail(t))), ground = targeting.ground(at);
            if (ground != null) at.setY(ground.getY()); else at.setY(boat.at().y());
            boat.move(v(at));
            for (LivingEntity target : targeting.around(player, at.clone().add(way), 1.9, 2.5)) {
                if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * share(aimed, target, met.size()));
                controls.push(target, way.clone().multiply(step * 1.05).setY(.06));
            }
        });
    }

    // ---- the wolf

    private boolean ancestorWolf(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        Location from = beside(cast.source.getLocation(), Targeting.flat(cast.source), .3, -1.4); int bite = 9, free = 24, waits = 40; int[] shakes = {14, 19}; double[] owed = {1}; Anchor prey = chest(cast, target);
        show(cast, from, flat(from, target.getLocation()), RelicBeasts.wolf(theme(cast), prey, 1.7, 1.2, bite, shakes, free, waits));
        controls.slow(cast.source, target, .5, free);
        later(cast, bite, () -> {
            bite(cast, target, .4, owed); controls.root(cast.source, target, 14);
            then(cast, free - bite + waits, rest -> { cast.stop(); prey.phase = HANDED_ON; pack(rest, target, cast.value("range"), cast.power() * owed[0], cast.value("antiheal")); });
        });
        for (int shake : shakes) later(cast, shake, () -> bite(cast, target, .2, owed));
        later(cast, free, () -> { bite(cast, target, .2, owed); controls.antiheal(cast.source, target, cast.value("antiheal"), 80); });
        return true;
    }
    private void bite(Cast cast, LivingEntity target, double share, double[] owed) { hit(cast, target, cast.power() * share); owed[0] -= share; }
    /** The wolf and two young ones go for the enemy the holder looks at. What the first bite still had to do comes along. */
    private void pack(Cast cast, LivingEntity held, double range, double owed, double antiheal) {
        Player player = cast.source; LivingEntity aimed = targeting.aim(player, range);
        LivingEntity target = aimed != null ? aimed : !held.isDead() ? held : targeting.around(player, held.getLocation(), range).stream().findFirst().orElse(null);
        if (target == null) return;
        Location goal = target.getLocation(); boolean same = target.equals(held); Vector way = flat(player.getLocation(), goal); int bite = 8, free = 18; int[] shakes = {12, 15}; Anchor prey = chest(cast, target);
        Location[] starts = {same ? beside(goal, way, -1, -3) : held.getLocation(), beside(goal, way, 0, 5), beside(goal, way, 5, 1)};
        for (int i = 0; i < starts.length; i++) show(cast, starts[i], flat(starts[i], goal), RelicBeasts.wolf(theme(cast), prey, i == 0 ? 1.7 : 1.05, 0, bite, shakes, free, 0));
        controls.slow(player, target, .5, free);
        later(cast, bite, () -> { hit(cast, target, owed + cast.power() * .4); controls.root(player, target, free - bite); });
        for (int shake : shakes) later(cast, shake, () -> hit(cast, target, cast.power() * .2));
        later(cast, free, () -> {
            hit(cast, target, cast.power() * .2); controls.antiheal(player, target, antiheal, 80); prey.end();
            if (same) controls.hurl(target, flat(player.getLocation(), target.getLocation()), 6, .45);
        });
    }

    // ---- the drums

    /** What the drummers know of the one who dances: when they began, which beat was the last he hit, how many he hit and how many he spoiled. */
    private static final class Song {
        final long begun; final Anchor sign; int heard, hits, spoiled;
        Song(long begun, Anchor sign) { this.begun = begun; this.sign = sign; }
        /** The beat a press at this time belongs to, 0 when there is none. */
        int beat(long now) {
            long since = now - begun - FIRST; int nearest = (int) Math.floorDiv(since + EARLY, (long) APART); long off = since - (long) nearest * APART;
            return nearest > heard && nearest <= BEATS && off <= LATE ? nearest : 0;
        }
        /** The time at which a beat no longer counts. */
        long over(int beat) { return begun + FIRST + (long) beat * APART + LATE + 1; }
    }
    private boolean warDrums(Cast cast) {
        double radius = cast.value("radius"); Song song = new Song(now(), follow(cast, cast.source, 0));
        show(cast, EmberRelicVfx.warDrums(theme(cast), radius));
        show(cast, EmberRelicVfx.beat(theme(cast), song.sign, radius));
        later(cast, FIRST - EmberRelicVfx.SWING, () -> turn(cast, radius, .5, 0, false));
        every(cast, FIRST + APART, APART, BEATS, i -> strikeAround(cast, cast.source.getLocation(), radius, cast.power() * .5 / BEATS));
        later(cast, FIRST + LATE + 1, () -> listen(cast, song, radius));
        return true;
    }
    private void listen(Cast cast, Song song, double radius) {
        then(cast, (int) (song.over(BEATS) - now()), press -> {
            int beat = song.beat(now());
            if (beat > 0) { song.heard = beat; song.hits++; turn(press, radius, song.hits * 2.0 / (BEATS * (BEATS + 1)), song.hits, false); }
            else { song.spoiled++; turn(press, radius, (song.hits + 1.0) / (BEATS * (BEATS + 1)), 0, true); }
            song.sign.value = song.hits;
            if (beat == BEATS || song.spoiled == 2) song.sign.end();
            else later(press, beat > 0 ? (int) (song.over(beat) - now()) : 3, () -> listen(press, song, radius));
        });
    }
    private void turn(Cast cast, double radius, double share, int nth, boolean weak) {
        show(cast, EmberRelicVfx.turn(theme(cast), follow(cast, cast.source, 0), radius, nth, weak));
        later(cast, EmberRelicVfx.SWING, () -> { if (weak) cone(cast, radius, 180, cast.power() * share); else strikeAround(cast, cast.source.getLocation(), radius, cast.power() * share); });
    }

    // ---- the dragon

    private boolean dragonBreath(Cast cast) {
        Player player = cast.source; int first = 8, ticks = 20, waits = 50; double half = Math.toRadians(35), range = cast.value("range"), burn = cast.value("burn");
        Location at = player.getLocation(); Vector way = Targeting.flat(player); VfxPlace place = new VfxPlace(at, way); Set<UUID> met = new HashSet<>();
        LivingEntity aimed = targeting.aim(player, range); Anchor head = follow(cast, player, 0).turn(v(way));
        show(cast, RelicBeasts.dragon(theme(cast), head, first, ticks, half, range, waits));
        every(cast, first, 1, ticks, i -> {
            double look = RelicBeasts.breath(first + i, first, ticks, half);
            Vector mouth = place.at(new V(Math.sin(look), 0, Math.cos(look))).toVector().subtract(at.toVector());
            for (LivingEntity target : targeting.cone(player, player.getEyeLocation(), mouth, range, 34)) {
                if (!met.add(target.getUniqueId())) continue;
                double share = share(aimed, target, met.size());
                hit(cast, target, (cast.power() - burn) * share); dot(cast, target, burn * share, 60); target.setFireTicks(Math.max(target.getFireTicks(), 40));
            }
        });
        every(cast, first + ticks, 1, waits, i -> head.turn(head.direction().lerp(v(Targeting.flat(player)), .25)));
        later(cast, first + ticks, () -> offerBite(cast, head, now() + waits));
        return true;
    }
    private void offerBite(Cast cast, Anchor head, long until) {
        if (until > now()) then(cast, (int) (until - now()), rest -> {
            LivingEntity target = targeting.aim(rest.source, rest.value("range"));
            if (target == null) { refuse(rest.source, "龍頭看了看，咬不到。"); offerBite(cast, head, until); return; }
            head.phase = HANDED_ON; head.end(); dragonBite(rest, target);
        });
    }
    private void dragonBite(Cast cast, LivingEntity target) {
        Player player = cast.source; Location from = player.getLocation(); int bite = 5, fling = 11; Set<UUID> met = new HashSet<>(Set.of(target.getUniqueId())); boolean light = !controls.boss(target);
        show(cast, from, flat(from, target.getLocation()), RelicBeasts.dragonBite(theme(cast), chest(cast, target), bite, fling, light));
        later(cast, bite, () -> { hit(cast, target, cast.power()); if (light) { controls.push(target, new Vector(0, .42, 0)); controls.root(player, target, fling - bite); } });
        if (!light) return;
        later(cast, fling, () -> controls.hurl(target, Targeting.flat(player), 7, .3));
        every(cast, fling + 1, 1, 14, i -> {
            for (LivingEntity other : targeting.around(player, target.getLocation(), 1.6, 2)) if (met.add(other.getUniqueId())) hit(cast, other, cast.power() * SECONDARY);
        });
    }

    // ---- the contract

    private boolean bindingContract(Cast cast) {
        Player player = cast.source; List<LivingEntity> near = targeting.around(player, player.getLocation(), cast.value("range"), 4), bound = List.copyOf(near.subList(0, Math.min(near.size(), cast.count("targets"))));
        if (bound.isEmpty()) return refuse(player, "附近沒有人可以簽約。");
        if (!bleed(player, cast.value("cost"))) return refuse(player, "血不夠蓋手印。");
        int signed = 10, pull = 30, valid = 50; double[] owed = {1}; Anchor paper = follow(cast, player, 0); List<Anchor> hooks = bound.stream().map(target -> chest(cast, target)).toList();
        show(cast, EmberRelicVfx.bindingContract(theme(cast), paper, hooks, pull, valid));
        for (LivingEntity target : bound) controls.root(player, target, pull);
        later(cast, signed, () -> {
            hitAll(cast, bound, cast.power() * .4); owed[0] = .6;
            then(cast, pull - signed + valid, rest -> { cast.stop(); paper.phase = HANDED_ON; paper.end(); breach(rest, bound, cast.power() * owed[0]); });
        });
        later(cast, pull, () -> { hitAll(cast, bound, cast.power() * .6); owed[0] = 0; for (LivingEntity target : bound) shove(cast, target, player.getLocation(), -.8, .2); });
        return true;
    }
    private void breach(Cast cast, List<LivingEntity> bound, double owed) {
        Player player = cast.source; int rip = EmberRelicVfx.RIP; List<LivingEntity> left = bound.stream().filter(target -> !target.isDead() && target.isValid()).toList();
        show(cast, EmberRelicVfx.breach(theme(cast), left.stream().map(target -> chest(cast, target)).toList(), follow(cast, player, 0)));
        later(cast, rip, () -> hitAll(cast, left, owed + cast.power()));
        if (!left.isEmpty()) later(cast, rip + 9, () -> heal(cast, player, cast.value("back") * left.size()));
    }

    // ---- the lamp

    private boolean oldLampman(Cast cast) {
        Player player = cast.source; int seconds = cast.count("seconds"); double radius = cast.value("radius"), weaken = cast.value("weaken"); Anchor beside = follow(cast, player, 0); double[] owed = {1};
        show(cast, RelicBeasts.lampman(theme(cast), beside, seconds * 20, radius));
        every(cast, 10, 20, seconds, i -> { owed[0] = 1 - (i + 1.0) / seconds; shine(cast, player.getLocation(), null, radius, cast.power() / seconds, cast.value("heal"), weaken); });
        later(cast, 10, () -> then(cast, seconds * 20 - 10, rest -> { cast.stop(); sitDown(rest, cast.power() * owed[0], weaken); }));
        return true;
    }
    private void sitDown(Cast cast, double owed, double weaken) {
        Player player = cast.source; int seconds = cast.count("seconds"); double radius = cast.value("radius"); LivingEntity aimed = targeting.aim(player, cast.value("range"));
        // He sits down beside an enemy, not on his feet, and never right before the eyes of the holder.
        Location seen = aimed == null ? targeting.aimGround(player, cast.value("range")) : beside(aimed.getLocation(), flat(player.getLocation(), aimed.getLocation()), .8, 1.9), at = seen == null || seen.distance(player.getLocation()) < 3 ? ahead(cast, 3) : seen;
        show(cast, at, flat(at, player.getLocation()), RelicBeasts.resting(theme(cast), seconds * 20, radius));
        every(cast, 10, 20, seconds, i -> shine(cast, at, aimed, radius, (owed + cast.power()) / seconds, cast.value("heal"), weaken));
    }
    /** The one the holder looked at takes the full share; without such a one, the nearest. */
    private void shine(Cast cast, Location at, LivingEntity aimed, double radius, double k, double heal, double weaken) {
        List<LivingEntity> lit = new ArrayList<>(targeting.around(cast.source, at, radius, 3));
        if (lit.remove(aimed)) lit.addFirst(aimed);
        for (LivingEntity target : hitAll(cast, lit, k)) {
            controls.weaken(cast.source, target, weaken, 30);
            // The light itself reminds them of somebody, so they have to forget again each time.
            if (target instanceof Mob mob && !controls.boss(target)) mob.setTarget(null);
        }
        for (Player friend : targeting.allies(cast.source, at, radius)) heal(cast, friend, heal);
    }
}
