package com.customrpg.talents.runtime;

import com.customrpg.vfx.*;
import org.bukkit.entity.*;

import java.util.*;
import java.util.function.BiConsumer;

/** Counters one player puts on many targets: embers, curses, charges. Optionally drawn on every marked target. */
public final class Marks {
    private static final int LIMIT = 60;
    private static final class Mark {
        final LivingEntity target; final MarkField.Spot spot; long until; int ticks; long grown;
        Mark(LivingEntity target, long seed) { this.target = target; spot = new MarkField.Spot(VisualStage.v(target.getLocation()), seed); }
    }
    private static final class Field {
        final Player source; final Map<UUID, Mark> marks = new LinkedHashMap<>(); final Set<MarkField.Spot> spots = Collections.newSetFromMap(new IdentityHashMap<>());
        Anchor anchor; long shown, retry;
        Field(Player source) { this.source = source; }
    }
    private final TalentRuntimes hub;
    private final String skill;
    private final MarkField.Painter painter;
    private final Map<UUID, Field> fields = new HashMap<>();
    private BiConsumer<Player, LivingEntity> expired = (source, target) -> {};

    Marks(TalentRuntimes hub, String skill, MarkField.Painter painter) { this.hub = hub; this.skill = skill; this.painter = painter; }
    /** Called when a mark runs out on its own, not when it is taken or its target dies. */
    public Marks onExpire(BiConsumer<Player, LivingEntity> action) { expired = action; return this; }

    /** Raises the count up to max and renews the time. Returns the new count, 0 when no more targets fit. */
    public int add(Player source, LivingEntity target, int amount, int max, int ticks) {
        if (amount <= 0 || target.isDead()) return 0;
        Field field = fields.computeIfAbsent(source.getUniqueId(), id -> new Field(source));
        Mark mark = field.marks.get(target.getUniqueId());
        if (mark == null) {
            if (field.marks.size() >= LIMIT) return 0;
            mark = new Mark(target, target.getUniqueId().getLeastSignificantBits());
            field.marks.put(target.getUniqueId(), mark); field.spots.add(mark.spot);
        }
        int count = Math.max(mark.spot.count, Math.min(max, mark.spot.count + amount));
        if (count > mark.spot.count) mark.grown = hub.now();
        mark.spot.count = count;
        mark.ticks = ticks; mark.until = hub.now() + ticks;
        return count;
    }
    public int count(Player source, LivingEntity target) {
        Field field = fields.get(source.getUniqueId());
        Mark mark = field == null ? null : field.marks.get(target.getUniqueId());
        return mark == null ? 0 : mark.spot.count;
    }
    /** Removes the mark and returns what it had reached. */
    public int take(Player source, LivingEntity target) {
        Field field = fields.get(source.getUniqueId());
        Mark mark = field == null ? null : field.marks.remove(target.getUniqueId());
        if (mark == null) return 0;
        field.spots.remove(mark.spot);
        return mark.spot.count;
    }
    /** Living targets this player has marked, oldest first. */
    public List<LivingEntity> targets(Player source) {
        Field field = fields.get(source.getUniqueId());
        return field == null ? List.of() : field.marks.values().stream().map(m -> m.target).filter(t -> !t.isDead() && t.isValid()).toList();
    }
    void tick(long now) {
        record Ended(Player source, LivingEntity target) {}
        List<Ended> ended = new ArrayList<>();
        for (var iterator = fields.values().iterator(); iterator.hasNext(); ) {
            Field field = iterator.next();
            for (var marks = field.marks.values().iterator(); marks.hasNext(); ) {
                Mark mark = marks.next();
                boolean gone = mark.target.isDead() || !mark.target.isValid();
                if (mark.until <= now) {
                    marks.remove(); field.spots.remove(mark.spot);
                    if (!gone) ended.add(new Ended(field.source, mark.target));
                    continue;
                }
                // The count of a dead target stays readable until the hub forgets it, for reactions to the kill.
                if (gone) { field.spots.remove(mark.spot); continue; }
                mark.spot.at = VisualStage.v(mark.target.getLocation());
                mark.spot.height = mark.target.getHeight(); mark.spot.width = mark.target.getWidth();
                mark.spot.left = (mark.until - now) / (double) Math.max(1, mark.ticks); mark.spot.since = (int) (now - mark.grown);
            }
            if (field.marks.isEmpty()) { if (field.anchor != null) field.anchor.end(); iterator.remove(); }
            else draw(field, now);
        }
        // The action may add marks again, so it runs after the walk.
        ended.forEach(end -> expired.accept(end.source, end.target));
    }
    private void draw(Field field, long now) {
        if (painter == null || hub.stage() == null || now < field.retry) return;
        var at = field.source.getLocation();
        if (field.anchor != null && now - field.shown < VfxRuntime.MAX_DURATION) { field.anchor.move(VisualStage.v(at)); return; }
        field.anchor = new Anchor(VisualStage.v(at)); field.shown = now;
        if (hub.stage().show(field.source, skill, at, at.getDirection(), new MarkField(field.anchor, field.spots, painter), 0, VisualStage.ULTIMATE) == null) {
            field.anchor = null; field.retry = now + 20;
        }
    }
    void cancel(Player source) { Field field = fields.remove(source.getUniqueId()); if (field != null && field.anchor != null) field.anchor.end(); }
    void forget(LivingEntity target) { for (Field field : fields.values()) { Mark mark = field.marks.remove(target.getUniqueId()); if (mark != null) field.spots.remove(mark.spot); } }
    void clear() { for (Field field : fields.values()) if (field.anchor != null) field.anchor.end(); fields.clear(); }
}
