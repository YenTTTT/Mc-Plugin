package com.customrpg.talents.series.sukuna;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Sukuna cuts first and lets the wound open later. A cut leaves a line on its victim and hides most of its power
 * behind it. Every new line lets the others sleep on; when no new one comes for a moment, or an opener lands, they
 * open in the same tick. A full body takes no new lines and does not wait, so nobody can put it off for ever.
 */
public final class SukunaSeries extends SeriesRuntime {
    /** Lines one body can carry, and ticks without a new line until all of them open. */
    static final int FULL = 7, DORMANT = 24;
    /** What a weapon hit hides behind its line, what a line is worth that jumps from a corpse, and what a full body adds. */
    private static final double TOUCH = .04, INHERITED = .08, WHOLE = 1.2;
    /** Of the damage of a domain, what hurts at once and what the last cut adds. The rest sleeps in the lines. */
    private static final double SCRATCH = .2, LAST = .2;
    /** How far above and below its ground a domain reaches, how deep somebody must appear in it to belong to it, and how far a boss or anybody else must get to be out of it. */
    private static final double HEIGHT = 8, DEEP = 1.6, OUT_BOSS = 1.5, OUT = 4;

    /** How far a boss is pulled, how close to the middle of the caster anybody is let go, and the slowest connection a beat makes allowance for, in ticks. */
    private static final double STEP = .8, BEFORE = 1.8;
    /** How high somebody on the threads hops when a step stops them. */
    private static final double BLOCK = 1.05;
    private static final int LATEST = 5;

    /** What sleeps in one body: its lines, and the power their cuts were given, by allowance. */
    private static final class Wound { int lines; final Map<DamagePool, Double> power = new EnumMap<>(DamagePool.class); }
    /** A reversal still running: wounds that open meanwhile close one of the patient's own. */
    private static final class Mending { final Cast cast; final Player patient; final long until; int left = FULL; Mending(Cast cast, Player patient, long until) { this.cast = cast; this.patient = patient; this.until = until; } }
    /** What an opener adds for a body, by its place in the list and the lines it carried. */
    private interface Extra { double power(int index, int lines); }
    /** Somebody who waits with the blade raised. The one blow they cut down is remembered, because it may consist of several hits. */
    private static final class Stance {
        final Cast cast; final Anchor body; LivingEntity struck; long at;
        Stance(Cast cast, Anchor body) { this.cast = cast; this.body = body; }
    }
    /** A closed room around a place. Whoever is inside shares its cuts. */
    private final class Domain {
        final Cast cast; final Location at; final double radius; final VfxMath.Frame frame; final int total; final ShrineVfx.Scene scene = new ShrineVfx.Scene();
        final Set<LivingEntity> inside = new LinkedHashSet<>();
        /** What sleeps in each body because of this domain, and when a body was last pushed off the border and last made it ring. */
        final Map<UUID, Double> hidden = new HashMap<>(); final Map<UUID, Long> pushed = new HashMap<>(), heard = new HashMap<>();
        Mode mode; int made;
        Domain(Cast cast, Location at, Vector facing) {
            this.cast = cast; this.at = at; radius = cast.value("radius"); total = cast.count("cuts"); frame = VfxMath.Frame.facing(v(at), v(facing), 0);
        }
        double far(Entity body) { Location to = body.getLocation(); return Math.hypot(to.getX() - at.getX(), to.getZ() - at.getZ()); }
        boolean level(Entity body) { return Math.abs(body.getLocation().getY() - at.getY()) <= HEIGHT; }
        List<LivingEntity> caught() { return inside.stream().filter(body -> targeting.enemy(cast.source, body)).toList(); }
        /** What each of so many bodies gets from the cuts made so far, as a share of what one alone would get from all of them. */
        double share(int bodies) { return (1 + cast.value("crowd") * (bodies - 1)) / bodies; }
    }

    private final Map<UUID, Map<UUID, Wound>> wounds = new HashMap<>();
    /** Bodies whose time is up in this tick. They are collected first, so that one effect can show all of them. */
    private final Map<Player, List<LivingEntity>> ripe = new LinkedHashMap<>();
    private final Marks cuts = marks(new SukunaVfx.Sleeping()).onExpire((source, body) -> ripe.computeIfAbsent(source, key -> new ArrayList<>()).add(body));
    private final Map<UUID, Mending> mending = new HashMap<>();
    private final Map<UUID, Integer> rhythm = new HashMap<>();
    private final Map<UUID, Stance> stances = new HashMap<>();
    /** How many cuts were thrown since the last wide one, and until when a blow on the beat makes the next one easier. */
    private final Map<UUID, Integer> thrown = new HashMap<>();
    private final Map<UUID, Long> focus = new HashMap<>();
    private final Map<UUID, Circle> circles = new HashMap<>();
    /** Oldest first: where two overlap, the older one decides about a body that both would push. */
    private final Map<UUID, Domain> domains = new LinkedHashMap<>();

    public SukunaSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.SUKUNA);
        active("sukuna_dismantle", this::dismantle).value("cuts", 1, 3).value("range", 8, 28);
        active("sukuna_cleave", this::cleave).value("range", 2.5, 6).value("lines", 1, FULL).value("most", 1, FULL);
        active("sukuna_flame", this::flame).value("range", 8, 26).value("radius", 2, 6);
        active("sukuna_pierce", this::pierce).value("range", 6, 18).value("lines", 1, FULL).value("seam", 1, 8);
        active("sukuna_rush", this::dash).value("distance", 3, 10).value("lines", 1, FULL);
        active("sukuna_reverse", this::reverse).value("heal", 0, .12).value("low", 0, .1).value("thread", 0, .02).value("window", 1, 10);
        active("sukuna_parry", this::parry).value("window", .5, 2).value("cuts", 1, FULL).value("sweep", 1, FULL).value("reach", 4, 24).value("back", 0, 6).value("guard", 0, .8);
        active("sukuna_beckon", this::beckon).value("range", 6, 20).value("most", 1, 4).value("per", 1, 3).value("alone", 1, 8).value("lines", 1, FULL);
        active("sukuna_circle", this::circle).value("radius", 2, 6).value("duration", 2, 8).value("lines", 1, FULL).value("pause", 1, 4).value("times", 1, 6).value("slow", 0, .5);
        active("sukuna_flash", this::flash).value("range", 2, 6).value("window", .05, .3).value("wide", .05, .4).value("focus", 0, 20).value("cuts", 1, FULL).value("miss", 0, 1);
        ultimate("sukuna_shrine", this::shrine).value("range", 0, 7).value("radius", 5, 10).value("duration", 4, 10).value("cuts", 7, 40).value("crowd", 0, .6);
        passive("sukuna_edge").value("every", 2, 10).value("bonus", 0, .3);
        passive("sukuna_spread").value("radius", 1, 8).value("lines", 1, FULL);
        passive("sukuna_dismantle_row").value("every", 2, 6).value("width", 4, 12).value("lines", 1, FULL);
        passive("sukuna_flame_quick").value("least", .1, 1);
        passive("sukuna_reverse_out").value("range", 4, 20).value("back", 0, 1);
        passive("sukuna_ease").value("health", .1, .6).value("extra", 0, 3).value("refund", 0, 1);
    }

    // ---- cuts and wounds

    int lines(Player source, LivingEntity body) { return cuts.count(source, body); }
    /** Leaves lines on a body and hides k behind them. On a full body the same lines only go deeper. */
    private void lay(Cast cast, LivingEntity body, int lines, double k) {
        Player source = cast.source;
        if (!alive(cast) || !targeting.enemy(source, body)) return;
        if (lines(source, body) < FULL) {
            if (cuts.add(source, body, lines, FULL, DORMANT) == 0) { hit(cast, body, k); return; }
            for (LivingEntity other : cuts.targets(source)) if (lines(source, other) < FULL) sleep(source, other);
        }
        Wound wound = wounds.computeIfAbsent(source.getUniqueId(), id -> new HashMap<>()).computeIfAbsent(body.getUniqueId(), id -> new Wound());
        wound.lines = lines(source, body);
        if (k > 0) wound.power.merge(cast.pool, k, Double::sum);
    }
    /** Starts the wait of one body again without adding a line. */
    private void sleep(Player source, LivingEntity body) { cuts.add(source, body, 1, lines(source, body), DORMANT); }
    /** Nothing opens by itself for now, not even a full body. */
    private void hold(Player source) { cuts.targets(source).forEach(body -> sleep(source, body)); }
    private Wound take(Player source, LivingEntity body) {
        cuts.take(source, body);
        Map<UUID, Wound> own = wounds.get(source.getUniqueId());
        return own == null ? null : own.remove(body.getUniqueId());
    }
    /** Lines open deeper the more of them there are. */
    private double depth(Player source, int lines) { return Math.min(1, .65 + .05 * lines) * (lines < FULL ? 1 : WHOLE + passive(source, "sukuna_edge", "bonus", 0)); }

    /** Opens every line in these bodies in one instant, and hits each of them with what the opener adds. */
    private void open(Cast cast, List<LivingEntity> bodies, boolean burning, Extra extra) {
        Player source = cast.source;
        V origin = v(source.getLocation());
        Map<LivingEntity, Wound> opening = new LinkedHashMap<>();
        Domain closed = domains.get(source.getUniqueId());
        int index = 0;
        for (LivingEntity body : bodies) {
            // Inside a domain nothing opens before its last cut; fire only burns there.
            if (closed != null && closed.inside.contains(body)) { hit(cast, body, extra.power(index++, lines(source, body))); continue; }
            Wound wound = take(source, body);
            if (targeting.enemy(source, body)) opening.put(body, wound == null ? new Wound() : wound);
        }
        // In a town the lines are simply gone.
        if (!alive(cast)) return;
        List<SukunaVfx.Site> sites = new ArrayList<>();
        int lines = 0;
        for (var entry : opening.entrySet()) if (entry.getValue().lines > 0) { sites.add(site(source, entry.getKey(), entry.getValue().lines, origin)); lines += entry.getValue().lines; }
        if (!sites.isEmpty()) show(cast, source.getLocation(), new Vector(0, 0, 1), new SukunaVfx.Opening(sites, burning, cast.ultimate() ? SukunaVfx.Opening.ROOM / 2 : SukunaVfx.Opening.ROOM),
                cast.ultimate() ? VisualStage.ULTIMATE : VisualStage.SKILL);
        for (var entry : opening.entrySet()) {
            LivingEntity body = entry.getKey(); Wound wound = entry.getValue();
            // One hit for each allowance, so that everything that opens counts as one blow.
            // The cuts of a domain are counted out already.
            wound.power.replaceAll((pool, k) -> pool == DamagePool.ULTIMATE ? k : k * depth(source, wound.lines));
            wound.power.merge(cast.pool, extra.power(index++, wound.lines), Double::sum);
            wound.power.forEach((pool, k) -> hit(cast, body, k, pool));
            if (wound.lines >= FULL) controls.slow(source, body, .5, 20);
        }
        sew(source, lines, sites);
        opening.forEach((body, wound) -> { if (wound.lines > 0 && body.isDead()) spread(source, body); });
    }
    private SukunaVfx.Site site(Player source, LivingEntity body, int lines, V origin) {
        V feet = v(body.getLocation()), to = v(source.getLocation()).sub(feet), flat = new V(to.x(), 0, to.z());
        return new SukunaVfx.Site(feet.sub(origin), flat.length() < .3 ? SukunaVfx.BACK : flat.unit(), body.getWidth(), body.getHeight(), lines, body.getUniqueId().getLeastSignificantBits());
    }
    /** A death by opening cuts passes lines on to whoever stands near. */
    private void spread(Player source, LivingEntity corpse) {
        if (!knows(source, "sukuna_spread")) return;
        Cast cast = proc(source, "sukuna_spread");
        Location at = corpse.getLocation();
        List<LivingEntity> near = targeting.around(source, at, cast.value("radius"), 4);
        if (near.isEmpty()) return;
        Location heart = at.clone().add(0, corpse.getHeight() * .55, 0);
        show(cast, heart, new Vector(0, 0, 1), new SukunaVfx.Spread(near.stream().map(body -> v(Targeting.chest(body)).sub(v(heart))).toList()));
        later(cast, SukunaVfx.Spread.REACH, () -> { for (LivingEntity body : near) lay(cast, body, cast.count("lines"), INHERITED * cast.count("lines")); });
    }
    /** While a reversal runs, wounds that open on enemies close on its patient. */
    private void sew(Player source, int lines, List<SukunaVfx.Site> sites) {
        Mending own = mending.get(source.getUniqueId());
        if (own == null || own.until <= now() || own.left == 0 || lines == 0) return;
        int closed = Math.min(own.left, lines);
        own.left -= closed;
        boolean other = own.patient != source;
        if (other && !targeting.ally(source, own.patient)) return;
        heal(own.cast, own.patient, own.cast.value("thread") * closed);
        if (other) heal(own.cast, source, own.cast.value("thread") * closed * passive(source, "sukuna_reverse_out", "back", 0));
        V patient = v(own.patient.getLocation()).sub(v(source.getLocation()));
        // Too far for a picture, not for the healing.
        if (patient.length() < 28) show(own.cast, source.getLocation(), new Vector(0, 0, 1), new SukunaVfx.Threads(sites, closed, patient));
    }

    /** With little health left the knife runs easily. */
    private boolean easy(Player source) { return source.getHealth() <= source.getMaxHealth() * passive(source, "sukuna_ease", "health", 0); }
    private int extra(Player source) { return easy(source) ? (int) passive(source, "sukuna_ease", "extra", 0) : 0; }
    /** The end of every cutting skill. The mana is charged after the cast, so it can only come back a tick later. */
    private boolean cutting(Cast cast) {
        if (easy(cast.source)) later(cast, 1, () -> mana(cast.source, cast.talent.mana() * passive(cast.source, "sukuna_ease", "refund", 0)));
        return true;
    }
    private static double share(int index) { return index == 0 ? 1 : SECONDARY; }

    // ---- skills

    private boolean dismantle(Cast cast) {
        boolean wide = wideNext(cast.source);
        if (wide ? !row(cast) : !throwCuts(cast)) return false;
        thrown.merge(cast.source.getUniqueId(), 1, (before, one) -> wide ? 0 : before + one);
        return cutting(cast);
    }
    private boolean wideNext(Player source) {
        int every = (int) passive(source, "sukuna_dismantle_row", "every", 0);
        return every > 0 && thrown.getOrDefault(source.getUniqueId(), 0) >= every - 1;
    }
    /** One cut across the whole field instead of several into one body. The one in the crosshair takes all of it, everybody else a share. */
    private boolean row(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        double range = cast.value("range"), half = passive(source, "sukuna_dismantle_row", "width", 8) / 2;
        LivingEntity aimed = targeting.aim(source, range);
        Vector way = (aimed == null ? eye.getDirection() : Targeting.chest(aimed).toVector().subtract(eye.toVector())).normalize();
        double length = targeting.reach(eye, way, range);
        if (aimed == null && across(source, eye, way, 0, length, half).isEmpty()) return noTarget(source);
        show(cast, eye, way, new SukunaVfx.Row(length, half));
        int lines = (int) passive(source, "sukuna_dismantle_row", "lines", 1) + extra(source);
        Set<LivingEntity> cut = new HashSet<>();
        every(cast, 1, 1, (int) Math.ceil((length - SukunaVfx.Row.START) / SukunaVfx.Row.SPEED) + 1, i -> {
            double head = SukunaVfx.Row.START + (i + 1) * SukunaVfx.Row.SPEED;
            for (LivingEntity body : across(source, eye, way, i == 0 ? 0 : head - SukunaVfx.Row.SPEED, Math.min(head, length + .5), half))
                if (cut.add(body)) slash(cast, body, lines, cast.power() * (body == aimed || aimed == null && cut.size() == 1 ? 1 : SECONDARY), .15);
        });
        return true;
    }
    /** Enemies a wide level cut meets between two distances of its way, if the thrower can see them. */
    private List<LivingEntity> across(Player source, Location eye, Vector way, double from, double to, double half) {
        VfxMath.Frame frame = VfxMath.Frame.facing(v(eye), v(way), 0);
        return targeting.around(source, source.getLocation(), to + 1, to + 2).stream().filter(body -> {
            V at = frame.local(v(Targeting.chest(body)));
            double thick = body.getWidth() / 2;
            return at.z() + thick > from && at.z() - thick <= to && Math.abs(at.x()) <= half + thick && Math.abs(at.y()) <= body.getHeight() * .55 + .4;
        }).toList();
    }
    /** A scratch now, and the rest of k behind new lines. */
    private void slash(Cast cast, LivingEntity body, int lines, double k, double scratch) { hit(cast, body, k * scratch); lay(cast, body, lines, k * (1 - scratch)); }
    private boolean throwCuts(Cast cast) {
        LivingEntity body = targeting.aim(cast.source, cast.value("range"));
        if (body == null) return noTarget(cast.source);
        Location eye = cast.source.getEyeLocation();
        Vector way = Targeting.chest(body).toVector().subtract(eye.toVector());
        int times = cast.count("cuts"), flight = SukunaVfx.Dismantle.flight(way.length()), more = extra(cast.source);
        show(cast, eye, way, new SukunaVfx.Dismantle(way.length(), times));
        double k = cast.power() / times;
        for (int i = 0; i < times; i++) {
            int lines = i == 0 ? 1 + more : 1;
            later(cast, 1 + flight + i * SukunaVfx.Dismantle.GAP, () -> slash(cast, body, lines, k, .15));
        }
        return true;
    }
    private boolean cleave(Cast cast) {
        LivingEntity body = targeting.aim(cast.source, cast.value("range"));
        if (body == null) return noTarget(cast.source);
        int most = cast.count("most"), lines = Math.min(most, cast.count("lines") + asks(body)), more = extra(cast.source);
        Vector way = body.getLocation().toVector().subtract(cast.origin.toVector()).setY(0);
        Anchor board = follow(cast, body, 0);
        show(cast, body.getLocation(), way.lengthSquared() < .01 ? Targeting.flat(cast.source) : way, new SukunaVfx.Cleave(board, lines, body.getWidth(), body.getHeight()));
        later(cast, 1 + SukunaVfx.Cleave.CUT, () -> {
            board.end();
            hit(cast, body, cast.power() * .3);
            lay(cast, body, lines + more, cast.power() * .7 * lines / most);
        });
        return cutting(cast);
    }
    /** How much more of the knife a body asks for: one line for each quarter of its health that is gone, two for its size. */
    private int asks(LivingEntity body) {
        double lost = 1 - body.getHealth() / Math.max(1, body.getMaxHealth());
        return (int) (lost * 4) + (controls.boss(body) || body.getHeight() >= 2.6 || body.getWidth() >= 1.3 ? 2 : 0);
    }
    private boolean pierce(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        Location from = cast.origin.clone().add(0, SukunaVfx.Pierce.HEIGHT, 0);
        double length = targeting.reach(from, way, cast.value("range"));
        if (length < 2) return refuse(source, "前面被擋住了。");
        List<V> floor = new ArrayList<>();
        var frame = VfxMath.Frame.facing(v(cast.origin), v(way), 0);
        for (double d = SukunaVfx.Pierce.START; d + 1 <= length; d += SukunaVfx.Pierce.SLAB) {
            Location step = targeting.ground(along(cast.origin, way, d + 1), 1, 3);
            if (step != null) floor.add(frame.local(v(step)));
        }
        int seam = cast.ticks("seam"), steps = (int) Math.ceil(length / SukunaVfx.Pierce.SPEED);
        show(cast, cast.origin, way, new SukunaVfx.Pierce(length, floor, seam));
        Set<LivingEntity> cut = new LinkedHashSet<>();
        int more = extra(source);
        // The edge takes a few ticks to fly its way and cuts whoever stands there when it passes.
        every(cast, 1 + SukunaVfx.Pierce.DRAW, 1, steps, i -> {
            double begin = i * SukunaVfx.Pierce.SPEED;
            for (LivingEntity body : targeting.along(source, along(from, way, begin), way, Math.min(SukunaVfx.Pierce.SPEED, length - begin), SukunaVfx.Pierce.HALF)) {
                if (cut.contains(body) || !targeting.clear(nearest(from, way, length, body), Targeting.chest(body))) continue;
                double k = cast.power() * share(cut.size());
                cut.add(body);
                hit(cast, body, k * .25); lay(cast, body, cast.count("lines") + more, k * .65);
            }
        });
        Set<LivingEntity> stepped = new HashSet<>();
        Location low = cast.origin.clone().add(0, .4, 0);
        every(cast, 1 + SukunaVfx.Pierce.DRAW + steps + 10, 4, Math.max(1, (seam - 10) / 4), i -> {
            for (LivingEntity body : targeting.along(source, low, way, length, .4)) if (stepped.add(body)) lay(cast, body, 1, cast.power() * .1 * share(stepped.size() - 1));
        });
        return cutting(cast);
    }
    private static Location along(Location from, Vector way, double distance) { return from.clone().add(way.clone().multiply(distance)); }
    /** The point of a line that is closest to a body. */
    private static Location nearest(Location from, Vector way, double length, LivingEntity body) {
        return along(from, way, Math.clamp(body.getLocation().toVector().subtract(from.toVector()).dot(way), 0, length));
    }
    private boolean dash(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        Set<LivingEntity> passed = new LinkedHashSet<>();
        Anchor runner = follow(cast, source, 0);
        int more = extra(source);
        boolean moved = rush(cast, way, cast.value("distance"), 4, at -> passed.addAll(targeting.around(source, at, 1.5, 2)), () -> {
            runner.end();
            Location stop = source.getLocation();
            passed.addAll(targeting.around(source, stop, 1.5, 2));
            // Nothing is to be seen until the runner has stood still for a moment.
            later(cast, SukunaVfx.Reveal.PAUSE, () -> reveal(cast, way, stop, List.copyOf(passed), more));
        });
        if (!moved) { runner.end(); return refuse(source, "前面被擋住了。"); }
        show(cast, cast.origin, way, new SukunaVfx.Streak(runner));
        return cutting(cast);
    }
    private void reveal(Cast cast, Vector way, Location stop, List<LivingEntity> passed, int more) {
        var frame = VfxMath.Frame.facing(v(cast.origin), v(way), 0);
        List<V> met = passed.stream().filter(body -> targeting.enemy(cast.source, body)).map(body -> frame.local(v(Targeting.chest(body)))).toList();
        show(cast, cast.origin, way, new SukunaVfx.Reveal(Math.max(1, frame.local(v(stop)).z()), met));
        for (int i = 0; i < passed.size(); i++) {
            hit(cast, passed.get(i), cast.power() * .2 * share(i));
            lay(cast, passed.get(i), cast.count("lines") + more, cast.power() * .8 * share(i));
        }
    }
    /** The next blow is cut out of the air. When none comes, the blade falls by itself. */
    private boolean parry(Cast cast) {
        Player source = cast.source;
        Stance old = stances.remove(source.getUniqueId());
        if (old != null) old.body.end();
        Stance stance = new Stance(cast, follow(cast, source, 0));
        stances.put(source.getUniqueId(), stance);
        int window = cast.ticks("window");
        aim(stance);
        show(cast, cast.origin, Targeting.flat(source), new SukunaVfx.Stance(stance.body, window));
        every(cast, 1, 1, window, i -> { if (stance.struck == null) aim(stance); });
        later(cast, window, () -> { if (stances.remove(source.getUniqueId(), stance)) { stance.body.end(); sweep(cast); } });
        return cutting(cast);
    }
    private static void aim(Stance stance) {
        stance.body.turn(v(Targeting.flat(stance.cast.source)));
        stance.body.value = Math.toRadians(stance.cast.source.getEyeLocation().getPitch());
    }
    private void sweep(Cast cast) {
        Player source = cast.source;
        int lines = cast.count("sweep"), more = extra(source);
        Vector way = Targeting.flat(source);
        show(cast, source.getLocation(), way, new SukunaVfx.Sweep());
        List<LivingEntity> met = targeting.cone(source, source.getEyeLocation(), way, SukunaVfx.Sweep.REACH, 130);
        for (int i = 0; i < met.size(); i++) {
            double k = cast.power() * .5 * share(i);
            hit(cast, met.get(i), k * .25); lay(cast, met.get(i), lines + more, k * .75);
        }
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Stance stance = stances.get(victim.getUniqueId());
        if (stance == null || attacker == null || event.isCancelled() || event.getDamage() <= 0 || lingering(event, attacker) || !alive(stance.cast)) return;
        boolean first = stance.struck == null;
        if (!first && (stance.struck != attacker || stance.at != now())) return;
        Projectile missile = event instanceof EntityDamageByEntityEvent blow && blow.getDamager() instanceof Projectile shot ? shot : null;
        if (controls.boss(attacker)) TalentMitigation.reduce(event, stance.cast.value("guard")); else avert(event);
        if (missile != null && catchable(missile)) missile.remove();
        if (!first) return;
        stance.struck = attacker; stance.at = now();
        // Not inside the blow that is being counted at this moment.
        later(stance.cast, 1, () -> answer(stance, attacker, missile != null || plugin.getMonsterCombat() != null && plugin.getMonsterCombat().thrown()));
    }
    private void answer(Stance stance, LivingEntity attacker, boolean missile) {
        Cast cast = stance.cast; Player source = cast.source;
        stances.remove(source.getUniqueId(), stance);
        // The blade stays where it met the blow, and the picture with it.
        stance.body.phase = 1;
        later(cast, SukunaVfx.Parried.STILL, stance.body::end);
        hasten(source, cast.skill, cast.value("back"));
        Location chest = source.getLocation().add(0, SukunaVfx.Parried.HEIGHT, 0);
        Vector way = Targeting.chest(attacker).toVector().subtract(chest.toVector());
        double distance = way.length();
        if (distance < .3) way = Targeting.flat(source);
        stance.body.turn(v(way.clone().setY(0)));
        boolean near = distance <= cast.value("reach") && targeting.enemy(source, attacker);
        show(cast, chest, way, new SukunaVfx.Parried(distance, near ? cast.count("cuts") : 0, missile));
        if (!near) return;
        hit(cast, attacker, cast.power() * .25);
        lay(cast, attacker, cast.count("cuts") + extra(source), cast.power() * .75);
    }
    private boolean flame(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        double height = eye.getY() - cast.origin.getY();
        Anchor hand = follow(cast, source, height);
        hand.move(v(eye)).turn(v(eye.getDirection()));
        show(cast, cast.origin, eye.getDirection(), new SukunaVfx.Nock(hand));
        // It follows the crosshair until it is fully drawn; only then does it fly. No line opens by itself before it lands.
        long begun = now();
        every(cast, 1, 1, SukunaVfx.Nock.DRAW, i -> { if (hand.ended()) return; hand.turn(v(source.getEyeLocation().getDirection())); hold(source); });
        later(cast, 1 + SukunaVfx.Nock.DRAW, () -> { if (hand.ended()) return; hand.end(); loose(cast, 1); });
        if (knows(source, "sukuna_flame_quick")) again(cast, SukunaVfx.Nock.DRAW, () -> {
            double least = passive(source, "sukuna_flame_quick", "least", 1);
            hand.end(); loose(cast, least + (1 - least) * Math.min(1, (now() - begun) / (double) SukunaVfx.Nock.DRAW));
        });
        return true;
    }
    /** Drawn is the share of its fire that the arrow has gathered. */
    private void loose(Cast cast, double drawn) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection();
        double range = cast.value("range");
        LivingEntity goal = targeting.aim(source, range);
        Location end = goal == null ? along(eye, look, targeting.reach(eye, look, range)) : Targeting.chest(goal);
        Vector way = end.toVector().subtract(eye.toVector());
        if (way.lengthSquared() < .25) way = look;
        Vector speed = way.clone().normalize().multiply(SukunaVfx.Arrow.SPEED);
        Shot shot = shoot(cast, eye.clone().add(0, -.25, 0), speed).thickness(.45).life((int) Math.ceil(range / SukunaVfx.Arrow.SPEED))
                .onHit((arrow, met) -> { strike(cast, Targeting.chest(met), arrow.velocity(), drawn); return true; })
                .onWall(at -> strike(cast, at, speed, drawn)).onEnd(at -> strike(cast, at, speed, drawn));
        if (goal != null) shot.homing(goal, .1);
        launch(shot, new SukunaVfx.Arrow(shot.anchor));
    }
    /** The arrow has landed: fire breaks out of every line near it. */
    private void strike(Cast cast, Location at, Vector way, double drawn) {
        double radius = cast.value("radius"), k = cast.power() * drawn;
        // A step back, or a wall would stand between the fire and everybody.
        Location heart = at.clone().subtract(way.clone().normalize().multiply(.3)), floor = targeting.ground(heart, 1, 3);
        if (floor == null) floor = heart;
        Vector flat = way.clone().setY(0);
        show(cast, floor, flat.lengthSquared() < .01 ? Targeting.flat(cast.source) : flat, new SukunaVfx.Blaze(radius, (int) Math.round(12 * drawn)));
        open(cast, targeting.around(cast.source, floor, radius, radius), true, (index, lines) -> k * share(index) * (.6 + .4 * Math.min(lines, FULL) / FULL));
    }
    private boolean reverse(Cast cast) {
        Player source = cast.source;
        Player patient = knows(source, "sukuna_reverse_out") ? targeting.aimAlly(source, passive(source, "sukuna_reverse_out", "range", 0)) : source;
        double lost = 1 - patient.getHealth() / Math.max(1, patient.getMaxHealth()), share = cast.value("heal") + cast.value("low") * lost;
        controls.cleanse(patient);
        for (var effect : patient.getActivePotionEffects()) if (effect.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL) patient.removePotionEffect(effect.getType());
        patient.setFireTicks(0);
        Anchor body = follow(cast, patient, 0);
        show(cast, patient.getLocation(), Targeting.flat(patient), new SukunaVfx.Reverse(body));
        if (patient != source) show(cast, cast.origin, new Vector(0, 0, 1), new SukunaVfx.Stitch(v(patient.getLocation()).sub(v(cast.origin))));
        later(cast, SukunaVfx.Reverse.CLOSED, () -> {
            if (patient == source) { heal(cast, source, share); return; }
            if (targeting.ally(source, patient)) heal(cast, patient, share);
            heal(cast, source, share * passive(source, "sukuna_reverse_out", "back", 0));
        });
        mending.put(source.getUniqueId(), new Mending(cast, patient, now() + cast.ticks("window")));
        return true;
    }

    /** Everybody who is cut comes along, as far as the cuts are many. Without any cut only the one in the crosshair. */
    private boolean beckon(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range");
        List<LivingEntity> bodies = new ArrayList<>(targeting.around(source, source.getLocation(), range, 8));
        bodies.removeIf(body -> lines(source, body) == 0);
        LivingEntity aimed = targeting.aim(source, range);
        if (bodies.isEmpty()) { if (aimed == null) return noTarget(source); bodies.add(aimed); }
        // When there are too many, those stay behind that carry the fewest.
        bodies.sort(Comparator.comparingInt(body -> body == aimed ? -FULL - 1 : -lines(source, body)));
        List<LivingEntity> caught = List.copyOf(bodies.subList(0, Math.min(bodies.size(), cast.count("most"))));
        Anchor self = follow(cast, source, 0);
        self.turn(v(Targeting.flat(source)));
        show(cast, cast.origin, Targeting.flat(source), new BeckonVfx(self, caught.stream().map(body -> new BeckonVfx.Catch(follow(cast, body, 0), body.getWidth(), body.getHeight(), lines(source, body), body.getUniqueId().getLeastSignificantBits())).toList()));
        // The threads must still have something to hold on to when they pull.
        hold(source);
        every(cast, 1, 1, BeckonVfx.YANK + BeckonVfx.PULL, i -> self.turn(v(Targeting.flat(source))));
        int more = extra(source);
        for (int i = 0; i < caught.size(); i++) {
            LivingEntity body = caught.get(i);
            double k = cast.power() * share(i);
            later(cast, 1 + BeckonVfx.YANK, () -> {
                if (!targeting.enemy(source, body)) return;
                int held = lines(source, body);
                slash(cast, body, cast.count("lines") + more, k, .3);
                if (!body.isDead()) pull(cast, body, controls.boss(body) ? STEP : held == 0 ? cast.value("alone") : held * cast.value("per"));
            });
        }
        return cutting(cast);
    }
    /** Drags a body over the ground toward the caster, and lets it go in front of him. What stops it is climbed, if it is a step and no wall. */
    private void pull(Cast cast, LivingEntity body, double distance) {
        double[] left = {distance}, asked = {0}, climb = {Math.max(0, cast.source.getLocation().getY() - body.getLocation().getY()) + BLOCK};
        Location[] before = {body.getLocation()};
        boolean boss = controls.boss(body);
        every(cast, 1, 1, BeckonVfx.PULL + 1, i -> {
            if (!targeting.enemy(cast.source, body)) return;
            Location here = body.getLocation();
            double moved = Math.hypot(here.getX() - before[0].getX(), here.getZ() - before[0].getZ());
            boolean stuck = !boss && moved < asked[0] * .8;
            left[0] -= Math.min(moved, asked[0]); before[0] = here;
            Vector way = cast.source.getLocation().toVector().subtract(here.toVector()).setY(0);
            double most = Math.min(left[0], way.length() - BEFORE - body.getWidth() / 2), step = i == BeckonVfx.PULL || most <= 0 ? 0 : most / (BeckonVfx.PULL - i);
            asked[0] = step;
            double hop = stuck && step > 0 && climb[0] >= BLOCK ? Math.clamp(cast.source.getLocation().getY() - here.getY() + .05, BLOCK, 2 * BLOCK) : 0;
            climb[0] -= hop;
            // A throw reaches bosses with a fifth of its strength. A little lift at the start takes the others over a doorstep.
            Vector speed = step == 0 ? new Vector() : way.normalize().multiply(step * (boss ? 5 : 1));
            controls.push(body, speed.setY(hop > 0 ? hop : i == 0 && !boss ? .2 : Math.min(0, body.getVelocity().getY())));
        });
    }

    /** A line that walks along. It answers by itself; its maker only decides where it goes. */
    private boolean circle(Cast cast) {
        Player source = cast.source;
        Circle circle = new Circle(cast, floor(source), now()), old = circles.put(source.getUniqueId(), circle);
        if (old != null) old.end();
        int ticks = cast.ticks("duration");
        speed(cast, source, -cast.value("slow"), ticks);
        show(cast, circle.at(), new Vector(0, 0, 1), new CircleVfx(circle.middle, circle.radius, ticks, circle.scene));
        return cutting(cast);
    }
    /** Where the line lies: on the ground, also while its maker jumps. */
    private Location floor(Player source) {
        Location ground = targeting.ground(source.getLocation(), 0, 2);
        return ground == null ? source.getLocation() : ground;
    }
    private void watch(Circle circle) {
        Player source = circle.cast.source;
        circle.move(floor(source));
        if (!circle.closed(now())) return;
        for (LivingEntity body : circle.crossed(targeting.around(source, circle.at(), circle.radius + 2, 3))) answer(circle, body);
    }
    private void answer(Circle circle, LivingEntity body) {
        int place = circle.answer(body, now());
        if (place < 0) return;
        Cast cast = circle.cast;
        circle.scene.touch(v(Targeting.chest(body)).sub(v(circle.at())));
        slash(cast, body, cast.count("lines") + extra(cast.source), cast.power() * share(place) / cast.count("times"), .2);
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        Circle circle = circles.get(victim.getUniqueId());
        if (circle != null && alive(circle.cast) && circle.closed(now()) && targeting.enemy(victim, attacker) && circle.holds(attacker)) answer(circle, attacker);
    }

    /** The first press draws the fist back. The second one is judged by how close it comes to the moment when the sparks meet. */
    private boolean flash(Cast cast) {
        Player source = cast.source;
        LivingEntity body = targeting.aim(source, cast.value("range"));
        if (body == null) return noTarget(source);
        int window = cast.ticks(focused(source) > 0 ? "wide" : "window"), delay = Math.clamp(source.getPing() / 50, 0, LATEST), last = FlashVfx.BEAT + delay + window;
        long begun = now();
        Anchor goal = follow(cast, body, body.getHeight() * .55).move(v(Targeting.chest(body)));
        face(goal, source, body);
        show(cast, body.getLocation(), source.getLocation().toVector().subtract(body.getLocation().toVector()).setY(0), new FlashVfx.Sign(goal, body.getWidth(), last));
        every(cast, 1, 1, last, i -> { if (!goal.ended()) face(goal, source, body); });
        // Wounds that open now would cover the sign.
        hold(source);
        again(cast, last + 1, () -> { goal.phase = 1; goal.end(); punch(cast, body, Math.abs(now() - begun - delay - FlashVfx.BEAT) <= window); });
        later(cast, last + 1, () -> { if (goal.phase == 0) { goal.phase = 1; goal.end(); punch(cast, body, false); } });
        return cutting(cast);
    }
    private static void face(Anchor goal, Player source, LivingEntity body) {
        V way = v(source.getEyeLocation()).sub(v(Targeting.chest(body)));
        goal.value = way.length(); goal.turn(way);
    }
    /** Ticks for which the last blow on the beat still helps. */
    private long focused(Player source) { return Math.max(0, focus.getOrDefault(source.getUniqueId(), 0L) - now()); }
    private void punch(Cast cast, LivingEntity aimed, boolean met) {
        Player source = cast.source;
        double range = cast.value("range");
        boolean there = targeting.enemy(source, aimed) && source.getLocation().distance(aimed.getLocation()) <= range + 1.5 && targeting.clear(source.getEyeLocation(), Targeting.chest(aimed));
        LivingEntity body = there ? aimed : targeting.aim(source, range);
        if (met) focus.put(source.getUniqueId(), now() + cast.ticks("focus"));
        Location chest = body == null ? along(source.getEyeLocation(), source.getEyeLocation().getDirection(), 2) : Targeting.chest(body);
        Vector way = chest.toVector().subtract(source.getEyeLocation().toVector());
        show(cast, chest, way.lengthSquared() < .01 ? Targeting.flat(source) : way, met && body != null ? new FlashVfx.Struck(body.getWidth(), body.getHeight()) : new FlashVfx.Missed());
        if (body == null) return;
        if (!met) { hit(cast, body, cast.power() * cast.value("miss")); return; }
        slash(cast, body, cast.count("cuts") + extra(source), cast.power(), .35);
        // He stands still for as long as the picture does.
        later(cast, FlashVfx.Struck.LINGER + 1, () -> shove(cast, body, source.getLocation(), 1, .3));
    }

    // ---- the domain

    private boolean shrine(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        Vector facing = Targeting.flat(source);
        Domain domain = new Domain(cast, at, facing);
        if (!domain.level(source)) return refuse(source, "落點太高或太低，門關不起來。");
        int ticks = cast.ticks("duration"), pace = Math.max(1, (ticks - ShrineVfx.RISE - ShrineVfx.STILL) / domain.total);
        Location rear = targeting.ground(along(at, facing, domain.radius + ShrineVfx.REAR), 4, 6);
        double lift = rear == null ? 0 : rear.getY() - at.getY();
        Domain old = domains.remove(source.getUniqueId());
        if (old != null) old.scene.gone = true;
        domain.mode = enter(cast, ticks).each(age -> keep(domain, age, pace)).onEnd(end -> finish(domain, end, facing, lift));
        domains.put(source.getUniqueId(), domain);
        domain.scene.eye = domain.frame.local(v(source.getEyeLocation()));
        show(cast, at, facing, new ShrineVfx.Shrine(domain.radius, lift, ticks, domain.scene));
        show(cast, at, facing, new ShrineVfx.Shell(domain.radius, ticks, domain.scene, true));
        return true;
    }
    private void keep(Domain domain, int age, int pace) {
        Player source = domain.cast.source;
        domain.scene.eye = domain.frame.local(v(source.getEyeLocation()));
        if (domain.far(source) > domain.radius + .3 || !domain.level(source)) { domain.mode.stop(); return; }
        if (age < ShrineVfx.SHUT) return;
        if (age == ShrineVfx.SHUT || age % 4 == 0) for (LivingEntity body : targeting.around(source, domain.at, domain.radius + 1.5, HEIGHT)) {
            if (domain.inside.contains(body)) continue;
            // Whoever stands there when it closes is caught, and so is whoever turns up in the middle of it later.
            if (domain.far(body) <= domain.radius - (age == ShrineVfx.SHUT ? 0 : DEEP)) domain.inside.add(body);
            else if (domain.far(body) <= domain.radius + .4 + Math.min(.8, body.getWidth() / 2) && decides(domain, body)) push(domain, body, 1, .3);
        }
        for (LivingEntity body : List.copyOf(domain.inside)) {
            if (body.isDead()) continue;
            if (age % 4 == 0 && lines(source, body) > 0) sleep(source, body);
            double over = domain.far(body) + Math.min(.8, body.getWidth() / 2) - domain.radius;
            boolean mine = decides(domain, body);
            if (!targeting.enemy(source, body) || !domain.level(body) || over > (!mine ? .5 : controls.boss(body) ? OUT_BOSS : OUT)) domain.inside.remove(body);
            else if (over > -.35 && mine) push(domain, body, -1, .3 + .3 * Math.max(0, over));
        }
        int step = age - ShrineVfx.RISE;
        if (step == 0) again(domain.cast, domain.mode.left(), domain.mode::stop);
        if (step >= 0 && step % pace == 0 && domain.made < domain.total) cut(domain);
    }
    /** Of several domains only one moves a body: the oldest that holds it, or else the oldest at whose border it stands. */
    private boolean decides(Domain domain, LivingEntity body) {
        for (Domain each : domains.values()) if (each.inside.contains(body)) return each == domain;
        for (Domain each : domains.values()) if (each.mode.age() >= ShrineVfx.SHUT && each.at.getWorld().equals(body.getWorld()) && each.far(body) <= each.radius + 2) return each == domain;
        return true;
    }
    /** Off the border, outward or inward, and with a pause between two pushes, so that a body can still walk by itself. */
    private void push(Domain domain, LivingEntity body, int side, double strength) {
        boolean boss = controls.boss(body);
        long last = domain.pushed.getOrDefault(body.getUniqueId(), -100L);
        if (now() - last < (boss ? 5 : strength > .45 ? 1 : 3)) return;
        domain.pushed.put(body.getUniqueId(), now());
        // A throw reaches bosses with a fifth of its strength.
        shove(domain.cast, body, domain.at, side * Math.min(1.1, strength) * (boss ? 5 : 1), 0);
        controls.slow(domain.cast.source, body, .5, 10);
        if (now() - domain.heard.getOrDefault(body.getUniqueId(), -100L) < 16) return;
        domain.heard.put(body.getUniqueId(), now());
        domain.scene.touch(domain.frame.local(v(body.getLocation())));
    }
    private void cut(Domain domain) {
        List<LivingEntity> bodies = domain.caught();
        domain.made++;
        domain.scene.cut(bodies.stream().map(body -> domain.frame.local(v(Targeting.chest(body)))).toList());
        double k = domain.cast.power() * domain.share(Math.max(1, bodies.size())) / domain.total;
        for (LivingEntity body : bodies) { hit(domain.cast, body, k * SCRATCH); hide(domain, body, k * (1 - SCRATCH - LAST)); }
    }
    private void hide(Domain domain, LivingEntity body, double k) {
        if (k <= 0 || !targeting.enemy(domain.cast.source, body)) return;
        lay(domain.cast, body, 1, k);
        domain.hidden.merge(body.getUniqueId(), k, Double::sum);
    }
    /** What slept in a dead body goes to the others inside, but nobody gets more than if they had been alone from the start. */
    private void inherit(Domain domain, LivingEntity corpse) {
        Double left = domain.hidden.remove(corpse.getUniqueId());
        List<LivingEntity> heirs = domain.caught();
        if (left == null || heirs.isEmpty() || !alive(domain.cast)) return;
        double most = domain.cast.power() * (1 - SCRATCH - LAST) * domain.made / domain.total;
        for (LivingEntity heir : heirs) hide(domain, heir, Math.min(left / heirs.size(), most - domain.hidden.getOrDefault(heir.getUniqueId(), 0.0)));
        Location heart = Targeting.chest(corpse);
        show(domain.cast, heart, new Vector(0, 0, 1), new SukunaVfx.Spread(heirs.stream().limit(6).map(body -> v(Targeting.chest(body)).sub(v(heart))).toList()));
    }
    private void finish(Domain domain, Mode.End end, Vector facing, double lift) {
        Cast cast = domain.cast; Player source = cast.source;
        close(cast);
        if (end == Mode.End.BROKEN) {
            domain.scene.gone = true;
            domains.remove(source.getUniqueId(), domain);
            // The bodies are left as if nothing had happened.
            cuts.targets(source).forEach(body -> take(source, body));
            return;
        }
        domain.scene.over = true;
        show(cast, domain.at, facing, new ShrineVfx.Verdict(domain.radius, lift));
        // One moment of silence after the last cut, then the bodies and the shrine come apart together.
        later(cast, ShrineVfx.PART, () -> {
            List<LivingEntity> caught = domain.caught(), bodies = new ArrayList<>(caught);
            domains.remove(source.getUniqueId(), domain);
            double k = caught.isEmpty() ? 0 : cast.power() * LAST * domain.share(caught.size()) * domain.made / domain.total;
            for (LivingEntity escaped : cuts.targets(source)) if (!caught.contains(escaped)) bodies.add(escaped);
            open(cast, bodies, false, (index, lines) -> index < caught.size() ? k : 0);
        });
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        int every = (int) passive(source, "sukuna_edge", "every", 0);
        boolean twice = every > 0 && rhythm.merge(source.getUniqueId(), 1, (a, b) -> (a + b) % every) == 0;
        lay(proc(source, null), target, (twice ? 2 : 1) + extra(source), TOUCH);
    }
    /** The deepest wound decides when everything opens, so that is the one to watch. */
    @Override public String gauge(Player player) {
        StringJoiner parts = new StringJoiner(" ");
        String wounds = wounds(player);
        if (wounds != null) parts.add(wounds);
        Circle circle = circles.get(player.getUniqueId());
        if (circle != null) parts.add("§f領域 " + (circle.left(now()) + 19) / 20);
        if (focused(player) > 0) parts.add("§4黑閃 " + (focused(player) + 19) / 20);
        if (wideNext(player)) parts.add("§f下一刀橫解");
        return parts.length() == 0 ? null : parts.toString();
    }
    private String wounds(Player player) {
        Domain domain = domains.get(player.getUniqueId());
        if (domain != null) return domain.mode.bar("§c御廚子") + " §f" + domain.made + "/" + domain.total + " 刀 ×" + domain.caught().size();
        int most = 0, bodies = 0;
        for (Wound wound : wounds.getOrDefault(player.getUniqueId(), Map.of()).values()) { most = Math.max(most, wound.lines); bodies++; }
        return most == 0 ? null : (most >= FULL ? "§f切口 " : "§c切口 ") + most + "/" + FULL + (bodies > 1 ? " ×" + bodies : "");
    }
    @Override protected void onTick(long now) {
        if (!ripe.isEmpty()) {
            Map<Player, List<LivingEntity>> due = new LinkedHashMap<>(ripe);
            ripe.clear();
            due.forEach((source, bodies) -> {
                // The first body whose time is up takes all others of this caster with it.
                for (LivingEntity other : cuts.targets(source)) if (!bodies.contains(other)) bodies.add(other);
                open(proc(source, null), bodies, false, (index, lines) -> 0);
            });
        }
        for (Circle circle : List.copyOf(circles.values())) {
            if (circle.left(now) > 0 && alive(circle.cast)) { watch(circle); continue; }
            circle.end(); circles.remove(circle.cast.source.getUniqueId(), circle);
        }
        if (now % 100 == 0) { focus.values().removeIf(until -> until <= now); mending.values().removeIf(own -> own.until <= now); wounds.values().removeIf(Map::isEmpty); }
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        wounds.remove(id); mending.remove(id); rhythm.remove(id); ripe.remove(player); stances.remove(id); thrown.remove(id); focus.remove(id);
        Circle circle = circles.remove(id);
        if (circle != null) circle.end();
        Domain domain = domains.remove(id);
        if (domain != null) domain.scene.gone = true;
    }
    @Override protected void onForget(LivingEntity target) {
        for (Domain domain : List.copyOf(domains.values())) if (domain.inside.remove(target) && target.isDead()) inherit(domain, target);
        wounds.values().forEach(own -> own.remove(target.getUniqueId()));
    }
    @Override protected void onClear() { wounds.clear(); mending.clear(); rhythm.clear(); ripe.clear(); stances.clear(); thrown.clear(); focus.clear(); circles.values().forEach(Circle::end); circles.clear(); domains.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO);
        return switch (skill) {
            case "sukuna_dismantle" -> {
                V feet = new V(0, -1.62, 9), chest = new V(0, -.6, 9);
                yield new Preview(Timeline.of(66).add(0, new SukunaVfx.Dismantle(chest.length(), 3), V.ZERO, chest)
                        .add(0, new SukunaVfx.Dummy(66, 33, 3, 6, 9), feet).add(33, opening(feet, 3, false)), Stand.EYES);
            }
            case "sukuna_cleave" -> {
                V feet = new V(0, 0, 2.8);
                yield new Preview(Timeline.of(66).add(0, new SukunaVfx.Cleave(a, 5, .6, 1.8), feet)
                        .add(0, new SukunaVfx.Dummy(66, 30, 6, 6, 6, 6, 6), feet).add(30, opening(feet, 5, false)), Stand.FEET);
            }
            case "sukuna_pierce" -> {
                List<V> floor = new ArrayList<>();
                for (double d = SukunaVfx.Pierce.START; d + 1 <= 14; d += SukunaVfx.Pierce.SLAB) floor.add(new V(0, 0, d + 1));
                V near = new V(.5, 0, 5), far = new V(-.6, 0, 10);
                yield new Preview(Timeline.of(90).add(0, new SukunaVfx.Pierce(14, floor, 40))
                        .add(0, new SukunaVfx.Dummy(90, 34, 8, 8), near).add(0, new SukunaVfx.Dummy(90, 34, 10, 10), far).add(34, opening(near, 2, false)).add(34, opening(far, 2, false)), Stand.FEET);
            }
            case "sukuna_rush" -> {
                V near = new V(.8, 0, 2.6), far = new V(-.7, 0, 5.2);
                int shown = 5 + SukunaVfx.Reveal.PAUSE;
                yield new Preview(Timeline.of(74).each(t -> { if (t <= 4) a.move(new V(0, 0, t * 2)); else a.end(); })
                        .add(0, new SukunaVfx.Streak(a)).add(shown, new SukunaVfx.Reveal(8, List.of(near.add(new V(0, 1, 0)), far.add(new V(0, 1, 0)))))
                        .add(0, new SukunaVfx.Dummy(74, 36, shown, shown, shown), near).add(0, new SukunaVfx.Dummy(74, 36, shown, shown, shown), far)
                        .add(36, opening(near, 3, false)).add(36, opening(far, 3, false)), Stand.FEET);
            }
            case "sukuna_parry" -> {
                V feet = new V(0, 0, 4), chest = new V(0, SukunaVfx.Parried.HEIGHT, 0);
                int blow = 16;
                a.turn(V.FORWARD);
                yield new Preview(Timeline.of(66).each(t -> { if (t == blow) a.phase = 1; if (t == blow + SukunaVfx.Parried.STILL) a.end(); })
                        .add(0, new SukunaVfx.Stance(a, 24)).add(blow, new SukunaVfx.Parried(4, 4, true), chest)
                        .add(0, new SukunaVfx.Dummy(66, blow + DORMANT, blow, blow, blow, blow), feet).add(blow + DORMANT, opening(feet, 4, false)), Stand.FEET);
            }
            case "sukuna_flame" -> {
                int landed = SukunaVfx.Nock.DRAW + 5;
                V hand = new V(0, 1.4, 0), goal = new V(0, 0, 11);
                Anchor arrow = new Anchor(hand);
                a.move(new V(0, 1.62, 0));
                yield new Preview(Timeline.of(landed + 40).each(t -> {
                    if (t >= SukunaVfx.Nock.DRAW) a.end();
                    arrow.move(hand.lerp(goal.add(new V(0, 1, 0)), Math.clamp((t - SukunaVfx.Nock.DRAW) / 5.0, 0, 1)));
                    if (t >= landed) arrow.end();
                }).add(0, new SukunaVfx.Nock(a)).add(SukunaVfx.Nock.DRAW, new SukunaVfx.Arrow(arrow), hand).add(landed, new SukunaVfx.Blaze(4, 8), goal)
                        .add(0, new SukunaVfx.Dummy(landed + 40, landed, 0, 0, 0, 0), goal).add(landed, new SukunaVfx.Opening(List.of(site(goal, 4)), true, 28), V.ZERO), Stand.FEET);
            }
            case "sukuna_reverse" -> {
                V feet = new V(1.5, 0, 5);
                yield new Preview(Timeline.of(64).add(0, new SukunaVfx.Reverse(a)).add(0, new SukunaVfx.Dummy(64, 24, 0, 0, 0, 0, 0), feet).add(24, opening(feet, 5, false))
                        .add(24, new SukunaVfx.Threads(List.of(site(feet, 5)), 5, V.ZERO)), Stand.FEET);
            }
            case "sukuna_shrine" -> {
                int last = ShrineVfx.RISE + 10 * 4 + ShrineVfx.STILL, apart = last + ShrineVfx.PART;
                ShrineVfx.Scene scene = new ShrineVfx.Scene();
                scene.eye = new V(0, 1.62, -6);
                yield new Preview(Timeline.of(apart + ShrineVfx.FALL).each(t -> { if (t >= ShrineVfx.RISE && t < last - ShrineVfx.STILL && t % 4 == ShrineVfx.RISE % 4) scene.cut(List.of(new V(0, 1, 0))); if (t == last) scene.over = true; })
                        .add(0, new ShrineVfx.Shrine(8, 0, last, scene)).add(0, new ShrineVfx.Shell(8, last, scene, false))
                        .add(0, new SukunaVfx.Dummy(apart + 30, apart, 26, 30, 34, 38, 42, 46, 50))
                        .add(last, new ShrineVfx.Verdict(8, 0)).add(apart, new SukunaVfx.Opening(List.of(site(V.ZERO, 7)), false, 9)), Stand.AHEAD);
            }
            case "sukuna_edge" -> new Preview(Timeline.of(100).add(0, new SukunaVfx.Dummy(100, 72, 0, 8, 16, 16, 24, 32, 32)).add(72, opening(V.ZERO, 7, false)), Stand.AHEAD);
            case "sukuna_spread" -> {
                List<V> near = List.of(new V(2.6, 0, .6), new V(-2.2, 0, 1.4), new V(.6, 0, 3));
                int passed = 10 + SukunaVfx.Spread.REACH;
                Timeline line = Timeline.of(76).add(0, new SukunaVfx.Dummy(76, 10, 0, 0, 0, 0, 0)).add(10, opening(V.ZERO, 5, false))
                        .add(10, new SukunaVfx.Spread(near), new V(0, 1, 0));
                for (V feet : near) line.add(0, new SukunaVfx.Dummy(76, passed + DORMANT, passed, passed, passed, passed), feet);
                yield new Preview(line.add(passed + DORMANT, new SukunaVfx.Opening(near.stream().map(feet -> site(feet, 4)).toList(), false, 45)), Stand.AHEAD);
            }
            default -> SukunaDemo.of(skill);
        };
    }
    static SukunaVfx.Site site(V feet, int lines) { return new SukunaVfx.Site(feet, SukunaVfx.BACK, .6, 1.8, lines, SukunaVfx.Dummy.SEED); }
    /** One dummy's lines opening, inside a timeline whose part already stands at its feet. */
    static VfxRuntime.Effect opening(V feet, int lines, boolean burning) { return new SukunaVfx.Opening(List.of(site(feet, lines)), burning, 30); }
}
