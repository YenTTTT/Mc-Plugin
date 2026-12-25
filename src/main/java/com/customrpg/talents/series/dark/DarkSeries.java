package com.customrpg.talents.series.dark;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Predicate;

/**
 * Dark is a tailor. It sews the shadows of its enemies to one thread; whatever its skills do to one of them, the
 * others feel as well. Most skills sew, some move people about on the thread, and some tear it out again.
 */
public final class DarkSeries extends SeriesRuntime {
    /** The numbers of the signature. They are also written in the signature text of dark.yml. */
    private static final int SEAMS = 6, SEAM_TICKS = 160;
    private static final double PASSED = .30;
    /** Shadows of the fallen that count, and how far from its owner a thread snaps. */
    private static final int STAYING = 3;
    private static final double THREAD = 28;
    /** How the power of a skill is divided over its parts. */
    private static final double NEEDLE = .42, RUN = .6, DROP = .4, BEAT = .07;
    private static final int CROSSINGS = 3;
    /** Effects with many anchors are drawn along the axes of the world. */
    private static final Vector WORLD = new Vector(0, 0, 1);

    /** Who performs a skill and from where: the caster, or the echo that repeats it more weakly. */
    private record Act(Cast cast, Location feet, Location eye, Vector facing, LivingEntity goal, Location mark, double share, boolean echo) {
        double power() { return cast.power() * share; }
    }
    private static final class Echo { int left; boolean used; Echo(int left) { this.left = left; } }
    private static final class Shade { Location at; boolean stopped; Shade(Location at) { this.at = at; } }
    private static final class Veil {
        static final class Visit { double side; int hits; long next; }
        final Vector across, along; final double half, power; final List<Double> touches = new ArrayList<>(); final Map<LivingEntity, Visit> visits = new HashMap<>(); boolean hung;
        Veil(Vector across, double half, double power) { this.across = across; along = new Vector(across.getZ(), 0, -across.getX()); this.half = half; this.power = power; }
    }
    private record Guard(Cast cast, Anchor anchor, long until) {}

    private final Map<UUID, Web> webs = new HashMap<>();
    private final Map<UUID, Guard> guards = new HashMap<>();
    private final Placed<Echo> echoes = placed();
    private final Placed<Shade> shades = placed();
    private final Placed<Veil> veils = placed();

    public DarkSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.DARK);
        active("dark_rend", cast -> perform(cast, cast.value("range"), this::rend)).value("range", 4, 18);
        active("dark_stitch", cast -> perform(cast, cast.value("range"), this::stitch)).value("range", 8, 26).value("targets", 1, 6).value("window", 2, 10).value("bonus", 0, .2);
        active("dark_step", cast -> perform(cast, cast.value("distance"), this::step)).value("distance", 4, 16).value("wait", 1, 10).value("root", 0, 2.5);
        active("dark_curtain", cast -> perform(cast, cast.value("range"), this::curtain)).value("range", 6, 24).value("width", 4, 12).value("duration", 2, 10).value("weaken", 0, .3);
        active("dark_servant", cast -> perform(cast, cast.value("range"), this::servant)).value("range", 6, 24).value("strikes", 2, 8);
        active("dark_fracture", cast -> perform(cast, 16, this::fracture)).value("shield", .02, .2).value("duration", 2, 12);
        active("dark_echo", this::echo).value("duration", 3, 15).value("repeats", 1, 4).value("share", .1, 1);
        ultimate("dark_eclipse", this::eclipse).value("range", 8, 30).value("radius", 4, 10);
        passive("dark_thread").value("more", 0, 6).value("passed", PASSED, .6);
        passive("dark_remnant").value("linger", 1, 15).value("share", 0, .2);
        passive("dark_pain").value("guard", 0, .25);
        echoes.onExpire(item -> { if (!item.data.used) hasten(item.owner(), "dark_echo", item.cast.talent.cooldown() / 2); });
        shades.onTick(item -> { if (item.data.at.distance(item.owner().getLocation()) > THREAD) shades.remove(item); });
        veils.onTick(this::hang);
    }

    // ---- the web

    private int most(Player source) { return SEAMS + (int) passive(source, "dark_thread", "more", 0); }
    private double passed(Web web) {
        return passive(web.owner, "dark_thread", "passed", PASSED) + Math.min(STAYING, web.alone().size()) * passive(web.owner, "dark_remnant", "share", 0);
    }
    /** Sewn enemies of a player within a distance, in the order of the thread. */
    private List<LivingEntity> sewn(Player source, Location from, double radius) {
        Web web = webs.get(source.getUniqueId());
        return web == null ? List.of() : web.living().stream().map(k -> k.target).filter(t -> targeting.enemy(source, t) && t.getLocation().distance(from) <= radius).toList();
    }
    private void sew(Player source, LivingEntity target) { sew(source, target, most(source)); }
    /** Sews the shadow of a target to the thread or renews its seam. Beyond the limit the oldest seam gives way. */
    private Web.Knot sew(Player source, LivingEntity target, int most) {
        if (!targeting.enemy(source, target)) return null;
        Web web = webs.computeIfAbsent(source.getUniqueId(), id -> new Web(source));
        web.now = now();
        Web.Knot knot = web.of(target);
        if (knot == null) {
            List<Web.Knot> living = web.living();
            if (living.size() >= most) web.loosen(living.getFirst());
            knot = web.add(target, target.getUniqueId().getLeastSignificantBits(), v(target.getLocation()));
            V back = v(source.getLocation()).sub(v(target.getLocation()));
            knot.face(new V(back.x(), 0, back.z()));
            track(knot);
        }
        knot.ticks = SEAM_TICKS; knot.until = now() + SEAM_TICKS;
        return knot;
    }
    private void lend(Player source, LivingEntity target) {
        Web web = webs.get(source.getUniqueId());
        Web.Knot knot = web == null ? null : web.of(target);
        if (knot != null) knot.lent = now() + 2;
    }
    private void track(Web.Knot knot) {
        Location feet = knot.target.getLocation();
        // The shadow of somebody in the air stays on the ground.
        if (knot.target.isOnGround()) knot.at = v(feet);
        else {
            Location floor = now() % 4 == 0 || knot.since == 0 ? targeting.ground(feet, 1, 6) : null;
            knot.at = new V(feet.getX(), floor == null ? Math.min(knot.at.y(), feet.getY()) : floor.getY(), feet.getZ());
        }
        knot.feet = v(feet); knot.height = knot.target.getHeight(); knot.width = knot.target.getWidth();
    }
    private void fell(Web web, Web.Knot knot) {
        int linger = (int) (passive(web.owner, "dark_remnant", "linger", 0) * 20);
        if (linger == 0) { web.loosen(knot); return; }
        List<Web.Knot> alone = web.alone();
        if (alone.size() >= STAYING) web.loosen(alone.getFirst());
        knot.alone = true; knot.since = 0; knot.ticks = linger; knot.until = now() + linger;
    }
    /** Damage of a dark skill: what a sewn enemy takes runs on along the thread. */
    private boolean strike(Cast cast, LivingEntity target, double k) {
        if (!hit(cast, target, k)) return false;
        Web web = webs.get(cast.source.getUniqueId());
        Web.Knot knot = web == null ? null : web.of(target);
        if (knot != null) web.wound(cast, knot, k);
        return true;
    }
    private void strikeAndSew(Cast cast, LivingEntity target, double k) {
        if (!strike(cast, target, k)) return;
        Web.Knot knot = sew(cast.source, target, most(cast.source));
        if (knot != null) knot.wounded = 0;
    }
    /** What the thread passes on arrives a moment later and goes no further. */
    private void settle(Web web) {
        web.settle(passed(web), (from, to, k) -> {
            List<Web.Knot> alone = web.alone();
            web.pulse(from == to && !alone.isEmpty() ? alone.getLast() : from, to);
            Cast cast = proc(web.owner, null);
            later(cast, Web.PULSE, () -> { if (hit(cast, to.target, k, DamagePool.PROC)) to.wounded = 0; });
        });
    }
    private void draw(Web web) {
        Location at = web.owner.getLocation();
        web.plain = !echoes.of(web.owner).isEmpty() || guards.containsKey(web.owner.getUniqueId()) && !veils.of(web.owner).isEmpty();
        if (web.anchor != null && now() - web.shown < VfxRuntime.MAX_DURATION) { web.anchor.move(v(at)); return; }
        if (now() < web.retry) return;
        web.anchor = new Anchor(v(at)); web.shown = now();
        if (show(proc(web.owner, null), at, WORLD, new Shadows.Threads(web, web.anchor), VisualStage.ULTIMATE) == null) { web.anchor = null; web.retry = now() + 20; }
    }

    // ---- performing a skill, twice if an echo stands by

    private boolean perform(Cast cast, double range, Predicate<Act> skill) {
        Player source = cast.source;
        LivingEntity goal = targeting.aim(source, range);
        Act own = new Act(cast, source.getLocation(), source.getEyeLocation(), Targeting.flat(source), goal, goal != null ? goal.getLocation() : targeting.aimGround(source, range), 1, false);
        if (!skill.test(own)) return false;
        for (Placed.Item<Echo> echo : echoes.of(source)) {
            if (echo.data.left <= 0) continue;
            echo.data.left--; echo.data.used = true;
            echo.renew(now(), Shadows.Echo.DELAY + Shadows.Echo.BOW);
            later(cast, Shadows.Echo.DELAY - Shadows.Echo.GESTURE, () -> { turn(echo, own); echo.anchor.phase++; });
            later(cast, Shadows.Echo.DELAY, () -> { if (!echo.gone()) skill.test(echoed(echo, own)); });
            if (echo.data.left == 0) later(echo.cast, Shadows.Echo.DELAY + Shadows.Echo.BOW, () -> echoes.remove(echo));
        }
        return true;
    }
    private Location mark(Act own) { return own.goal != null && targeting.enemy(own.cast.source, own.goal) ? own.goal.getLocation() : own.mark; }
    private void turn(Placed.Item<Echo> echo, Act own) { echo.anchor.turn(v(toward(echo.at, mark(own), own.facing))); }
    private static Vector toward(Location from, Location to, Vector otherwise) {
        if (to == null) return otherwise;
        Vector way = to.toVector().subtract(from.toVector()).setY(0);
        return way.lengthSquared() < .25 ? otherwise : way.normalize();
    }
    /** The same skill from where the echo stands: at the same enemy, or at whoever is nearest to where it was aimed. */
    private Act echoed(Placed.Item<Echo> echo, Act own) {
        Player source = own.cast.source;
        Location mark = mark(own), eye = echo.at.clone().add(0, 1.62, 0);
        LivingEntity goal = own.goal != null && targeting.enemy(source, own.goal) ? own.goal : mark == null ? null : targeting.around(source, mark, 4, 3).stream().findFirst().orElse(null);
        if (goal != null && !targeting.clear(eye, Targeting.chest(goal))) goal = null;
        return new Act(own.cast, echo.at.clone(), eye, toward(echo.at, mark, own.facing), goal, mark, echo.cast.value("share"), true);
    }
    /** Steps of one block along the ground, as far as somebody could walk. */
    private List<Location> way(Act act, double range) {
        List<Location> way = new ArrayList<>();
        Location last = act.feet;
        for (int n = 1; n <= range; n++) {
            Location at = targeting.ground(last.clone().add(act.facing), 1, 3);
            if (at == null || at.getY() - last.getY() > 1.3 || targeting.protectedAt(at) || !targeting.clear(last.clone().add(0, 1.4, 0), at.clone().add(0, 1.4, 0))) break;
            way.add(at); last = at;
        }
        return way;
    }
    private static List<V> local(Act act, List<Location> way) {
        var frame = VfxMath.Frame.facing(v(act.feet), v(act.facing), 0);
        return way.stream().map(at -> frame.local(v(at))).toList();
    }
    /** The aimed enemy takes the full blow; without one the first that is met does. */
    private static double weight(Act act, LivingEntity target, int met) { return act.goal == null ? met == 1 ? 1 : SECONDARY : target.equals(act.goal) ? 1 : SECONDARY; }

    // ---- skills

    private boolean rend(Act act) {
        List<Location> way = way(act, act.cast.value("range"));
        if (way.size() < 2) return !act.echo && refuse(act.cast.source, "前面沒有地方可以剪。");
        show(act.cast, act.feet, act.facing, new DarkVfx.Rend(local(act, way), act.echo));
        Set<LivingEntity> cut = new HashSet<>();
        every(act.cast, DarkVfx.Rend.WIND, 1, DarkVfx.Rend.ticks(way.size()), i -> {
            for (int n = DarkVfx.Rend.reach(i); n < Math.min(way.size(), DarkVfx.Rend.reach(i + 1)); n++)
                for (LivingEntity target : targeting.around(act.cast.source, way.get(n), 1.1, 2.5))
                    if (cut.add(target)) strikeAndSew(act.cast, target, act.power() * weight(act, target, cut.size()));
        });
        return true;
    }

    private boolean stitch(Act act) {
        if (act.goal == null) return !act.echo && noTarget(act.cast.source);
        Location hand = act.eye.clone().add(act.facing.clone().multiply(1.1)).subtract(0, .75, 0);
        Anchor needle = new Anchor(v(hand)).turn(V.FORWARD);
        int window = act.echo ? 0 : act.cast.ticks("window");
        show(act.cast, hand, WORLD, new DarkVfx.Needle(needle, DarkVfx.Needle.LEG * act.cast.count("targets") + window + 12));
        fly(act, needle, v(hand), act.goal, new ArrayList<>());
        return true;
    }
    /** One leg of the needle: over the ground, down into it, and up through the shadow of the next target. */
    private void fly(Act act, Anchor needle, V from, LivingEntity prey, List<LivingEntity> met) {
        Cast cast = act.cast;
        V way = v(Targeting.chest(prey)).sub(from);
        int ticks = Math.clamp((int) Math.ceil(way.length()), 7, DarkVfx.Needle.LEG);
        V swing = DarkVfx.Needle.swing(way, met.size() + (int) (cast.seed & 1), met.isEmpty());
        V[] before = {from};
        every(cast, 1, 1, ticks, i -> {
            // Pulled tight in the middle of its way.
            if (needle.ended()) return;
            V chest = v(Targeting.chest(prey)), under = v(prey.getLocation()).sub(new V(0, 2.2, 0));
            V at = VfxMath.bezier(from, from.add(swing), under, chest, (i + 1) / (double) ticks);
            needle.move(at).turn(at.sub(before[0])); before[0] = at;
            if (i < ticks - 1) return;
            met.add(prey); needle.phase++;
            strikeAndSew(cast, prey, act.power() * NEEDLE * (met.size() == 1 ? 1 : SECONDARY));
            if (!act.echo) again(cast, cast.ticks("window"), () -> pull(cast, needle));
            LivingEntity next = met.size() >= cast.count("targets") ? null : targeting.around(cast.source, prey.getLocation(), 8, 4).stream().filter(t -> !met.contains(t)).findFirst().orElse(null);
            if (next != null) { fly(act, needle, at, next, met); return; }
            // It waits above the last one for the second press, or leaves.
            if (act.echo) { later(cast, 6, needle::end); return; }
            every(cast, 1, 1, cast.ticks("window"), t -> { if (!needle.ended()) needle.move(v(prey.getLocation()).add(new V(0, prey.getHeight() + 1.5 - Math.max(0, 1 - t / 8.0), 0))).turn(new V(0, -1, .001)); });
            later(cast, cast.ticks("window"), needle::end);
        });
    }
    /** Pulls the thread tight: everybody on it is dragged together, then the seams tear out. */
    private void pull(Cast cast, Anchor needle) {
        needle.end();
        Player source = cast.source;
        Web web = webs.get(source.getUniqueId());
        List<LivingEntity> sewn = sewn(source, source.getLocation(), 24);
        if (web == null || sewn.isEmpty()) { refuse(source, "線上已經沒有人了。"); return; }
        Vector middle = new Vector();
        for (LivingEntity target : sewn) middle.add(target.getLocation().toVector().multiply(1.0 / sewn.size()));
        // A single one is dragged onto its own torn shadow.
        Web.Knot first = web.of(sewn.getFirst());
        if (sewn.size() == 1) middle.add(new Vector(first.side.x(), 0, first.side.z()).multiply(Shadows.Threads.tear(first) / 2));
        Location mid = middle.toLocation(source.getWorld()), floor = targeting.ground(mid, 2, 5), at = floor == null ? mid : floor;
        List<Anchor> ends = new ArrayList<>();
        for (LivingEntity target : sewn) ends.add(follow(cast, target, 0));
        show(cast, at, WORLD, new DarkVfx.Tear(v(at), ends));
        for (int i = 0; i < sewn.size(); i++) {
            LivingEntity target = sewn.get(i);
            every(cast, DarkVfx.Tear.TIGHT, 2, (DarkVfx.Tear.RIP - DarkVfx.Tear.TIGHT) / 2, n -> {
                Vector way = at.toVector().subtract(target.getLocation().toVector()).setY(0);
                double far = way.length();
                if (far > 1.1 && !target.isDead()) controls.push(target, way.normalize().multiply(Math.min(1.2, far * .3)).setY(n == 0 ? .18 : .04));
            });
        }
        later(cast, DarkVfx.Tear.RIP, () -> {
            double k = cast.power() * (1 - NEEDLE) * (1 + Math.min(SEAMS - 1, sewn.size() - 1) * cast.value("bonus"));
            for (int i = 0; i < sewn.size(); i++) {
                LivingEntity target = sewn.get(i);
                Web.Knot knot = web.of(target);
                hit(cast, target, i == 0 ? k : k * SECONDARY);
                if (knot != null) { knot.wounded = 0; web.loosen(knot); }
            }
        });
    }

    private boolean step(Act act) {
        Cast cast = act.cast;
        List<Location> way = way(act, cast.value("distance"));
        if (way.size() < 2) return !act.echo && refuse(cast.source, "影子跑不出去，前面被擋住了。");
        int run = way.size(), wait = act.echo ? 4 : cast.ticks("wait");
        Shade shade = new Shade(act.feet);
        Placed.Item<Shade> item = act.echo ? null : shades.add(cast, act.feet, shade, 1, run + wait + 2);
        Anchor anchor = item != null ? item.anchor : new Anchor(v(act.feet));
        anchor.turn(v(act.facing));
        show(cast, act.feet, act.facing, new Shadows.Shade(anchor, run + wait + 14));
        Set<LivingEntity> met = new HashSet<>();
        every(cast, 2, 1, run, i -> {
            if (shade.stopped || anchor.ended()) return;
            shade.at = way.get(i);
            anchor.move(v(shade.at));
            for (LivingEntity target : targeting.around(cast.source, shade.at, .9, 2)) if (met.add(target)) strikeAndSew(cast, target, act.power() * RUN * weight(act, target, met.size()));
        });
        later(cast, 2 + run, () -> { if (!shade.stopped) anchor.phase = Math.max(1, anchor.phase); if (item == null) anchor.end(); });
        if (item != null) again(cast, run + wait, () -> swap(item, true));
        return true;
    }
    private void swap(Placed.Item<Shade> item, boolean first) {
        if (item.gone()) return;
        Cast cast = item.cast; Player source = cast.source; Shade shade = item.data;
        Location here = source.getLocation(), there = targeting.landing(source, shade.at), floor = targeting.ground(here);
        if (there == null || !there.getWorld().equals(here.getWorld())) { again(cast, (int) item.left(now()), () -> swap(item, first)); refuse(source, "影子站的地方，你站不進去。"); return; }
        if (floor == null) floor = here;
        if (!blink(cast, there)) { again(cast, (int) item.left(now()), () -> swap(item, first)); return; }
        shade.stopped = true;
        shade.at = floor;
        item.anchor.move(v(floor)); item.anchor.phase = 2 + item.anchor.phase;
        show(cast, floor, Targeting.flat(source), new DarkVfx.Pins(PINS));
        show(cast, new DarkVfx.Shed());
        double k = cast.power() * (1 - RUN);
        int root = cast.ticks("root");
        later(cast, DarkVfx.Pins.SPRING, () -> {
            int met = 0;
            for (LivingEntity target : targeting.around(source, shade.at, PINS, 2.5)) {
                if (first) strikeAndSew(cast, target, met++ == 0 ? k : k * SECONDARY); else sew(source, target);
                controls.root(source, target, root);
            }
        });
        if (first) again(cast, (int) item.left(now()), () -> swap(item, false)); else later(cast, 8, () -> shades.remove(item));
    }
    private static final double PINS = 2.6;

    private boolean curtain(Act act) {
        Cast cast = act.cast;
        if (act.mark == null) return !act.echo && noGround(cast.source);
        Location at = targeting.ground(act.mark, 1, 5);
        if (at == null || targeting.protectedAt(at)) return !act.echo && noGround(cast.source);
        double half = cast.value("width") / 2; int ticks = cast.ticks("duration");
        Placed.Item<Veil> item = veils.add(cast, at, new Veil(act.facing, half, act.power()), 2, DarkVfx.Veil.FALL + ticks);
        show(cast, at, act.facing, new DarkVfx.Veil(item.anchor, half, ticks, item.data.touches, act.echo));
        later(cast, DarkVfx.Veil.FALL, () -> {
            item.data.hung = true;
            int met = 0;
            for (LivingEntity target : under(item, DarkVfx.Veil.NEAR)) { strikeAndSew(cast, target, item.data.power * DROP * (met++ == 0 ? 1 : SECONDARY)); drape(item, target); }
        });
        return true;
    }
    private List<LivingEntity> under(Placed.Item<Veil> item, double near) {
        return targeting.around(item.owner(), item.at, item.data.half + 1, 4).stream().filter(t -> {
            Vector off = t.getLocation().toVector().subtract(item.at.toVector());
            return Math.abs(off.dot(item.data.across)) <= near + t.getWidth() / 2 && Math.abs(off.dot(item.data.along)) <= item.data.half + t.getWidth() / 2;
        }).toList();
    }
    private void drape(Placed.Item<Veil> item, LivingEntity target) {
        controls.weaken(item.owner(), target, item.cast.value("weaken"), 50);
        item.data.touches.add(target.getLocation().toVector().subtract(item.at.toVector()).dot(item.data.along));
    }
    /** Whoever crosses the cloth or lingers in it is hurt, a few times at most. */
    private void hang(Placed.Item<Veil> item) {
        Veil veil = item.data;
        if (!veil.hung) return;
        veil.visits.keySet().removeIf(target -> !target.isValid());
        for (LivingEntity target : under(item, 2.2)) {
            double off = target.getLocation().toVector().subtract(item.at.toVector()).dot(veil.across);
            Veil.Visit visit = veil.visits.computeIfAbsent(target, t -> { Veil.Visit made = new Veil.Visit(); made.side = off; made.next = now() + 20; return made; });
            boolean crossed = off * visit.side < 0, inside = Math.abs(off) <= .7 + target.getWidth() / 2;
            if (Math.abs(off) > .15) visit.side = off;
            if (!crossed && !(inside && now() >= visit.next) || crossed && now() < visit.next - 12 || visit.hits >= CROSSINGS) continue;
            visit.next = now() + 20; visit.hits++;
            strikeAndSew(item.cast, target, veil.power * (1 - DROP) / CROSSINGS);
            drape(item, target);
        }
    }

    private boolean servant(Act act) {
        Cast cast = act.cast;
        if (act.goal == null) return !act.echo && noTarget(cast.source);
        LivingEntity[] master = {act.goal};
        Vector behind = toward(act.feet, act.goal.getLocation(), act.facing);
        // The caster's own servant and the echo's one take different sides.
        if (act.echo) behind = behind.clone().rotateAroundY(1.9);
        int strikes = cast.count("strikes"), total = Shadows.Servant.ticks(strikes);
        Anchor anchor = new Anchor(v(act.goal.getLocation())); anchor.value = Math.clamp(act.goal.getHeight() * 1.45, 2.5, 5);
        show(cast, act.goal.getLocation(), behind, new Shadows.Servant(anchor, strikes, act.echo));
        sew(cast.source, act.goal);
        every(cast, 1, 1, total, i -> {
            LivingEntity target = master[0];
            if (target == null) return;
            if (!targeting.enemy(cast.source, target)) {
                Location last = target.getLocation();
                target = master[0] = sewn(cast.source, cast.source.getLocation(), 20).stream().min(Comparator.comparingDouble(t -> t.getLocation().distanceSquared(last))).orElse(null);
                if (target == null) { anchor.end(); return; }
            }
            anchor.move(v(target.getLocation()));
            // It is the shadow of this very enemy, so the ground below it is empty.
            lend(cast.source, target);
            int blow = Shadows.Servant.blow(i, strikes);
            if (blow > 0) strikeAndSew(cast, target, act.power() * (blow == strikes ? 2 : 1) / (strikes + 1.0));
        });
        return true;
    }

    private boolean fracture(Act act) {
        if (act.echo) return shards(act);
        Cast cast = act.cast; Player source = cast.source;
        Guard before = guards.remove(source.getUniqueId());
        if (before != null) before.anchor.end();
        int ticks = cast.ticks("duration");
        shield(cast, source, cast.value("shield"), ticks);
        Anchor anchor = follow(cast, source, 0);
        Guard guard = new Guard(cast, anchor, now() + ticks);
        guards.put(source.getUniqueId(), guard);
        show(cast, new DarkVfx.Fold(anchor, ticks));
        // Whoever breaks it early gives up what is left of it.
        again(cast, ticks, () -> { shield(cast, source, 1e-6, 1); shatter(guard); });
        return true;
    }
    private void shatter(Guard guard) {
        if (!guards.remove(guard.cast.source.getUniqueId(), guard)) return;
        Player source = guard.cast.source;
        guard.anchor.end();
        again(guard.cast, 0, () -> {});
        shards(new Act(guard.cast, source.getLocation(), source.getEyeLocation(), Targeting.flat(source), null, null, 1, false));
    }
    /** Shards leave for the first sewn enemy and follow the thread from one to the next. */
    private boolean shards(Act act) {
        Cast cast = act.cast;
        List<LivingEntity> found = sewn(cast.source, act.feet, 20);
        List<LivingEntity> goals = found.isEmpty() ? targeting.around(cast.source, act.feet, 9, 5).stream().limit(3).toList() : found;
        if (goals.isEmpty()) return false;
        Location from = act.feet.clone().add(0, .7, 0), last = from;
        List<Anchor> stops = new ArrayList<>(); int[] arrive = new int[goals.size()];
        double at = DarkVfx.Shards.BREAK;
        for (int i = 0; i < goals.size(); i++) {
            LivingEntity goal = goals.get(i);
            at += Math.max(2, last.distance(Targeting.chest(goal)) / 1.6); arrive[i] = (int) Math.round(at); last = Targeting.chest(goal);
            stops.add(follow(cast, goal, goal.getHeight() * .55).move(v(last)));
            int place = i;
            later(cast, arrive[i] + 1, () -> strikeAndSew(cast, goal, act.power() * (place == 0 ? 1 : SECONDARY)));
        }
        show(cast, from, WORLD, new DarkVfx.Shards(v(from), stops, arrive));
        return true;
    }

    /** Where the echo stands: within sight, but not in the way. Between walls it stands where the caster stands. */
    private Location beside(Player source) {
        Vector ahead = Targeting.flat(source), left = new Vector(ahead.getZ(), 0, -ahead.getX());
        for (double side : new double[]{1.9, -1.9}) {
            Location at = targeting.ground(source.getLocation().add(ahead.clone().multiply(2)).add(left.clone().multiply(side)), 1, 3);
            if (at != null && !targeting.protectedAt(at) && targeting.clear(source.getEyeLocation(), at.clone().add(0, 1.4, 0))) return at;
        }
        return targeting.ground(source.getLocation(), 1, 5);
    }
    private boolean echo(Cast cast) {
        Location at = beside(cast.source);
        if (at == null) return noGround(cast.source);
        at.setYaw(cast.source.getLocation().getYaw()); at.setPitch(0);
        int ticks = cast.ticks("duration");
        Placed.Item<Echo> item = echoes.add(cast, at, new Echo(cast.count("repeats")), 1, ticks);
        item.anchor.turn(v(Targeting.flat(cast.source)));
        show(cast, at, Targeting.flat(cast.source), new Shadows.Echo(item.anchor, ticks + Shadows.Echo.DELAY + Shadows.Echo.BOW + 12));
        return true;
    }

    private boolean eclipse(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        List<Anchor> threads = new ArrayList<>(); Set<LivingEntity> caught = new LinkedHashSet<>();
        // It sets at the far side of the field, nearer when there is a wall, and hangs lower under a roof.
        Vector ahead = Targeting.flat(cast.source);
        double behind = Math.max(0, Math.min(radius * Eclipse.BEHIND, targeting.reach(at.clone().add(0, 1.5, 0), ahead, radius) - 1.5));
        Location foot = targeting.ground(at.clone().add(ahead.clone().multiply(behind)), 2, 5);
        if (foot == null) foot = at;
        double room = targeting.reach(foot.clone().add(0, .5, 0), new Vector(0, 1, 0), Eclipse.HIGH + 2) - 1.5;
        show(cast, at, WORLD, new Eclipse(v(at), v(foot), v(ahead).mul(-1), radius, room, threads, false));
        int most = Math.max(most(cast.source), Eclipse.THREADS);
        // Whoever comes too close before the second beat is caught as well.
        every(cast, Eclipse.CATCH, 4, (Eclipse.BEATS[1] - Eclipse.CATCH) / 4 + 1, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, radius, 6)) {
                if (caught.size() >= Eclipse.THREADS || !caught.add(target)) continue;
                sew(cast.source, target, most); threads.add(follow(cast, target, 0));
                // The sun needs most of the models a player may have.
                Web web = webs.get(cast.source.getUniqueId());
                if (web != null) web.busy = now() + Eclipse.FALL + 20;
                controls.slow(cast.source, target, .35, Eclipse.FALL - Eclipse.CATCH);
            }
        });
        for (int beat : Eclipse.BEATS) later(cast, beat + 1, () -> {
            int met = 0;
            for (LivingEntity target : caught) if (strike(cast, target, cast.power() * BEAT * (met == 0 ? 1 : SECONDARY))) { met++; sew(cast.source, target, most); }
        });
        later(cast, Eclipse.FALL + 1, () -> {
            // The sun follows its threads, so leaving the circle does not help.
            Set<LivingEntity> judged = new LinkedHashSet<>(targeting.around(cast.source, at, radius, 6));
            judged.addAll(caught);
            int met = 0;
            for (LivingEntity target : judged) if (strike(cast, target, cast.power() * (1 - BEAT * Eclipse.BEATS.length) * (met == 0 ? 1 : SECONDARY))) {
                met++; sew(cast.source, target, most); controls.stun(cast.source, target, 20);
            }
        });
        return true;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) { if (invested(source)) sew(source, target); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Guard guard = guards.get(victim.getUniqueId());
        if (guard != null && attacker != null) {
            guard.anchor.phase++;
            later(guard.cast, 1, () -> { if (targeting.enemy(victim, attacker)) sew(victim, attacker); });
        }
        double moved = passive(victim, "dark_pain", "guard", 0);
        // Damage that was itself passed on stays where it is, or two players would hand it back and forth.
        if (attacker instanceof Player && SkillDamageGuard.isSkillDamage(attacker) && SkillDamageGuard.pool(attacker) == DamagePool.PROC) return;
        Web web = moved <= 0 ? null : webs.get(victim.getUniqueId());
        List<Web.Knot> living = web == null ? List.of() : web.living();
        if (living.isEmpty()) return;
        Web.Knot struck = attacker == null ? null : web.of(attacker);
        Web.Knot to = struck != null ? struck : living.stream().min(Comparator.comparingDouble(k -> k.target.getLocation().distanceSquared(victim.getLocation()))).orElseThrow();
        double k = event.getDamage() * moved / Math.max(1e-6, dps(victim));
        TalentMitigation.reduce(event, moved);
        Cast cast = proc(victim, "dark_pain");
        web.pulse(null, to);
        later(cast, Web.PULSE, () -> { if (hit(cast, to.target, k)) to.wounded = 0; });
    }
    @Override public String gauge(Player player) {
        Web web = webs.get(player.getUniqueId());
        int sewn = web == null ? 0 : web.living().size(), alone = web == null ? 0 : web.alone().size(), left = echoes.of(player).stream().mapToInt(e -> e.data.left).sum();
        if (sewn + alone + left == 0) return null;
        return "§5縫影 " + sewn + (alone > 0 ? "§8+" + alone : "") + (left > 0 ? " §d回聲 " + left : "");
    }

    // ---- keeping house

    @Override protected void onTick(long now) {
        for (var iterator = webs.values().iterator(); iterator.hasNext(); ) {
            Web web = iterator.next(); Player owner = web.owner;
            if (!hub.usable(owner)) { if (web.anchor != null) web.anchor.end(); iterator.remove(); continue; }
            for (Web.Knot knot : web.held()) {
                if (knot.until <= now || knot.alone && knot.at.sub(v(owner.getLocation())).length() > THREAD) web.loosen(knot);
                else if (knot.alone) continue;
                else if (dead(knot.target)) fell(web, knot);
                else if (!knot.target.isValid() || !knot.target.getWorld().equals(owner.getWorld()) || knot.target.getLocation().distance(owner.getLocation()) > THREAD) web.loosen(knot);
                else track(knot);
            }
            settle(web);
            if (web.age(now)) { draw(web); continue; }
            if (web.anchor != null) web.anchor.end();
            iterator.remove();
        }
        for (Guard guard : List.copyOf(guards.values()))
            if (!alive(guard.cast)) { guard.anchor.end(); guards.remove(guard.cast.source.getUniqueId(), guard); }
            else if (guard.until <= now || hub.shieldLeft(guard.cast.source, guard.cast.source, guard.cast.skill) <= 0) shatter(guard);
            else guard.anchor.turn(v(Targeting.flat(guard.cast.source)));
    }
    private static boolean dead(LivingEntity target) { return target.isDead() && target.getHealth() <= 0; }
    @Override protected void onForget(LivingEntity target) {
        for (Web web : webs.values()) {
            Web.Knot knot = web.of(target);
            if (knot != null) if (dead(target)) fell(web, knot); else web.loosen(knot);
        }
    }
    @Override protected void onCancel(Player player) {
        Web web = webs.remove(player.getUniqueId());
        if (web != null && web.anchor != null) web.anchor.end();
        Guard guard = guards.remove(player.getUniqueId());
        if (guard != null) guard.anchor.end();
    }
    @Override protected void onClear() {
        for (Web web : webs.values()) if (web.anchor != null) web.anchor.end();
        guards.values().forEach(guard -> guard.anchor.end());
        webs.clear(); guards.clear();
    }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return DarkShow.of(skill); }
}
