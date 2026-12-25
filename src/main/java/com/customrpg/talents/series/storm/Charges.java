package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.entity.*;

import java.util.*;

/**
 * Who carries which sign, how strong and for how long. For each player an enemy has one sign or none, never both.
 * All signs of a player are drawn by one effect, because they lean toward each other.
 */
final class Charges {
    static final int FULL = 3, TICKS = 200;
    private static final int LIMIT = 40, LOOK_AROUND = 8;
    /** The part of the series this needs: whom a charge would jump to, and a place on the stage. */
    interface Link {
        LivingEntity partner(Player source, LivingEntity target, Pole wanted);
        boolean show(Player source, VfxRuntime.Effect effect);
    }
    private static final class Charge {
        final LivingEntity target; final SignVfx.Sign sign; long until, grown;
        Charge(LivingEntity target) { this.target = target; sign = new SignVfx.Sign(target.getUniqueId().getLeastSignificantBits()); }
    }
    private static final class Field {
        final Player source; final Map<UUID, Charge> charges = new LinkedHashMap<>(); final List<SignVfx.Sign> signs = new ArrayList<>();
        Anchor anchor; SignVfx.Signs view; long shown, retry;
        Field(Player source) { this.source = source; }
        Charge remove(UUID target) { Charge gone = charges.remove(target); if (gone != null) signs.remove(gone.sign); return gone; }
    }
    private final Link link;
    private final Map<UUID, Field> fields = new LinkedHashMap<>();
    private long now;
    Charges(Link link) { this.link = link; }

    private Charge find(Player source, LivingEntity target) {
        Field field = fields.get(source.getUniqueId());
        return field == null ? null : field.charges.get(target.getUniqueId());
    }
    /** The sign a target carries, or null. */
    Pole sign(Player source, LivingEntity target) { Charge charge = find(source, target); return charge == null ? null : charge.sign.pole; }
    int count(Player source, LivingEntity target) { Charge charge = find(source, target); return charge == null ? 0 : charge.sign.count; }
    /** Raises a charge up to its maximum and renews its time. A target that carries the other sign must be discharged first. */
    void add(Player source, LivingEntity target, Pole pole, int amount) {
        if (target.isDead() || amount <= 0) return;
        Field field = fields.computeIfAbsent(source.getUniqueId(), id -> new Field(source));
        Charge charge = field.charges.get(target.getUniqueId());
        if (charge == null) {
            if (field.charges.size() >= LIMIT) return;
            field.charges.put(target.getUniqueId(), charge = new Charge(target));
            charge.sign.pole = pole; place(charge);
            field.signs.add(charge.sign);
        }
        if (charge.sign.pole != pole) throw new IllegalStateException("Two signs on one target");
        int before = charge.sign.count;
        charge.sign.count = Math.min(FULL, before + amount);
        if (charge.sign.count > before) charge.grown = now;
        charge.until = now + TICKS;
    }
    /** Removes the charge of a target and returns how strong it was. */
    int take(Player source, LivingEntity target) {
        Field field = fields.get(source.getUniqueId());
        Charge gone = field == null ? null : field.remove(target.getUniqueId());
        return gone == null ? 0 : gone.sign.count;
    }
    /** Living targets with this sign, or with any sign when it is null; oldest first. */
    List<LivingEntity> targets(Player source, Pole pole) {
        Field field = fields.get(source.getUniqueId());
        return field == null ? List.of() : field.charges.values().stream().filter(c -> (pole == null || c.sign.pole == pole) && !c.target.isDead() && c.target.isValid()).map(c -> c.target).toList();
    }

    void tick(long tick) {
        now = tick;
        Map<UUID, Integer> rows = new HashMap<>();
        for (var iterator = fields.values().iterator(); iterator.hasNext(); ) {
            Field field = iterator.next();
            for (Charge charge : List.copyOf(field.charges.values()))
                if (charge.until <= now || charge.target.isDead() || !charge.target.isValid()) field.remove(charge.target.getUniqueId());
            for (Charge charge : field.charges.values()) {
                place(charge);
                charge.sign.left = (charge.until - now) / (double) TICKS; charge.sign.since = (int) (now - charge.grown);
                charge.sign.row = rows.merge(charge.target.getUniqueId(), 1, Integer::sum) - 1;
                if (Math.floorMod(now + charge.sign.seed, LOOK_AROUND) == 0) {
                    LivingEntity near = link.partner(field.source, charge.target, charge.sign.pole.other());
                    Charge other = near == null ? null : field.charges.get(near.getUniqueId());
                    charge.sign.partner = other == null ? null : other.sign;
                }
                if (charge.sign.partner != null && (charge.sign.partner.pole == charge.sign.pole || !field.signs.contains(charge.sign.partner))) charge.sign.partner = null;
            }
            if (field.charges.isEmpty()) { if (field.anchor != null) field.anchor.end(); iterator.remove(); }
            else draw(field);
        }
    }
    private static void place(Charge charge) {
        charge.sign.at = VisualStage.v(charge.target.getLocation()); charge.sign.height = charge.target.getHeight(); charge.sign.width = charge.target.getWidth();
    }
    private void draw(Field field) {
        V at = VisualStage.v(field.source.getLocation());
        if (field.anchor != null && now - field.shown < VfxRuntime.MAX_DURATION) { field.anchor.move(at); return; }
        if (now < field.retry) return;
        field.anchor = new Anchor(at); field.shown = now; field.view = new SignVfx.Signs(field.anchor, field.signs);
        if (!link.show(field.source, field.view)) { field.anchor = null; field.view = null; field.retry = now + 20; }
    }
    /** How many models the signs of a player need at the moment. */
    int models(Player source) { Field field = fields.get(source.getUniqueId()); return field == null || field.view == null ? 0 : field.view.used(); }
    void cancel(Player source) { Field field = fields.remove(source.getUniqueId()); if (field != null && field.anchor != null) field.anchor.end(); }
    void forget(LivingEntity target) { for (Field field : fields.values()) field.remove(target.getUniqueId()); }
    void clear() { for (Field field : fields.values()) if (field.anchor != null) field.anchor.end(); fields.clear(); }
}
