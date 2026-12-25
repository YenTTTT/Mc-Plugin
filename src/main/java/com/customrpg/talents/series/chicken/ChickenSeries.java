package com.customrpg.talents.series.chicken;

import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * A flock of real chickens is the ammunition. Weapon hits and eggs hatch chicks, food turns them into hens, most
 * skills hit harder the bigger the flock is, and the charge spends it.
 */
public final class ChickenSeries extends Games {
    private static final int CAP = 12, HITS_PER_CHICK = 5, EGGS_PER_CHICK = 3;
    /** All flocks together. The server allows 160 summons, and other branches need some of them. */
    static final int ALL_FLOCKS = 110;
    /** One peck, and the most all pecks of a flock together do to one target in half a second, in seconds of basic attacks. */
    private static final double PECK = .008, CROWDED = .175;
    private static final int RIDE = 200;
    /** The belly landing: how far away, and how many chicks were in the egg. */
    private static final int DIVE_RANGE = 24, BROOD = 8;
    /** Ticks between two hits of the fire, and how long the golden shell lasts. */
    private static final int PULSE = 5, SHELL = 200;
    /** Share of the ultimate that comes with the last blow of the fire and of the rampage. */
    private static final double LAST = .15;
    /** So many pecks of small chicks in half a second are a full rampage. More beaks do not find a place. */
    private static final int MOB = 7;
    private static final String[] DISHES = {"三杯", "鹽酥", "麻油", "白斬", "宮保", "椒麻", "蔥油", "手扒", "桶仔", "甕仔", "口水", "照燒", "左宗棠", "紙包", "人蔘", "咖哩"};

    private final Map<UUID, Flock> flocks = new HashMap<>();
    private final Marks dizzy = marks(ChickenVfx::dizzy), singed = marks(GachaVfx::singed);
    private static final class Nest {
        final Cast cast; final Location at; final Anchor anchor; final long until; LivingEntity grudge; final Set<UUID> guests = new HashSet<>();
        Nest(Cast cast, Location at, Anchor anchor, long until) { this.cast = cast; this.at = at; this.anchor = anchor; this.until = until; }
    }
    private final Map<UUID, Nest> nests = new HashMap<>();
    /** One use of the capsule machine, from the coin to the open egg. */
    private static final class Turn {
        final Anchor machine; final Location egg; final List<Prize> reel; final int first; Prize shown; boolean out;
        Turn(Anchor machine, Location egg, List<Prize> reel, int first) { this.machine = machine; this.egg = egg; this.reel = reel; this.first = first; }
        Prize at(int age) { return reel.get((first + Math.max(0, age - GachaVfx.Machine.LAND) / GachaVfx.Machine.SLOT) % reel.size()); }
        void show(Prize prize) { shown = prize; machine.phase = prize.ordinal(); }
    }
    private final Map<UUID, Turn> turns = new HashMap<>();
    /** The prize a player is in the middle of. */
    private final Map<UUID, Prize> states = new HashMap<>();
    private record Last(Prize prize, long at) {}
    /** What the machine gave last. It outlives death, or dying would be a way around a rule. */
    private final Map<UUID, Last> last = new HashMap<>();
    /** When these passives are ready again. They outlive death, or dying would reset them. */
    private final Map<UUID, Long> rescues = new HashMap<>(), glides = new HashMap<>();

    public ChickenSeries(TalentRuntimes hub) {
        super(hub);
        active("chicken_egg", this::egg).value("slow", 0, .5).value("hold", 1, 10).value("range", 8, 32);
        active("chicken_feed", this::feed).value("range", 6, 24).value("radius", 1.5, 5).value("duration", 1, 10).value("meals", 0, 10);
        active("chicken_stampede", this::stampede).value("range", 5, 16);
        active("chicken_rooster", this::duel).value("range", 6, 24).value("stun", 0, 1.5);
        active("chicken_supply", this::supply).value("range", 3, 20).value("heal", 0, .12).value("shell", 0, .15).value("duration", 2, 15);
        active("chicken_nest", this::nest).value("duration", 2, 12).value("guard", 0, .3).value("radius", 2, 4);
        active("chicken_dawn", this::dawn).value("radius", 3, 12).value("stun", 0, 1.5).value("frenzy", 0, 15);
        ultimate("chicken_gacha", this::gacha).value("radius", 3, 8).value("breath", 2, 10).value("heal", 0, .4).value("shell", 0, .2).value("share", 4, 24).value("frenzy", 2, 12).value("retry", 1, 60);
        passive("chicken_coop").value("room", 0, 28).value("faster", 0, 4);
        passive("chicken_glide").value("cooldown", 3, 60);
        passive("chicken_rooster_streak").value("reach", 3, 14).value("more", 1, 4).value("kick", 0, .25);
        passive("chicken_rescue").value("health", .05, .5).value("cooldown", 30, 300);
    }

    // ---- the flock

    @Override Flock flock(Player owner) { return flocks.computeIfAbsent(owner.getUniqueId(), id -> new Flock(owner, targeting, yolks, this::family)); }
    @Override Collection<Flock> everybody() { return flocks.values(); }
    private int cap(Player owner) { return CAP + (int) passive(owner, "chicken_coop", "room", 0); }
    private Location beside(Player owner) {
        Vector back = Targeting.flat(owner).multiply(-.9);
        Location at = targeting.landing(owner, owner.getLocation().add(back).add(new Vector(back.getZ(), 0, -back.getX()).multiply(.7)));
        return at == null ? owner.getLocation() : at;
    }
    /** One more chick. When there is no room left, the oldest chick grows up instead. Only a bird on its own is shown hatching. */
    @Override void hatch(Player owner, Location at, boolean shown) {
        Flock flock = flock(owner);
        if (flock.birds.size() >= cap(owner) || !roomFor(flock)) { grow(flock, shown); return; }
        Cast cast = proc(owner, null);
        Summons.Summon summon = hub.summons().call(cast, Chicken.class, at, Flock.NATURE, chicken -> {
            chicken.setBaby(); chicken.setAgeLock(true); chicken.setEggLayTime(Integer.MAX_VALUE); chicken.setVariant(Chicken.Variant.TEMPERATE);
            chicken.setCollidable(false); chicken.setInvulnerable(true);
        });
        if (summon == null) return;
        Flock.Bird bird = new Flock.Bird(summon, summon.body.getUniqueId().hashCode() & 0xFFFF);
        flock.birds.add(bird);
        summon.onAttack((self, target) -> peck(flock, bird, target)).onEnd(self -> flock.birds.remove(bird));
        if (shown) show(cast, at, Targeting.flat(owner), new ChickenVfx.Hatch());
    }
    /** When there are too many birds in the world, the largest flock sends one home for a clearly smaller one, so that nobody comes too late for a flock of their own. */
    private boolean roomFor(Flock flock) {
        int all = 0; Flock largest = flock;
        for (Flock other : flocks.values()) { all += other.birds.size(); if (other.birds.size() > largest.birds.size()) largest = other; }
        if (all < ALL_FLOCKS) return true;
        Flock.Bird spare = largest.birds.size() <= flock.birds.size() + 1 ? null : largest.birds.stream().filter(bird -> !bird.lent()).findFirst().orElse(null);
        if (spare == null) return false;
        hub.summons().dismiss(spare.summon);
        return true;
    }
    /** The oldest chick becomes a hen. False when there is none. */
    private boolean grow(Flock flock, boolean shown) {
        Flock.Bird bird = flock.chick();
        if (bird == null) return false;
        bird.hen = true;
        Chicken body = (Chicken) bird.body();
        body.setAdult();
        body.customName(Component.text(DISHES[bird.rhythm % DISHES.length]));
        hub.summons().extend(bird.summon, 600);
        if (shown) show(proc(flock.owner, null), body.getLocation(), Targeting.flat(flock.owner), new ChickenVfx.Grow());
        return true;
    }
    /** Takes this many birds' worth out of the flock: hens slim down to chicks first, then chicks go home. */
    private void spend(Flock flock, int weight) {
        for (Flock.Bird bird : flock.birds) {
            if (weight == 0) return;
            if (!bird.hen) continue;
            bird.hen = false; weight--;
            Chicken body = (Chicken) bird.body();
            body.setBaby(); body.customName(null);
        }
        for (Flock.Bird bird : List.copyOf(flock.birds)) {
            if (weight-- <= 0) return;
            hub.summons().dismiss(bird.summon);
        }
    }
    private void peck(Flock flock, Flock.Bird bird, LivingEntity target) {
        if (flock.busy() || bird.lent() || family(target) || now() < bird.nextPeck) return;
        bird.nextPeck = now() + (flock.frenzy > now() ? 10 : 20);
        flock.pounce(bird, target);
        flock.pecks.merge(target, PECK * (bird.hen ? 2 : 1) * (yolks.count(flock.owner, target) > 0 ? 2 : 1), Double::sum);
    }

    // ---- skills

    private boolean egg(Cast cast) {
        Player source = cast.source;
        boolean rotten = source.isSneaking() && knows(source, "chicken_egg_rotten"), lively = !rotten && ++flock(source).eggs % EGGS_PER_CHICK == 0;
        Vector look = source.getEyeLocation().getDirection(), flat = Targeting.flat(source);
        Location hand = source.getEyeLocation().add(flat.clone().multiply(.45)).add(new Vector(-flat.getZ(), 0, flat.getX()).multiply(.3)).subtract(0, .2, 0);
        LivingEntity target = targeting.aim(source, cast.value("range"));
        int flight = target == null ? 0 : (int) Math.ceil(hand.distance(crown(target)) / ChickenVfx.Toss.SPEED);
        Vector velocity = target == null ? look.clone().multiply(ChickenVfx.Toss.SPEED).add(new Vector(0, .14, 0)) : lob(hand, crown(target), flight);
        long landing = now() + flight;
        Shot shot = shoot(cast, hand, velocity).gravity(ChickenVfx.Toss.GRAVITY).thickness(.4).life(50);
        if (target != null) shot.onStep(flying -> {
            // It follows a walking target, but not one that jumps aside.
            int left = (int) (landing - now());
            if (left < 1 || target.isDead()) return;
            Vector wish = lob(flying.at(), crown(target), left), bend = wish.clone().subtract(flying.velocity());
            if (bend.length() < .5) flying.velocity(wish);
        });
        shot.onHit((flying, met) -> {
            if (rotten) {
                Location floor = targeting.ground(met.getLocation());
                hit(cast, met, cast.power());
                rot(cast, floor == null ? met.getLocation() : floor);
                return true;
            }
            show(cast, crown(met), flat, new ChickenVfx.Splat(false, lively));
            if (hit(cast, met, cast.power())) {
                controls.slow(source, met, cast.value("slow"), cast.ticks("hold"));
                yolks.add(source, met, 1, 1, cast.ticks("hold"));
            }
            if (lively) landed(source, met.getLocation());
            return true;
        }).onWall(at -> {
            Location floor = targeting.ground(at);
            if (rotten) { if (floor != null) rot(cast, floor); return; }
            boolean lying = floor != null && at.getY() - floor.getY() < .4;
            show(cast, lying ? floor : at, flat, new ChickenVfx.Splat(lying, lively));
            if (lively) landed(source, at);
        }).onEnd(at -> { if (lively) landed(source, at); });
        return launch(shot, new ChickenVfx.Toss(shot.anchor, lively, rotten));
    }
    /** The speed that brings an egg from one point to the other in this many ticks. */
    private static Vector lob(Location from, Location to, int ticks) {
        return to.toVector().subtract(from.toVector()).multiply(1.0 / Math.max(1, ticks)).add(new Vector(0, ChickenVfx.Toss.GRAVITY * (ticks + 1) / 2, 0));
    }
    private static Location crown(LivingEntity target) { return target.getLocation().add(0, target.getHeight(), 0); }
    private void landed(Player source, Location at) {
        Location floor = targeting.ground(at);
        hatch(source, floor == null ? beside(source) : floor, true);
    }

    private boolean feed(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        int pulses = Math.max(1, cast.ticks("duration") / 10), length = ChickenVfx.Feast.WARN + pulses * 10;
        Vector way = at.toVector().subtract(cast.origin.toVector()).setY(0);
        if (way.lengthSquared() < .01) way = Targeting.flat(cast.source);
        // From the hip, so that no grain flies through the eyes.
        Vector ahead = Targeting.flat(cast.source);
        V hand = VfxMath.Frame.facing(v(at), v(way), 0).local(v(cast.source.getEyeLocation().add(ahead.clone().multiply(.5)).add(new Vector(-ahead.getZ(), 0, ahead.getX()).multiply(.8)).subtract(0, .9, 0)));
        show(cast, at, way, new ChickenVfx.Feast(radius, length, hand));
        Flock flock = flock(cast.source);
        flock.dine(at, radius, length);
        int[] meals = {0};
        every(cast, ChickenVfx.Feast.WARN, 10, pulses, i -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 3), cast.power() / pulses * (.6 + .4 * flock.crowd()))) ruffled.add(cast.source, target, 1, 1, 14);
            if (i % 2 == 0 || meals[0] >= cast.count("meals")) return;
            meals[0]++;
            if (!grow(flock, true)) hatch(cast.source, at.clone().add(new Vector(0, 0, radius * .6).rotateAroundY(i * 2.4)), true);
        });
        return true;
    }

    private boolean stampede(Cast cast) {
        Vector way = Targeting.flat(cast.source);
        List<Location> road = road(cast.source, way, cast.value("range"));
        if (road.size() * Flock.ROAD < 2.5) return refuse(cast.source, "前面被擋住了。");
        Flock flock = flock(cast.source);
        int ranks = Math.min(6, flock.weight() / 2);
        double length = (road.size() - 1) * Flock.ROAD;
        List<Double> heights = road.stream().map(at -> at.getY() - cast.origin.getY()).toList();
        // One player may show 128 models; the vanguard alone is sixty.
        show(cast, cast.origin, way, new ChickenVfx.Charge(heights, 0, Math.min(3, ranks)));
        if (ranks > 3) show(cast, cast.origin, way, new ChickenVfx.Charge(heights, 4, ranks));
        Location goal = road.getLast();
        if (ranks <= 3) later(cast, ChickenVfx.Charge.arrival(Math.min(1, ranks), length), () -> show(cast, goal, way, new ChickenVfx.Plumes(5 + ranks * 2, 2.8, 2)));
        flock.charge(road, way, ChickenVfx.Charge.GATHER, ChickenVfx.Charge.SPEED);
        LivingEntity[] first = {null};
        for (int rank = 0; rank <= ranks; rank++) {
            int row = rank;
            Set<LivingEntity> seen = new HashSet<>();
            every(cast, ChickenVfx.Charge.GATHER, 1, (int) Math.ceil((length + ChickenVfx.Charge.gap(row)) / ChickenVfx.Charge.SPEED) + 1, i -> {
                double done = ChickenVfx.Charge.place(row, ChickenVfx.Charge.GATHER + i);
                if (done < 0) return;
                Location at = road.get((int) Math.clamp(Math.round(done / Flock.ROAD), 0, road.size() - 1));
                for (LivingEntity target : targeting.around(cast.source, at, ChickenVfx.Charge.WIDTH, 2.5)) {
                    if (!seen.add(target)) continue;
                    if (first[0] == null) first[0] = target;
                    if (!hit(cast, target, cast.power() * (row == 0 ? .4 : .1) * (target.equals(first[0]) ? 1 : SECONDARY))) continue;
                    if (row % 2 == 0 && seen.size() <= (row == 0 ? 3 : 1)) show(cast, Targeting.chest(target), way, new ChickenVfx.Bump(row == 0 ? 1.2 : .7));
                    boolean last = row == ranks;
                    shove(cast, target, at.clone().subtract(way), last ? .85 : .12, last ? .5 : row == 0 ? .3 : .12);
                }
            });
        }
        later(cast, ChickenVfx.Charge.arrival(0, length) + 14, () -> spend(flock, ranks * 2));
        return true;
    }
    /** Points along the ground until something blocks the way. */
    private List<Location> road(Player source, Vector way, double range) {
        List<Location> road = new ArrayList<>(List.of(source.getLocation()));
        for (double d = Flock.ROAD; d <= range + 1e-6; d += Flock.ROAD) {
            Location last = road.getLast(), next = targeting.ground(last.clone().add(way.clone().multiply(Flock.ROAD)), 1, 3);
            if (next == null || next.getY() - last.getY() > 1.1 || targeting.protectedAt(next) || !targeting.clear(last.clone().add(0, 1.2, 0), next.clone().add(0, 1.2, 0))) break;
            road.add(next);
        }
        return road;
    }

    private boolean duel(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        round(cast, target, cast.origin, (int) passive(cast.source, "chicken_rooster_streak", "more", 0));
        return true;
    }
    /** He comes from a place and fights one opponent. If that one falls he may have some rounds left for the next. */
    private void round(Cast cast, LivingEntity target, Location from, int left) {
        boolean streak = knows(cast.source, "chicken_rooster_streak");
        Vector view = target.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (view.lengthSquared() < .01) view = Targeting.flat(cast.source);
        Vector side = new Vector(view.getZ(), 0, -view.getX()).normalize();
        show(cast, target.getLocation(), view, new ChickenVfx.Duel(follow(cast, target, 0), target.getWidth(), target.getHeight(), Math.min(6, view.length()), streak));
        Flock flock = flock(cast.source);
        flock.watch(target::getLocation, 3.2, ChickenVfx.Duel.END);
        later(cast, ChickenVfx.Duel.KICK, () -> { if (hit(cast, target, cast.power() * .22)) controls.push(target, side.clone().multiply(-.15).setY(.2)); });
        later(cast, ChickenVfx.Duel.SPIN, () -> { if (hit(cast, target, cast.power() * .28)) controls.push(target, side.clone().multiply(-.1).setY(.28)); });
        later(cast, ChickenVfx.Duel.DIVE, () -> {
            if (!hit(cast, target, cast.power() * .5 * (.6 + .4 * flock.crowd()))) return;
            controls.stun(cast.source, target, cast.ticks("stun"));
            dizzy.add(cast.source, target, 1, 1, Math.max(20, cast.ticks("stun")));
        });
        if (!streak) return;
        later(cast, ChickenVfx.Duel.HEEL, () -> { if (hit(cast, target, cast.power() * passive(cast.source, "chicken_rooster_streak", "kick", 0))) controls.push(target, side.clone().multiply(-.4).setY(.25)); });
        boolean[] over = {false};
        if (left > 0) every(cast, 1, 1, ChickenVfx.Duel.ENCORE, i -> {
            if (over[0] || !target.isDead() && target.isValid()) return;
            over[0] = true;
            Location ring = target.getLocation();
            targeting.around(cast.source, ring, passive(cast.source, "chicken_rooster_streak", "reach", 0), 4).stream().filter(next -> !next.equals(target) && !family(next)).findFirst()
                    .ifPresent(next -> later(cast, 6, () -> { if (!next.isDead() && next.isValid()) round(cast, next, ring, left - 1); }));
        });
    }

    private boolean supply(Cast cast) {
        Player source = cast.source;
        Location at = stall(source, Targeting.flat(source), 2.1);
        show(cast, at, Targeting.flat(source), new ChickenVfx.GoldenEgg());
        later(cast, ChickenVfx.GoldenEgg.CRACK, () -> {
            List<Player> hungry = targeting.allies(source, source.getLocation(), cast.value("range")).stream()
                    .sorted(Comparator.comparingDouble(p -> p.getHealth() / p.getMaxHealth())).limit(2).toList();
            if (hungry.isEmpty()) return;
            for (int i = 0; i < 2; i++) serve(cast, at.clone().add(0, .8, 0), hungry.get(i % hungry.size()), i, hungry.size() == 1 ? 2 : 1);
        });
        return true;
    }
    /** One yolk on its way to a friend. Both go to the same person when nobody else is there. */
    private void serve(Cast cast, Location from, Player friend, int yolk, int portions) {
        Anchor anchor = new Anchor(v(from));
        show(cast, from, Targeting.flat(cast.source), new ChickenVfx.Yolk(anchor, yolk));
        int flight = ChickenVfx.Yolk.FLIGHT + yolk * 4;
        // One's own breakfast comes in low, below the eyes.
        double arc = friend.equals(cast.source) ? .2 : 1.6;
        every(cast, 1, 1, flight, i -> {
            // Whoever died or went elsewhere in the meantime gets no breakfast.
            if (friend.isDead() || !friend.getWorld().equals(from.getWorld())) { anchor.end(); return; }
            double t = (i + 1.0) / flight;
            anchor.move(v(from).lerp(v(Targeting.chest(friend)), VfxShapes.smooth(t)).add(new V(0, Math.sin(Math.PI * t) * arc, 0)));
            if (i < flight - 1) return;
            anchor.end();
            heal(cast, friend, cast.value("heal"));
            if (yolk == 0 && portions == 2) return;
            armour(cast, friend, cast.value("shell") * portions, cast.ticks("duration"), true);
        });
    }
    /** A shield that looks like half a golden egg, until it is used up. */
    private void armour(Cast cast, Player friend, double share, int ticks, boolean shown) {
        if (shield(cast, friend, share, ticks) <= 0 || !shown) return;
        Anchor shell = follow(cast, friend, 0);
        show(cast, friend.getLocation(), Targeting.flat(friend), new ChickenVfx.Shell(shell, ticks), VisualStage.STATUS);
        every(cast, 5, 5, ticks / 5, k -> { if (hub.shieldLeft(cast.source, friend, cast.skill) <= 0) shell.end(); });
    }

    private boolean nest(Cast cast) {
        Player source = cast.source;
        Location floor = targeting.ground(cast.origin, 1, 6);
        if (floor == null) return refuse(source, "母雞要坐在地上才行。");
        Nest old = nests.remove(source.getUniqueId());
        if (old != null) old.anchor.end();
        double radius = cast.value("radius");
        int ticks = cast.ticks("duration"), pecks = Math.max(1, ticks / 20);
        Anchor anchor = new Anchor(v(floor));
        show(cast, floor, Targeting.flat(source), new ChickenVfx.Brood(anchor, radius, ticks));
        flock(source).watch(() -> floor, radius + .6, ChickenVfx.Brood.LAND + ticks);
        later(cast, ChickenVfx.Brood.LAND, () -> {
            for (LivingEntity target : targeting.around(source, floor, radius + .8, 3)) {
                hit(cast, target, cast.power() * .35);
                shove(cast, target, floor, .75, .3);
            }
            Nest nest = new Nest(cast, floor, anchor, now() + ticks);
            nests.put(source.getUniqueId(), nest);
            every(cast, 14, 20, pecks, i -> {
                for (Player friend : targeting.allies(source, floor, radius)) if (sheltered(nest, friend)) nest.guests.add(friend.getUniqueId());
                LivingEntity target = nest.grudge != null && targeting.enemy(source, nest.grudge) && !family(nest.grudge) && nest.grudge.getLocation().distance(floor) <= radius + 4 ? nest.grudge
                        : targeting.around(source, floor, radius + 2.5, 3).stream().filter(one -> !family(one)).findFirst().orElse(null);
                if (target == null) return;
                anchor.turn(v(target.getLocation().toVector().subtract(floor.toVector()).setY(0)));
                anchor.value = target.getLocation().distance(floor); anchor.phase++;
                later(cast, ChickenVfx.Brood.PECK, () -> {
                    if (!hit(cast, target, cast.power() * .65 / pecks)) return;
                    show(cast, Targeting.chest(target), Targeting.flat(source), new ChickenVfx.Bump(.8));
                });
            });
            later(cast, ticks, () -> {
                anchor.end();
                if (nests.remove(source.getUniqueId(), nest) && knows(source, "chicken_nest_gold")) reward(cast, floor, nest.guests.size());
            });
        });
        return true;
    }
    private boolean sheltered(Nest nest, Player player) {
        if (nest.until <= now() || !nest.at.getWorld().equals(player.getWorld()) || !targeting.ally(nest.cast.source, player)) return false;
        Location at = player.getLocation();
        return Math.hypot(at.getX() - nest.at.getX(), at.getZ() - nest.at.getZ()) <= nest.cast.value("radius") && Math.abs(at.getY() - nest.at.getY()) < 3;
    }

    private boolean dawn(Cast cast) {
        Player source = cast.source;
        Location wanted = targeting.landing(source, cast.origin.clone().add(Targeting.flat(source).multiply(2.8)));
        Location at = wanted == null ? cast.origin : wanted;
        double radius = cast.value("radius");
        show(cast, at, Targeting.flat(source), new ChickenVfx.Dawn(radius));
        Flock flock = flock(source);
        flock.watch(() -> at, 2.6, ChickenVfx.Dawn.CROW + 12);
        later(cast, ChickenVfx.Dawn.CROW, () -> {
            for (Player friend : targeting.allies(source, at, radius)) controls.cleanse(friend);
            flock.frenzy = now() + cast.ticks("frenzy");
            List<LivingEntity> targets = targeting.around(source, at, radius, 5);
            for (int i = 0; i < targets.size(); i++) {
                LivingEntity target = targets.get(i);
                double k = cast.power() * (i == 0 ? 1 : SECONDARY);
                // The crow needs a moment to reach those farther away.
                later(cast, ChickenVfx.Dawn.delay(target.getLocation().distance(at), radius), () -> {
                    if (!hit(cast, target, k)) return;
                    controls.stun(source, target, cast.ticks("stun"));
                    dizzy.add(source, target, 1, 1, Math.max(20, cast.ticks("stun")));
                });
            }
        });
        return true;
    }

    // ---- the capsule machine

    private boolean gacha(Cast cast) {
        Player source = cast.source;
        Vector ahead = Targeting.flat(source);
        Location spot = stall(source, ahead, 2.9);
        Last before = last.get(source.getUniqueId());
        List<Prize> reel = Prize.reel(before == null ? null : before.prize);
        Prize fate = Prize.draw(reel, VfxShapes.noise(cast.seed, 0));
        // The reel starts where it has to, so that it ends on this egg when nobody interferes.
        int first = Math.floorMod(reel.indexOf(fate) - (GachaVfx.Machine.SLOTS - 1), reel.size());
        Turn turn = new Turn(new Anchor(v(spot)), spot.clone().subtract(ahead.clone().multiply(GachaVfx.Machine.ROLL)), reel, first);
        show(cast, spot, ahead, new GachaVfx.Machine(turn.machine));
        int length = GachaVfx.Machine.LAND + GachaVfx.Machine.SLOT * GachaVfx.Machine.SLOTS;
        // What the player sees is a little late.
        int late = 1 + Math.clamp(source.getPing() / 50, 0, 3);
        Mode wait = enter(cast, length);
        wait.each(age -> {
            turn.show(turn.at(age));
            if (age == GachaVfx.Machine.LAND) again(cast, length - age, wait::stop);
        }).onEnd(end -> {
            close(cast);
            if (end == Mode.End.BROKEN) { leave(source, turn); return; }
            Prize prize = end == Mode.End.CHOICE ? turn.at(wait.age() - late) : fate;
            turn.show(prize); turn.out = true; turn.machine.value = GachaVfx.Machine.OUT;
            last.put(source.getUniqueId(), new Last(prize, now()));
            enter(cast, GachaVfx.Machine.HATCH).onEnd(how -> {
                turns.remove(source.getUniqueId(), turn);
                if (how == Mode.End.BROKEN) { turn.machine.end(); return; }
                turn.machine.value = GachaVfx.Machine.OPEN;
                if (prize == Prize.DUD) later(cast, GachaVfx.Machine.SHAME, turn.machine::end); else turn.machine.end();
                switch (prize) {
                    case DIVE -> dive(cast, turn.egg);
                    case CHILI -> breathe(cast);
                    case GOLD -> bless(cast, turn.egg);
                    case RAMPAGE -> rampage(cast, turn.egg);
                    case DUD -> refund(cast);
                }
            });
        });
        turns.put(source.getUniqueId(), turn);
        turn.show(turn.at(0));
        return true;
    }
    private void leave(Player source, Turn turn) { turns.remove(source.getUniqueId(), turn); turn.machine.end(); }
    /** A place for something large that does not stand in the way: so far ahead on the right, on the left, or wherever there is room. */
    private Location stall(Player source, Vector ahead, double far) {
        Vector right = new Vector(-ahead.getZ(), 0, ahead.getX());
        for (double[] way : new double[][]{{far, 1.5}, {far, -1.5}, {1.8, 1.8}, {1.8, -1.8}, {-.4, 2}, {-.4, -2}}) {
            Location at = targeting.landing(source, source.getLocation().add(ahead.clone().multiply(way[0])).add(right.clone().multiply(way[1])));
            if (at != null && targeting.clear(source.getEyeLocation(), at.clone().add(0, 1, 0))) return at;
        }
        return source.getLocation();
    }
    /** What a press would stop on now, or null when no machine is running. */
    Prize shown(Player source) { Turn turn = turns.get(source.getUniqueId()); return turn == null ? null : turn.shown; }

    /** The hen lands where the caster looks, or on the nearest enemy when he looks at the sky. */
    private void dive(Cast cast, Location egg) {
        Player source = cast.source;
        Location wanted = targeting.aimGround(source, DIVE_RANGE), at = wanted != null ? wanted
                : targeting.around(source, source.getLocation(), DIVE_RANGE, 8).stream().map(target -> targeting.ground(target.getLocation())).filter(Objects::nonNull).findFirst().orElse(egg);
        double radius = cast.value("radius");
        Vector away = at.toVector().subtract(source.getLocation().toVector()).setY(0);
        double near = away.length();
        show(cast, at, near < .1 ? Targeting.flat(source) : away, new ChickenVfx.Descent(radius, Math.max(0, ChickenVfx.Descent.ROOM - near)));
        flock(source).watch(() -> at, radius + 1.2, ChickenVfx.Descent.BURST);
        later(cast, ChickenVfx.Descent.LAND, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 6), cast.power() * .6)) {
                controls.stun(source, target, 24);
                dizzy.add(source, target, 1, 1, 24);
                shove(cast, target, at, .35, .55);
            }
        });
        later(cast, ChickenVfx.Descent.BURST, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 6), cast.power() * .4)) shove(cast, target, at, .7, .4);
            for (int i = 0; i < BROOD; i++) hatch(source, around(at, 1.2 + i % 3 * .5, i, BROOD), false);
        });
    }
    private Location around(Location at, double far, int i, int all) {
        Location spot = targeting.ground(at.clone().add(new Vector(0, 0, far).rotateAroundY(Math.PI * 2 * i / all)));
        return spot == null ? at : spot;
    }

    private void breathe(Cast cast) {
        Player source = cast.source;
        int ticks = cast.ticks("breath"), pulses = Math.max(1, ticks / PULSE);
        Anchor head = new Anchor(v(source.getEyeLocation()));
        aim(source, head);
        show(cast, source.getEyeLocation(), source.getEyeLocation().getDirection(), new GachaVfx.Chili(head, ticks));
        Mode mode = enter(cast, GachaVfx.Chili.BITE + ticks);
        states.put(source.getUniqueId(), Prize.CHILI);
        mode.each(age -> {
            aim(source, head);
            int t = age - GachaVfx.Chili.BITE;
            if (t < 0 || t % PULSE != 0) return;
            for (LivingEntity target : hitAll(cast, inFire(source, GachaVfx.Chili.RANGE), cast.power() / pulses)) singed.add(source, target, 1, 1, PULSE * 3);
        }).onEnd(end -> {
            states.remove(source.getUniqueId());
            head.end();
            if (end == Mode.End.BROKEN) return;
            show(cast, source.getEyeLocation(), source.getEyeLocation().getDirection(), new GachaVfx.Burp(head.value));
            for (LivingEntity target : hitAll(cast, inFire(source, GachaVfx.Chili.RANGE), cast.power() * LAST)) shove(cast, target, source.getLocation(), .8, .35);
        });
    }
    private void aim(Player source, Anchor head) {
        Location eye = source.getEyeLocation();
        head.move(v(eye)).turn(v(eye.getDirection()));
        head.value = targeting.reach(eye, eye.getDirection(), GachaVfx.Chili.RANGE);
    }
    private List<LivingEntity> inFire(Player source, double range) {
        Location eye = source.getEyeLocation();
        return targeting.cone(source, eye, eye.getDirection(), range, GachaVfx.Chili.DEGREES);
    }

    private void bless(Cast cast, Location egg) {
        Player source = cast.source;
        show(cast, egg, Targeting.flat(source), new GachaVfx.Rain(cast.value("share")));
        fill(cast, egg);
        later(cast, GachaVfx.Rain.BURST, () -> {
            List<Player> friends = targeting.allies(source, source.getLocation(), cast.value("share"));
            for (int i = 0; i < friends.size(); i++) {
                heal(cast, friends.get(i), cast.value("heal"));
                // Everybody gets the shield, the nearest five also something to wear.
                armour(cast, friends.get(i), cast.value("shell"), SHELL, i < 5);
            }
        });
    }
    /** As many birds as there is room for, a few in every tick. */
    private void fill(Cast cast, Location at) {
        Player source = cast.source;
        int missing = cap(source) - flock(source).birds.size();
        if (missing > 0) every(cast, 1, 1, (missing + 2) / 3, step -> {
            for (int i = 0; i < 3 && flock(source).birds.size() < cap(source); i++) hatch(source, around(at, .8 + step % 4 * .4, step * 3 + i, 11), false);
        });
    }

    private void rampage(Cast cast, Location egg) {
        Player source = cast.source;
        int ticks = cast.ticks("frenzy");
        Flock flock = flock(source);
        fill(cast, egg);
        flock.rampage(cast);
        flock.frenzy = Math.max(flock.frenzy, now() + ticks);
        Anchor cloud = new Anchor(v(egg));
        show(cast, egg, Targeting.flat(source), new GachaVfx.Brawl(cloud, ticks));
        show(cast, egg, Targeting.flat(source), new ChickenVfx.Plumes(10, 3, 2.4));
        Mode mode = enter(cast, ticks);
        states.put(source.getUniqueId(), Prize.RAMPAGE);
        mode.each(age -> {
            if (age % 4 == 1) {
                LivingEntity target = targeting.aim(source, Flock.SIGHT);
                if (target != null) flock.choose(target);
            }
            LivingEntity victim = flock.mobbed();
            cloud.value = victim == null ? 0 : victim.getWidth();
            // The cloud rolls from one victim to the next.
            if (victim != null) cloud.move(cloud.at().lerp(v(victim.getLocation()), .4));
        }).onEnd(end -> {
            states.remove(source.getUniqueId());
            if (flock.rampage == cast) flock.rampage(null);
            cloud.end();
            LivingEntity victim = flock.mobbed();
            if (end != Mode.End.BROKEN && victim != null && hit(cast, victim, cast.power() * LAST)) shove(cast, victim, source.getLocation(), .5, .55);
        });
    }

    /** Nothing in it. The coin comes back, and the machine may be tried again soon. */
    private void refund(Cast cast) {
        Player source = cast.source;
        source.sendMessage("§7空蛋。神雞不想談這件事，魔力退你。");
        mana(source, cast.talent.mana());
        var skills = plugin.getTalentSkillManager();
        if (skills != null) hasten(source, cast.skill, Math.max(0, skills.remaining(source, cast.skill) / 1000.0 - cast.value("retry")));
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        Flock flock = flock(source);
        flock.struck = target;
        if (++flock.hits < HITS_PER_CHICK - (int) passive(source, "chicken_coop", "faster", 0)) return;
        flock.hits = 0;
        hatch(source, beside(source), true);
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        for (Nest nest : nests.values()) if (sheltered(nest, victim)) nest.grudge = attacker;
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        if (attacker == null) return;
        double guard = 0;
        for (Nest nest : nests.values()) if (sheltered(nest, victim)) guard = Math.max(guard, nest.cast.value("guard"));
        if (guard > 0) TalentMitigation.reduce(event, guard);
    }
    @Override public void crouched(Player source, boolean down) {
        if (!down || !knows(source, "chicken_glide") || source.isOnGround() || source.isFlying() || source.isGliding() || source.isInWater() || source.isInsideVehicle() || hub.controls().held(source) || glides.getOrDefault(source.getUniqueId(), 0L) > now()) return;
        Flock flock = flocks.get(source.getUniqueId());
        if (flock == null || flock.birds.isEmpty()) return;
        Cast cast = proc(source, "chicken_glide");
        glides.put(source.getUniqueId(), now() + cast.ticks("cooldown"));
        Anchor anchor = follow(cast, source, 0);
        show(cast, new ChickenVfx.Glide(anchor, RIDE));
        every(cast, 1, 1, RIDE, i -> {
            source.setFallDistance(0);
            if (i > 4 && (source.isOnGround() || source.isInWater()) || hub.controls().held(source)) { anchor.end(); cast.stop(); return; }
            Vector ahead = Targeting.flat(source).multiply(.4);
            source.setVelocity(ahead.setY(i < 5 ? .34 - i * .05 : -.11 + Math.sin(i * .9) * .04));
            if (i == RIDE - 1) anchor.end();
        });
    }
    @Override public boolean lastStand(EntityDamageEvent event, Player victim) {
        Flock flock = flocks.get(victim.getUniqueId());
        if (flock == null || flock.birds.size() < 3 || !knows(victim, "chicken_rescue") || rescues.getOrDefault(victim.getUniqueId(), 0L) > now()) return false;
        Cast cast = proc(victim, "chicken_rescue");
        rescues.put(victim.getUniqueId(), now() + cast.ticks("cooldown"));
        victim.setHealth(Math.max(1, victim.getMaxHealth() * cast.value("health")));
        victim.setNoDamageTicks(ChickenVfx.Litter.TICKS + 6);
        victim.sendMessage("§e雞群扛起你就跑！");
        Anchor anchor = follow(cast, victim, 0);
        Vector way = escape(event, victim);
        show(cast, victim.getLocation(), way, new ChickenVfx.Litter(anchor));
        flock.carry(ChickenVfx.Litter.TICKS);
        if (!rush(cast, way, 8, ChickenVfx.Litter.TICKS, at -> {}, anchor::end)) later(cast, ChickenVfx.Litter.TICKS, anchor::end);
        return true;
    }
    /** Away from whoever dealt the blow, or straight back. */
    private Vector escape(EntityDamageEvent event, Player victim) {
        Entity from = event instanceof org.bukkit.event.entity.EntityDamageByEntityEvent blow ? blow.getDamager() : null;
        Vector away = from == null ? Targeting.flat(victim).multiply(-1) : victim.getLocation().toVector().subtract(from.getLocation().toVector()).setY(0);
        if (away.lengthSquared() < .01) away = Targeting.flat(victim).multiply(-1);
        for (double turn : new double[]{0, .7, -.7, 1.4, -1.4}) {
            Vector way = away.clone().rotateAroundY(turn).normalize();
            Location goal = targeting.slide(victim, way, 8);
            if (goal != null && goal.distance(victim.getLocation()) > 4) return way;
        }
        return away.normalize();
    }
    @Override public String gauge(Player player) {
        Turn turn = turns.get(player.getUniqueId());
        Mode mode = mode(player);
        Prize prize = turn != null ? turn.shown : states.get(player.getUniqueId());
        String state = mode == null || prize == null ? null : turn == null ? mode.bar(prize.code + prize.title) : prize.code + (turn.out ? "§l" : "● ") + prize.title;
        String birds = birds(player);
        if (state == null) state = state(player);
        return state == null ? birds : birds == null ? state : state + " " + birds;
    }
    private String birds(Player player) {
        Flock flock = flocks.get(player.getUniqueId());
        if (flock == null || flock.birds.isEmpty()) return null;
        int hens = flock.hens(), chicks = flock.birds.size() - hens;
        return (chicks > 0 ? "§e小雞 " + chicks : "") + (chicks > 0 && hens > 0 ? " " : "") + (hens > 0 ? "§6母雞 " + hens : "") + (flock.frenzy > now() ? " §c亢奮" : "");
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
        // A peck can kill another farmer, who then loses his flock in the middle of this round.
        for (Flock flock : List.copyOf(flocks.values())) {
            flock.tick(now);
            if (now % 10 != 0 || flock.pecks.isEmpty() || flocks.get(flock.owner.getUniqueId()) != flock) continue;
            Cast mad = flock.rampage, cast = mad != null ? mad : proc(flock.owner, null);
            double most = mad == null ? CROWDED : mad.power() * (1 - LAST / 2) / (mad.ticks("frenzy") / 10.0), beak = mad == null ? 1 : most / (MOB * PECK);
            Map<LivingEntity, Double> due = new LinkedHashMap<>(flock.pecks);
            flock.pecks.clear();
            due.forEach((target, k) -> { hit(cast, target, Math.min(mad == null || flock.first(target) ? most : most * SECONDARY, k * beak)); ruffled.add(flock.owner, target, 1, 1, 14); });
        }
        if (now % 200 == 0) for (Map<UUID, Long> ready : List.of(rescues, glides)) ready.values().removeIf(at -> at <= now);
        if (now % 200 == 0) last.values().removeIf(one -> one.at < now - 36000);
    }
    @Override protected void onCancel(Player player) {
        super.onCancel(player);
        flocks.remove(player.getUniqueId());
        Nest nest = nests.remove(player.getUniqueId());
        if (nest != null) nest.anchor.end();
    }
    @Override protected void onForget(LivingEntity target) {
        super.onForget(target);
        for (Flock flock : flocks.values()) flock.forget(target);
        for (Nest nest : nests.values()) if (target.equals(nest.grudge)) nest.grudge = null;
    }
    @Override protected void onClear() { super.onClear(); flocks.clear(); nests.values().forEach(nest -> nest.anchor.end()); nests.clear(); last.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO), b = new Anchor(V.ZERO);
        return switch (skill) {
            case "chicken_egg" -> {
                V hand = new V(-.3, 1.4, .4), crown = new V(0, 1.85, 8), floor = new V(2, .02, 6.5);
                yield new Preview(Timeline.of(96).each(t -> {
                    a.move(hand.lerp(crown, Math.min(1, t / 8.0)).add(new V(0, Math.sin(Math.PI * Math.min(1, t / 8.0)) * .7, 0))); if (t >= 8) a.end();
                    double far = Math.clamp((t - 34) / 8.0, 0, 1);
                    b.move(hand.lerp(floor, far).add(new V(0, Math.sin(Math.PI * far) * 1.3, 0))); if (t >= 42) b.end();
                }).add(0, new ChickenVfx.Scarecrow(96), new V(0, 0, 8), new V(0, 0, 1)).add(0, new ChickenVfx.Toss(a, false, false)).add(8, new ChickenVfx.Splat(false, false), crown)
                        .add(8, MarkField.sample(ChickenVfx::hat, 1), new V(0, .05, 8)).add(34, new ChickenVfx.Toss(b, true, false)).add(42, new ChickenVfx.Splat(true, true), floor).add(50, new ChickenVfx.Hatch(), floor.add(new V(.9, 0, -.4))), Stand.FEET);
            }
            case "chicken_feed" -> new Preview(new ChickenVfx.Feast(3.3, ChickenVfx.Feast.WARN + 90, new V(0, 1.3, -6)), Stand.AHEAD);
            case "chicken_stampede" -> new Preview(Timeline.of(64).add(0, new ChickenVfx.Charge(Collections.nCopies(25, 0.0), 0, 2)).add(ChickenVfx.Charge.arrival(1, 12), new ChickenVfx.Plumes(11, 2.8, 2), new V(0, 0, 12)), Stand.FEET);
            case "chicken_rooster" -> new Preview(Timeline.of(74).add(0, new ChickenVfx.Scarecrow(74)).add(0, new ChickenVfx.Duel(a, .6, 1.8, 5, false)), Stand.AHEAD);
            case "chicken_supply" -> {
                int crack = ChickenVfx.GoldenEgg.CRACK, flight = ChickenVfx.Yolk.FLIGHT;
                V egg = new V(0, 0, 2.2), from = new V(0, .8, 2.2), friend = new V(-2.6, 0, 1.4);
                yield new Preview(Timeline.of(110).each(t -> {
                    double first = VfxShapes.smooth(Math.clamp((t - crack) / (double) flight, 0, 1)), second = VfxShapes.smooth(Math.clamp((t - crack) / (flight + 4.0), 0, 1));
                    a.move(from.lerp(new V(0, 1, 0), first).add(new V(0, Math.sin(Math.PI * first) * 1.6, 0))); if (first >= 1) a.end();
                    b.move(from.lerp(friend.add(new V(0, 1, 0)), second).add(new V(0, Math.sin(Math.PI * second) * 1.6, 0))); if (second >= 1) b.end();
                }).add(0, new ChickenVfx.GoldenEgg(), egg).add(crack, new ChickenVfx.Yolk(a, 0)).add(crack, new ChickenVfx.Yolk(b, 1))
                        .add(crack + flight, new ChickenVfx.Shell(new Anchor(V.ZERO), 60)).add(crack + flight + 4, new ChickenVfx.Shell(new Anchor(V.ZERO), 56), friend), Stand.FEET);
            }
            case "chicken_nest" -> new Preview(Timeline.of(124).each(t -> { if (t == 40 || t == 64 || t == 84) a.turn(VfxMath.polar(1, t * .9, 0)).phase++; }).add(0, new ChickenVfx.Brood(a, 3, 100)), Stand.FEET);
            case "chicken_dawn" -> new Preview(Timeline.of(50).add(0, new ChickenVfx.Dawn(7.5), new V(0, 0, 2.8)), Stand.FEET);
            // Another egg every few seconds, as in real life.
            case "chicken_gacha" -> new Preview(show(Prize.values()[(int) Math.floorMod(seed + now() / 40, 5L)]), Stand.FEET);
            case "chicken_coop" -> new Preview(new ChickenVfx.Parade(1, 6), Stand.AHEAD);
            case "chicken_glide" -> new Preview(Timeline.of(64).each(t -> { double i = Math.min(t, 44); a.move(new V(0, 2.6 * VfxShapes.out(VfxShapes.span(i, 0, 8)) * (1 - VfxShapes.span(i, 8, 44)), i * .12)); if (t >= 44) a.end(); })
                    .add(0, new ChickenVfx.Glide(a, 44)), Stand.FEET);
            case "chicken_rescue" -> new Preview(Timeline.of(40).each(t -> { a.move(new V(0, 0, Math.min(t, ChickenVfx.Litter.TICKS) * .57)); if (t >= ChickenVfx.Litter.TICKS) a.end(); }).add(0, new ChickenVfx.Litter(a)), Stand.FEET);
            default -> super.preview(skill, seed);
        };
    }
    /** The machine beside the viewer, and what is in this egg. */
    static Timeline show(Prize prize) {
        int stop = GachaVfx.Machine.LAND + 5 * GachaVfx.Machine.SLOT + 2, open = stop + GachaVfx.Machine.HATCH;
        Anchor machine = new Anchor(V.ZERO), a = new Anchor(V.ZERO);
        V spot = new V(-1.5, 0, 2.9), egg = spot.sub(new V(0, 0, GachaVfx.Machine.ROLL)), foe = new V(.6, 0, 6);
        List<Prize> reel = List.of(Prize.values());
        int first = Math.floorMod(prize.ordinal() - 5, reel.size());
        int length = open + switch (prize) { case DIVE -> 132; case CHILI -> 112; case GOLD -> 80; case RAMPAGE -> 104; case DUD -> GachaVfx.Machine.SHAME + 16; };
        Timeline scene = Timeline.of(length).each(t -> {
            machine.phase = t >= stop ? prize.ordinal() : reel.get((first + Math.max(0, t - GachaVfx.Machine.LAND) / GachaVfx.Machine.SLOT) % 5).ordinal();
            machine.value = t >= open ? GachaVfx.Machine.OPEN : t >= stop ? GachaVfx.Machine.OUT : GachaVfx.Machine.RUNNING;
            if (t >= open + (prize == Prize.DUD ? GachaVfx.Machine.SHAME : 0)) machine.end();
        }).add(0, new GachaVfx.Machine(machine), spot);
        return switch (prize) {
            case DIVE -> scene.add(open, new ChickenVfx.Descent(6, 0), new V(0, 0, 8));
            case CHILI -> {
                V eye = new V(0, 1.62, 0);
                yield scene.each(t -> {
                    // It looks around with the fire before it says goodbye.
                    a.turn(new V(Math.sin((t - open) * .06) * .3 + .1, -.09, 1)); a.value = 8;
                    if (t >= open + 90) a.end();
                }).add(open + 6, new ChickenVfx.Scarecrow(100), foe).add(open, new GachaVfx.Chili(a, 90), eye).add(open + 90, new GachaVfx.Burp(8), eye, new V(.1, -.09, 1));
            }
            case GOLD -> scene.add(open, new GachaVfx.Rain(8), egg).add(open + GachaVfx.Rain.BURST + 6, new ChickenVfx.Shell(new Anchor(V.ZERO), 50));
            case RAMPAGE -> scene.each(t -> { a.value = t > open + 14 ? .6 : 0; if (t >= open + 80) a.end(); })
                    .add(open + 14, new ChickenVfx.Scarecrow(90), foe).add(open, new ChickenVfx.Plumes(6, 3, 2.4), egg).add(open, new GachaVfx.Brawl(a, 80), foe);
            case DUD -> scene;
        };
    }
}
