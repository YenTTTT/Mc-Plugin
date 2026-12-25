package com.customrpg.talents.series.fire;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxShapes;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** Skills in which fire is worked with: a breath that is drawn first, a keg with a cord, and a stove for friends. */
abstract class FireCraft extends SeriesRuntime {
    /** Of the breath: a shorter one than this does not exist; how often the stream burns; how much of the way to the crosshair it turns in a tick. */
    static final int SHORTEST = 10, BEAT = 4;
    private static final double TURN = .45, DRAWING = -.5, POURING = -.3;
    /** Of the keg: a cord thrown to neighbours, at most this many, and the ticks between them. */
    private static final int HEIRS = 5, STAGGER = 3;
    /** Of the stove: it stands this far ahead, is kicked from no farther than that, and never right after it was set up. */
    private static final double AHEAD = 2, LEG = 6;
    private static final int STEADY = 10, GREEDY = 12, STEAM = 20, SCORCH = 40;

    private static final class Breath {
        final Cast cast; final Anchor body; boolean wanted;
        Breath(Cast cast, Anchor body) { this.cast = cast; this.body = body; }
    }
    private final Map<UUID, Breath> breaths = new HashMap<>();

    /** What the kegs of one cast share: their picture. */
    private static final class Powder { final Cast cast; final Anchor field; final List<FuseVfx.Keg> kegs = new ArrayList<>(); Powder(Cast cast, Anchor field) { this.cast = cast; this.field = field; } }
    private static final class Fuse {
        final Powder powder; final LivingEntity target; final FuseVfx.Keg keg; final int full; final double k; int left; Location at;
        Fuse(Powder powder, LivingEntity target, FuseVfx.Keg keg, int ticks, double k) { this.powder = powder; this.target = target; this.keg = keg; full = left = ticks; this.k = k; at = target.getLocation(); }
    }
    private final List<Fuse> fuses = new ArrayList<>();

    private static final class Stove { final HearthVfx.Company company = new HearthVfx.Company(); final Map<UUID, Double> fed = new HashMap<>(); final Map<UUID, Long> struck = new HashMap<>(); }
    private final Placed<Stove> stoves = this.<Stove>placed().onTick(this::warm);
    private final List<Placed.Item<Stove>> lit = new ArrayList<>();

    FireCraft(TalentRuntimes hub) {
        super(hub, TalentBranch.FIRE);
        active("fire_breath", this::breathe).value("breath", 1, 4).value("near", 2, 8).value("far", 4, 14).value("embers", 1, 5).value("least", .2, 1);
        active("fire_fuse", this::plant).value("range", 6, 24).value("cord", 2, 10).value("radius", 1, 5).value("bite", 0, 1).value("rage", 0, .1).value("cap", 0, .4).value("short", 1, 6).value("heirs", 0, .6);
        active("fire_hearth", this::settle).value("duration", 4, 20).value("radius", 2, 7).value("heal", 0, .03).value("most", 0, .12).value("singe", 0, .1).value("sweep", 3, 10).value("kick", 0, 1);
    }
    /** Lays embers of this caster on a target. */
    abstract void kindle(Cast cast, LivingEntity target, int amount);
    /** The same for a hit. */
    abstract void brand(Cast cast, LivingEntity target, int amount);

    // ---- the breath

    private boolean breathe(Cast cast) {
        Player source = cast.source;
        if (breaths.containsKey(source.getUniqueId())) return refuse(source, "你還在吐氣。");
        int full = cast.ticks("breath");
        Breath breath = new Breath(cast, follow(cast, source, 0).turn(v(Targeting.flat(source))));
        breaths.put(source.getUniqueId(), breath);
        speed(cast, source, DRAWING, full + 1);
        show(cast, new BreathVfx.Drawing(breath.body, full));
        again(cast, full, () -> breath.wanted = true);
        every(cast, 1, 1, full, i -> { if (!breath.body.ended()) draw(breath, i + 1, full); });
        return true;
    }
    private void draw(Breath breath, int age, int full) {
        Player source = breath.cast.source;
        breath.body.turn(v(Targeting.flat(source)));
        breath.body.value = age / (double) full;
        if (controls.stunned(source)) {
            finish(breath);
            hasten(source, breath.cast.skill, breath.cast.talent.cooldown() / 2);
            show(breath.cast, new BreathVfx.Cough());
        } else if (age == full || age >= SHORTEST && breath.wanted) {
            breath.body.end(); close(breath.cast);
            pour(breath, VfxShapes.span(age, SHORTEST, full));
        }
    }
    private void finish(Breath breath) {
        breath.body.end(); close(breath.cast);
        breaths.remove(breath.cast.source.getUniqueId(), breath);
        hub.physique().giveBack(breath.cast.source, breath.cast.skill);
    }
    /** @param drawn 0 for the shortest breath, 1 for a full one */
    private void pour(Breath breath, double drawn) {
        Cast cast = breath.cast;
        Player source = cast.source;
        double length = cast.value("near") + (cast.value("far") - cast.value("near")) * drawn, least = cast.value("least"), k = cast.power() * (least + (1 - least) * drawn) * BEAT / BreathVfx.POUR;
        int embers = 1 + (int) Math.round((cast.count("embers") - 1) * drawn);
        speed(cast, source, POURING, BreathVfx.POUR);
        Vector aim = source.getEyeLocation().getDirection();
        Anchor mouth = new Anchor(v(mouth(source, aim))).turn(v(aim));
        aim(mouth, source, aim, length, length);
        show(cast, mouth(source, aim), aim, new BreathVfx.Stream(mouth));
        Map<UUID, Integer> laid = new HashMap<>();
        every(cast, 1, 1, BreathVfx.POUR, i -> {
            if (mouth.ended()) return;
            if (controls.stunned(source)) { mouth.end(); finish(breath); return; }
            aim.multiply(1 - TURN).add(source.getEyeLocation().getDirection().multiply(TURN)).normalize();
            Vector way = aim(mouth, source, aim, length, Math.min(length, BreathVfx.SPEED * (i + 1)));
            if ((i + 1) % BEAT == 0) {
                List<LivingEntity> burnt = targeting.along(source, mouth(source, aim), way, Math.min(mouth.value, BreathVfx.SPEED * (i + 1)), .6);
                for (LivingEntity target : hitAll(cast, burnt, k)) {
                    int before = laid.merge(target.getUniqueId(), 1, Integer::sum);
                    if (before == 1) brand(cast, target, 1); else if (before <= embers) kindle(cast, target, 1);
                }
            }
            if (i == BreathVfx.POUR - 1) { mouth.end(); breaths.remove(source.getUniqueId(), breath); }
        });
    }
    /** Half a block before the eyes and well below them. */
    private Location mouth(Player source, Vector aim) {
        Location eye = source.getEyeLocation();
        return eye.clone().add(aim.clone().multiply(Math.max(0, targeting.reach(eye, aim, .6) - .1))).subtract(0, .4, 0);
    }
    /** Points the stream from the mouth to where the crosshair meets its end. Returns that direction. */
    private Vector aim(Anchor mouth, Player source, Vector aim, double length, double front) {
        Location from = mouth(source, aim);
        Vector way = source.getEyeLocation().add(aim.clone().multiply(length)).toVector().subtract(from.toVector()).normalize();
        mouth.move(v(from)).turn(v(way)).value = targeting.reach(from, way, length);
        return way;
    }

    // ---- the keg

    private boolean plant(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        if (fuses.stream().anyMatch(fuse -> fuse.powder.cast.source.equals(source) && fuse.target.equals(target))) return refuse(source, "他身上已經有火藥桶了。");
        Vector ahead = Targeting.flat(source), side = ahead.clone().multiply(-1);
        Location hand = source.getLocation().add(ahead.clone().multiply(.7)).add(-ahead.getZ() * .45, .75, ahead.getX() * .45);
        Powder powder = new Powder(cast, new Anchor(v(target.getLocation())).turn(V.FORWARD));
        int cord = cast.ticks("cord");
        stick(powder, target, false, hand, v(side), cord, cast.power());
        show(cast, target.getLocation(), new Vector(0, 0, 1), new FuseVfx.Kegs(powder.field, powder.kegs, cord + cast.ticks("short") + HEIRS * STAGGER + 4));
        return true;
    }
    private void stick(Powder powder, LivingEntity target, boolean small, Location from, V side, int ticks, double k) {
        var keg = new FuseVfx.Keg(small, v(from), v(target.getLocation()), side, target.getWidth(), target.getHeight());
        powder.kegs.add(keg);
        fuses.add(new Fuse(powder, target, keg, ticks, k));
    }
    /** Embers that land on a keg eat its cord and make it angry. */
    final void feed(Player source, LivingEntity target, int embers) {
        for (Fuse fuse : fuses) if (fuse.target.equals(target) && fuse.powder.cast.source.equals(source)) { fuse.left -= (int) Math.round(embers * fuse.powder.cast.value("bite") * 20); fuse.keg.fed += embers; }
    }
    private void smoulder() {
        for (Fuse fuse : List.copyOf(fuses)) {
            if (!alive(fuse.powder.cast)) { drop(fuse); continue; }
            boolean dead = fuse.target.isDead();
            if (!dead && (!fuse.target.isValid() || !fuse.target.getWorld().equals(fuse.powder.cast.source.getWorld()))) { drop(fuse); continue; }
            if (!dead) { fuse.at = fuse.target.getLocation(); fuse.keg.at = v(fuse.at); if (!fuse.keg.small) fuse.powder.field.move(fuse.keg.at); }
            fuse.left--;
            fuse.keg.cord = Math.max(0, fuse.left / (double) fuse.full);
            if (dead || fuse.left <= 0) blow(fuse, dead);
        }
    }
    private void drop(Fuse fuse) {
        fuses.remove(fuse);
        fuse.keg.gone = true;
        if (fuses.stream().noneMatch(other -> other.powder == fuse.powder)) fuse.powder.field.end();
    }
    private void blow(Fuse fuse, boolean dead) {
        Cast cast = fuse.powder.cast;
        double force = 1 + Math.min(cast.value("cap"), fuse.keg.fed * cast.value("rage"));
        fuse.keg.burst = true;
        if (fuse.keg.small) { drop(fuse); hit(cast, fuse.target, fuse.k * force); return; }
        double radius = cast.value("radius");
        show(cast, fuse.at, Targeting.flat(cast.source), new FuseVfx.Bang(radius, force));
        if (!dead) { hit(cast, fuse.target, fuse.k * force); kindle(cast, fuse.target, 1); }
        int heirs = 0;
        for (LivingEntity near : targeting.around(cast.source, fuse.at, radius, 3)) {
            if (near.equals(fuse.target) || !hit(cast, near, fuse.k * force * SECONDARY)) continue;
            kindle(cast, near, 1);
            shove(cast, near, fuse.at, .35, .3);
            if (heirs == HEIRS || near.isDead() || fuses.stream().anyMatch(other -> other.target.equals(near) && other.powder.cast.source.equals(cast.source))) continue;
            Vector side = fuse.at.toVector().subtract(near.getLocation().toVector()).setY(0);
            stick(fuse.powder, near, true, fuse.at, v(side.lengthSquared() < .01 ? Targeting.flat(cast.source).multiply(-1) : side.normalize()), cast.ticks("short") + heirs++ * STAGGER, cast.power() * cast.value("heirs"));
        }
        drop(fuse);
    }

    // ---- the stove

    private boolean settle(Cast cast) {
        Player source = cast.source;
        Location feet = source.getLocation(), chest = feet.clone().add(0, 1, 0), ahead = feet.clone().add(Targeting.flat(source).multiply(AHEAD));
        Location at = targeting.clear(chest, ahead.clone().add(0, 1, 0)) ? targeting.ground(ahead) : null;
        if (at == null) at = targeting.ground(feet);
        if (at == null) return refuse(source, "這裡放不下爐子。");
        int ticks = cast.ticks("duration");
        var stove = stoves.add(cast, at, new Stove(), 1, ticks);
        stove.anchor.turn(v(Targeting.flat(source)));
        lit.add(stove);
        show(cast, at, Targeting.flat(source), new HearthVfx.Hearth(stove.anchor, cast.value("radius"), stove.data.company, ticks), com.customrpg.vfx.VisualStage.STATUS);
        offer(stove);
        return true;
    }
    private void offer(Placed.Item<Stove> stove) {
        again(stove.cast, (int) stove.left(now()), () -> {
            Player source = stove.cast.source;
            if (now() - stove.born < STEADY) offer(stove);
            else if (source.getLocation().distance(stove.at) > LEG) { refuse(source, "離爐子太遠，踢不到。"); offer(stove); }
            else kick(stove);
        });
    }
    private void warm(Placed.Item<Stove> stove) {
        Cast cast = stove.cast;
        int age = (int) (now() - stove.born);
        double radius = cast.value("radius");
        if (age % STEAM == 0) {
            var company = stove.data.company;
            company.guests.clear();
            for (Player guest : targeting.allies(cast.source, stove.at, radius)) {
                double had = stove.data.fed.getOrDefault(guest.getUniqueId(), 0.0), share = Math.min(cast.value("heal"), cast.value("most") - had);
                if (share < 1e-6) continue;
                stove.data.fed.put(guest.getUniqueId(), had + share);
                heal(cast, guest, share);
                company.guests.add(v(Targeting.chest(guest)));
            }
            company.served++;
        }
        if (age % SCORCH == 0) for (LivingEntity target : targeting.around(cast.source, stove.at, radius, 3)) { hit(cast, target, cast.power() * cast.value("singe")); kindle(cast, target, 1); }
    }
    /** Whoever sits at a stove and strikes leaves an ember of the one who lit it. */
    private void share(Player striker, LivingEntity target) {
        lit.removeIf(Placed.Item::gone);
        for (var stove : lit) {
            if (!stove.at.getWorld().equals(striker.getWorld()) || stove.at.distance(striker.getLocation()) > stove.cast.value("radius") + .3 || !targeting.friends(stove.owner(), striker)) continue;
            if (stove.data.struck.getOrDefault(striker.getUniqueId(), 0L) > now()) continue;
            stove.data.struck.put(striker.getUniqueId(), now() + GREEDY);
            kindle(stove.cast, target, 1);
        }
    }
    private void kick(Placed.Item<Stove> stove) {
        Cast cast = stove.cast;
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        double length = targeting.reach(stove.at.clone().add(0, .6, 0), way, cast.value("sweep"));
        stove.anchor.phase = 1;
        stoves.remove(stove);
        show(cast, stove.at, way, new HearthVfx.Spill(length));
        Set<LivingEntity> burnt = new HashSet<>();
        every(cast, 1, 1, HearthVfx.SWEEP, i -> {
            double share = HearthVfx.rolled(i + 1);
            Location sample = stove.at.clone().add(way.clone().multiply(length * share)), at = targeting.ground(sample);
            for (LivingEntity target : targeting.around(source, at == null ? sample : at, HearthVfx.width(share), 2.5)) {
                if (!burnt.add(target) || !hit(cast, target, cast.power() * cast.value("kick") * (burnt.size() == 1 ? 1 : SECONDARY))) continue;
                brand(cast, target, 2);
                controls.push(target, way.clone().multiply(.45).setY(.3));
            }
        });
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) { share(source, target); }
    @Override public String gauge(Player player) {
        List<String> all = new ArrayList<>();
        Breath breath = breaths.get(player.getUniqueId());
        if (breath != null && !breath.body.ended()) all.add("§e吸氣 " + (int) (breath.body.value * 100) + "%");
        for (var stove : stoves.of(player)) all.add("§6爐火 " + (stove.left(now()) + 19) / 20);
        return all.isEmpty() ? null : String.join(" ", all);
    }
    @Override protected void onTick(long now) { breaths.values().removeIf(breath -> !alive(breath.cast)); smoulder(); }
    @Override protected void onCancel(Player player) {
        breaths.remove(player.getUniqueId());
        for (Fuse fuse : List.copyOf(fuses)) if (fuse.powder.cast.source.getUniqueId().equals(player.getUniqueId())) drop(fuse);
    }
    @Override protected void onClear() { breaths.clear(); lit.clear(); List.copyOf(fuses).forEach(this::drop); }
}
