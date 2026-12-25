package com.customrpg.talents.series.earth;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.Frame;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** Three skills that are not over with the first press: a stone that is carried and thrown, a rammer that keeps time, an ox that is woken. */
abstract class EarthCrafts extends EarthGround {
    private static final double STONE_REACH = 16, STONE_ANGLE = .5;
    /** Early presses of a hand that is still on the key do not count. A blow may come so many ticks early or late; a slow connection gets its own time on top. */
    private static final int DEAF = 5, SLACK = 3, MOST_LAG = 4;
    /** What the three blows are worth, how far they reach as a share of the last one, how hard they lift. */
    private static final double[] BLOWS = {.22, .33, .45}, LIFTS = {.16, .22, .66};
    private static final double MISSED = .5;

    /** A stone behind somebody's shoulder. */
    private static final class Load {
        final Cast cast; final EarthVfx.Kind kind; final Consumer<Placed.Item<EarthVfx.Stone>> back; final Anchor body, aim; final long since, until; boolean over;
        Load(Cast cast, EarthVfx.Kind kind, Consumer<Placed.Item<EarthVfx.Stone>> back, Anchor body, Anchor aim, long now, int ticks) { this.cast = cast; this.kind = kind; this.back = back; this.body = body; this.aim = aim; since = now; until = now + ticks; }
        /** Torn out of the ground just now, not one that stood already. */
        boolean raw() { return back == null; }
    }
    /** Somebody ramming the ground. */
    private static final class Song {
        final Cast cast; final double surge; final CraftVfx.Beat beat; final Anchor body; int stage; long due; boolean answered;
        Song(Cast cast, double surge, CraftVfx.Beat beat, Anchor body) { this.cast = cast; this.surge = surge; this.beat = beat; this.body = body; }
    }

    /** An ox under the ground: the pressure it got, and which way its head lies. */
    private record Sleeper(double surge, Vector way) {}

    private final Map<UUID, Load> loads = new HashMap<>();
    private final Map<UUID, Song> songs = new HashMap<>();
    private final Placed<Sleeper> oxen = this.<Sleeper>placed().onExpire(this::turn);

    EarthCrafts(TalentRuntimes hub) {
        super(hub);
        active("earth_throw", this::haul).value("range", 10, 24).value("radius", 1.5, 3.5).value("bonus", 0, .3).value("hold", 2, 6);
        active("earth_ram", this::ram).value("first", 1.5, 4).value("second", 2, 5).value("third", 3, 6).value("points", 0, 12);
        active("earth_ox", this::ox).value("range", 10, 24).value("radius", 3, 6).value("duration", 4, 12).value("sleep", 1, 8).value("early", .3, 1);
    }

    // ---- the stone on the shoulder

    private boolean haul(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        Placed.Item<EarthVfx.Stone> item = chosen(source);
        Location pit = item != null ? item.at : targeting.ground(source.getLocation().add(left(way).multiply(1.3)).add(way.clone().multiply(.4)), 1, 2);
        if (pit == null) pit = targeting.ground(source.getLocation(), 1, 2);
        if (pit == null) return refuse(source, "腳下沒有地面，拔不出石頭。");
        Load old = loads.get(source.getUniqueId());
        if (old != null) drop(old);
        Consumer<Placed.Item<EarthVfx.Stone>> back = item == null ? null : torn(item);
        if (item != null) { item.data.tear(); stones.remove(item); }
        int ticks = cast.ticks("hold");
        Load load = new Load(cast, item == null ? EarthVfx.Kind.PILLAR : item.data.kind, back, follow(cast, source, 0), new Anchor(v(pit)), now(), ticks);
        load.body.turn(v(way)).value = source.getHeight() / 1.8;
        loads.put(source.getUniqueId(), load);
        show(cast, source.getLocation(), way, new CraftVfx.Haul(load.body, load.aim, load.kind, v(pit), cast.value("radius"), ticks));
        every(cast, 1, 1, ticks - 1, i -> {
            if (load.over) return;
            load.body.turn(v(Targeting.flat(source))).value = source.getHeight() / 1.8;
            Location goal = i % 2 == 0 ? targeting.aimGround(source, cast.value("range")) : null;
            if (i % 2 == 0) load.aim.phase = goal == null ? 0 : 1;
            if (goal != null) load.aim.move(v(goal));
        });
        later(cast, ticks, () -> drop(load));
        again(cast, ticks, () -> swing(load));
        return true;
    }
    /** The standing stone nearest to the crosshair, if one is near it at all and nothing is in between. */
    private Placed.Item<EarthVfx.Stone> chosen(Player source) {
        Location eye = source.getEyeLocation(); Vector look = eye.getDirection();
        Placed.Item<EarthVfx.Stone> best = null; double least = STONE_ANGLE;
        for (var item : stones.near(source, source.getLocation(), STONE_REACH)) {
            Location heart = item.at.clone().add(0, EarthVfx.Standing.height(item.data.kind) / 2, 0);
            Vector line = heart.toVector().subtract(eye.toVector());
            double angle = line.lengthSquared() < .01 ? 0 : line.angle(look);
            if (angle < least && targeting.clear(eye, heart)) { least = angle; best = item; }
        }
        return best;
    }
    private void swing(Load load) {
        int wait = (int) (load.since + CraftVfx.Haul.READY - now());
        if (wait > 0) later(load.cast, wait, () -> fling(load)); else fling(load);
    }
    private void fling(Load load) {
        if (load.over) return;
        Cast cast = load.cast; Player source = cast.source;
        Location goal = targeting.aimGround(source, cast.value("range"));
        if (goal == null) {
            refuse(source, "請瞄準射程內可以落地的地方。");
            int left = (int) (load.until - now());
            if (left > 1) again(cast, left, () -> swing(load));
            return;
        }
        release(load);
        double surge = surge(cast), k = power(cast, surge) * (load.raw() ? 1 : 1 + cast.value("bonus"));
        Vector way = Targeting.flat(source);
        Location eye = source.getEyeLocation(), from = eye.clone().add(left(way).multiply(.9)).add(0, .7, 0);
        if (!targeting.clear(eye, from)) from = eye.clone().add(0, .3, 0);
        Vector line = goal.toVector().subtract(from.toVector());
        int time = 7 + (int) Math.round(Math.hypot(line.getX(), line.getZ()) * .5);
        Vector velocity = line.multiply(1.0 / time);
        velocity.setY(velocity.getY() + CraftVfx.Thrown.PULL * (time + 1) / 2);
        Vector along = velocity.clone().setY(0);
        Vector heading = along.lengthSquared() < 1e-4 ? way : along.normalize();
        Shot shot = shoot(cast, from, velocity).gravity(CraftVfx.Thrown.PULL).life(time + 40);
        shot.onHit((flying, target) -> { land(load, target.getLocation(), heading, k); return true; })
                .onWall(at -> land(load, at.subtract(heading.clone().multiply(.5)), heading, k)).onEnd(at -> land(load, at, heading, k));
        launch(shot, new CraftVfx.Thrown(shot.anchor, load.kind, time));
    }
    private void land(Load load, Location at, Vector way, double k) {
        Cast cast = load.cast;
        Location floor = targeting.ground(at, 1, 10);
        if (floor == null || targeting.protectedAt(floor)) return;
        double radius = cast.value("radius");
        show(cast, floor, way, new CraftVfx.Crash(radius, load.raw()));
        List<LivingEntity> under = targeting.around(cast.source, floor, radius, 3);
        for (LivingEntity target : hitAll(cast, under, k)) shove(cast, target, floor, .3, .36);
        if (load.raw()) return;
        // Behind whoever was hit, so that the stone hides nobody.
        Location past = floor.clone().add(way.clone().multiply(1.2));
        Location spot = !under.isEmpty() && targeting.clear(floor.clone().add(0, .8, 0), past.clone().add(0, .8, 0)) ? targeting.landing(cast.source, past) : null;
        if (spot == null) spot = targeting.landing(cast.source, floor);
        if (spot != null) load.back.accept(raise(cast, spot, way, load.kind, true));
    }
    /** Nobody threw it: it stands beside whoever carried it. */
    private void drop(Load load) {
        if (load.over) return;
        release(load);
        Player source = load.cast.source;
        Vector way = Targeting.flat(source);
        Location at = beside(source, way);
        if (at == null || !alive(load.cast)) return;
        var item = raise(load.cast, at, way, load.kind, true);
        if (!load.raw()) load.back.accept(item);
    }
    private void release(Load load) {
        load.over = true; load.body.end();
        loads.remove(load.cast.source.getUniqueId(), load);
        close(load.cast);
    }

    // ---- the rammer

    private boolean ram(Cast cast) {
        Player source = cast.source;
        Song old = songs.remove(source.getUniqueId());
        if (old != null) old.body.end();
        Song song = new Song(cast, surge(cast), new CraftVfx.Beat(radii(cast)), follow(cast, source, 0));
        song.body.turn(v(Targeting.flat(source))).value = 1;
        songs.put(source.getUniqueId(), song);
        show(cast, source.getLocation(), Targeting.flat(source), new CraftVfx.Rammer(song.body, song.beat));
        ring(song);
        return true;
    }
    private static double[] radii(Cast cast) { return new double[]{cast.value("first"), cast.value("second"), cast.value("third")}; }
    /** The next ring closes. Whoever does not answer it at all has missed it. */
    private void ring(Song song) {
        Cast cast = song.cast;
        int stage = song.stage, end = CraftVfx.Rammer.RING + SLACK + lag(cast.source) + 1;
        song.due = now() + CraftVfx.Rammer.RING; song.answered = false;
        song.beat.ring(stage);
        later(cast, DEAF, () -> again(cast, end - DEAF, () -> strike(song)));
        later(cast, end, () -> { if (song.stage == stage && !song.answered) { close(cast); strike(song); } });
    }
    private static int lag(Player player) { return Math.clamp(player.getPing() / 50, 0, MOST_LAG); }
    private void strike(Song song) {
        Cast cast = song.cast; Player source = cast.source;
        long off = now() - song.due;
        boolean met = off >= -SLACK && off <= SLACK + lag(source);
        song.answered = true;
        song.body.turn(v(Targeting.flat(source)));
        song.beat.strike(met);
        later(cast, CraftVfx.Rammer.DROP, () -> {
            Location at = source.getLocation();
            double radius = song.beat.radii[song.stage], k = power(cast, song.surge) * BLOWS[song.stage] * (met ? 1 : MISSED);
            for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 3), k)) if (met) shove(cast, target, at, .08, LIFTS[song.stage]);
            if (met) {
                load(source, cast.value("points"));
                for (var item : stones.near(source, at, radius)) { item.renew(now(), standsFor(source)); item.anchor.phase++; }
            }
            if (met && ++song.stage < BLOWS.length) { ring(song); return; }
            song.body.end();
            songs.remove(source.getUniqueId(), song);
        });
    }

    // ---- the ox

    private boolean ox(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        Vector way = left(Targeting.flat(cast.source)).multiply(-1);
        int ticks = cast.ticks("duration"), sleep = cast.ticks("sleep");
        var item = oxen.add(cast, at, new Sleeper(surge(cast), way), 1, ticks);
        show(cast, at, way, new CraftVfx.Ox(item.anchor, cast.value("radius"), sleep, ticks));
        again(cast, ticks, () -> { if (!item.gone()) { oxen.remove(item); turn(item); } });
        return true;
    }
    /** It rolls over. The longer it slept, the more it is worth. */
    private void turn(Placed.Item<Sleeper> item) {
        Cast cast = item.cast;
        double early = cast.value("early"), slept = Math.min(1, (now() - item.born) / (double) cast.ticks("sleep")), radius = cast.value("radius");
        later(cast, CraftVfx.Ox.HIT, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, item.at, radius, 3), power(cast, item.data.surge) * (early + (1 - early) * slept))) shove(cast, target, item.at, .14, .62 + .16 * slept);
            shatter(cast, item.at, radius, new HashSet<>());
        });
        later(cast, CraftVfx.Ox.GONE, () -> {
            // The horn stays where the head went down, unless there is a wall.
            Location front = item.at.clone().add(item.data.way.clone().multiply(CraftVfx.Ox.FRONT));
            Location floor = targeting.clear(item.at.clone().add(0, .8, 0), front.clone().add(0, .8, 0)) ? targeting.landing(cast.source, front) : null;
            raise(cast, floor == null ? item.at : floor, item.data.way, EarthVfx.Kind.HORN);
        });
    }

    /** What the skill bar shows about a skill that waits for the next press, or null. */
    final String task(Player player) {
        Load load = loads.get(player.getUniqueId());
        if (load != null) return "§6扛石 " + (load.until - now() + 19) / 20;
        Song song = songs.get(player.getUniqueId());
        if (song != null) return "§6夯 " + "●".repeat(song.stage) + "§8" + "●".repeat(BLOWS.length - Math.min(BLOWS.length, song.stage));
        for (var item : oxen.of(player)) return now() - item.born >= item.cast.ticks("sleep") ? "§6地牛 睡飽了" : "§7地牛 " + (item.cast.ticks("sleep") - (now() - item.born) + 19) / 20;
        return null;
    }
    /** Whoever walks into a town puts everything down for good, or it would go on by itself behind the gate. */
    @Override protected void onTick(long now) {
        super.onTick(now);
        loads.values().removeIf(load -> { if (alive(load.cast)) return false; load.over = true; load.body.end(); load.cast.stop(); return true; });
        songs.values().removeIf(song -> { if (alive(song.cast)) return false; song.body.end(); song.cast.stop(); return true; });
    }
    @Override protected void onCancel(Player player) { super.onCancel(player); loads.remove(player.getUniqueId()); songs.remove(player.getUniqueId()); }
    @Override protected void onClear() { super.onClear(); loads.clear(); songs.clear(); }
}
