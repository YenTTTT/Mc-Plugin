package com.customrpg.talents.series.beast;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Summons.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * The player leads a pack. Basic hits say whom it hunts, every bite colours the paw print over that enemy, and a
 * full print is the moment to strike. Forms change what the basic hits themselves do.
 */
public final class BeastSeries extends SeriesRuntime {
    /** Four toes and a pad: how much blood the print over the prey can show. */
    static final int FULL = 5;
    private static final String WOLVES = "wolf";
    private static final int SCENT = 240, RED = 80, GATE = 10, BITE = 40, BITES = 30, BLEED = 60, SPRING = 30;
    private static final double LEAP = .25, SPLASH = .4, LOST = 28;
    private static final NamespacedKey SPEED = new NamespacedKey("customrpg", "beast_form_speed"), FIRM = new NamespacedKey("customrpg", "beast_form_firmness");
    enum Shape {
        WOLF("狼形"), BEAR("熊形"), FOX("狐形");
        private final String title;
        Shape(String title) { this.title = title; }
    }
    private static final class Form {
        final Cast cast; final Shape shape; final Anchor anchor; final FormVfx.Cloak cloak; final long until; long next; int blows;
        Form(Cast cast, Shape shape, Anchor anchor, FormVfx.Cloak cloak, long until) { this.cast = cast; this.shape = shape; this.anchor = anchor; this.cloak = cloak; this.until = until; }
        /** The fox slips out of one blow. The anchor holds it, so the effect shows it too. */
        boolean nimble() { return shape == Shape.FOX && anchor.value > .5; }
    }
    /** Everything this branch remembers about one player. */
    private static final class Pack {
        final Player leader; LivingEntity prey; Form form;
        /** Until when the print is closed: full and waiting, or about to be spent. Zero while it can take blood. */
        long closed;
        long struck = -1, stained = -GATE, frenzy;
        /** While something great is on stage, the small signs of bites and blows make room for it. */
        long quiet;
        void hush(long until) { quiet = Math.max(quiet, until); }
        Pack(Player leader) { this.leader = leader; }
    }
    private final Marks scent = marks(BeastVfx::prey);
    private final Map<UUID, Pack> packs = new HashMap<>();

    public BeastSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.BEAST);
        active("beast_call", this::call).value("pack", 1, 4).value("stay", 8, 40);
        active("beast_hunt", this::hunt).value("range", 6, 24).value("step", 0, .19).value("splash", 1, 5);
        active("beast_wolf", this::wolf).value("range", 4, 20).value("blood", 0, 5).value("duration", 4, 20).value("speed", 0, .4).value("bleed", 0, .5);
        active("beast_bees", this::bees).value("range", 6, 20).value("stings", 4, 20).value("slow", 0, .5);
        active("beast_bear", this::bear).value("radius", 1.5, 5).value("stun", 0, 1.5).value("duration", 4, 20).value("guard", 0, .3).value("swipe", 0, .3);
        active("beast_roar", this::roar).value("range", 4, 12).value("weaken", 0, .3).value("time", 1, 8).value("frenzy", 1, 12);
        active("beast_fox", this::fox).value("fires", 1, 8).value("distance", 4, 12).value("duration", 4, 20).value("wisp", 0, .3);
        ultimate("beast_king", this::king).value("length", 10, 26).value("width", 5, 12);
        passive("beast_pack").value("wolves", 0, 2).value("bite", 0, .5);
        passive("beast_bond").value("heal", 0, .08);
        passive("beast_trail").value("radius", 3, 14).value("blood", 0, 5).value("refund", 0, 5);
    }

    // ---- the prey

    private Pack pack(Player leader) { return packs.computeIfAbsent(leader.getUniqueId(), id -> new Pack(leader)); }
    private Form form(Player player) { Pack pack = packs.get(player.getUniqueId()); return pack == null || pack.form == null || pack.form.until <= now() ? null : pack.form; }
    private LivingEntity prey(Player leader) {
        Pack pack = packs.get(leader.getUniqueId());
        return pack == null || pack.prey == null || pack.prey.isDead() || !pack.prey.isValid() ? null : pack.prey;
    }
    private int blood(Player leader) { LivingEntity prey = prey(leader); return prey == null ? 0 : Math.max(0, scent.count(leader, prey) - 1); }
    /** Puts the scent on a target, or keeps it there. The blood of another one is lost. */
    private void track(Player leader, LivingEntity target) {
        if (target.isDead()) return;
        Pack pack = pack(leader);
        if (!target.equals(pack.prey)) {
            if (pack.prey != null) scent.take(leader, pack.prey);
            pack.prey = target; pack.closed = 0;
        }
        scent.add(leader, target, 1, Math.max(1, scent.count(leader, target)), SCENT);
    }
    /** Blood on the prey. A full print sends the whole pack, then stays red until it is spent or fades. */
    private void stain(Player leader, LivingEntity target, int amount) {
        Pack pack = packs.get(leader.getUniqueId());
        if (pack == null || !target.equals(pack.prey) || pack.closed != 0 || target.isDead()) return;
        if (scent.add(leader, target, amount, FULL + 1, SCENT) > FULL) { pack.closed = now() + RED; leap(leader, target); }
    }
    private void wash(Pack pack) {
        pack.closed = 0;
        if (pack.prey != null && scent.take(pack.leader, pack.prey) > 0 && !pack.prey.isDead()) scent.add(pack.leader, pack.prey, 1, 1, SCENT);
    }
    private void leap(Player leader, LivingEntity target) {
        Cast cast = proc(leader, null);
        pack(leader).hush(now() + BeastVfx.Leap.STRIKE);
        List<Summon> wolves = wolves(leader, target);
        show(cast, target.getLocation(), Targeting.flat(leader), new BeastVfx.Leap(follow(cast, target, 0), Math.max(1, 3 - wolves.size()), target.getHeight(), target.getWidth()), VisualStage.SKILL);
        later(cast, 4, () -> wolves.forEach(wolf -> spring(wolf.body, target)));
        later(cast, BeastVfx.Leap.STRIKE, () -> { if (hit(cast, target, LEAP)) share(leader, target.getLocation()); });
    }
    /** What the pack takes from its prey does the leader and the wolves good. */
    private void share(Player leader, Location from) {
        if (!knows(leader, "beast_bond")) return;
        Cast cast = proc(leader, "beast_bond");
        heal(cast, leader, cast.value("heal"));
        for (Summon wolf : hub.summons().of(leader, WOLVES)) {
            double most = health(wolf.body);
            wolf.body.setHealth(Math.min(most, wolf.body.getHealth() + most * cast.value("heal") * 2));
        }
        if (from.distance(leader.getLocation()) < 24) show(cast, from, Targeting.flat(leader), new BeastVfx.Bond(space(from, Targeting.flat(leader)), follow(cast, leader, 0)), VisualStage.STATUS);
    }
    /** The place and direction an effect is shown with, for effects that look for their anchors in the world. */
    private static VfxMath.Frame space(Location at, Vector direction) { return VfxMath.Frame.facing(v(at), v(direction), 0); }
    /** A target the leader could reach with a leap. */
    private boolean within(Player leader, LivingEntity target, double range) {
        return targeting.enemy(leader, target) && target.getLocation().distance(leader.getLocation()) <= range + target.getWidth() / 2 && targeting.clear(leader.getEyeLocation(), Targeting.chest(target));
    }

    // ---- 野性呼喚

    private static final DyeColor[] COLLARS = {DyeColor.LIME, DyeColor.YELLOW, DyeColor.WHITE, DyeColor.GREEN};
    private static final double[] SIZES = {1.12, .98, 1.05, 1.18};
    private static Wolf.Variant coat(int index) { return switch (index % 4) { case 0 -> Wolf.Variant.WOODS; case 1 -> Wolf.Variant.PALE; case 2 -> Wolf.Variant.CHESTNUT; default -> Wolf.Variant.BLACK; }; }
    private static double health(LivingEntity body) { var most = body.getAttribute(Attribute.MAX_HEALTH); return most == null ? body.getHealth() : most.getValue(); }

    private boolean call(Cast cast) {
        Player leader = cast.source;
        int extra = (int) passive(leader, "beast_pack", "wolves", 0), stay = cast.ticks("stay"), most = cast.count("pack") + extra;
        List<Summon> wolves = hub.summons().of(leader, WOLVES);
        for (Summon wolf : wolves) {
            hub.summons().extend(wolf, (int) (now() + stay - wolf.anchor.value)); wolf.anchor.value = now() + stay;
            wolf.body.setHealth(health(wolf.body));
        }
        // Those that are already here answer the howl with a jump.
        later(cast, 10, () -> hub.summons().of(leader, WOLVES).forEach(wolf -> wolf.body.setVelocity(new Vector(0, .42, 0))));
        Vector ahead = Targeting.flat(leader), side = new Vector(ahead.getZ(), 0, -ahead.getX());
        var frame = space(cast.origin, ahead);
        List<V> bushes = new ArrayList<>();
        double[][] places = {{2.5, -.2}, {-2.5, -.2}, {1.2, -2.8}};
        for (int i = 0; i < Math.min(Math.min(2 + extra, places.length), most - wolves.size()); i++) {
            Location at = targeting.landing(leader, cast.origin.clone().add(side.clone().multiply(places[i][0])).add(ahead.clone().multiply(places[i][1])));
            Location bush = at == null ? cast.origin : at;
            later(cast, BeastVfx.Call.BURST + i * 2, () -> summon(cast, bush, most, stay));
            bushes.add(frame.local(v(bush)));
        }
        show(cast, new BeastVfx.Call(bushes));
        return true;
    }
    private void summon(Cast cast, Location bush, int most, int stay) {
        Player leader = cast.source;
        List<Summon> wolves = hub.summons().of(leader, WOLVES);
        if (wolves.size() >= most) return;
        int coat = 0;
        while (contains(wolves, coat)) coat++;
        int chosen = coat;
        double k = cast.power() / BITES * (1 + passive(leader, "beast_pack", "bite", 0));
        Summon wolf = hub.summons().call(cast, Wolf.class, bush, new Nature(WOLVES, .4, k, BITE, 2.1, 1.35, stay), body -> dress(body, chosen));
        if (wolf == null) return;
        // The anchor keeps what the runtime does not tell: when the wolf goes, and which coat it wears.
        wolf.anchor.value = now() + stay; wolf.anchor.phase = chosen;
        wolf.brave().onAttack(this::bite);
        wolf.body.setVelocity(Targeting.flat(leader).multiply(.55).setY(.42));
    }
    private static boolean contains(List<Summon> wolves, int coat) { for (Summon wolf : wolves) if (wolf.anchor.phase == coat) return true; return false; }
    private static void dress(Wolf wolf, int coat) {
        var most = wolf.getAttribute(Attribute.MAX_HEALTH);
        double health = most == null ? 0 : most.getBaseValue();
        // Only a tame wolf shows its collar, but taming also gives it the health of a dog.
        wolf.setTamed(true);
        if (most != null) { most.setBaseValue(health); wolf.setHealth(health); }
        wolf.setCollarColor(COLLARS[coat % COLLARS.length]); wolf.setVariant(coat(coat));
        var size = wolf.getAttribute(Attribute.SCALE);
        if (size != null) size.setBaseValue(SIZES[coat % SIZES.length]);
    }
    private void bite(Summon wolf, LivingEntity target) {
        snap(wolf, target);
        Pack pack = packs.get(wolf.owner().getUniqueId());
        // Stirred up by a roar, it bites again before the others have closed their mouths.
        if (pack != null && pack.frenzy > now()) later(wolf.cast, BITE / 2, () -> {
            if (!wolf.gone() && targeting.enemy(wolf.owner(), target) && wolf.body.getLocation().distance(target.getLocation()) <= 3.5 + target.getWidth() / 2) snap(wolf, target);
        });
    }
    private void snap(Summon wolf, LivingEntity target) {
        Player leader = wolf.owner();
        if (!hub.summons().strike(wolf, target, wolf.nature.power())) return;
        if (prey(leader) == null) track(leader, target);
        Vector way = target.getLocation().toVector().subtract(wolf.body.getLocation().toVector()).setY(0);
        way = way.lengthSquared() < .01 ? Targeting.flat(leader) : way.normalize();
        wolf.body.setVelocity(way.clone().multiply(.22).setY(.24));
        if (pack(leader).quiet <= now()) show(wolf.cast, Targeting.chest(target), way, new BeastVfx.Bite(Math.clamp(target.getWidth() * 1.5, .9, 1.8)), VisualStage.STATUS);
        stain(leader, target, 1);
    }
    private List<Summon> wolves(Player leader, LivingEntity near) {
        Location at = near.getLocation();
        return hub.summons().of(leader, WOLVES).stream().filter(wolf -> wolf.body.getWorld().equals(at.getWorld()) && wolf.body.getLocation().distance(at) <= 14).toList();
    }
    private static void spring(LivingEntity body, LivingEntity target) {
        Vector way = target.getLocation().toVector().subtract(body.getLocation().toVector()).setY(0);
        double far = way.length();
        if (far > .5) body.setVelocity(way.multiply(Math.min(1.1, far * .14) / far).setY(.36));
    }

    // ---- 首領號令

    private boolean hunt(Cast cast) {
        Player leader = cast.source;
        double range = cast.value("range");
        LivingEntity marked = prey(leader), victim = marked != null && within(leader, marked, range) ? marked : targeting.aim(leader, range);
        if (victim == null) return noTarget(leader);
        track(leader, victim);
        int blood = Math.min(FULL, blood(leader));
        double k = cast.power() * (1 - cast.value("step") * (FULL - blood));
        // Nothing may change the print while everybody is in the air.
        pack(leader).closed = now() + BeastVfx.Hunt.STRIKE + 1;
        pack(leader).hush(now() + BeastVfx.Hunt.STRIKE + 6);
        Vector way = victim.getLocation().toVector().subtract(leader.getLocation().toVector()).setY(0);
        Vector ahead = way.lengthSquared() < .01 ? Targeting.flat(leader) : way.clone().normalize();
        show(cast, victim.getLocation(), ahead, new BeastVfx.Hunt(follow(cast, victim, 0), wolves(leader, victim).size() < 2, victim.getHeight(), victim.getWidth()));
        boolean flying = pounce(cast, victim, ahead, way.length());
        later(cast, BeastVfx.Hunt.STRIKE - 7, () -> wolves(leader, victim).forEach(wolf -> spring(wolf.body, victim)));
        later(cast, BeastVfx.Hunt.STRIKE, () -> {
            if (flying) leader.setVelocity(new Vector(0, 0, 0));
            Pack pack = packs.get(leader.getUniqueId());
            if (pack != null && victim.equals(pack.prey)) wash(pack);
            Location at = victim.getLocation();
            show(cast, Targeting.chest(victim), ahead, new BeastVfx.Rend(4, 2, 1.1 + .12 * blood, .62, 3 + blood, victim.getWidth() / 2));
            List<LivingEntity> near = targeting.around(leader, at, cast.value("splash"), 3);
            if (hit(cast, victim, k)) {
                share(leader, at);
                for (Summon wolf : wolves(leader, victim)) hub.summons().strike(wolf, victim, wolf.nature.power());
                finish(leader, victim);
            }
            for (LivingEntity other : near) if (!other.equals(victim)) hit(cast, other, k * SPLASH);
        });
        return true;
    }
    /** Each form ends the hunt in its own way. */
    private void finish(Player leader, LivingEntity victim) {
        Form form = form(leader);
        if (form == null) return;
        switch (form.shape) {
            case WOLF -> dot(proc(leader, form.cast.skill), victim, form.cast.value("bleed") * 1.5, BLEED);
            case BEAR -> controls.stun(leader, victim, 20);
            case FOX -> form.anchor.value = 1;
        }
    }
    /** The leader jumps in an arc and lands beside the prey, if the way is free and there is ground to land on. */
    private boolean pounce(Cast cast, LivingEntity victim, Vector ahead, double far) {
        Player leader = cast.source;
        double gap = far - victim.getWidth() / 2 - 1.3;
        if (gap < 1.5 || controls.held(leader) || leader.isInsideVehicle()) return false;
        Location wanted = leader.getLocation().add(ahead.clone().multiply(gap));
        wanted.setY(victim.getLocation().getY());
        Location goal = targeting.landing(leader, wanted);
        if (goal == null || !targeting.clear(leader.getEyeLocation(), goal.clone().add(0, 1.4, 0))) return false;
        int crouch = 3, air = BeastVfx.Hunt.STRIKE - crouch;
        every(cast, crouch, 1, air, i -> {
            int left = air - i;
            Vector step = goal.toVector().subtract(leader.getLocation().toVector()).multiply(1.0 / left);
            // Just enough lift to come down on the goal in the ticks that are left.
            step.setY(step.getY() + .04 * (left - 1));
            if (step.length() > 2.2) step.normalize().multiply(2.2);
            leader.setVelocity(step); leader.setFallDistance(0);
        });
        return true;
    }

    // ---- the forms

    private void become(Cast cast, Shape shape) { become(cast, shape, 0); }
    private void become(Cast cast, Shape shape, int wait) {
        Pack pack = pack(cast.source);
        shed(pack);
        int ticks = cast.ticks("duration");
        Anchor anchor = follow(cast, cast.source, 0).turn(v(Targeting.flat(cast.source)));
        pack.form = new Form(cast, shape, anchor, new FormVfx.Cloak(anchor, shape, ticks, wait), now() + ticks);
        if (shape == Shape.WOLF) adjust(cast.source, Attribute.MOVEMENT_SPEED, SPEED, cast.value("speed"), AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        if (shape == Shape.BEAR) adjust(cast.source, Attribute.KNOCKBACK_RESISTANCE, FIRM, .7, AttributeModifier.Operation.ADD_NUMBER);
        if (shape == Shape.FOX) anchor.value = 1;
        show(cast, cast.source.getLocation(), Targeting.flat(cast.source), pack.form.cloak, VisualStage.SKILL);
    }
    private static void shed(Pack pack) {
        if (pack.form == null) return;
        pack.form.anchor.end(); pack.form = null;
        adjust(pack.leader, Attribute.MOVEMENT_SPEED, SPEED, 0, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        adjust(pack.leader, Attribute.KNOCKBACK_RESISTANCE, FIRM, 0, AttributeModifier.Operation.ADD_NUMBER);
    }
    private static void adjust(Player player, Attribute attribute, NamespacedKey key, double amount, AttributeModifier.Operation operation) {
        AttributeInstance value = player.getAttribute(attribute);
        if (value == null) return;
        value.removeModifier(key);
        if (amount > 0) value.addTransientModifier(new AttributeModifier(key, amount, operation));
    }

    private boolean wolf(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        Vector aim = eye.getDirection();
        double range = cast.value("range");
        LivingEntity target = targeting.aim(source, range);
        Location goal = target != null ? Targeting.chest(target) : eye.clone().add(aim.clone().multiply(Math.max(1.5, targeting.reach(eye, aim, range * .7) - .4)));
        become(cast, Shape.WOLF);
        show(cast, eye, aim, new FormVfx.Maw(space(eye, aim), target == null ? new Anchor(v(goal)) : follow(cast, target, target.getHeight() * .55)));
        later(cast, FormVfx.Maw.SNAP, () -> {
            LivingEntity bitten = target != null ? target : targeting.around(source, goal.clone().subtract(0, 1, 0), 1.5, 2).stream().findFirst().orElse(null);
            if (bitten == null || !hit(cast, bitten, cast.power())) return;
            track(source, bitten); stain(source, bitten, cast.count("blood"));
        });
        return true;
    }
    private boolean bear(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        double radius = cast.value("radius");
        Location at = source.getLocation();
        for (double far = radius * .5 + 1.7; far > .5; far -= .8) {
            Location ground = targeting.ground(source.getLocation().add(way.clone().multiply(far)), 1, 2);
            if (ground != null && targeting.clear(source.getEyeLocation(), ground.clone().add(0, .5, 0))) { at = ground; break; }
        }
        Location spot = at;
        become(cast, Shape.BEAR);
        show(cast, spot, way, new FormVfx.Paw(radius));
        later(cast, FormVfx.Paw.SLAM, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(source, spot, radius, 3), cast.power())) { controls.stun(source, target, cast.ticks("stun")); controls.push(target, new Vector(0, .25, 0)); }
        });
        return true;
    }
    private boolean fox(Cast cast) {
        Player source = cast.source;
        LivingEntity marked = prey(source), target = marked != null && within(source, marked, 9) ? marked : targeting.aim(source, 9);
        double turn = cast.seed % 2 == 0 ? 1 : -1;
        List<Location> way = curve(source, target, cast.value("distance"), turn), other = curve(source, target, cast.value("distance"), -turn);
        if (other.size() > way.size()) way = other;
        if (way.size() < 4) return refuse(source, "前面被擋住了。");
        become(cast, Shape.FOX, way.size());
        List<Location> path = way;
        var frame = space(cast.origin, Targeting.flat(source));
        show(cast, new FormVfx.Dash(path.stream().map(at -> frame.local(v(at))).toList()));
        every(cast, 1, 1, path.size() + 1, i -> {
            Vector step = i == path.size() ? new Vector(0, 0, 0) : path.get(i).toVector().subtract(source.getLocation().toVector());
            if (step.length() > 2) step.normalize().multiply(2);
            source.setVelocity(step); source.setFallDistance(0);
        });
        int fires = cast.count("fires");
        List<Location> spots = new ArrayList<>();
        for (int i = 0; i < fires; i++) spots.add(path.get(Math.min(path.size() - 1, (int) ((i + .5) * path.size() / fires))).clone().add(0, .8, 0));
        flames(cast, spots, 16, cast.power() / fires);
        return true;
    }
    /** The places a fox passes, one for each tick: around the target and behind it, or in a bow straight ahead. Ends where the way is blocked. */
    private List<Location> curve(Player source, LivingEntity target, double distance, double turn) {
        Location start = source.getLocation();
        Vector ahead = Targeting.flat(source);
        if (target != null) {
            Vector to = target.getLocation().toVector().subtract(start.toVector()).setY(0);
            if (to.lengthSquared() > .5) { distance = Math.min(distance + 2, to.length() + 2 + target.getWidth() / 2); ahead = to.normalize(); }
        }
        Vector side = new Vector(ahead.getZ(), 0, -ahead.getX()).multiply(turn * (target == null ? 2.6 : 3.2));
        Vector end = ahead.clone().multiply(distance), a = ahead.clone().multiply(distance * .2).add(side), b = ahead.clone().multiply(distance * .85).add(side);
        List<Location> way = new ArrayList<>();
        Location last = start;
        int ticks = Math.max(7, (int) Math.round(distance * 1.15));
        for (int i = 1; i <= ticks; i++) {
            V p = VfxMath.bezier(V.ZERO, v(a), v(b), v(end), VfxShapes.smooth(i / (double) ticks));
            Location step = start.clone().add(p.x(), 0, p.z());
            step.setY(last.getY());
            Location ground = targeting.ground(step, 1, 2);
            if (ground == null || source.collidesAt(ground) || targeting.protectedAt(ground) || ground.getBlock().isLiquid() || !targeting.clear(last.clone().add(0, .7, 0), ground.clone().add(0, .7, 0))) break;
            way.add(ground); last = ground;
        }
        return way;
    }
    /** Fox fires hang where they were left, then fly at the prey, or at whoever is nearest to them. */
    private void flames(Cast cast, List<Location> spots, int wait, double k) {
        Player source = cast.source;
        List<Anchor> flames = new ArrayList<>();
        for (Location spot : spots) flames.add(new Anchor(v(spot)));
        show(cast, spots.getFirst(), Targeting.flat(source), new FormVfx.Foxfires(space(spots.getFirst(), Targeting.flat(source)), flames, wait + spots.size() * 3 + 60));
        for (int i = 0; i < spots.size(); i++) {
            Anchor flame = flames.get(i); Location spot = spots.get(i); double turn = i % 2 == 0 ? 1 : -1;
            later(cast, wait + i * 3, () -> {
                LivingEntity marked = prey(source), goal = marked != null && targeting.enemy(source, marked) && marked.getLocation().distance(spot) <= 16 && targeting.clear(spot, Targeting.chest(marked)) ? marked
                        : targeting.around(source, spot.clone().subtract(0, .6, 0), 9, 4).stream().findFirst().orElse(null);
                if (goal == null) { flame.end(); return; }
                flame.phase = 1;
                Vector to = goal.getLocation().toVector().subtract(spot.toVector()).setY(0);
                Vector start = (to.lengthSquared() < .01 ? Targeting.flat(source) : to.normalize()).multiply(.35).add(new Vector(to.getZ(), 0, -to.getX()).multiply(.4 * turn)).setY(.5);
                if (!launch(shoot(cast, spot, start.normalize().multiply(.75)).homing(goal, .26).thickness(.45).life(45)
                        .onStep(shot -> flame.move(v(shot.at())).turn(v(shot.velocity())))
                        .onWall(at -> flame.end()).onEnd(at -> flame.end())
                        .onHit((shot, met) -> { flame.move(v(shot.at())); flame.end(); hit(cast, met, k); return true; }))) flame.end();
            });
        }
    }

    // ---- 蜂巢誓盟

    private boolean bees(Cast cast) {
        Player source = cast.source;
        Location goal = targeting.aimGround(source, cast.value("range"));
        if (goal == null) return noGround(source);
        Location from = source.getEyeLocation().add(Targeting.flat(source).multiply(.6)).subtract(0, .25, 0);
        Vector way = goal.toVector().add(new Vector(0, .4, 0)).subtract(from.toVector());
        double pull = .05; int ticks = (int) Math.clamp(Math.hypot(way.getX(), way.getZ()) / .8, 7, 20);
        Vector speed = way.multiply(1.0 / ticks);
        speed.setY(speed.getY() + pull * (ticks + 1) / 2);
        Shot shot = shoot(cast, from, speed).gravity(pull).thickness(.5).life(ticks + 12);
        shot.onHit((nest, met) -> { crack(cast, met.getLocation()); return true; }).onWall(at -> crack(cast, at)).onEnd(at -> crack(cast, at));
        return launch(shot, new BeastVfx.Nest(shot.anchor));
    }
    private void crack(Cast cast, Location at) {
        Location ground = targeting.ground(at, 1, 3), spot = ground == null ? at : ground;
        show(cast, spot, Targeting.flat(cast.source), new BeastVfx.Crack());
        List<LivingEntity> near = targeting.around(cast.source, spot, BeastVfx.Crack.RADIUS, 3);
        hitAll(cast, near, cast.power() * .25);
        swarm(cast, spot.clone().add(0, 1, 0), near.isEmpty() ? null : near.getFirst());
    }
    /** The bees follow the scent: they change over when the prey does. Without a prey they take whoever is nearest. */
    private void swarm(Cast cast, Location place, LivingEntity first) {
        Player source = cast.source;
        int stings = cast.count("stings"), rest = 9, life = stings * rest + 80;
        double k = cast.power() * .75 / stings;
        Anchor anchor = new Anchor(v(place));
        show(cast, place, Targeting.flat(source), new BeastVfx.Swarm(v(Targeting.flat(source)), anchor, life + 14));
        LivingEntity[] host = {first}; int[] done = {0, rest};
        every(cast, 1, 1, life, i -> {
            if (done[0] >= stings) return;
            if (i % 5 == 0) host[0] = host(source, place, host[0]);
            if (host[0] == null) return;
            Vector way = Targeting.chest(host[0]).toVector().subtract(place.toVector());
            double far = way.length();
            place.add(far > .9 ? way.multiply(.9 / far) : way);
            anchor.move(v(place));
            if (--done[1] > 0 || far > 1.5) return;
            done[1] = rest; done[0]++;
            anchor.phase++;
            if (hit(cast, host[0], k)) {
                controls.slow(source, host[0], cast.value("slow"), 25);
                if (done[0] % 2 == 0) stain(source, host[0], 1);
            }
            for (LivingEntity other : targeting.around(source, host[0].getLocation(), 1.6, 2)) if (!other.equals(host[0])) hit(cast, other, k * SPLASH);
            if (done[0] >= stings) anchor.end();
        });
    }
    private LivingEntity host(Player source, Location place, LivingEntity current) {
        LivingEntity marked = prey(source);
        if (marked != null && targeting.enemy(source, marked) && marked.getLocation().distance(place) <= 18 && targeting.clear(place, Targeting.chest(marked))) return marked;
        if (current != null && targeting.enemy(source, current) && current.getLocation().distance(place) <= 8) return current;
        return targeting.around(source, place.clone().subtract(0, .6, 0), 8, 4).stream().findFirst().orElse(null);
    }

    // ---- 原始怒吼

    private boolean roar(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range");
        Vector way = Targeting.flat(source);
        Location eye = source.getEyeLocation();
        Form form = form(source);
        show(cast, new FormVfx.Roar(form == null ? null : form.shape, range));
        if (form != null) form.cloak.roar();
        pack(source).frenzy = now() + FormVfx.Roar.OPEN + cast.ticks("frenzy");
        Set<LivingEntity> seen = new HashSet<>();
        every(cast, FormVfx.Roar.OPEN, 1, FormVfx.Roar.RUN + 1, i -> {
            for (LivingEntity target : targeting.cone(source, eye, way, range * FormVfx.Roar.front(i), FormVfx.Roar.ANGLE)) if (seen.add(target)) {
                hit(cast, target, cast.power() * (seen.size() == 1 ? 1 : SECONDARY));
                controls.weaken(source, target, cast.value("weaken"), cast.ticks("time"));
                controls.stun(source, target, 10);
                shove(cast, target, source.getLocation(), .95, .28);
            }
        });
        return true;
    }

    // ---- 萬獸奔騰

    private boolean king(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        KingVfx.Lane lane = lane(source, way, cast.value("length"), cast.value("width"));
        if (lane.length() < 6) return refuse(source, "前面沒有夠長的路給獸群跑。");
        pack(source).hush(now() + KingVfx.START[2] + KingVfx.SLAM + KingVfx.TEAR);
        show(cast, new KingVfx.Herald(lane));
        List<LivingEntity> trampled = new ArrayList<>();
        for (int wave = 0; wave < KingVfx.START.length; wave++) { int number = wave; later(cast, KingVfx.START[wave], () -> run(cast, way, lane, number, trampled)); }
        // The wolves of the pack run with the first wave.
        every(cast, KingVfx.START[0] + 3, 2, 7, i -> { for (Summon wolf : hub.summons().of(source, WOLVES)) wolf.body.setVelocity(way.clone().multiply(.8).setY(i % 3 == 0 ? .25 : -.05)); });
        later(cast, KingVfx.START[2] + KingVfx.SLAM + KingVfx.TEAR + 3, () -> {
            if (prey(source) == null) trampled.stream().filter(target -> targeting.enemy(source, target)).findFirst().ifPresent(target -> track(source, target));
            LivingEntity prey = prey(source);
            if (prey != null) stain(source, prey, FULL);
        });
        return true;
    }
    private void run(Cast cast, Vector way, KingVfx.Lane lane, int wave, List<LivingEntity> trampled) {
        double slam = slam(cast, way, lane);
        show(cast, cast.origin, way, wave < 2 ? new KingVfx.Herd(wave, lane) : new KingVfx.Bear(lane, slam));
        Set<LivingEntity> seen = new HashSet<>();
        double[] reached = {0};
        every(cast, 1, 1, KingVfx.lasts(wave), i -> {
            double front = KingVfx.front(wave, i + 1, lane.length(), slam);
            if (front <= 0) return;
            for (LivingEntity target : between(cast, way, lane, reached[0], front, wave < 2 ? KingVfx.WEDGE : 0)) {
                if (!seen.add(target)) continue;
                if (!trampled.contains(target)) trampled.add(target);
                hit(cast, target, cast.power() * KingVfx.SHARE[wave] * (seen.size() == 1 || target.equals(prey(cast.source)) ? 1 : SECONDARY));
                Vector off = target.getLocation().toVector().subtract(cast.origin.toVector());
                double aside = off.getX() * way.getZ() - off.getZ() * way.getX(), room = Math.clamp((lane.length() - off.dot(way) - 1.5) / 6, 0, 1);
                // Nobody is thrown off the lane before the bear has come: the wolves drive them on, the horns toss them to the middle.
                controls.push(target, switch (wave) {
                    case 0 -> way.clone().multiply(.45 * room).setY(.25);
                    case 1 -> new Vector(way.getZ(), 0, -way.getX()).multiply(-Math.signum(aside) * Math.clamp((Math.abs(aside) - 1) / 8.7, 0, .45)).add(way.clone().multiply(.3 * room)).setY(.6);
                    default -> way.clone().multiply(.35).setY(.65);
                });
                if (wave == 2) controls.stun(cast.source, target, 20);
            }
            reached[0] = front;
        });
    }
    /** How far down the lane the bear comes down: on the prey, else a little way ahead. */
    private double slam(Cast cast, Vector way, KingVfx.Lane lane) {
        double near = Math.min(6.2, lane.length() - 2), far = Math.max(near, lane.length() - 5);
        LivingEntity prey = prey(cast.source);
        return Math.clamp(prey == null ? 9 : prey.getLocation().toVector().subtract(cast.origin.toVector()).dot(way), near, far);
    }
    /** Enemies on the lane whom a wave has run over since its head was at the first distance. */
    private List<LivingEntity> between(Cast cast, Vector way, KingVfx.Lane lane, double from, double to, double wedge) {
        double half = lane.width() / 2, back = from - 1.5 - wedge * half, middle = (back + to) / 2;
        Location center = cast.origin.clone().add(way.clone().multiply(middle)).add(0, lane.rise(middle), 0);
        return targeting.around(cast.source, center, Math.hypot(half, (to - back) / 2) + .5, 4).stream().filter(target -> {
            Vector off = target.getLocation().toVector().subtract(cast.origin.toVector());
            double along = off.dot(way), across = Math.abs(off.getX() * way.getZ() - off.getZ() * way.getX()), behind = wedge * across, body = target.getWidth() / 2;
            return along >= Math.max(0, from - behind) - 1.5 && along <= Math.min(lane.length(), to - behind) + body && across <= half + body;
        }).toList();
    }
    /** Follows the ground ahead block by block until a wall, a drop or a town ends it. */
    private KingVfx.Lane lane(Player source, Vector way, double length, double width) {
        Location last = source.getLocation();
        double start = last.getY();
        List<Double> floor = new ArrayList<>(List.of(0.0));
        while (floor.size() <= length) {
            Location next = targeting.ground(last.clone().add(way), 2, 4);
            if (next == null || targeting.protectedAt(next) || !targeting.clear(last.clone().add(0, 1.4, 0), next.clone().add(0, 1.4, 0))) break;
            floor.add(next.getY() - start); last = next;
        }
        return new KingVfx.Lane(floor.size() - 1, width, floor.stream().mapToDouble(Double::doubleValue).toArray());
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        Pack pack = pack(source);
        // One swing can reach several enemies; the first of them is the one that was meant.
        if (!target.equals(prey(source)) && pack.struck == now()) return;
        track(source, target);
        pack.struck = now();
        Form form = form(source);
        if (pack.stained + GATE <= now()) { pack.stained = now(); stain(source, target, form != null && form.shape == Shape.WOLF ? 2 : 1); }
        if (form != null) blow(form, target);
    }
    private void blow(Form form, LivingEntity target) {
        Player source = form.cast.source;
        if (form.next > now()) return;
        Cast cast = proc(source, form.cast.skill);
        double tilt = form.blows++ % 2 == 0 ? .6 : Math.PI - .6;
        Vector ahead = Targeting.flat(source);
        boolean seen = pack(source).quiet <= now();
        switch (form.shape) {
            case WOLF -> {
                form.next = now() + GATE;
                dot(cast, target, cast.value("bleed"), BLEED);
                if (seen) show(cast, Targeting.chest(target), ahead, new BeastVfx.Rend(3, 1, .85, tilt, 2, target.getWidth() / 2), VisualStage.STATUS);
            }
            case BEAR -> {
                form.next = now() + 2 * GATE;
                if (seen) show(cast, source.getLocation().add(ahead.clone().multiply(2.1)).add(0, 1.1, 0), ahead, new BeastVfx.Rend(3, 1, 1.9, tilt * .5, 0, 0), VisualStage.STATUS);
                hitAll(cast, targeting.cone(source, source.getEyeLocation(), ahead, 4, 130), cast.value("swipe"));
            }
            case FOX -> {
                form.next = now() + SPRING;
                Vector away = source.getLocation().toVector().subtract(target.getLocation().toVector()).setY(0);
                boolean springs = !source.isSneaking() && away.length() <= 4.5 && away.lengthSquared() > .01;
                // Never backwards off a cliff.
                Location behind = springs ? targeting.slide(source, away.normalize(), 3) : null;
                springs = behind != null && targeting.ground(behind, 1, 2) != null;
                // Without a jump the fire hangs at the shoulder, not in front of the eyes.
                Vector side = springs ? new Vector() : new Vector(ahead.getZ(), 0, -ahead.getX()).multiply(.9);
                flames(cast, List.of(source.getLocation().add(side).add(0, springs ? .8 : 1.2, 0)), 7, cast.value("wisp"));
                if (springs) source.setVelocity(away.multiply(.72).setY(.36));
            }
        }
        form.anchor.phase++;
    }
    @Override public void killed(Player source, LivingEntity victim) {
        Pack pack = packs.get(source.getUniqueId());
        if (pack == null || !victim.equals(pack.prey)) return;
        pack.prey = null; pack.closed = 0;
        if (!knows(source, "beast_trail")) return;
        Cast cast = proc(source, "beast_trail");
        LivingEntity next = targeting.around(source, victim.getLocation(), cast.value("radius"), 4).stream().findFirst().orElse(null);
        if (next == null) return;
        hasten(source, "beast_hunt", cast.value("refund"));
        Vector ahead = Targeting.flat(source);
        var frame = space(victim.getLocation(), ahead);
        show(cast, victim.getLocation(), ahead, new BeastVfx.Trail(frame.local(v(next.getLocation()))));
        later(cast, BeastVfx.Trail.RUN, () -> {
            // Whoever was hit in the meantime was chosen on purpose.
            if (prey(source) != null || !targeting.enemy(source, next)) return;
            track(source, next); stain(source, next, cast.count("blood"));
        });
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Form form = form(victim);
        if (form == null || attacker == null) return;
        if (form.shape == Shape.BEAR) TalentMitigation.reduce(event, form.cast.value("guard"));
        if (!form.nimble() || event.isCancelled()) return;
        form.anchor.value = 0;
        event.setDamage(0); event.setCancelled(true);
        show(form.cast, new FormVfx.Dodge(form.cast.seed % 2 == 0 ? 1 : -1));
    }
    @Override public String gauge(Player player) {
        List<String> parts = new ArrayList<>();
        Form form = form(player);
        if (form != null) parts.add("§e" + form.shape.title + " " + (form.until - now() + 19) / 20);
        int wolves = hub.summons().of(player, WOLVES).size(), blood = blood(player);
        if (wolves > 0) parts.add("§7狼 " + wolves);
        if (prey(player) != null) parts.add(blood >= FULL ? "§c爪印全紅" : "§c爪印 " + blood + "/" + FULL);
        return parts.isEmpty() ? null : String.join(" ", parts);
    }
    @Override protected void onTick(long now) {
        for (Pack pack : List.copyOf(packs.values())) {
            if (pack.form != null) {
                if (pack.form.until <= now || !alive(pack.form.cast)) shed(pack);
                else pack.form.anchor.turn(v(Targeting.flat(pack.leader)));
            }
            // A dead prey is kept until the hub has told everybody about the kill.
            if (pack.prey != null && !pack.prey.isDead()) {
                boolean lost = !pack.prey.getWorld().equals(pack.leader.getWorld()) || pack.prey.getLocation().distance(pack.leader.getLocation()) > LOST;
                if (lost) scent.take(pack.leader, pack.prey);
                if (lost || scent.count(pack.leader, pack.prey) == 0) { pack.prey = null; pack.closed = 0; }
                else if (pack.closed != 0 && pack.closed <= now) wash(pack);
                if (pack.prey != null && now % 5 == 0 && pack.prey.getLocation().distance(pack.leader.getLocation()) <= 20) hub.summons().order(pack.leader, pack.prey, 8);
            }
            if (pack.prey == null && pack.form == null && Math.max(pack.frenzy, pack.quiet) <= now) packs.remove(pack.leader.getUniqueId());
        }
    }
    @Override protected void onCancel(Player player) { Pack pack = packs.remove(player.getUniqueId()); if (pack != null) shed(pack); }
    @Override protected void onForget(LivingEntity target) { for (Pack pack : packs.values()) if (target.equals(pack.prey)) { pack.prey = null; pack.closed = 0; } }
    @Override protected void onClear() { packs.values().forEach(BeastSeries::shed); packs.clear(); }

    // ---- demonstrations

    /** Where a part of a demonstration stands, for effects that look for their anchors. In combat that is space(). */
    private static VfxMath.Frame stage(V offset) { return VfxMath.Frame.facing(offset, V.FORWARD, 0); }
    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO), b = new Anchor(V.ZERO);
        return switch (skill) {
            case "beast_call" -> new Preview(new BeastVfx.Call(List.of(new V(2.5, 0, -.2), new V(-2.5, 0, -.2), new V(1.2, 0, -2.8))), Stand.FEET);
            case "beast_hunt" -> new Preview(Timeline.of(44).add(0, new BeastVfx.Hunt(a, true, 1.8, .6)).add(BeastVfx.Hunt.STRIKE, new BeastVfx.Rend(4, 2, 1.7, .62, 8, .3), new V(0, 1, 0)), Stand.AHEAD);
            case "beast_wolf" -> new Preview(Timeline.of(80).add(0, new FormVfx.Maw(stage(new V(0, 1.62, 0)), new Anchor(new V(0, 1.1, 6))), new V(0, 1.62, 0)).add(0, new FormVfx.Cloak(b, Shape.WOLF, 70)).each(t -> b.phase = t / 30), Stand.FEET);
            case "beast_bear" -> new Preview(Timeline.of(80).add(0, new FormVfx.Paw(2.8), new V(0, 0, 3.1)).add(0, new FormVfx.Cloak(b, Shape.BEAR, 70)).add(45, new BeastVfx.Rend(3, 1, 1.9, .3, 0, 0), new V(0, 1.1, 2.1)).each(t -> b.phase = t < 45 ? 0 : 1), Stand.FEET);
            case "beast_fox" -> {
                List<V> way = new ArrayList<>(); List<Anchor> flames = new ArrayList<>();
                for (int i = 1; i <= 10; i++) way.add(VfxMath.bezier(V.ZERO, new V(3.2, 0, 1.6), new V(3.2, 0, 6.8), new V(0, 0, 8), VfxShapes.smooth(i / 10.0)));
                for (int i = 0; i < 5; i++) flames.add(new Anchor(way.get(i * 2).add(new V(0, .8, 0))));
                b.value = 1;
                yield new Preview(Timeline.of(84).each(t -> {
                    for (int i = 0; i < flames.size(); i++) {
                        double u = (t - 16 - i * 3) / 9.0; Anchor flame = flames.get(i);
                        if (u < 0 || flame.ended()) continue;
                        V next = VfxMath.bezier(flame.start(), flame.start().add(new V(i % 2 == 0 ? 2 : -2, 2, 0)), new V(0, 2.2, 5), new V(0, 1, 5), Math.min(1, u));
                        flame.phase = 1; flame.turn(next.sub(flame.at())).move(next);
                        if (u >= 1) flame.end();
                    }
                }).add(0, new FormVfx.Dash(way)).add(0, new FormVfx.Foxfires(stage(V.ZERO), flames, 70)).add(17, new FormVfx.Cloak(b, Shape.FOX, 56)), Stand.FEET);
            }
            case "beast_bees" -> {
                V host = new V(0, 1.1, 6); Anchor swarm = new Anchor(host);
                yield new Preview(Timeline.of(96).each(t -> {
                    if (t <= 10) a.move(new V(0, 1.3 + .05 * t * (10 - t) * .5, t * .6)); else a.end();
                    swarm.phase = Math.max(0, t - 12) / 9;
                    if (t > 20) swarm.move(host.add(new V(Math.sin((t - 20) * .03) * 1.2, 0, 0)));
                    if (t > 80) swarm.end();
                }).add(0, new BeastVfx.Nest(a)).add(11, new BeastVfx.Crack(), new V(0, 0, 6)).add(11, new BeastVfx.Swarm(V.FORWARD, swarm, 85), host), Stand.FEET);
            }
            case "beast_roar" -> new Preview(new FormVfx.Roar(null, 9), Stand.FEET);
            case "beast_king" -> {
                KingVfx.Lane lane = KingVfx.Lane.flat(22, 9);
                yield new Preview(Timeline.of(KingVfx.START[2] + KingVfx.SLAM + 30).add(0, new KingVfx.Herald(lane)).add(KingVfx.START[0], new KingVfx.Herd(0, lane)).add(KingVfx.START[1], new KingVfx.Herd(1, lane))
                        .add(KingVfx.START[2], new KingVfx.Bear(lane, 9)), Stand.FEET);
            }
            case "beast_pack" -> {
                // The signature in short: every bite colours a toe, and a full print sends them all.
                MarkField.Spot spot = new MarkField.Spot(V.ZERO, seed);
                Timeline play = Timeline.of(100).add(0, BeastVfx.print(spot, t -> t < 58 ? Math.clamp(1 + (t - 4) / 9, 1, FULL + 1) : t < 72 ? FULL + 1 : 1), V.ZERO);
                for (int i = 0; i < FULL; i++) play.add(11 + i * 9, new BeastVfx.Bite(.9), new V(0, 1, 0), VfxMath.polar(1, i * 2.4, 0));
                yield new Preview(play.add(50, new BeastVfx.Leap(a, 3, 1.8, .6)), Stand.AHEAD);
            }
            case "beast_bond" -> new Preview(Timeline.of(64).add(0, new BeastVfx.Bond(stage(V.ZERO), new Anchor(new V(0, 0, -6)))).add(30, new BeastVfx.Bond(stage(V.ZERO), new Anchor(new V(0, 0, -6)))), Stand.AHEAD);
            case "beast_trail" -> {
                MarkField.Spot fallen = new MarkField.Spot(V.ZERO, seed), next = new MarkField.Spot(V.ZERO, seed + 1);
                V to = new V(5.5, 0, 1.5);
                yield new Preview(Timeline.of(60).add(0, BeastVfx.print(fallen, t -> t < 8 ? FULL : 0), V.ZERO).add(8, new BeastVfx.Trail(to)).add(8 + BeastVfx.Trail.RUN, BeastVfx.print(next, t -> 4), to), Stand.AHEAD);
            }
            default -> null;
        };
    }
}
