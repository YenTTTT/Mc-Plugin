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
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Supplier;

/**
 * The player leads a pack. Basic hits say whom it hunts, every bite colours the paw print over that enemy, and a
 * full print is the moment to strike. Forms change what the basic hits themselves do.
 */
public final class BeastSeries extends Wilds {
    /** Four toes and a pad: how much blood the print over the prey can show. */
    static final int FULL = 5;
    private static final String WOLVES = "wolf", KING = "king";
    private static final int SCENT = 240, RED = 80, GATE = 10, BITE = 40, BITES = 30, BLEED = 60, SPRING = 30, LURED = 60;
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
    /** The great wolf of one player, from the first tremble of the ground until its time is over, also when it falls earlier. */
    private static final class King {
        final Cast cast; final double size; final Anchor anchor; final KingVfx.Mane mane; final Mode mode;
        /** Null until it breaks out of the grass. */
        Summon summon;
        Shape shape; Vector heading; Location last; double health;
        /** Where a leap goes. It does not look back at its prey on the way. */
        Vector course;
        /** When it may strike again, until when it is in the air or in the middle of a blow, and when it last made room for the leader. */
        long next, busy, moved = -60;
        boolean leaving, fallen;
        /** Who bleeds from its teeth: when the wound opens again, and for how long. */
        final Map<LivingEntity, long[]> wounds = new HashMap<>();
        King(Cast cast, double size, Anchor anchor, KingVfx.Mane mane, Mode mode, Vector heading) { this.cast = cast; this.size = size; this.anchor = anchor; this.mane = mane; this.mode = mode; this.heading = heading; }
        boolean stands() { return summon != null && !summon.gone() && !mode.over(); }
        Location at() { return summon.body.getLocation(); }
    }
    /** Everything this branch remembers about one player. */
    private static final class Pack {
        final Player leader; LivingEntity prey; Form form; King king;
        /** Until when the print is closed: full and waiting, or about to be spent. Zero while it can take blood. */
        long closed;
        long struck = -1, stained = -GATE, frenzy;
        /** While something great is on stage, the small signs of bites and blows make room for it. */
        long quiet;
        void hush(long until) { quiet = Math.max(quiet, until); }
        Pack(Player leader) { this.leader = leader; }
    }
    private final Marks scent = marks(BeastVfx::prey);
    /** Each holds the share of health it gives. */
    private final Placed<Double> combs = this.<Double>placed().onTick(this::taste);
    private final Map<UUID, Pack> packs = new HashMap<>();

    public BeastSeries(TalentRuntimes hub) {
        super(hub);
        active("beast_call", this::call).value("pack", 1, 4).value("stay", 8, 40);
        active("beast_hunt", this::hunt).value("range", 6, 24).value("step", 0, .19).value("splash", 1, 5);
        active("beast_wolf", this::wolf).value("range", 4, 20).value("blood", 0, 5).value("duration", 4, 20).value("speed", 0, .4).value("bleed", 0, .5);
        active("beast_bees", this::bees).value("range", 6, 20).value("stings", 4, 20).value("slow", 0, .5);
        active("beast_bear", this::bear).value("radius", 1.5, 5).value("stun", 0, 1.5).value("duration", 4, 20).value("guard", 0, .3).value("swipe", 0, .3);
        active("beast_roar", this::roar).value("range", 4, 12).value("weaken", 0, .3).value("time", 1, 8).value("frenzy", 1, 12);
        active("beast_fox", this::fox).value("fires", 1, 8).value("distance", 4, 12).value("duration", 4, 20).value("wisp", 0, .3);
        ultimate("beast_sovereign", this::sovereign).value("stay", 10, 30).value("health", 1, 5).value("leap", 2, 10).value("radius", 1, 3);
        passive("beast_pack").value("wolves", 0, 2).value("bite", 0, .5);
        passive("beast_bond").value("heal", 0, .08);
        passive("beast_trail").value("radius", 3, 14).value("blood", 0, 5).value("refund", 0, 5);
        passive("beast_call_kin").value("health", 1, 3).value("lure", 2, 10).value("blood", 0, 3);
        passive("beast_bees_honey").value("stay", 3, 20).value("heal", 0, .08);
        passive("beast_roar_fear").value("time", 0, 3).value("more", 0, 1).value("most", 0, 3);
    }

    // ---- the prey

    private Pack pack(Player leader) { return packs.computeIfAbsent(leader.getUniqueId(), id -> new Pack(leader)); }
    private Form form(Player player) { Pack pack = packs.get(player.getUniqueId()); return pack == null || pack.form == null || pack.form.until <= now() ? null : pack.form; }
    @Override LivingEntity prey(Player leader) {
        Pack pack = packs.get(leader.getUniqueId());
        return pack == null || pack.prey == null || pack.prey.isDead() || !pack.prey.isValid() ? null : pack.prey;
    }
    private int blood(Player leader) { LivingEntity prey = prey(leader); return prey == null ? 0 : Math.max(0, scent.count(leader, prey) - 1); }
    /** Puts the scent on a target, or keeps it there. The blood of another one is lost. */
    @Override void track(Player leader, LivingEntity target) {
        if (target.isDead()) return;
        Pack pack = pack(leader);
        if (!target.equals(pack.prey)) {
            if (pack.prey != null) scent.take(leader, pack.prey);
            pack.prey = target; pack.closed = 0;
        }
        scent.add(leader, target, 1, Math.max(1, scent.count(leader, target)), SCENT);
    }
    /** Blood on the prey. A full print sends the whole pack, then stays red until it is spent or fades. */
    @Override void stain(Player leader, LivingEntity target, int amount) {
        Pack pack = packs.get(leader.getUniqueId());
        if (pack == null || !target.equals(pack.prey) || pack.closed != 0 || target.isDead()) return;
        if (scent.add(leader, target, amount, FULL + 1, SCENT) > FULL) { pack.closed = now() + RED; leap(leader, target); }
    }
    private void wash(Pack pack) {
        pack.closed = 0;
        if (pack.prey != null && scent.take(pack.leader, pack.prey) > 0 && !pack.prey.isDead()) scent.add(pack.leader, pack.prey, 1, 1, SCENT);
    }
    @Override void hush(Player leader, int ticks) { pack(leader).hush(now() + ticks); }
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
        for (Summon wolf : hub.summons().of(leader)) {
            double most = health(wolf.body);
            wolf.body.setHealth(Math.min(most, wolf.body.getHealth() + most * cast.value("heal") * 2));
        }
        if (from.distance(leader.getLocation()) < 24) show(cast, from, Targeting.flat(leader), new BeastVfx.Bond(space(from, Targeting.flat(leader)), follow(cast, leader, 0)), VisualStage.STATUS);
    }
    /** A target the leader could reach with a leap. */
    @Override boolean within(Player leader, LivingEntity target, double range) {
        return targeting.enemy(leader, target) && target.getLocation().distance(leader.getLocation()) <= range + target.getWidth() / 2 && targeting.clear(leader.getEyeLocation(), Targeting.chest(target));
    }

    // ---- 野性呼喚

    private static final DyeColor[] COLLARS = {DyeColor.LIME, DyeColor.YELLOW, DyeColor.WHITE, DyeColor.GREEN};
    private static final double[] SIZES = {1.12, .98, 1.05, 1.18};
    private static final double[][] PLACES = {{2.5, -.2}, {-2.5, -.2}, {1.2, -2.8}};
    private static final Shape[] MIXED = {Shape.BEAR, Shape.FOX, Shape.WOLF};
    /** The health of a wolf as a share of its leader's, and how long nobody can catch a fox that springs back. */
    private static final double STRONG = .4;
    private static final int NIMBLE = 16;
    private static Wolf.Variant coat(int index) { return switch (index % 4) { case 0 -> Wolf.Variant.WOODS; case 1 -> Wolf.Variant.PALE; case 2 -> Wolf.Variant.CHESTNUT; default -> Wolf.Variant.BLACK; }; }
    private static double health(LivingEntity body) { var most = body.getAttribute(Attribute.MAX_HEALTH); return most == null ? body.getHealth() : most.getValue(); }

    private boolean call(Cast cast) {
        Player leader = cast.source;
        int extra = (int) passive(leader, "beast_pack", "wolves", 0), stay = cast.ticks("stay"), most = cast.count("pack") + extra, coming = Math.min(2 + extra, PLACES.length);
        Form form = form(leader);
        // Without a form, or without the talent, there is no single kind that has to come.
        Shape wanted = knows(leader, "beast_call_kin") && form != null ? form.shape : null;
        if (wanted != null) makeRoom(leader, wanted, most - coming);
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
        for (int i = 0; i < Math.min(coming, most - wolves.size()); i++) {
            Location at = targeting.landing(leader, cast.origin.clone().add(side.clone().multiply(PLACES[i][0])).add(ahead.clone().multiply(PLACES[i][1])));
            Location bush = at == null ? cast.origin : at;
            Shape kin = wanted != null ? wanted : knows(leader, "beast_call_kin") ? MIXED[i] : Shape.WOLF;
            later(cast, BeastVfx.Call.BURST + i * 2, () -> summon(cast, bush, most, stay, kin));
            bushes.add(frame.local(v(bush)));
        }
        show(cast, new BeastVfx.Call(bushes, wanted == null ? Shape.WOLF : wanted));
        return true;
    }
    /** Animals of another kind go back into the grass when there would be no place for those that are called. */
    private void makeRoom(Player leader, Shape wanted, int left) {
        List<Summon> pack = hub.summons().of(leader, WOLVES);
        int over = pack.size() - left;
        for (Summon one : pack) if (over > 0 && kin(one) != wanted) { hub.summons().dismiss(one); over--; }
    }
    private static Shape kin(Summon one) { return one.body instanceof PolarBear ? Shape.BEAR : one.body instanceof Fox ? Shape.FOX : Shape.WOLF; }
    private void summon(Cast cast, Location bush, int most, int stay, Shape kin) {
        Player leader = cast.source;
        List<Summon> wolves = hub.summons().of(leader, WOLVES);
        if (wolves.size() >= most) return;
        int coat = 0;
        while (contains(wolves, coat)) coat++;
        int chosen = coat;
        double k = cast.power() * (cast.ultimate() ? HEIR : 1.0 / BITES) * (1 + passive(leader, "beast_pack", "bite", 0));
        Summon wolf = switch (kin) {
            case WOLF -> hub.summons().call(cast, Wolf.class, bush, new Nature(WOLVES, STRONG, k, BITE, 2.1, 1.35, stay), body -> dress(body, chosen));
            // Half as often and twice as hard.
            case BEAR -> hub.summons().call(cast, PolarBear.class, bush, new Nature(WOLVES, STRONG * passive(leader, "beast_call_kin", "health", 1), 2 * k, 2 * BITE, 2.5, 1.3, stay), body -> set(body, Attribute.SCALE, .85));
            case FOX -> hub.summons().call(cast, Fox.class, bush, new Nature(WOLVES, STRONG, k, BITE, 2.1, 1.45, stay), body -> { body.setFoxType(chosen % 2 == 0 ? Fox.Type.RED : Fox.Type.SNOW); set(body, Attribute.SCALE, 1.35); });
        };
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
        set(wolf, Attribute.SCALE, SIZES[coat % SIZES.length]);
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
        Shape kin = kin(wolf);
        wolf.body.setVelocity(kin == Shape.FOX ? way.clone().multiply(-.55).setY(.34) : way.clone().multiply(.22).setY(.24));
        if (kin == Shape.FOX) { wolf.body.setInvulnerable(true); later(wolf.cast, NIMBLE, () -> wolf.body.setInvulnerable(false)); }
        if (kin == Shape.BEAR) for (LivingEntity other : targeting.around(leader, wolf.body.getLocation(), passive(leader, "beast_call_kin", "lure", 0), 4)) hub.taunts().draw(other, wolf.body, LURED);
        if (pack(leader).quiet <= now()) show(wolf.cast, Targeting.chest(target), way, new BeastVfx.Bite(Math.clamp(target.getWidth() * 1.5, .9, 1.8)), VisualStage.STATUS);
        stain(leader, target, 1 + (kin == Shape.FOX ? (int) passive(leader, "beast_call_kin", "blood", 0) : 0));
    }
    @Override List<Summon> wolves(Player leader, LivingEntity near) {
        Location at = near.getLocation();
        return hub.summons().of(leader, WOLVES).stream().filter(wolf -> wolf.body.getWorld().equals(at.getWorld()) && wolf.body.getLocation().distance(at) <= 14).toList();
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
        King king = king(leader, victim);
        Vector way = victim.getLocation().toVector().subtract(leader.getLocation().toVector()).setY(0);
        Vector ahead = way.lengthSquared() < .01 ? Targeting.flat(leader) : way.clone().normalize();
        show(cast, victim.getLocation(), ahead, new BeastVfx.Hunt(follow(cast, victim, 0), wolves(leader, victim).size() < 2 && king == null, victim.getHeight(), victim.getWidth()));
        boolean flying = pounce(cast, victim, ahead, way.length());
        if (king != null) heed(king, victim);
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
    private static void adjust(LivingEntity body, Attribute attribute, NamespacedKey key, double amount, AttributeModifier.Operation operation) {
        AttributeInstance value = body.getAttribute(attribute);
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
        getOff(source);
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
            if (i == life - 1) { leaveComb(cast, place); return; }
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
            if (done[0] >= stings) { anchor.end(); leaveComb(cast, place); }
        });
    }
    /** What the swarm leaves for the first friend who is hurt and passes by. */
    private void leaveComb(Cast cast, Location place) {
        Player source = cast.source;
        Location ground = targeting.ground(place, 1, 4);
        if (ground == null || !knows(source, "beast_bees_honey")) return;
        int stay = (int) (passive(source, "beast_bees_honey", "stay", 0) * 20);
        var comb = combs.add(cast, ground, passive(source, "beast_bees_honey", "heal", 0), 2, stay);
        show(cast, ground, Targeting.flat(source), new WildVfx.Comb(comb.anchor, stay));
    }
    private void taste(Placed.Item<Double> comb) {
        if (now() - comb.born < 8) return;
        for (Player friend : targeting.allies(comb.owner(), comb.at, 1.4)) {
            if (friend.getHealth() >= friend.getMaxHealth()) continue;
            heal(comb.cast, friend, comb.data);
            comb.anchor.value = 1; combs.remove(comb);
            return;
        }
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
        int fright = howl(cast);
        every(cast, FormVfx.Roar.OPEN, 1, FormVfx.Roar.RUN + 1, i -> {
            for (LivingEntity target : targeting.cone(source, eye, way, range * FormVfx.Roar.front(i), FormVfx.Roar.ANGLE)) if (seen.add(target)) {
                hit(cast, target, cast.power() * (seen.size() == 1 ? 1 : SECONDARY));
                controls.weaken(source, target, cast.value("weaken"), cast.ticks("time"));
                controls.stun(source, target, 10);
                shove(cast, target, source.getLocation(), .95, .28);
                if (fright > 0) hub.taunts().scare(target, source.getLocation(), fright);
            }
        });
        return true;
    }

    /** Those of the pack that are near howl along. How many ticks everybody small runs from it, zero without the talent. */
    private int howl(Cast cast) {
        Player source = cast.source;
        if (!knows(source, "beast_roar_fear")) return 0;
        List<Summon> choir = wolves(source, source);
        if (!choir.isEmpty()) later(cast, FormVfx.Roar.OPEN, () -> {
            var frame = space(source.getLocation(), Targeting.flat(source));
            show(cast, new WildVfx.Choir(choir.stream().filter(wolf -> !wolf.gone()).map(wolf -> frame.local(v(wolf.body.getEyeLocation()))).toList()));
        });
        return (int) (20 * Math.min(passive(source, "beast_roar_fear", "most", 0), passive(source, "beast_roar_fear", "time", 0) + choir.size() * passive(source, "beast_roar_fear", "more", 0)));
    }

    // ---- 獸王降臨

    /** As high as a house, and smaller where the ceiling is low. */
    private static final double[] GROWN = {2.6, 2, 1.4};
    private static final double[][] BEDS = {{35, 4.5}, {-35, 4.5}, {0, 5}, {80, 4}, {-80, 4}, {180, 3.5}, {0, 2.5}};
    /** Shares of the power: the arrival, one bite, two snaps, a wound each second, one paw, one fox fire, one leap, its part in the hunt, and a bite of the wolves that take its place. */
    private static final double ARRIVAL = .06, CRUNCH = .05, SNAP = .015, WOUND = .006, SWIPE = .064, FIRE = .028, LANDING = .064, HUNT = .055, HEIR = .018;
    private static final int CRUNCHES = 28, SNAPS = 18, SWIPES = 36, FIRES = 24, CROUCH = 5;
    private static final double SEEN = 18, REACH = 2.9, CIRCLE = 5.5, PAWS = .6;
    private static final NamespacedKey SWIFT = new NamespacedKey("customrpg", "beast_king_speed");

    private boolean sovereign(Cast cast) {
        Player leader = cast.source;
        double size = GROWN[GROWN.length - 1]; Location bed = null;
        for (int i = 0; i < GROWN.length && bed == null; i++) { bed = bed(leader, GROWN[i], cast.seed % 2 == 0 ? 1 : -1); if (bed != null) size = GROWN[i]; }
        Location grass = bed == null ? leader.getLocation() : bed;
        Vector heading = leader.getLocation().toVector().subtract(grass.toVector()).setY(0);
        heading = heading.lengthSquared() < .01 ? Targeting.flat(leader) : heading.normalize();
        int ticks = KingVfx.BURST + cast.ticks("stay");
        Anchor anchor = new Anchor(v(grass)).turn(v(heading));
        Mode mode = enter(cast, ticks);
        King king = new King(cast, size, anchor, new KingVfx.Mane(anchor, size, ticks + 8), mode, heading);
        pack(leader).king = king;
        mode.each(age -> reign(king)).onEnd(end -> retire(king, end));
        show(cast, grass, heading, new KingVfx.Coming(size));
        later(cast, KingVfx.BURST, () -> arrive(king, grass));
        return true;
    }
    /** Open ground near the leader where a body of this size fits, before their eyes if there is any. */
    private Location bed(Player leader, double size, int side) {
        Vector ahead = Targeting.flat(leader);
        for (double[] bed : BEDS) {
            Location at = targeting.landing(leader, leader.getLocation().add(ahead.clone().rotateAroundY(Math.toRadians(bed[0] * side)).multiply(bed[1])));
            if (at != null && room(at, size) && targeting.clear(leader.getEyeLocation(), at.clone().add(0, 1.2, 0))) return at;
        }
        return null;
    }
    /** Small steps in the ground do not matter to it. */
    private static boolean room(Location at, double size) {
        double wide = .3 * size;
        return !at.getWorld().hasCollisionsIn(new BoundingBox(at.getX() - wide, at.getY() + .6, at.getZ() - wide, at.getX() + wide, at.getY() + .85 * size, at.getZ() + wide));
    }
    private void arrive(King king, Location grass) {
        Cast cast = king.cast;
        king.summon = hub.summons().call(cast, Wolf.class, grass, new Nature(KING, cast.value("health"), 0, 20, REACH * king.size / GROWN[0], 1.35, king.mode.left() + 20), body -> crown(body, king.size));
        // Too many creatures in the world: at least the pack comes.
        if (king.summon == null) { fall(king, grass); return; }
        king.summon.brave().onAttack((summon, target) -> {}).onEnd(summon -> { if (summon.gone() && !king.mode.over() && alive(cast)) fall(king, summon.body.getLocation()); });
        king.last = grass; king.health = king.summon.body.getHealth();
        show(cast, grass, king.heading, king.mane);
        LivingEntity prey = prey(cast.source);
        Vector way = prey == null ? king.heading.clone().multiply(-1) : prey.getLocation().toVector().subtract(grass.toVector()).setY(0);
        king.heading = way.lengthSquared() < .01 ? king.heading : way.clone().normalize();
        Location goal = targeting.ground(grass.clone().add(king.heading.clone().multiply(prey == null ? 2 : Math.clamp(way.length() - PAWS * king.size - .8, 0, 3))), 1, 2);
        fly(king, () -> goal == null ? grass : goal, 1.7, KingVfx.LANDS, () -> {
            land(king, 3, ARRIVAL, true);
            king.busy = now() + 14;
            offer(king, 16);
        });
    }
    private static void crown(Wolf wolf, double size) {
        wolf.setVariant(Wolf.Variant.SNOWY); wolf.setAngry(true);
        // It neither shoves its leader around nor is it shoved.
        wolf.setCollidable(false);
        var firm = wolf.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (firm != null) firm.setBaseValue(.8);
        var scale = wolf.getAttribute(Attribute.SCALE);
        if (scale != null) scale.setBaseValue(size);
        var step = wolf.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) step.setBaseValue(1.1);
    }
    private King king(Player leader) { Pack pack = packs.get(leader.getUniqueId()); return pack == null || pack.king == null || !pack.king.stands() ? null : pack.king; }
    /** The king, if it can take part in a hunt right now. */
    private King king(Player leader, LivingEntity victim) {
        King king = king(leader);
        return king == null || king.leaving || king.busy > now() || king.at().distance(victim.getLocation()) > 14 ? null : king;
    }

    /** One tick of its life. */
    private void reign(King king) {
        if (!king.stands()) return;
        Mob body = king.summon.body;
        Player leader = king.cast.source;
        if (!king.leaving && king.mode.left() <= KingVfx.HOWL) leave(king);
        LivingEntity target = king.summon.target != null && targeting.enemy(leader, king.summon.target) ? king.summon.target : null;
        face(king, target);
        Form form = form(leader);
        Shape shape = form == null ? null : form.shape;
        if (shape != king.shape) { king.shape = shape; king.mane.wear(shape); adjust(body, Attribute.MOVEMENT_SPEED, SWIFT, shape == Shape.WOLF ? .3 : 0, AttributeModifier.Operation.MULTIPLY_SCALAR_1); }
        if (body.getHealth() < king.health - .5) king.mane.hurt();
        king.health = body.getHealth();
        king.wounds.entrySet().removeIf(wound -> {
            if (wound.getValue()[0] > now()) return false;
            hit(king.cast, wound.getKey(), king.cast.power() * WOUND);
            return (wound.getValue()[0] += 20) > wound.getValue()[1] || wound.getKey().isDead();
        });
        if (king.leaving || king.busy > now() || target == null || controls.stunned(body)) return;
        double gap = king.at().distance(target.getLocation()) - target.getWidth() / 2;
        // A fox does not walk up to its prey; it stays on the circle.
        if (shape == Shape.FOX && gap <= CIRCLE + 3) body.getPathfinder().stopPathfinding();
        if (king.next > now() || gap > (shape == Shape.FOX ? CIRCLE + 3 : king.summon.nature.reach() + .3) || !targeting.clear(body.getEyeLocation(), Targeting.chest(target))) return;
        if (shape != Shape.FOX && aside(king, target)) return;
        if (shape == null) crunch(king, target);
        else switch (shape) { case WOLF -> snaps(king, target); case BEAR -> swipe(king, target); case FOX -> circle(king, target); }
    }
    private void face(King king, LivingEntity target) {
        Location at = king.at();
        Vector moved = at.toVector().subtract(king.last.toVector()).setY(0), to = target == null ? null : target.getLocation().toVector().subtract(at.toVector()).setY(0);
        Vector wanted = king.course != null ? king.course : moved.length() > .06 && king.busy <= now() ? moved.normalize() : to != null && to.length() > .5 && to.length() < 10 ? to.normalize() : king.heading;
        Vector turned = king.heading.clone().multiply(.6).add(wanted.clone().multiply(.4));
        king.heading = turned.lengthSquared() < .01 ? wanted.clone() : turned.normalize();
        king.last = at;
        king.anchor.move(v(at)).turn(v(king.heading));
    }
    /** Turns to the target at once and throws its weight forward, which also turns the body the players see. */
    private Vector lunge(King king, LivingEntity target, double strength, double lift, int busy) {
        Mob body = king.summon.body;
        Vector way = target.getLocation().toVector().subtract(king.at().toVector()).setY(0);
        double far = way.length();
        way = far < .1 ? king.heading.clone() : way.normalize();
        body.setRotation((float) Math.toDegrees(Math.atan2(-way.getX(), way.getZ())), 0);
        double gap = far - target.getWidth() / 2;
        // Bite after bite it would end up on top of its prey.
        body.setVelocity(way.clone().multiply(gap > 2.3 ? strength : gap < 1.4 ? -.2 : .02).setY(lift));
        king.heading = way.clone(); king.busy = now() + busy; king.mane.strike(); pack(king.cast.source).hush(king.busy);
        return way;
    }
    private boolean near(King king, LivingEntity target, double range) { return king.stands() && targeting.enemy(king.cast.source, target) && king.at().distance(target.getLocation()) <= range + target.getWidth() / 2; }
    /** Damage in the name of the ultimate. Whoever it hurts first is the prey from then on, and the prey loses blood. */
    private boolean strike(King king, LivingEntity target, double share) {
        Player leader = king.cast.source;
        if (!king.stands() || !hub.summons().strike(king.summon, target, king.cast.power() * share)) return false;
        if (prey(leader) == null) track(leader, target);
        stain(leader, target, 1);
        return true;
    }

    /** A body like this between the leader and the prey would catch every blow of the leader, so it springs to the flank. */
    private boolean aside(King king, LivingEntity target) {
        if (king.moved > now() - 60) return false;
        Location middle = target.getLocation();
        Vector leader = king.cast.source.getLocation().toVector().subtract(middle.toVector()).setY(0), own = king.at().toVector().subtract(middle.toVector()).setY(0);
        double far = leader.length();
        if (far < .5 || far > 7 || own.length() < .1 || own.dot(leader) < .6 * far * own.length()) return false;
        double side = own.getX() * leader.getZ() - own.getZ() * leader.getX() > 0 ? 1 : -1;
        for (double angle : new double[]{105 * side, -105 * side}) {
            Location goal = targeting.ground(middle.clone().add(leader.clone().normalize().rotateAroundY(Math.toRadians(angle)).multiply(target.getWidth() / 2 + .8 * king.size)), 2, 3);
            if (goal == null || goal.getBlock().isLiquid() || targeting.protectedAt(goal) || !room(goal, king.size) || !targeting.clear(Targeting.chest(target), goal.clone().add(0, 1.2, 0))) continue;
            king.moved = now();
            fly(king, () -> goal, 1, 8, () -> {});
            return true;
        }
        return false;
    }
    private void crunch(King king, LivingEntity target) {
        king.next = now() + CRUNCHES;
        Vector way = lunge(king, target, .5, .16, KingVfx.Crunch.SHUT + 4);
        show(king.cast, Targeting.chest(target), way, new KingVfx.Crunch(Math.clamp(.7 + target.getWidth() * .5, 1, 1.9)));
        later(king.cast, KingVfx.Crunch.SHUT, () -> { if (near(king, target, 5)) strike(king, target, CRUNCH); });
    }
    /** Two quick snaps from two sides; the wound bleeds on. */
    private void snaps(King king, LivingEntity target) {
        king.next = now() + SNAPS;
        Vector way = lunge(king, target, .55, .12, 8);
        show(king.cast, Targeting.chest(target), way, new BeastVfx.Rend(3, 2, 1.45, king.next % 4 < 2 ? .7 : Math.PI - .7, 4, target.getWidth() / 2));
        for (int i = 0; i < 2; i++) later(king.cast, 1 + i * BeastVfx.Rend.AGAIN, () -> {
            if (near(king, target, 5) && strike(king, target, SNAP)) king.wounds.computeIfAbsent(target, prey -> new long[]{now() + 20, 0})[1] = now() + BLEED;
        });
    }
    /** Everybody before it goes down, and everybody around forgets about the leader. */
    private void swipe(King king, LivingEntity target) {
        king.next = now() + SWIPES;
        Vector way = lunge(king, target, .3, .1, KingVfx.Swipe.STRIKE + 5);
        show(king.cast, king.at(), way, new KingVfx.Swipe(king.size));
        later(king.cast, KingVfx.Swipe.STRIKE, () -> {
            if (!king.stands()) return;
            Player leader = king.cast.source;
            Location at = king.at();
            if (near(king, target, KingVfx.Swipe.REACH + 1) && strike(king, target, SWIPE)) topple(king, target, way);
            for (LivingEntity other : targeting.cone(leader, at.clone().add(0, 1, 0), way, KingVfx.Swipe.REACH, KingVfx.Swipe.ANGLE)) if (!other.equals(target) && strike(king, other, SWIPE * SECONDARY)) topple(king, other, way);
            for (LivingEntity other : targeting.around(leader, at, 8, 4)) hub.taunts().draw(other, king.summon.body, 80);
        });
    }
    private void topple(King king, LivingEntity target, Vector way) { controls.stun(king.cast.source, target, 14); controls.push(target, way.clone().multiply(.25).setY(.38)); }
    /** It springs along a circle around its prey, and two of its flames stay behind and follow. */
    private void circle(King king, LivingEntity target) {
        king.next = now() + FIRES;
        Location at = king.at(), middle = target.getLocation();
        Vector out = at.toVector().subtract(middle.toVector()).setY(0);
        out = out.lengthSquared() < .1 ? king.heading.clone().multiply(-1) : out.normalize();
        ignite(king, out);
        king.mane.strike();
        double turn = king.cast.seed % 2 == 0 ? 1 : -1;
        for (double angle : new double[]{55, -55, 30}) {
            Location goal = targeting.ground(middle.clone().add(out.clone().rotateAroundY(Math.toRadians(angle * turn)).multiply(CIRCLE + target.getWidth() / 2)), 2, 3);
            if (goal == null || goal.getBlock().isLiquid() || targeting.protectedAt(goal) || !room(goal, king.size) || !targeting.clear(at.clone().add(0, 1.2, 0), goal.clone().add(0, 1.2, 0))) continue;
            fly(king, () -> goal, 1.1, 10, () -> {});
            return;
        }
        king.busy = now() + 4;
    }

    private void ignite(King king, Vector way) {
        List<Location> flames = new ArrayList<>();
        for (int i = -1; i <= 1; i += 2) flames.add(king.at().add(new Vector(way.getZ(), 0, -way.getX()).multiply(i * .5 * king.size)).add(0, .95 * king.size, 0));
        flames(king.cast, flames, 9, king.cast.power() * FIRE);
    }

    /** Carries the king through the air in an arc. The goal may move until half of the way is done. */
    private void fly(King king, Supplier<Location> goal, double height, int air, Runnable landed) {
        Mob body = king.summon.body;
        Location from = king.at(); Location[] to = {goal.get()};
        king.busy = now() + air + 2; pack(king.cast.source).hush(king.busy + 6);
        body.getPathfinder().stopPathfinding(); body.setAware(false); king.mane.fly(true);
        every(king.cast, 1, 1, air + 1, i -> {
            if (!king.stands()) return;
            if (i == air) {
                body.setVelocity(new Vector(0, 0, 0)); body.setFallDistance(0); body.setAware(!controls.stunned(body)); king.mane.fly(false);
                landed.run();
                return;
            }
            if (i < air / 2) to[0] = goal.get();
            double q = (i + 1) / (double) air;
            Vector step = from.toVector().multiply(1 - q).add(to[0].toVector().multiply(q)).add(new Vector(0, 4 * height * q * (1 - q), 0)).subtract(king.at().toVector());
            if (step.length() > 2.8) step.normalize().multiply(2.8);
            body.setVelocity(step); body.setFallDistance(0);
        });
    }
    /** Both paws come down in front of it. Only what they meet is hurt. */
    private void land(King king, double radius, double share, boolean first) {
        Location paws = king.at().add(king.heading.clone().multiply(PAWS * king.size)), ground = targeting.ground(paws, 1, 2), spot = ground == null ? king.at() : ground;
        show(king.cast, spot, king.heading, new KingVfx.Landing(king.size, radius, first));
        List<LivingEntity> under = targeting.around(king.cast.source, spot, radius, 2.5);
        for (int i = 0; i < under.size(); i++) if (strike(king, under.get(i), share * (i == 0 ? 1 : SECONDARY))) controls.push(under.get(i), new Vector(0, .3, 0));
    }
    /** Holds out the second press, again and again, as long as there is time for a leap. */
    private void offer(King king, int wait) {
        later(king.cast, wait, () -> {
            int left = king.mode.left() - KingVfx.HOWL - CROUCH - 17;
            if (king.stands() && left > 0) again(king.cast, left, () -> leap(king));
        });
    }
    private void leap(King king) {
        Player leader = king.cast.source;
        if (!king.stands()) return;
        LivingEntity aimed = targeting.aim(leader, SEEN);
        Location spot = targeting.aimGround(leader, SEEN);
        if (spot == null || spot.distance(king.at()) > SEEN + 10) { noGround(leader); offer(king, 1); return; }
        offer(king, king.cast.ticks("leap"));
        // The enemy one points at is an order: that one.
        if (aimed != null) track(leader, aimed);
        later(king.cast, (int) Math.max(1, king.busy - now()), () -> leap(king, aimed, spot));
    }
    private void leap(King king, LivingEntity aimed, Location spot) {
        if (!king.stands() || king.leaving) return;
        Supplier<Location> goal = () -> {
            Location under = aimed == null || !targeting.enemy(king.cast.source, aimed) ? null : targeting.ground(aimed.getLocation(), 1, 6);
            if (under != null && under.distance(spot) < 5) { spot.setX(under.getX()); spot.setY(under.getY()); spot.setZ(under.getZ()); }
            return spot;
        };
        double far = spot.distance(king.at()), radius = king.cast.value("radius");
        int air = (int) Math.clamp(Math.round(8 + far * .45), 9, 17);
        Vector way = spot.toVector().subtract(king.at().toVector()).setY(0);
        king.course = way.length() > 1 ? way.normalize() : king.heading.clone();
        king.heading = king.course.clone();
        king.busy = now() + CROUCH + air + 2; king.next = Math.max(king.next, king.busy + 4);
        king.summon.body.getPathfinder().stopPathfinding();
        king.mane.strike();
        if (king.shape == Shape.FOX) ignite(king, king.course);
        Anchor shadow = new Anchor(v(spot));
        show(king.cast, spot, king.heading, new KingVfx.Shadow(shadow, radius, CROUCH + air));
        later(king.cast, CROUCH, () -> {
            if (!king.stands() || king.leaving) { shadow.end(); king.course = null; return; }
            // The paws meet the spot, the body stays behind them.
            Vector back = king.course.clone().multiply(-PAWS * king.size);
            fly(king, () -> {
                goal.get(); shadow.move(v(spot));
                Location stand = targeting.ground(spot.clone().add(back), 1, 2);
                return stand != null && room(stand, king.size) ? stand : spot;
            }, 2 + far * .2, air, () -> { shadow.end(); land(king, radius, LANDING, false); king.course = null; });
        });
    }
    /** It answers the order of the leader: it springs with the others and bites at the same moment. */
    private void heed(King king, LivingEntity victim) {
        int strike = BeastVfx.Hunt.STRIKE;
        king.busy = now() + strike + 4;
        later(king.cast, strike - 7, () -> { if (king.stands()) { spring(king.summon.body, victim); king.mane.strike(); } });
        later(king.cast, strike - KingVfx.Crunch.SHUT, () -> { if (king.stands()) show(king.cast, Targeting.chest(victim), king.heading, new KingVfx.Crunch(Math.clamp(.9 + victim.getWidth() * .5, 1.2, 2))); });
        later(king.cast, strike, () -> { if (near(king, victim, 7)) strike(king, victim, HUNT); });
    }

    private void leave(King king) {
        king.leaving = true; king.busy = Long.MAX_VALUE;
        close(king.cast);
        Mob body = king.summon.body;
        body.getPathfinder().stopPathfinding(); body.setAware(false); body.setVelocity(new Vector(0, 0, 0));
        ((Wolf) body).setSitting(true);
        king.mane.fly(false); king.mane.strike();
        show(king.cast, king.at(), king.heading, new KingVfx.Leaving(king.size));
    }
    /** It died early. Its cry drives the pack wild for the rest of its time, and brings two wolves to those who have none. */
    private void fall(King king, Location at) {
        Player leader = king.cast.source;
        king.fallen = true; king.anchor.end();
        close(king.cast);
        int left = king.mode.left();
        Pack pack = pack(leader);
        pack.frenzy = Math.max(pack.frenzy, now() + left);
        show(king.cast, at, king.heading, new KingVfx.Fallen(king.size));
        for (int i = 0; i < 2 && left > 40; i++) later(king.cast, KingVfx.Fallen.CRY + 2 + i * 4, () -> summon(king.cast, at, 3, king.mode.left(), Shape.WOLF));
    }
    private void retire(King king, Mode.End end) {
        close(king.cast); king.anchor.end();
        Pack pack = packs.get(king.cast.source.getUniqueId());
        if (pack != null && pack.king == king) pack.king = null;
        if (king.summon != null) hub.summons().dismiss(king.summon);
        if (end == Mode.End.BROKEN) king.cast.stop();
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
        if (!form.nimble() || event.isCancelled() || lingering(event, attacker)) return;
        form.anchor.value = 0;
        avert(event);
        show(form.cast, new FormVfx.Dodge(form.cast.seed % 2 == 0 ? 1 : -1));
    }
    @Override public String gauge(Player player) {
        List<String> parts = new ArrayList<>();
        Form form = form(player);
        if (form != null) parts.add("§e" + form.shape.title + " " + (form.until - now() + 19) / 20);
        Pack pack = packs.get(player.getUniqueId());
        King king = pack == null ? null : pack.king;
        if (king != null) parts.add(king.fallen ? king.mode.bar("§c狼群狂暴") : king.mode.bar("§6獸王") + (king.stands() ? " §c♥" + (int) Math.ceil(100 * king.summon.body.getHealth() / health(king.summon.body)) + "%" : ""));
        int wolves = hub.summons().of(player, WOLVES).size(), blood = blood(player);
        if (riding(player) > 0) parts.add("§6野豬 " + riding(player));
        if (wolves > 0) parts.add((hub.summons().of(player, WOLVES).stream().allMatch(one -> kin(one) == Shape.WOLF) ? "§7狼 " : "§7獸 ") + wolves);
        if (prey(player) != null) parts.add(blood >= FULL ? "§c爪印全紅" : "§c爪印 " + blood + "/" + FULL);
        return parts.isEmpty() ? null : String.join(" ", parts);
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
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
            if (pack.prey == null && pack.form == null && pack.king == null && Math.max(pack.frenzy, pack.quiet) <= now) packs.remove(pack.leader.getUniqueId());
        }
    }
    @Override protected void onCancel(Player player) { super.onCancel(player); Pack pack = packs.remove(player.getUniqueId()); if (pack != null) shed(pack); }
    @Override protected void onForget(LivingEntity target) { super.onForget(target); for (Pack pack : packs.values()) if (target.equals(pack.prey)) { pack.prey = null; pack.closed = 0; } }
    @Override protected void onClear() { super.onClear(); packs.values().forEach(BeastSeries::shed); packs.clear(); }

    // ---- demonstrations

    static final List<V> BUSHES = List.of(new V(2.5, 0, -.2), new V(-2.5, 0, -.2), new V(1.2, 0, -2.8));

    /** Where a part of a demonstration stands, for effects that look for their anchors. In combat that is space(). */
    static VfxMath.Frame stage(V offset) { return VfxMath.Frame.facing(offset, V.FORWARD, 0); }
    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO), b = new Anchor(V.ZERO);
        return switch (skill) {
            case "beast_call" -> new Preview(new BeastVfx.Call(BUSHES, Shape.WOLF), Stand.FEET);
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
            case "beast_bait", "beast_python", "beast_boar", "beast_call_kin", "beast_bees_honey", "beast_roar_fear" -> BeastShow.of(skill);
            case "beast_sovereign" -> new Preview(audience(), Stand.FEET);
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
    /** The whole audience of the king: it comes, bites, strikes as a bear, leaps where it is told, and goes. */
    private static VfxRuntime.Effect audience() {
        int lands = KingVfx.BURST + KingVfx.LANDS, bite = 70, paw = 98, leap = 130, air = 14, ends = 170;
        double size = GROWN[0];
        V bed = new V(3, 0, 5), first = new V(1.6, 0, 6.2), foe = new V(0, 0, 9.4), second = new V(.6, 0, 7.6), third = new V(-3.4, 0, 6.6), paws = new V(-4.4, 0, 6);
        Anchor king = new Anchor(bed).turn(new V(-.6, 0, 1)), spot = new Anchor(paws);
        KingVfx.Mane mane = new KingVfx.Mane(king, size, ends + KingVfx.HOWL - KingVfx.BURST);
        KingVfx.Likeness wolf = new KingVfx.Likeness(king, size, ends + KingVfx.HOWL - KingVfx.BURST);
        return Timeline.of(ends + KingVfx.HOWL + 30).each(t -> {
            V last = king.at();
            if (t <= lands) king.move(arc(bed, first, VfxShapes.span(t, KingVfx.BURST, lands), 1.7));
            else if (t < leap) king.move(first.lerp(second, VfxShapes.smooth(VfxShapes.span(t, bite - 8, bite + 4))));
            else king.move(arc(second, third, VfxShapes.span(t, leap, leap + air), 3));
            boolean flies = t >= KingVfx.BURST && t < lands || t > leap && t < leap + air;
            V to = t > leap - CROUCH ? paws.sub(second) : foe.sub(king.at());
            king.turn(king.direction().lerp(to.unit(), .35));
            mane.fly(flies); wolf.fly(flies);
            if (t == bite || t == paw || t == leap - CROUCH || t == ends + 3) mane.strike();
            if (t == paw - 12) mane.wear(Shape.BEAR);
            if (t == leap + air + 6) mane.wear(null);
            if (t == leap + air) spot.end();
            king.value = t < lands + 4 ? .2 : t < lands + 16 ? 1 : t > bite - 2 && t < bite + 4 || t > ends + 2 ? 1 : .15;
        }).add(0, new KingVfx.Coming(size), bed, bed.mul(-1)).add(KingVfx.BURST, wolf, bed).add(KingVfx.BURST, mane, bed)
                .add(lands, new KingVfx.Landing(size, 3, true), first.add(new V(-.2, 0, 1)), new V(-.4, 0, 1))
                .add(bite, new KingVfx.Crunch(1.2), foe.add(new V(0, 1, 0)), foe.sub(second)).add(paw, new KingVfx.Swipe(size), second, foe.sub(second))
                .add(leap - CROUCH, new KingVfx.Shadow(spot, 2, CROUCH + air), paws, paws.sub(second)).add(leap + air, new KingVfx.Landing(size, 2, false), paws, paws.sub(second))
                .add(ends, new KingVfx.Leaving(size), third, paws.sub(second));
    }
    private static V arc(V from, V to, double q, double height) { return from.lerp(to, q).add(new V(0, 4 * height * q * (1 - q), 0)); }
}
