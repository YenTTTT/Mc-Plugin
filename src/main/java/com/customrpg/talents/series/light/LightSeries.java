package com.customrpg.talents.series.light;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Light surveys the field: skills set sigils, and three of them draw lines to each other. The ground between the
 * lines helps friends and burns enemies. The other skills flare the lines, travel along them, or pull them shut.
 */
public final class LightSeries extends SeriesRuntime {
    private static final int LIFE = 300, BLOWS = 5;
    private static final double GAP = 2.6, RING = 3, GLOW = .14, MEND = .01, GUARD = .08;
    private static final Vector NORTH = new Vector(0, 0, 1);

    /** What the sigils of one player draw at the moment. */
    private static final class Field {
        final Player owner; List<Placed.Item<Integer>> sigils = List.of(); Zone zone; Cast cast; Anchor anchor; long next;
        Field(Player owner) { this.owner = owner; }
        void close() { if (anchor != null) anchor.end(); anchor = null; zone = null; }
    }
    /** The ultimate while it stands: its own area, independent of sigils. */
    private static final class Dawn {
        final Cast cast; final Location centre; final double radius; final Zone zone; final long until; final Set<UUID> saved = new HashSet<>();
        Dawn(Cast cast, Location centre, double radius, Zone zone, long until) { this.cast = cast; this.centre = centre; this.radius = radius; this.zone = zone; this.until = until; }
        boolean holds(Location at) { return centre.getWorld().equals(at.getWorld()) && flat(at, centre) <= radius + .3 && Math.abs(at.getY() - centre.getY()) < 6; }
    }
    private static final class Ward {
        final Cast cast; final Anchor anchor; final long until; int left = 3; long next;
        Ward(Cast cast, Anchor anchor, long until) { this.cast = cast; this.anchor = anchor; this.until = until; }
    }
    private final Placed<Integer> sigils = placed();
    private final Map<UUID, Field> fields = new HashMap<>();
    private final Map<UUID, Dawn> dawns = new HashMap<>();
    /** The shielded person, then the caster of the shield. */
    private final Map<UUID, Map<UUID, Ward>> wards = new HashMap<>();
    private final Map<UUID, Integer> blows = new HashMap<>();
    /** When somebody's light can catch a falling friend again. It outlives death. */
    private final Map<UUID, Long> caught = new HashMap<>();

    public LightSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.LIGHT);
        active("light_lance", this::lance).value("range", 8, 30);
        active("light_edge", this::edge).value("range", 6, 24).value("side", .2, 1).value("hold", 0, 2);
        active("light_mend", this::mend).value("heal", .02, .12).value("range", 6, 24);
        active("light_pillar", this::pillar).value("range", 6, 24).value("radius", 1, 4);
        active("light_step", this::step).value("distance", 3, 10).value("heal", 0, .1);
        active("light_aegis", this::aegis).value("radius", 3, 12).value("shield", .03, .15).value("duration", 2, 10).value("dazzle", 0, .3);
        active("light_purge", this::purge).value("radius", 1, 5);
        ultimate("light_sanctuary", this::sanctuary).value("range", 8, 24).value("radius", 4, 10).value("duration", 4, 12).value("shield", 0, .2);
        passive("light_fourth").value("linger", 0, 8);
        passive("light_overflow").value("share", 0, 1);
        passive("light_catch").value("health", .05, .4).value("cooldown", 60, 300);
    }

    // ---- sigils

    private int most(Player owner) { return knows(owner, "light_fourth") ? 4 : 3; }
    private int life(Player owner) { return LIFE + (int) (passive(owner, "light_fourth", "linger", 0) * 20); }
    private static double flat(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }
    private static Location place(Location world, V at) { return new Location(world.getWorld(), at.x(), at.y(), at.z()); }

    /** Sets a sigil on the ground at or near the wanted place. With a focus they arrange themselves around it. */
    private void plant(Cast cast, Location wanted, Location focus) {
        Player owner = cast.source;
        Location at = targeting.ground(settle(owner, wanted, focus));
        if (at == null || targeting.protectedAt(at)) return;
        Cast mark = proc(owner, null);
        var item = sigils.add(mark, at, 0, most(owner), life(owner));
        item.anchor.value = 1;
        show(mark, at, NORTH, new LightVfx.Sigil(item.anchor, cast.skill.equals("light_lance")), VisualStage.STATUS);
        fields.computeIfAbsent(owner.getUniqueId(), id -> new Field(owner));
    }
    /** A sigil too close to its neighbours slides to where the three of them enclose the focus. */
    private Location settle(Player owner, Location wanted, Location focus) {
        List<Placed.Item<Integer>> standing = sigils.of(owner);
        List<Location> others = standing.stream().skip(Math.max(0, standing.size() + 1 - most(owner))).map(i -> i.at).filter(a -> a.getWorld().equals(wanted.getWorld())).toList();
        if (others.stream().allMatch(o -> flat(o, wanted) >= GAP)) return wanted;
        Location middle = focus == null ? wanted : focus, from = middle.clone().add(0, 1, 0);
        double ideal = RING * Math.sqrt(3), best = -Double.MAX_VALUE;
        Location chosen = wanted;
        for (int i = 0; i < 12; i++) {
            V side = VfxMath.polar(RING, i * Math.PI / 6, 0);
            Location at = targeting.ground(middle.clone().add(side.x(), 0, side.z()));
            if (at == null || targeting.protectedAt(at) || !targeting.clear(from, at.clone().add(0, .6, 0))) continue;
            double score = -flat(at, wanted) * .01;
            for (Location other : others) score -= Math.min(6, Math.abs(flat(at, other) - ideal));
            if (others.size() >= 2) {
                List<Location> all = new ArrayList<>(others); all.add(at);
                Zone zone = Zone.of(all);
                if (zone != null && zone.holds(middle, .2)) score += 4;
            }
            if (score > best) { best = score; chosen = at; }
        }
        return chosen;
    }
    /** As far behind a body as there is room, seen along a direction. */
    private Location behind(LivingEntity body, Vector way) {
        double room = Math.max(0, Math.min(RING, targeting.reach(Targeting.chest(body), way, RING + .5) - .5));
        Location at = body.getLocation().add(way.clone().normalize().multiply(room));
        return targeting.ground(at) == null ? body.getLocation() : at;
    }
    /** The area a player commands right now: the sigils, or else the great sanctuary. */
    private Zone zone(Player owner) {
        Field field = fields.get(owner.getUniqueId());
        if (field != null && field.zone != null) return field.zone;
        Dawn dawn = dawns.get(owner.getUniqueId());
        return dawn == null ? null : dawn.zone;
    }
    private boolean blessed(Player owner, Location at) {
        Field field = fields.get(owner.getUniqueId());
        Dawn dawn = dawns.get(owner.getUniqueId());
        return field != null && field.zone != null && field.zone.holds(at, .3) || dawn != null && dawn.holds(at);
    }
    /** Enemies inside that at least one corner can shine on, nearest to the middle first. */
    private List<LivingEntity> inside(Player owner, Zone zone) {
        Location centre = zone.centre();
        if (!targeting.loaded(centre)) return List.of();
        double reach = zone.longest();
        List<LivingEntity> found = new ArrayList<>();
        for (Entity entity : zone.world().getNearbyEntities(centre, reach, 10, reach)) {
            if (entity instanceof LivingEntity target && zone.holds(target.getLocation(), target.getWidth() / 2) && targeting.enemy(owner, target)
                    && zone.corners().stream().anyMatch(c -> targeting.clear(place(centre, c.add(V.UP)), Targeting.chest(target)))) found.add(target);
        }
        found.sort(Comparator.comparingDouble(t -> t.getLocation().distanceSquared(centre)));
        return found.size() > Targeting.MAX_TARGETS ? found.subList(0, Targeting.MAX_TARGETS) : found;
    }
    private List<Player> guests(Player owner, Zone zone) {
        return targeting.allies(owner, zone.centre(), zone.longest() + 6).stream().filter(friend -> zone.holds(friend.getLocation(), .3)).toList();
    }

    /** Redraws the lines when a sigil came or went, and lets the light work once a second. */
    private void shine(Field field) {
        Player owner = field.owner;
        List<Placed.Item<Integer>> standing = sigils.of(owner);
        int life = life(owner);
        for (var item : standing) item.anchor.value = Math.min(1, item.left(now()) / (double) life);
        if (!standing.equals(field.sigils)) {
            boolean fresh = field.zone == null;
            field.sigils = standing;
            Zone zone = Zone.of(standing.stream().map(i -> i.at).toList());
            if (zone == null) field.close();
            else if (fresh || !zone.corners().equals(field.zone.corners())) {
                field.close();
                field.zone = zone; field.cast = proc(owner, null);
                if (fresh) field.next = now() + LightVfx.Sanctum.DRAW;
                Location centre = zone.centre();
                field.anchor = new Anchor(v(centre));
                show(field.cast, centre, NORTH, new LightVfx.Sanctum(field.anchor, locals(centre, NORTH, zone.corners()), locals(centre, NORTH, ridges(zone)), fresh), VisualStage.STATUS);
            }
        }
        if (field.zone == null || field.next > now()) return;
        field.next = now() + 20;
        for (Player friend : guests(owner, field.zone)) heal(field.cast, friend, MEND);
        List<LivingEntity> burning = inside(owner, field.zone);
        for (int i = 0; i < burning.size(); i++) {
            controls.expose(owner, burning.get(i), .08, 30);
            hit(field.cast, burning.get(i), i == 0 ? GLOW : GLOW * SECONDARY, DamagePool.DOT);
        }
    }
    private static List<V> locals(Location origin, Vector way, List<V> places) {
        var frame = VfxMath.Frame.facing(v(origin), v(way), 0);
        return places.stream().map(frame::local).toList();
    }
    /** Where the ground rises between two corners, the line has to climb over it: one point in the middle of every edge. */
    private List<V> ridges(Zone zone) {
        List<V> tops = new ArrayList<>();
        for (int i = 0; i < zone.corners().size(); i++) {
            V half = zone.corners().get(i).lerp(zone.next(i), .5);
            Location floor = targeting.ground(place(zone.centre(), half), 3, 3);
            tops.add(floor != null && floor.getY() > half.y() + .25 ? new V(half.x(), floor.getY(), half.z()) : half);
        }
        return tops;
    }

    /** Heals for a skill; what is too much may become a shield. */
    private void restore(Cast cast, Player friend, double share) {
        double strength = support(cast.source), spill = share * strength - (1 - friend.getHealth() / friend.getMaxHealth()), kept = passive(cast.source, "light_overflow", "share", 0);
        heal(cast, friend, share);
        if (kept > 0 && spill > .002) shield(proc(cast.source, "light_overflow"), friend, Math.min(share, spill / strength) * kept, 120);
    }

    // ---- skills

    private boolean lance(Cast cast) {
        Location eye = cast.source.getEyeLocation();
        Vector aim = eye.getDirection();
        // Thrown from the right shoulder toward what the crosshair points at.
        Location hand = eye.clone().add(aim.clone().multiply(.5)).add(Targeting.flat(cast.source).crossProduct(new Vector(0, 1, 0)).multiply(.35)).add(0, -.2, 0);
        double range = cast.value("range"), speed = 1.7;
        Vector way = eye.clone().add(aim.clone().multiply(targeting.reach(eye, aim, range))).toVector().subtract(hand.toVector());
        if (way.lengthSquared() < 1 || way.dot(aim) < 0 || !targeting.clear(eye, hand)) { way = aim.clone(); hand = eye.clone(); }
        Vector flight = way.normalize().multiply(speed);
        Shot shot = shoot(cast, hand, flight).thickness(.45).life((int) Math.ceil(range / speed));
        LivingEntity target = targeting.aim(cast.source, range);
        if (target != null) shot.homing(target, .12);
        shot.onHit((flying, met) -> {
            show(cast, flying.at(), flying.velocity(), new LightVfx.Pierce());
            hit(cast, met, cast.power());
            Vector on = flying.velocity().setY(0);
            plant(cast, behind(met, on.lengthSquared() < 1e-4 ? Targeting.flat(cast.source) : on), met.getLocation());
            return true;
        // A hair back from the wall, so the sigil stands in front of it and not inside.
        }).onWall(at -> stick(cast, at.clone().subtract(flight.clone().normalize().multiply(.4)))).onEnd(at -> stick(cast, at));
        return launch(shot, new LightVfx.Lance(shot.anchor));
    }
    private void stick(Cast cast, Location at) { Location floor = targeting.ground(at, 1, 12); if (floor != null) plant(cast, floor, null); }

    private record Cut(Location from, Vector way, double length) {}
    private boolean edge(Cast cast) {
        Location eye = cast.source.getEyeLocation(), chest = cast.source.getLocation().add(0, 1.1, 0);
        Vector look = eye.getDirection();
        Location end = eye.clone().add(look.clone().multiply(targeting.reach(eye, look, cast.value("range"))));
        Vector way = end.toVector().subtract(chest.toVector());
        if (way.lengthSquared() < 1) way = look.clone();
        Zone zone = zone(cast.source);
        List<Cut> cuts = new ArrayList<>(List.of(new Cut(chest, way, targeting.reach(chest, way, way.length()))));
        if (zone != null) for (int i = 0; i < zone.corners().size(); i++) {
            Location from = place(chest, zone.corners().get(i).add(new V(0, .9, 0))), to = place(chest, zone.next(i).add(new V(0, .9, 0)));
            Vector along = to.toVector().subtract(from.toVector()), back = along.clone().multiply(-1);
            double length = along.length(), free = targeting.reach(from, along, length);
            cuts.add(new Cut(from, along, free));
            // Something stands in the line: the other end shines up to it as well.
            if (free < length - .2) cuts.add(new Cut(to, back, targeting.reach(to, back, length - free)));
        }
        Vector facing = Targeting.flat(cast.source);
        List<LightVfx.Line> lines = new ArrayList<>();
        for (Cut cut : cuts) if (cut.length > .3) {
            List<V> ends = locals(cast.origin, facing, List.of(v(cut.from), v(cut.from.clone().add(cut.way.clone().normalize().multiply(cut.length)))));
            lines.add(new LightVfx.Line(ends.get(0), ends.get(1)));
        }
        show(cast, cast.origin, facing, new LightVfx.Slit(lines));
        later(cast, LightVfx.Slit.OPEN, () -> {
            Map<LivingEntity, Integer> crossed = new LinkedHashMap<>();
            Set<LivingEntity> own = new HashSet<>();
            for (int i = 0; i < cuts.size(); i++) for (LivingEntity target : targeting.along(cast.source, cuts.get(i).from, cuts.get(i).way, cuts.get(i).length, .45)) {
                crossed.merge(target, 1, Integer::sum);
                if (i == 0) own.add(target);
            }
            int place = 0;
            for (var entry : crossed.entrySet()) {
                LivingEntity target = entry.getKey();
                double k = own.contains(target) ? place++ == 0 ? 1 : SECONDARY : cast.value("side");
                hit(cast, target, cast.power() * k * (entry.getValue() > 1 ? 1.4 : 1));
                if (entry.getValue() > 1) controls.root(cast.source, target, cast.ticks("hold"));
            }
            if (zone == null) stick(cast, chest.clone().add(cuts.getFirst().way.clone().normalize().multiply(Math.max(0, cuts.getFirst().length - .4))));
        });
        return true;
    }

    private boolean mend(Cast cast) {
        Player friend = targeting.aimAlly(cast.source, cast.value("range"));
        Anchor body = follow(cast, friend, 0);
        show(cast, friend.getLocation(), Targeting.flat(friend), new LightVfx.Mend(body));
        later(cast, LightVfx.Mend.TOUCH, () -> {
            if (!targeting.ally(cast.source, friend)) return;
            restore(cast, friend, cast.value("heal") * (blessed(cast.source, friend.getLocation()) ? 1.3 : 1));
            Location feet = friend.getLocation(), back = feet.clone().subtract(Targeting.flat(friend).multiply(1.1));
            plant(cast, targeting.clear(feet.clone().add(0, 1, 0), back.clone().add(0, 1, 0)) && targeting.ground(back) != null ? back : feet, feet);
        });
        return true;
    }

    private boolean pillar(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        Zone zone = zone(cast.source);
        List<V> corners = zone != null && zone.holds(at, .3) ? zone.corners() : List.of();
        Vector facing = Targeting.flat(cast.source);
        show(cast, at, facing, new LightVfx.Judgement(radius, locals(at, facing, corners)));
        later(cast, LightVfx.Judgement.FALL, () -> {
            Set<LivingEntity> seen = new HashSet<>(hitAll(cast, targeting.around(cast.source, at, radius, 6), cast.power()));
            if (corners.isEmpty()) return;
            int steps = LightVfx.Judgement.GLIDE / 2;
            every(cast, 1, 2, steps + 1, i -> {
                double t = LightVfx.Judgement.glide(i / (double) steps);
                for (V corner : corners) for (LivingEntity target : targeting.around(cast.source, place(at, corner.lerp(v(at), t)), 1.1, 4))
                    if (seen.add(target)) hit(cast, target, cast.power() * SECONDARY);
                if (i == steps) hitAll(cast, targeting.around(cast.source, at, radius, 6), cast.power() * .35);
            });
        });
        return true;
    }

    private boolean step(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection();
        Placed.Item<Integer> goal = null; Location landing = null; double best = -Double.MAX_VALUE;
        for (var item : sigils.of(source)) {
            double far = item.at.getWorld().equals(eye.getWorld()) ? item.at.distance(cast.origin) : 99;
            if (far < 2 || far > 28 || !targeting.clear(eye, item.at.clone().add(0, 1.2, 0))) continue;
            double angle = Math.toDegrees(look.angle(item.at.clone().add(0, .8, 0).toVector().subtract(eye.toVector())));
            // Anything near the crosshair beats distance.
            double score = angle <= 25 ? 1000 - angle : far;
            Location free = score > best ? targeting.landing(source, item.at) : null;
            if (free != null) { best = score; goal = item; landing = free; }
        }
        if (landing == null) landing = targeting.slide(source, look, cast.value("distance"));
        if (landing == null) return refuse(source, "前面被擋住了。");
        Location from = cast.origin.clone().add(0, 1, 0), to = landing.clone().add(0, 1, 0);
        Vector way = to.toVector().subtract(from.toVector()), level = way.clone().setY(0);
        if (level.lengthSquared() < 1e-4) level = Targeting.flat(source);
        if (!blink(cast, landing)) return false;
        show(cast, cast.origin, level, new LightVfx.Gate(locals(cast.origin, level, List.of(v(landing))).getFirst()));
        if (goal != null) goal.renew(now(), life(source)); else plant(cast, cast.origin, null);
        later(cast, LightVfx.Gate.RAY, () -> {
            hitAll(cast, targeting.along(source, from, way, way.length(), .8), cast.power());
            V a = v(from), ab = v(to).sub(a);
            for (Player friend : targeting.allies(source, from.clone().add(way.clone().multiply(.5)), way.length() / 2 + 3)) {
                V p = v(friend.getLocation().add(0, 1, 0)).sub(a);
                double t = Math.clamp(p.dot(ab) / Math.max(1e-6, ab.dot(ab)), 0, 1);
                if (!friend.equals(source) && p.sub(ab.mul(t)).length() <= 1.6) restore(cast, friend, cast.value("heal"));
            }
        });
        return true;
    }

    private boolean aegis(Cast cast) {
        int ticks = cast.ticks("duration");
        List<Anchor> bodies = new ArrayList<>();
        List<Player> friends = new ArrayList<>(targeting.allies(cast.source, cast.origin, cast.value("radius")));
        friends.remove(cast.source); friends.addFirst(cast.source);
        for (Player friend : friends) {
            shield(cast, friend, cast.value("shield"), ticks);
            Anchor body = follow(cast, friend, 0);
            bodies.add(body);
            Ward old = wards.computeIfAbsent(friend.getUniqueId(), id -> new HashMap<>()).put(cast.source.getUniqueId(), new Ward(cast, body, now() + ticks));
            if (old != null) old.anchor.end();
        }
        for (var item : sigils.of(cast.source)) item.renew(now(), life(cast.source));
        show(cast, new LightVfx.Aegis(bodies, v(Targeting.flat(cast.source)), ticks));
        return true;
    }

    private boolean purge(Cast cast) {
        Player source = cast.source;
        List<Placed.Item<Integer>> standing = sigils.of(source);
        Field field = fields.get(source.getUniqueId());
        Zone zone = field == null ? null : field.zone;
        Set<Player> friends = new LinkedHashSet<>(targeting.allies(source, cast.origin, 8));
        if (zone != null) friends.addAll(guests(source, zone));
        int washed = 0;
        for (Player friend : friends) if (controls.cleanse(friend) && washed++ < 3) show(cast, friend.getLocation(), Targeting.flat(friend), new LightVfx.Rinse());
        if (standing.isEmpty()) return washed > 0 || refuse(source, "沒有聖印可以收，也沒有人需要淨化。");
        standing.forEach(sigils::remove);
        if (zone == null) {
            for (var item : standing) show(cast, item.at, NORTH, new LightVfx.Net(List.of(), 2.2));
            later(cast, LightVfx.Net.SHUT, () -> { for (var item : standing) hitAll(cast, targeting.around(source, item.at, 2.2, 4), cast.power() * .45); });
            return true;
        }
        Location floor = targeting.ground(zone.centre(), 3, 4), centre = floor == null ? zone.centre() : floor;
        double radius = cast.value("radius"), tight = 1 + .2 * Math.clamp((15 - zone.longest()) / 10, 0, 1);
        List<LivingEntity> netted = inside(source, zone);
        show(cast, centre, NORTH, new LightVfx.Net(locals(centre, NORTH, zone.corners()), radius));
        every(cast, 2, 2, LightVfx.Net.SHUT / 2 - 1, i -> {
            for (LivingEntity target : netted) {
                double far = target.isDead() || !target.getWorld().equals(centre.getWorld()) ? 0 : flat(target.getLocation(), centre);
                if (far > 1) shove(cast, target, centre, -Math.min(.75, .14 * far), .06);
            }
        });
        later(cast, LightVfx.Net.SHUT, () -> {
            Set<LivingEntity> struck = new LinkedHashSet<>(targeting.around(source, centre, radius, 4));
            // Too heavy to be dragged, but the net closed over them all the same.
            for (LivingEntity target : netted) if (!target.isDead() && zone.holds(target.getLocation(), 1)) struck.add(target);
            hitAll(cast, List.copyOf(struck), cast.power() * tight);
        });
        return true;
    }

    private boolean sanctuary(Cast cast) {
        Player source = cast.source;
        Field field = fields.get(source.getUniqueId());
        Location aimed = targeting.aimGround(source, cast.value("range")), drawn = field == null || field.zone == null ? null : targeting.ground(field.zone.centre(), 3, 4);
        Location at = drawn != null && (aimed == null || field.zone.holds(aimed, .5)) ? drawn : aimed;
        if (at == null || targeting.protectedAt(at)) return noGround(source);
        sigils.of(source).forEach(sigils::remove);
        double radius = cast.value("radius");
        int hold = cast.ticks("duration"), waves = (hold - 16) / 16;
        Vector facing = Targeting.flat(source);
        var frame = VfxMath.Frame.facing(v(at), v(facing), 0);
        List<Location> corners = new ArrayList<>(), gifts = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            corners.add(place(at, frame.point(VfxMath.polar(radius, i * Math.PI * 2 / 3, 0))));
            gifts.add(place(at, frame.point(VfxMath.polar(radius * .75, i * Math.PI * 2 / 3, 0))));
        }
        List<LightVfx.Blow> strikes = new ArrayList<>();
        show(cast, at, facing, new LightVfx.Dawn(radius, hold, strikes));
        later(cast, LightVfx.Dawn.RISE, () -> {
            Dawn dawn = new Dawn(cast, at, radius, Zone.of(corners), now() + hold);
            dawns.put(source.getUniqueId(), dawn);
            for (Player friend : targeting.allies(source, at, radius)) shield(cast, friend, cast.value("shield"), hold);
            hitAll(cast, targeting.around(source, at, radius, 6), cast.power() * .2);
            every(cast, 20, 20, hold / 20, i -> {
                for (Player friend : targeting.allies(source, at, radius)) heal(cast, friend, .02);
                for (LivingEntity target : targeting.around(source, at, radius, 6)) controls.expose(source, target, .08, 30);
            });
            every(cast, 8, 16, waves, i -> {
                List<LivingEntity> near = targeting.around(source, at, radius, 6);
                List<Location> marks = new ArrayList<>();
                // The same enemy every time, and the others in turn.
                for (int n = 0; n < Math.min(3, near.size()); n++) marks.add(near.get(n == 0 ? 0 : 1 + (i * 2 + n - 1) % (near.size() - 1)).getLocation());
                for (Location mark : marks) strikes.add(new LightVfx.Blow(frame.local(v(mark)), LightVfx.Dawn.RISE + 8 + i * 16));
                later(cast, LightVfx.Dawn.DROP, () -> {
                    Set<LivingEntity> struck = new LinkedHashSet<>();
                    for (Location mark : marks) struck.addAll(targeting.around(source, mark, 1.7, 5));
                    hitAll(cast, List.copyOf(struck), cast.power() * .63 / waves);
                });
            });
            later(cast, hold, () -> {
                dawns.remove(source.getUniqueId(), dawn);
                for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 6), cast.power() * .17)) shove(cast, target, at, .9, .4);
                for (Location gift : gifts) if (sigils.of(source).size() < 3) plant(cast, gift, null);
            });
        });
        return true;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source) || sigils.of(source).size() >= 3) { blows.remove(source.getUniqueId()); return; }
        if (blows.merge(source.getUniqueId(), 1, Integer::sum) < BLOWS) return;
        blows.remove(source.getUniqueId());
        plant(proc(source, null), behind(target, Targeting.flat(source)), target.getLocation());
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Set<Player> owners = new LinkedHashSet<>();
        for (Dawn dawn : dawns.values()) owners.add(dawn.cast.source);
        for (Field field : fields.values()) owners.add(field.owner);
        for (Player owner : owners) if (targeting.ally(owner, victim) && blessed(owner, victim.getLocation())) { TalentMitigation.reduce(event, GUARD); break; }
        Map<UUID, Ward> worn = wards.get(victim.getUniqueId());
        if (worn == null || attacker == null) return;
        for (Ward ward : List.copyOf(worn.values())) {
            if (ward.until <= now() || ward.next > now() || ward.left <= 0 || !alive(ward.cast) || !targeting.enemy(ward.cast.source, attacker)) continue;
            ward.next = now() + 10; ward.left--;
            ward.anchor.phase++;
            controls.weaken(ward.cast.source, attacker, ward.cast.value("dazzle"), 60);
            // Not inside the blow that is being counted at this moment.
            later(ward.cast, 1, () -> hit(ward.cast, attacker, ward.cast.power() / 3));
        }
    }
    @Override public boolean lastStand(EntityDamageEvent event, Player victim) {
        for (Dawn dawn : List.copyOf(dawns.values())) {
            if (dawn.until <= now() || !alive(dawn.cast) || !targeting.ally(dawn.cast.source, victim) || !dawn.holds(victim.getLocation()) || !dawn.saved.add(victim.getUniqueId())) continue;
            save(dawn.cast, victim, .2);
            return true;
        }
        for (Field field : List.copyOf(fields.values())) {
            Player owner = field.owner;
            if (field.zone == null || !knows(owner, "light_catch") || caught.getOrDefault(owner.getUniqueId(), 0L) > now() || !alive(field.cast)
                    || !targeting.ally(owner, victim) || !field.zone.holds(victim.getLocation(), .3)) continue;
            Cast cast = proc(owner, "light_catch");
            caught.put(owner.getUniqueId(), now() + cast.ticks("cooldown"));
            sigils.near(owner, victim.getLocation(), 64).stream().findFirst().ifPresent(sigils::remove);
            save(cast, victim, cast.value("health"));
            return true;
        }
        return false;
    }
    private void save(Cast cast, Player victim, double health) {
        victim.setHealth(Math.max(1, victim.getMaxHealth() * health));
        victim.sendMessage("§e光接住了你。");
        show(cast, victim.getLocation(), Targeting.flat(victim), new LightVfx.Catch(follow(cast, victim, 0)));
    }
    @Override public String gauge(Player player) {
        int count = sigils.of(player).size();
        Field field = fields.get(player.getUniqueId());
        if (dawns.containsKey(player.getUniqueId())) return "§e§l黎明";
        return count == 0 ? null : field != null && field.zone != null ? "§e§l聖域 " + count : "§f聖印 " + count + "/" + most(player);
    }
    @Override protected void onTick(long now) {
        fields.values().removeIf(field -> { shine(field); return field.sigils.isEmpty(); });
        dawns.values().removeIf(dawn -> dawn.until < now || !alive(dawn.cast));
        for (var worn : wards.values()) worn.values().removeIf(ward -> {
            boolean over = ward.until <= now || ward.left <= 0 && ward.next <= now || !alive(ward.cast) || ward.anchor.ended();
            if (over) ward.anchor.end();
            return over;
        });
        wards.values().removeIf(Map::isEmpty);
        if (now % 200 == 0) caught.values().removeIf(at -> at <= now);
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        Field field = fields.remove(id);
        if (field != null) field.close();
        dawns.remove(id); blows.remove(id);
        for (var worn : wards.values()) { Ward ward = worn.remove(id); if (ward != null) ward.anchor.end(); }
    }
    @Override protected void onClear() {
        fields.values().forEach(Field::close); fields.clear(); dawns.clear(); blows.clear();
        wards.values().forEach(worn -> worn.values().forEach(ward -> ward.anchor.end())); wards.clear();
    }

    @Override public Preview preview(String skill, long seed) { return LightVfx.demonstration(skill); }
}
