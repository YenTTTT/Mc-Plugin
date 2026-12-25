package com.customrpg.talents.series.hunter;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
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
 * Hunters fight with their breath. Aura gathers while they crouch, and a little with every blow, and the next
 * technique takes all of it: the same key is a tap or a catastrophe, depending on how long they dared to wait.
 */
public final class HunterSeries extends SeriesRuntime {
    /** Where the three steps begin: wrapped, trained, hardened. */
    private static final double FULL = 100, WRAP = 10, TRAIN = 40, HARD = 90;
    private static final double GATHER = 1.8, BLOW = 8, SCATTER = 12, LOW = .4;
    /** What a technique is worth without trained aura, with it, and with hardened aura. */
    private static final double[] MIGHT = {.7, 1, 1.4};
    /** Ticks: a swing interrupts gathering, a technique too, and aura nobody uses stops being shown. */
    private static final int SWING = 10, SPENT = 12, SHOWN = 200;
    private static final NamespacedKey SWIFT = new NamespacedKey("customrpg", "nen_godspeed"), HEAVY = new NamespacedKey("customrpg", "nen_ko"), SERENE = new NamespacedKey("customrpg", "nen_kannon");
    /**
     * The ultimate, as shares of its power with hardened aura and every palm: all palms together, and the last blow.
     * Ticks: between two palms of a player who clicks, the rest after which both hands strike together, between two palms of one who only
     * watches, and how long the last blow waits for somebody to hit.
     */
    private static final double PALMS = .54, ZERO = .54;
    private static final int CLICK = 4, REST = 9, IDLE = 14, WAIT = 40;

    private final Gauge air = store(FULL, 100, 15);
    private final Marks felt = marks(HunterVfx::felt);

    /** Everything that belongs to the body of one hunter. It exists only while they do something. */
    private static final class Flow {
        final Player player;
        final HunterVfx.Breath breath = new HunterVfx.Breath();
        /** Effects that turn with the body. */
        final List<Anchor> facing = new ArrayList<>();
        Anchor aura;
        long shown, active, busy, still, scattered = -100, warded = -100, veiled, hushed;
        Location place;
        Flow(Player player, long now) { this.player = player; active = now; still = now; }
    }
    private static final class Bond { final Cast cast; final int form; final Anchor body; final Map<BondVfx.Strand, LivingEntity> held = new LinkedHashMap<>(); BondVfx.Gum gum; boolean snapped; Bond(Cast cast, int form, Anchor body) { this.cast = cast; this.form = form; this.body = body; } }
    private static final class Quick { final Cast cast; final Anchor body; final long until; int left; long next; Quick(Cast cast, Anchor body, long until, int left) { this.cast = cast; this.body = body; this.until = until; this.left = left; } }
    private static final class Judged { final Cast cast; final LivingEntity target; final Anchor nail; final long until; long next; int stabs; Judged(Cast cast, LivingEntity target, Anchor nail, long until) { this.cast = cast; this.target = target; this.nail = nail; this.until = until; } }
    private static final class Kannon {
        final Cast cast; final Mode mode; final Anchor body; final int form; final long from, until;
        long last; int thrown, waited;
        LivingEntity target;
        /** The last blow: when it began, on whom, how much of it is left. Without a target it meets only air. */
        long closing = -1; LivingEntity held; Anchor grip; double share;
        Kannon(Cast cast, Mode mode, Anchor body, int form, long from, long until) { this.cast = cast; this.mode = mode; this.body = body; this.form = form; this.from = from; this.until = until; last = from - IDLE + CLICK; }
    }
    private record Charge(Cast cast, Anchor body) {}
    private final Map<UUID, Flow> flows = new HashMap<>();
    private final Map<UUID, Bond> bonds = new HashMap<>();
    private final Map<UUID, Quick> quick = new HashMap<>();
    private final Map<UUID, Charge> charges = new HashMap<>();
    private final Map<UUID, Kannon> statues = new HashMap<>();
    private final List<Judged> judged = new ArrayList<>();

    public HunterSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.HUNTER);
        active("nen_cards", this::cards).value("cards", 1, 6).value("aura", 0, 10).value("range", 8, 30);
        active("nen_janken", this::janken).value("rock", 2, 5).value("scissors", 5, 10).value("paper", 10, 24);
        active("nen_en", this::en).value("radius", 3, 9).value("duration", 2, 10).value("feed", 0, 20).value("expose", 0, .2);
        active("nen_bungee", this::bungee).value("range", 6, 20).value("hold", 2, 8);
        active("nen_chain", this::chain).value("range", 6, 18).value("hold", 1, 2.5).value("weaken", 0, .3).value("judge", 2, 12);
        active("nen_ko", this::ko).value("charge", .8, 2).value("open", 0, .5).value("reach", 3, 8);
        active("nen_godspeed", this::godspeed).value("range", 4, 14).value("duration", 2, 10).value("speed", 0, .5);
        ultimate("nen_kannon", this::kannon).value("palms", 8, 30).value("seconds", 4, 10).value("range", 8, 20);
        passive("nen_ten").value("guard", 0, .08);
        passive("nen_zetsu").value("wait", 1, 5).value("heal", 0, .04);
        passive("nen_vow").value("haste", 0, 1.5);
    }

    // ---- aura

    private Flow flow(Player player) {
        Flow flow = flows.computeIfAbsent(player.getUniqueId(), id -> new Flow(player, now()));
        flow.active = now();
        return flow;
    }
    private double aura(Player player) { return Math.max(air.get(player), knows(player, "nen_ten") ? WRAP : 0); }
    /** 0 nothing, 1 wrapped, 2 trained, 3 hardened. */
    private int step(Player player) { double aura = aura(player); return aura >= HARD ? 3 : aura >= TRAIN ? 2 : aura >= WRAP ? 1 : 0; }
    private static boolean low(Player player) { return player.getHealth() < player.getMaxHealth() * LOW; }
    /** Every technique ends the wait: it takes all aura and returns its form, 0 weak, 1 strong, 2 full. */
    private int release(Cast cast) {
        int form = Math.max(0, step(cast.source) - 1);
        air.take(cast.source, FULL);
        Flow flow = flow(cast.source);
        if (form > 0) flow.breath.spends++;
        flow.busy = Math.max(flow.busy, now() + SPENT); flow.still = now();
        return form;
    }
    /** An anchor on the caster that also turns with them. */
    private Anchor body(Cast cast) {
        Anchor anchor = follow(cast, cast.source, 0).turn(v(Targeting.flat(cast.source)));
        flow(cast.source).facing.add(anchor);
        return anchor;
    }
    private void breathe(Flow flow, long now) {
        Player p = flow.player;
        if (!hub.usable(p) || !invested(p)) { drop(p); return; }
        Location at = p.getLocation();
        V facing = v(Targeting.flat(p));
        flow.facing.removeIf(Anchor::ended);
        flow.facing.forEach(anchor -> anchor.turn(facing));
        if (flow.place == null || !flow.place.getWorld().equals(at.getWorld()) || flow.place.distanceSquared(at) > .01) { flow.place = at; flow.still = now; if (flow.breath.hushed) hub.stealth().reveal(p); }
        boolean oath = low(p) && knows(p, "nen_vow"), gathering = p.isSneaking() && now >= flow.busy && !controls.stunned(p);
        if (gathering) { air.add(p, GATHER * (1 + (oath ? passive(p, "nen_vow", "haste", 0) : 0))); flow.active = now; }
        int step = step(p);
        if (step > flow.breath.step) flow.breath.surges++;
        flow.breath.step = step; flow.breath.gathering = gathering && air.get(p) < FULL; flow.breath.vowed = oath;
        if (flow.breath.hushed) {
            if (!p.isSneaking()) hub.stealth().reveal(p);
            else if ((now - flow.hushed) % 20 == 0) { Cast cast = proc(p, "nen_zetsu"); heal(cast, p, cast.value("heal")); }
        } else if (gathering && knows(p, "nen_zetsu") && now - flow.still >= passive(p, "nen_zetsu", "wait", 3) * 20 && !hub.stealth().hidden(p)) hush(flow);
        boolean seen = now >= flow.veiled && (step > 0 || gathering) && now - flow.active < SHOWN;
        if (!seen || flow.aura != null && now - flow.shown >= HunterVfx.Aura.LIFE - 10) { if (flow.aura != null) flow.aura.end(); flow.aura = null; }
        if (seen && flow.aura == null && now >= flow.shown) {
            flow.aura = new Anchor(v(at)).turn(facing); flow.shown = now;
            if (show(proc(p, null), at, Targeting.flat(p), new HunterVfx.Aura(flow.aura, flow.breath), VisualStage.ULTIMATE) == null) { flow.aura = null; flow.shown = now + 20; }
        }
        if (flow.aura != null) flow.aura.move(v(at)).turn(facing);
        else if (now - flow.active >= SHOWN && flow.facing.isEmpty() && !p.isSneaking()) flows.remove(p.getUniqueId());
    }
    /** Nothing left to notice. Standing up, moving, striking or being struck ends it. */
    private void hush(Flow flow) {
        flow.breath.hushed = true; flow.hushed = now();
        show(proc(flow.player, "nen_zetsu"), new HunterVfx.Hush());
        hub.stealth().hide(flow.player, 2400, () -> { flow.breath.hushed = false; flow.still = now(); });
    }
    private void drop(Player player) {
        Flow flow = flows.remove(player.getUniqueId());
        if (flow == null) return;
        if (flow.aura != null) flow.aura.end();
        if (flow.breath.hushed) hub.stealth().reveal(player);
    }
    private static void pace(Player player, NamespacedKey key, double share) {
        AttributeInstance speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(key);
        if (share != 0) speed.addTransientModifier(new AttributeModifier(key, share, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    // ---- aiming

    /** The enemy under the crosshair, else the nearest one roughly ahead. */
    private LivingEntity prey(Player p, double range) {
        LivingEntity aimed = targeting.aim(p, range);
        if (aimed != null) return aimed;
        Location eye = p.getEyeLocation();
        return targeting.cone(p, eye, eye.getDirection(), range, 50).stream().findFirst().orElse(null);
    }
    private static boolean within(Player p, LivingEntity target, double range) {
        return !target.isDead() && target.isValid() && target.getWorld().equals(p.getWorld()) && target.getLocation().distance(p.getLocation()) <= range;
    }
    private Location hand(Player p) {
        Vector flat = Targeting.flat(p);
        Location eye = p.getEyeLocation(), hand = p.getLocation().add(-flat.getZ() * .42 + flat.getX() * .4, 1.05, flat.getX() * .42 + flat.getZ() * .4);
        return targeting.clear(eye, hand) ? hand : eye;
    }
    private static Vector toward(Location from, LivingEntity target, Player p) {
        Vector way = target == null ? p.getEyeLocation().getDirection() : Targeting.chest(target).toVector().subtract(from.toVector());
        return way.lengthSquared() < 1e-4 ? p.getEyeLocation().getDirection() : way.normalize();
    }
    private static Vector vector(V v) { return new Vector(v.x(), v.y(), v.z()); }
    private static List<LivingEntity> first(LivingEntity main, List<LivingEntity> others) {
        List<LivingEntity> all = new ArrayList<>(List.of(main));
        for (LivingEntity other : others) if (!other.equals(main)) all.add(other);
        return all;
    }

    // ---- skills

    private boolean cards(Cast cast) {
        Player p = cast.source;
        LivingEntity target = prey(p, cast.value("range"));
        int cards = cast.count("cards");
        Anchor body = body(cast);
        var deck = new HunterVfx.Deck(body, cards, false);
        show(cast, deck);
        every(cast, HunterVfx.Deck.FIRST, HunterVfx.Deck.GAP, cards, i -> deal(cast, target, i, cards, deck));
        later(cast, deck.duration(), body::end);
        return true;
    }
    /** Each card leaves in its own direction and bends back; the string on a target throws it through a second time. */
    private void deal(Cast cast, LivingEntity target, int i, int cards, HunterVfx.Deck deck) {
        Player p = cast.source;
        LivingEntity goal = target == null || target.isDead() ? null : target;
        Location from = hand(p);
        Vector aim = toward(from, goal, p);
        V way = VfxMath.rotate(v(aim), V.UP, (i % 2 == 0 ? 1 : -1) * (.75 - .22 * (i / 2))).add(new V(0, i < 2 ? .12 : .5, 0)).unit();
        Shot shot = shoot(cast, from, vector(way).multiply(1.15)).thickness(.35).life(34);
        int[] flown = {0, 0};
        shot.onStep(card -> {
            flown[0]++;
            if (card.anchor.phase > 0) { if (--flown[1] == 0) { card.forgetHits(); card.homing(goal, .9); } return; }
            if (goal != null) card.homing(goal, Math.min(.8, .05 + .055 * flown[0]));
            else card.velocity(card.velocity().multiply(.82).add(aim.clone().multiply(.18 * 1.15)));
        }).onHit((card, met) -> {
            // Meant for one: it slips past everybody who only stands in the way.
            if (goal != null && !goal.isDead() && !met.equals(goal)) return false;
            boolean back = card.anchor.phase > 0;
            deck.cut(v(card.at()), v(card.velocity()), back);
            if (hit(cast, met, cast.power() / cards * (back ? .5 : 1))) { air.add(p, cast.value("aura")); flow(p); }
            if (back || !met.equals(goal) || !tied(p, met)) return true;
            // It rises while it overshoots, or it would be stopped by the ground.
            Vector on = card.velocity();
            card.velocity(on.setY(.12 + .4 * Math.abs(on.getY())));
            card.anchor.phase = 1; flown[1] = 3; card.homing(null, 0).life(24);
            return false;
        });
        if (launch(shot)) deck.fly(i, shot.anchor);
    }

    private boolean janken(Cast cast) {
        LivingEntity target = prey(cast.source, cast.value("paper"));
        double gap = target == null ? Double.MAX_VALUE : target.getLocation().distance(cast.origin) - target.getWidth() / 2;
        int form = release(cast);
        if (gap <= cast.value("rock")) rock(cast, target, form);
        else if (gap <= cast.value("scissors")) scissors(cast, target, gap, form);
        else paper(cast, target, form);
        return true;
    }
    private void rock(Cast cast, LivingEntity target, int form) {
        Player p = cast.source;
        Anchor goal = follow(cast, target, target.getHeight() * .55);
        show(cast, new HandVfx.Rock(goal, false, form));
        later(cast, HandVfx.Rock.HIT, () -> {
            goal.end();
            if (!within(p, target, cast.value("rock") + 3)) return;
            List<LivingEntity> met = first(target, form == 0 ? List.of() : targeting.around(p, target.getLocation(), form + 1, 3));
            for (LivingEntity struck : hitAll(cast, met, cast.power() * MIGHT[form])) {
                shove(cast, struck, p.getLocation(), .7 + .35 * form, .3 + .07 * form);
                if (form == 2) controls.stun(p, struck, 20);
            }
        });
    }
    private void scissors(Cast cast, LivingEntity target, double gap, int form) {
        Player p = cast.source;
        double reach = Math.max(cast.value("scissors"), gap + 1) * new double[]{1, 1.15, 1.35}[form], degrees = new double[]{50, 70, 95}[form];
        Vector way = target.getLocation().toVector().subtract(cast.origin.toVector()).setY(0);
        Vector flat = way.lengthSquared() < .01 ? Targeting.flat(p) : way.normalize();
        var effect = new HandVfx.Scissors(reach, degrees, form, false);
        show(cast, cast.origin, flat, effect);
        later(cast, HandVfx.Scissors.SNIP, () -> {
            List<LivingEntity> between = targeting.cone(p, cast.origin.clone().add(0, 1.1, 0), flat, reach, degrees);
            if (between.contains(target)) between = first(target, between);
            for (LivingEntity struck : hitAll(cast, between, cast.power() * MIGHT[form])) effect.cut.add(v(Targeting.chest(struck)));
        });
    }
    private void paper(Cast cast, LivingEntity target, int form) {
        Player p = cast.source;
        Location eye = p.getEyeLocation().subtract(0, .3, 0);
        Vector way = toward(eye, target, p);
        Location from = eye.clone().add(way.clone().multiply(.9));
        Shot shot = shoot(cast, targeting.clear(eye, from) ? from : eye, way.clone().multiply(1.15)).thickness(new double[]{.45, .9, 1.6}[form]).life((int) (cast.value("paper") / 1.15) + 2).homing(target, .12);
        int[] landed = {0};
        shot.onHit((palm, met) -> {
            // A wide hand reaches around corners; what it cannot see it does not touch.
            if (!targeting.clear(palm.at(), Targeting.chest(met))) return false;
            // A crowd gets one great print and two small ones, or it would fill the whole stage.
            if (landed[0] < 3) show(cast, Targeting.chest(met), palm.velocity(), new HandVfx.Slap(landed[0] == 0 ? form : 0));
            List<LivingEntity> near = form != 1 ? List.of() : targeting.around(p, met.getLocation(), 1.8, 2);
            for (LivingEntity struck : hitAll(cast, first(met, near), cast.power() * MIGHT[form] * (landed[0] > 0 ? SECONDARY : 1))) controls.push(struck, palm.velocity().normalize().multiply(.65 + .25 * form).setY(.28));
            landed[0]++;
            if (met.equals(target)) palm.homing(null, 0);
            return form < 2;
        }).onWall(at -> show(cast, at, way.clone().multiply(-1), new HandVfx.Slap(form)));
        launch(shot, new HandVfx.Paper(shot.anchor, form));
    }

    private boolean en(Cast cast) {
        Player p = cast.source;
        int form = Math.max(0, step(p) - 1), hold = cast.ticks("duration");
        double radius = cast.value("radius") * new double[]{1, 1.35, 1.75}[form], share = cast.value("expose");
        Location at = cast.origin;
        flow(p);
        show(cast, at, Targeting.flat(p), new HunterVfx.En(radius, hold, form == 2));
        Set<UUID> known = new HashSet<>();
        every(cast, 1, 2, (HunterVfx.En.GROW + hold) / 2, i -> {
            double front = HunterVfx.En.front(radius, i * 2 + 1);
            int room = Targeting.MAX_TARGETS;
            // Feeling needs no sight, so this does not ask for a clear line.
            for (Entity near : at.getWorld().getNearbyEntities(at, front, 7, front)) {
                if (!(near instanceof LivingEntity target) || target.getLocation().distanceSquared(at) > front * front || !targeting.enemy(p, target) || room-- <= 0) continue;
                if (target instanceof Player other) hub.stealth().reveal(other);
                if (known.add(target.getUniqueId())) air.add(p, cast.value("feed") * (controls.boss(target) ? 3 : 1));
                else if (i % 5 != 0) continue;
                felt.add(p, target, 1, 1, 26);
                controls.expose(p, target, share, 26);
                flow(p);
            }
        });
        return true;
    }

    private boolean tied(Player p, LivingEntity target) {
        Bond bond = bonds.get(p.getUniqueId());
        return bond != null && bond.held.entrySet().stream().anyMatch(e -> e.getValue().equals(target) && e.getKey().stuck && !e.getKey().lost);
    }
    private boolean bungee(Cast cast) {
        Player p = cast.source;
        LivingEntity target = prey(p, cast.value("range"));
        if (target == null) return noTarget(p);
        int form = release(cast), more = new int[]{0, 1, 3}[form], hold = cast.ticks("hold");
        loosen(bonds.remove(p.getUniqueId()));
        Bond bond = new Bond(cast, form, body(cast));
        bonds.put(p.getUniqueId(), bond);
        List<LivingEntity> targets = first(target, targeting.around(p, target.getLocation(), 7, 4).stream().filter(t -> !t.equals(target)).limit(more).toList());
        for (LivingEntity each : targets) bond.held.put(new BondVfx.Strand(new Anchor(v(hand(p)))), each);
        bond.gum = new BondVfx.Gum(bond.body, List.copyOf(bond.held.keySet()), hold + 60, false);
        show(cast, bond.gum);
        bond.held.forEach((strand, each) -> {
            Location from = hand(p);
            Shot drop = shoot(cast, from, toward(from, each, p).multiply(1.6)).homing(each, .4).thickness(.3).life(24);
            strand.end = drop.anchor;
            drop.onHit((shot, met) -> {
                if (!met.equals(each)) return false;
                strand.end = follow(cast, each, each.getHeight() * .55); strand.stuck = true;
                hit(cast, each, cast.power() * MIGHT[form] * .25 * (each.equals(target) ? 1 : SECONDARY));
                return true;
            }).onWall(at -> lose(bond, strand)).onEnd(at -> lose(bond, strand));
            launch(drop);
        });
        again(cast, hold, () -> snap(bond));
        later(cast, hold, () -> snap(bond));
        return true;
    }
    private void lose(Bond bond, BondVfx.Strand strand) {
        strand.lost = true;
        if (!bond.held.keySet().stream().allMatch(s -> s.lost)) return;
        // The second press would do nothing any more, so it is taken back.
        if (!bond.snapped) again(bond.cast, 1, () -> {});
        bond.snapped = true; later(bond.cast, 7, () -> loosen(bond));
    }
    private void loosen(Bond bond) {
        if (bond == null) return;
        bond.snapped = true; bond.body.end();
        bond.held.keySet().forEach(strand -> strand.end.end());
        bonds.remove(bond.cast.source.getUniqueId(), bond);
    }
    private void snap(Bond bond) {
        if (bond.snapped) return;
        bond.snapped = true;
        Cast cast = bond.cast; Player p = cast.source;
        List<LivingEntity> held = new ArrayList<>();
        bond.held.forEach((strand, target) -> {
            if (strand.stuck && !strand.lost && !target.isDead() && target.isValid() && target.getWorld().equals(p.getWorld()) && target.getLocation().distance(p.getLocation()) < 28) held.add(target);
            else strand.lost = true;
        });
        if (held.isEmpty()) { later(cast, 7, () -> loosen(bond)); return; }
        double k = cast.power() * MIGHT[bond.form] * .75;
        if (held.size() > 1) crash(bond, held, k); else recoil(bond, held.getFirst(), k);
    }
    /** How much the length of the string adds: from 60% close by to everything at ten blocks. */
    private static double stretch(Player p, LivingEntity target) { return .6 + .4 * Math.clamp((target.getLocation().distance(p.getLocation()) - 2) / 8, 0, 1); }
    private void recoil(Bond bond, LivingEntity target, double k) {
        Cast cast = bond.cast; Player p = cast.source;
        double length = target.getLocation().distance(p.getLocation()), pain = stretch(p, target);
        boolean heavy = controls.boss(target);
        bond.gum.knot = v(Targeting.chest(target)); bond.body.phase = heavy ? 2 : 1;
        // Somebody too heavy to move gets the whole string in the face instead.
        if (!heavy) shove(cast, target, p.getLocation(), -Math.clamp((length - 1.6) / 7.5, .15, 1.8), .26 + .02 * Math.min(length, 12));
        later(cast, heavy ? 5 : 6, () -> {
            show(cast, Targeting.chest(target), Targeting.flat(p), new BondVfx.Splash(heavy ? 1.5 : 1.15));
            hit(cast, target, k * pain);
            loosen(bond);
        });
    }
    private void crash(Bond bond, List<LivingEntity> held, double k) {
        Cast cast = bond.cast; Player p = cast.source;
        LivingEntity rock = held.stream().filter(controls::boss).findFirst().orElse(null);
        Vector sum = new Vector();
        for (LivingEntity each : held) sum.add(each.getLocation().toVector());
        Location middle = rock != null ? rock.getLocation() : sum.multiply(1.0 / held.size()).toLocation(p.getWorld());
        bond.gum.knot = v(middle).add(new V(0, 1, 0)); bond.body.phase = 2;
        double[] pain = held.stream().mapToDouble(each -> stretch(p, each)).toArray();
        for (LivingEntity each : held) {
            double far = Math.hypot(each.getLocation().getX() - middle.getX(), each.getLocation().getZ() - middle.getZ());
            if (far > .4) shove(cast, each, middle, -Math.clamp(far / 5.2, .1, 1.8), .24);
        }
        later(cast, BondVfx.Gum.CRASH, () -> {
            show(cast, middle.clone().add(0, 1, 0), Targeting.flat(p), new BondVfx.Splash(1.5 + .2 * held.size()));
            for (int i = 0; i < held.size(); i++) if (hit(cast, held.get(i), k * pain[i] * (i == 0 ? 1 : SECONDARY))) controls.stun(p, held.get(i), 10);
            loosen(bond);
        });
    }

    private boolean chain(Cast cast) {
        Player p = cast.source;
        LivingEntity target = prey(p, cast.value("range"));
        if (target == null) return noTarget(p);
        int form = release(cast), hold = cast.ticks("hold");
        Anchor body = body(cast);
        Location from = hand(p);
        Shot head = shoot(cast, from, toward(from, target, p).multiply(1.8)).homing(target, .45).thickness(.4).life(16);
        var grip = new BondVfx.Grip(head.anchor);
        show(cast, new BondVfx.Chain(body, grip, form, hold + 40, false));
        head.onHit((shot, met) -> {
            grip.end = follow(cast, met, 0); grip.width = met.getWidth(); grip.height = met.getHeight(); grip.closed = true;
            double k = cast.power() * MIGHT[form];
            hit(cast, met, k * .4);
            controls.root(p, met, hold);
            if (form > 0) controls.weaken(p, met, cast.value("weaken"), hold);
            if (form == 2) judge(cast, met);
            every(cast, hold / 3, hold / 3, 3, i -> { if (met.isDead()) { body.end(); return; } grip.squeezes++; hit(cast, met, k * .2); });
            later(cast, hold + 2, () -> { body.end(); grip.end.end(); });
            return true;
        }).onWall(at -> body.end()).onEnd(at -> body.end());
        return launch(head);
    }
    private void judge(Cast cast, LivingEntity target) {
        judged.removeIf(old -> { boolean same = old.cast.source.equals(cast.source) && old.target.equals(target); if (same) old.nail.end(); return same; });
        Anchor nail = follow(cast, target, 0);
        judged.add(new Judged(cast, target, nail, now() + cast.ticks("judge")));
        show(cast, target.getLocation(), Targeting.flat(cast.source), new BondVfx.Verdict(nail, target.getHeight(), target.getWidth(), cast.ticks("judge")));
    }

    private boolean ko(Cast cast) {
        Player p = cast.source;
        int form = release(cast), wind = cast.ticks("charge");
        double reach = cast.value("reach") * new double[]{.8, 1, 1.3}[form], width = new double[]{2.2, 2.8, 3.6}[form];
        Anchor body = new Anchor(v(p.getLocation())).turn(v(Targeting.flat(p)));
        charges.put(p.getUniqueId(), new Charge(cast, body));
        flow(p).busy = now() + wind + SPENT;
        pace(p, HEAVY, -.6);
        show(cast, new HandVfx.Ko(body, reach, width, form, wind));
        later(cast, wind, () -> {
            charges.remove(p.getUniqueId()); pace(p, HEAVY, 0);
            Location from = p.getLocation().add(0, 1, 0);
            Vector way = Targeting.flat(p);
            body.move(v(p.getLocation())).turn(v(way));
            later(cast, HandVfx.Ko.HIT, () -> {
                List<LivingEntity> met = targeting.along(p, from, way, targeting.reach(from, way, reach), width / 2).stream()
                        .filter(t -> t.getLocation().toVector().subtract(from.toVector()).setY(0).dot(way) > -.2 && targeting.clear(from, Targeting.chest(t))).toList();
                for (LivingEntity struck : hitAll(cast, met, cast.power() * MIGHT[form])) {
                    controls.push(struck, way.clone().multiply(.9 + .35 * form).setY(.35 + .05 * form));
                    if (form == 2) controls.stun(p, struck, 20);
                }
            });
        });
        return true;
    }

    private boolean godspeed(Cast cast) {
        Player p = cast.source;
        LivingEntity target = prey(p, cast.value("range"));
        Location start = cast.origin, goal;
        Vector way = Targeting.flat(p);
        if (target == null) goal = targeting.slide(p, way, cast.value("range"));
        else {
            Vector gap = target.getLocation().toVector().subtract(start.toVector());
            double far = gap.clone().setY(0).length() - target.getWidth() / 2 - 1.2;
            if (gap.clone().setY(0).lengthSquared() > .01) way = gap.clone().setY(0).normalize();
            Location beside = far < .6 ? null : targeting.landing(p, target.getLocation().subtract(way.clone().multiply(target.getWidth() / 2 + 1.2)));
            goal = beside != null && targeting.clear(start.clone().add(0, 1, 0), beside.clone().add(0, 1, 0)) ? beside : far < .6 ? null : targeting.slide(p, way, far);
        }
        if (target == null && goal == null) return refuse(p, "前面被擋住了。");
        int form = release(cast), answers = new int[]{2, 3, 5}[form], ticks = cast.ticks("duration");
        if (goal != null) {
            Vector run = goal.toVector().subtract(start.toVector());
            show(cast, start, run.clone().setY(run.getY() * .5), new HunterVfx.Step(run.length()));
            blink(cast, goal);
        }
        if (target != null) later(cast, 2, () -> {
            if (!within(p, target, 4.5 + target.getWidth())) return;
            Location chest = Targeting.chest(target);
            Vector face = toward(p.getEyeLocation(), target, p).setY(0);
            if (face.lengthSquared() < .01) face = Targeting.flat(p);
            List<LivingEntity> met = first(target, targeting.around(p, target.getLocation(), 5, 4).stream().filter(t -> !t.equals(target)).limit(new int[]{0, 2, 5}[form]).toList());
            var frame = VfxMath.Frame.facing(v(chest), v(face), 0);
            show(cast, chest, face, new HunterVfx.Jolt(1.15 + .25 * form, met.stream().skip(1).map(t -> frame.local(v(Targeting.chest(t)))).toList()));
            for (LivingEntity struck : hitAll(cast, met, cast.power() * MIGHT[form] * .55)) if (struck.equals(target)) shove(cast, struck, p.getLocation(), .35, .18);
        });
        slowDown(p);
        Anchor body = body(cast);
        Quick state = new Quick(cast, body, now() + ticks, answers);
        quick.put(p.getUniqueId(), state);
        pace(p, SWIFT, cast.value("speed"));
        show(cast, p.getLocation(), Targeting.flat(p), new HunterVfx.Quick(body, answers, ticks + 8, false));
        later(cast, ticks, () -> { if (quick.get(p.getUniqueId()) == state) slowDown(p); });
        return true;
    }
    private void slowDown(Player p) {
        Quick state = quick.remove(p.getUniqueId());
        if (state == null) return;
        state.body.end(); pace(p, SWIFT, 0);
    }
    private void answer(Quick state, LivingEntity attacker) {
        Player p = state.cast.source;
        Location from = p.getLocation();
        if (attacker.isDead() || !attacker.getWorld().equals(from.getWorld()) || !targeting.enemy(p, attacker)) return;
        Vector way = attacker.getLocation().toVector().subtract(from.toVector());
        if (way.length() > 14 || way.lengthSquared() < .01 || !targeting.clear(p.getEyeLocation(), Targeting.chest(attacker))) return;
        show(state.cast, from, way, new HunterVfx.Reflex(way.length() - attacker.getWidth() / 2));
        later(state.cast, 3, () -> { if (hit(state.cast, attacker, state.cast.power() * .15)) shove(state.cast, attacker, from, .4, .15); });
    }

    private boolean kannon(Cast cast) {
        Player p = cast.source;
        int form = release(cast), ticks = cast.ticks("seconds"), whole = KannonVfx.RISE + ticks;
        // The last blow ends it. The time given here is only what it can take at most.
        Mode mode = enter(cast, whole + WAIT + 2 * KannonVfx.Zero.STROKE);
        Kannon state = new Kannon(cast, mode, body(cast), form, now() + KannonVfx.RISE, now() + whole);
        statues.put(p.getUniqueId(), state);
        // Its own aura would only stand in the way. The end of the state brings it back.
        flow(p).veiled = Long.MAX_VALUE;
        pace(p, SERENE, -.35);
        show(cast, new KannonVfx.Prayer());
        show(cast, new KannonVfx.Statue(state.body, 1200));
        offer(state);
        mode.each(age -> pray(state)).onEnd(how -> {
            statues.remove(p.getUniqueId(), state);
            close(cast); pace(p, SERENE, 0); state.body.end();
            if (state.grip != null && how == Mode.End.BROKEN) state.grip.end();
            Flow flow = flows.get(p.getUniqueId());
            if (flow != null) flow.veiled = now() + 10;
        });
        return true;
    }
    /** Pressed again, the last blow comes early. */
    private void offer(Kannon state) {
        again(state.cast, state.mode.left(), () -> {
            if (now() >= state.from && state.closing < 0) {
                state.held = last(state);
                if (state.held != null) { finish(state); return; }
                refuse(state.cast.source, "零式要有個對象。附近沒有敵人。");
            }
            offer(state);
        });
    }
    private void pray(Kannon state) {
        Player p = state.cast.source;
        long now = now();
        if (state.closing >= 0) { close(state); return; }
        if (now >= state.until || state.thrown >= state.cast.count("palms")) {
            // The last palm is let go before the great hands come.
            if (now - state.last < KannonVfx.Palm.LIFE - 2) return;
            state.held = last(state);
            if (state.held != null || state.waited++ >= WAIT) finish(state);
            return;
        }
        if (now < state.from || now - state.last < IDLE) return;
        LivingEntity target = targeting.aim(p, state.cast.value("range"));
        if (target == null) target = reachable(state, state.target) ? state.target : prey(p, state.cast.value("range"));
        if (target != null) palm(state, target, 1); else state.last = now - IDLE + CLICK;
    }
    /**
     * One click, one palm; after a short rest it is two. So the rhythm of a sword is worth as much as wild clicking, which would only cost
     * the blows of the weapon their strength. Without anybody at the crosshair nothing is thrown and nothing is lost.
     */
    private void click(Kannon state) {
        long rest = now() - state.last;
        if (now() < state.from || now() >= state.until || state.closing >= 0 || rest < CLICK) return;
        LivingEntity target = targeting.aim(state.cast.source, state.cast.value("range"));
        if (target != null) palm(state, target, rest >= REST ? 2 : 1);
    }
    private void palm(Kannon state, LivingEntity target, int most) {
        Cast cast = state.cast;
        int palms = cast.count("palms"), hands = Math.min(most, palms - state.thrown);
        if (hands <= 0) return;
        state.last = now(); state.target = target;
        Anchor goal = follow(cast, target, target.getHeight() * .55).move(v(Targeting.chest(target)));
        show(cast, new KannonVfx.Palm(goal, state.thrown, hands, state.form, target.getWidth(), false));
        state.thrown += hands; state.body.value += hands;
        later(cast, KannonVfx.Palm.HIT, () -> {
            goal.end();
            // Somebody else was faster: those palms may be thrown again.
            if (!reachable(state, target)) { state.thrown -= hands; return; }
            hit(cast, target, weight(state) * PALMS * hands / palms);
        });
    }
    /** The power of the whole, by the same steps as every other technique; hardened aura makes it full. */
    private static double weight(Kannon state) { return state.cast.power() * MIGHT[state.form] / MIGHT[2]; }
    private boolean reachable(Kannon state, LivingEntity target) {
        Player p = state.cast.source;
        return target != null && within(p, target, state.cast.value("range") + 6) && targeting.enemy(p, target);
    }
    /** Whom the last blow is for: the one struck last, else the one at the crosshair, else the nearest. */
    private LivingEntity last(Kannon state) {
        Player p = state.cast.source;
        double range = state.cast.value("range");
        if (reachable(state, state.target) && targeting.clear(p.getEyeLocation(), Targeting.chest(state.target))) return state.target;
        LivingEntity aimed = targeting.aim(p, range);
        return aimed != null ? aimed : targeting.around(p, p.getLocation(), range).stream().findFirst().orElse(null);
    }
    private void finish(Kannon state) {
        close(state.cast);
        // Called early, it is worth as much as was fought for: by the time that passed or by the palms thrown.
        if (state.share == 0) state.share = Math.clamp(Math.max((now() - state.from) / (double) (state.until - state.from), state.thrown / (double) state.cast.count("palms")), .05, 1);
        grasp(state);
    }
    private void grasp(Kannon state) {
        Cast cast = state.cast; Player p = cast.source;
        LivingEntity held = state.held;
        state.closing = now();
        state.mode.extend(Math.max(0, KannonVfx.Zero.STROKE + 2 - state.mode.left()));
        state.body.phase = KannonVfx.Statue.CLOSING;
        Location at = held != null ? held.getLocation() : p.getLocation().add(Targeting.flat(p).multiply(4));
        state.grip = held != null ? follow(cast, held, 0) : new Anchor(v(at));
        show(cast, at, Targeting.flat(p), new KannonVfx.Zero(state.grip, state.form, held == null ? .6 : held.getWidth(), held == null ? 1.8 : held.getHeight(), state.share, false));
        if (held != null) controls.root(p, held, KannonVfx.Zero.STROKE);
    }
    private void close(Kannon state) {
        if (state.held != null && !reachable(state, state.held)) {
            // The hands closed around nobody. They look for the next one, and the blow keeps its strength.
            LivingEntity next = last(state);
            if (next != null) { state.grip.end(); state.held = next; grasp(state); return; }
            state.held = null;
        }
        if (now() - state.closing < KannonVfx.Zero.STROKE) return;
        state.body.phase = KannonVfx.Statue.STRUCK;
        if (state.held != null) hit(state.cast, state.held, weight(state) * ZERO * state.share);
        state.mode.stop();
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        air.add(source, BLOW); flow(source);
    }
    @Override public void swung(Player source) {
        if (!invested(source)) return;
        Flow flow = flow(source);
        flow.busy = Math.max(flow.busy, now() + SWING); flow.still = now();
        if (flow.breath.hushed) hub.stealth().reveal(source);
        Kannon state = statues.get(source.getUniqueId());
        if (state != null) click(state);
    }
    @Override public void crouched(Player source, boolean down) {
        if (!invested(source)) return;
        Flow flow = flow(source);
        // Standing around does not count toward the wait of nen_zetsu.
        if (down) flow.still = now();
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        for (Judged verdict : List.copyOf(judged)) if (verdict.target.equals(attacker) && verdict.next <= now() && verdict.until > now()) {
            verdict.next = now() + 10; verdict.nail.phase++;
            hit(verdict.cast, attacker, verdict.cast.power() * .12, DamagePool.PROC);
            if (++verdict.stabs >= 5) { verdict.nail.end(); judged.remove(verdict); }
        }
        if (!invested(victim)) return;
        Flow flow = flow(victim);
        flow.still = now();
        if (!victim.isSneaking() || air.get(victim) <= 0 || now() - flow.scattered < 10 || low(victim) && knows(victim, "nen_vow")) return;
        flow.scattered = now(); flow.breath.losses++;
        air.take(victim, SCATTER);
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        if (attacker == null) return;
        Charge charge = charges.get(victim.getUniqueId());
        if (charge != null) event.setDamage(event.getDamage() * (1 + charge.cast.value("open")));
        Quick state = quick.get(victim.getUniqueId());
        if (state != null && state.until > now() && state.left > 0 && state.next <= now()) {
            TalentMitigation.reduce(event, .5);
            state.next = now() + 8; state.body.value = --state.left;
            later(state.cast, 1, () -> answer(state, attacker));
        }
        if (!knows(victim, "nen_ten")) return;
        int step = step(victim);
        TalentMitigation.reduce(event, step * passive(victim, "nen_ten", "guard", 0));
        Flow flow = flow(victim);
        if (now() - flow.warded < 12 || flow.breath.hushed) return;
        flow.warded = now();
        Vector from = attacker.getLocation().toVector().subtract(victim.getLocation().toVector()).setY(0);
        show(proc(victim, "nen_ten"), victim.getLocation(), from.lengthSquared() < .01 ? Targeting.flat(victim) : from, new HunterVfx.Ward(step), VisualStage.STATUS);
    }
    @Override public String gauge(Player player) {
        if (!invested(player)) return null;
        Kannon state = statues.get(player.getUniqueId());
        if (state != null) return state.closing >= 0 ? "§f§l零式" : "§6觀音 " + (Math.max(0, state.until - now()) + 19) / 20 + " §e剩 " + (state.cast.count("palms") - state.thrown) + " 掌";
        int aura = (int) aura(player);
        return aura == 0 ? null : new String[]{"§7氣 ", "§a氣・纏 ", "§e氣・練 ", "§f§l氣・硬 "}[step(player)] + aura;
    }
    @Override protected void onTick(long now) {
        for (Flow flow : List.copyOf(flows.values())) breathe(flow, now);
        charges.values().forEach(charge -> charge.body.move(v(charge.cast.source.getLocation())).turn(v(Targeting.flat(charge.cast.source))));
        judged.removeIf(verdict -> { boolean over = verdict.until <= now || verdict.nail.ended(); if (over) verdict.nail.end(); return over; });
    }
    @Override protected void onCancel(Player player) {
        drop(player);
        loosen(bonds.get(player.getUniqueId()));
        slowDown(player);
        Charge charge = charges.remove(player.getUniqueId());
        if (charge != null) { charge.body.end(); pace(player, HEAVY, 0); }
        judged.removeIf(verdict -> { boolean own = verdict.cast.source.equals(player); if (own) verdict.nail.end(); return own; });
    }
    @Override protected void onForget(LivingEntity target) {
        judged.removeIf(verdict -> { boolean gone = verdict.target.equals(target); if (gone) verdict.nail.end(); return gone; });
        for (Bond bond : bonds.values()) bond.held.forEach((strand, held) -> { if (held.equals(target) && !strand.lost) lose(bond, strand); });
    }
    @Override protected void onClear() {
        for (Flow flow : List.copyOf(flows.values())) onCancel(flow.player);
        for (Quick state : List.copyOf(quick.values())) onCancel(state.cast.source);
        for (Charge charge : List.copyOf(charges.values())) onCancel(charge.cast.source);
        for (Bond bond : List.copyOf(bonds.values())) loosen(bond);
        judged.forEach(verdict -> verdict.nail.end()); judged.clear();
    }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return HunterShow.of(skill); }
}
