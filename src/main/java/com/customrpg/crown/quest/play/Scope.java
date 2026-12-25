package com.customrpg.crown.quest.play;

import com.customrpg.crown.CrownTags;
import com.customrpg.crown.Bodies;
import com.customrpg.vfx.VfxRuntime;
import com.customrpg.vfx.VfxRuntime.Canvas;
import com.customrpg.vfx.VfxRuntime.Effect;
import com.customrpg.vfx.VisualStage;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** Things that come into the world together and vanish together: with one stage, or with the whole scene. */
public abstract class Scope {
    /** One picture that follows the state of the scene. Local coordinates are world directions: +x east, +z south. */
    @FunctionalInterface public interface Draw { void frame(int age, Canvas canvas); }
    /** Something to touch, by right click or with a blow. Several things of one name are told apart by their number. */
    public record Box(String name, int number, Interaction body) { public Location at() { return body.getLocation(); } }
    private record Later(int at, Runnable action) {}
    private static final class Drawing {
        final String id; final Location at; final Draw draw; final int since;
        UUID shown;
        Drawing(String id, Location at, Draw draw, int since) { this.id = id; this.at = at; this.draw = draw; this.since = since; }
    }
    private static final Vector SOUTH = new Vector(0, 0, 1);

    final UUID owner = UUID.randomUUID();
    private final List<Entity> bodies = new ArrayList<>();
    private final Map<UUID, Box> boxes = new HashMap<>();
    private final List<Target> targets = new ArrayList<>();
    private final List<Later> laters = new ArrayList<>();
    private final List<Drawing> drawings = new ArrayList<>();
    private int age;
    private boolean closed;

    abstract Play play();

    // ---- time

    /** Ticks since it began, counted in twos. */
    protected final int age() { return age; }
    protected final boolean closed() { return closed; }
    protected final void after(int ticks, Runnable action) { if (!closed) laters.add(new Later(age + Math.max(1, ticks), action)); }
    /** Again and again until this ends. */
    protected final void every(int ticks, Runnable action) { after(ticks, () -> { action.run(); every(ticks, action); }); }
    /** Two ticks have passed. */
    final void pass() {
        age += 2;
        for (Later later : List.copyOf(laters)) if (!closed && later.at <= age && laters.remove(later)) later.action.run();
    }

    // ---- pictures

    /** Draws something for as long as this lasts. The drawing is asked every tick, so it can follow whatever happens. */
    protected final void live(String id, Location at, Draw draw) {
        open();
        Drawing drawing = new Drawing(id, at.clone(), draw, age);
        drawings.add(drawing);
        show(drawing);
    }
    /** Takes a picture away again. */
    protected final void unlive(String id) {
        drawings.removeIf(drawing -> {
            if (!drawing.id.equals(id)) return false;
            if (drawing.shown != null) play().plugin.getVfxService().cancelInstance(drawing.shown);
            return true;
        });
    }
    /** The engine drops pictures when the server lags, a chunk sleeps or the house is full. They come back as soon as they can. */
    final void refresh() { for (Drawing drawing : drawings) if (drawing.shown == null || !play().plugin.getVfxService().showing(drawing.shown)) show(drawing); }
    /** What is put into the world after the end would stay there for ever. */
    private void open() { if (closed) throw new IllegalStateException("This part of the scene is over"); }
    private void show(Drawing drawing) {
        int shift = age - drawing.since;
        drawing.shown = play().plugin.getVfxService().show(owner, "play_" + drawing.id, drawing.at, SOUTH, new Effect() {
            @Override public int duration() { return VfxRuntime.MAX_DURATION; }
            @Override public double extent() { return 32; }
            @Override public int modelBudget() { return 64; }
            @Override public boolean done(int ticks) { return closed || !drawings.contains(drawing); }
            @Override public void frame(int ticks, Canvas canvas) { if (!closed) drawing.draw.frame(ticks + shift, canvas); }
        }, 0, VisualStage.STATUS);
    }

    // ---- things

    protected final Box box(String name, Location at, double width, double height) { return box(name, 0, at, width, height); }
    protected final Box box(String name, int number, Location at, double width, double height) {
        open();
        Interaction body = at.getWorld().spawn(at, Interaction.class, made -> {
            own(made);
            made.setInteractionWidth((float) width);
            made.setInteractionHeight((float) height);
            made.setResponsive(true);
        });
        Box box = new Box(name, number, body);
        boxes.put(body.getUniqueId(), box);
        bodies.add(body);
        return box;
    }
    protected final void unbox(Box box) { boxes.remove(box.body.getUniqueId()); bodies.remove(box.body); box.body.remove(); }
    protected final void unbox(String name) { for (Box box : List.copyOf(boxes.values())) if (box.name.equals(name)) unbox(box); }
    final Box box(Entity entity) { return boxes.get(entity.getUniqueId()); }
    final Collection<Box> boxes() { return Collections.unmodifiableCollection(boxes.values()); }

    /**
     * Something that weapons and skills can break. It has no looks of its own, draw it.
     * @param tough how many ordinary monsters it takes; more people have more to do
     */
    protected final Target target(Location at, double width, double height, double tough) {
        open();
        Target target = new Target(Bodies.target(at, width, height, Play.OWNER), tough * play().monsterHealth() * play().more());
        targets.add(target);
        bodies.add(target.body);
        return target;
    }
    final Target target(Entity entity) { for (Target target : targets) if (target.body.equals(entity)) return target; return null; }
    final List<Target> targets() { return List.copyOf(targets); }
    final void struck(Target target, Player by, double damage) { if (target.struck(by, damage)) targets.remove(target); }

    /** Somebody who plays a part: nobody can hurt or push them. */
    protected final <T extends LivingEntity> T actor(Class<T> type, Location at, Consumer<T> dress) {
        open();
        T made = at.getWorld().spawn(at, type, CreatureSpawnEvent.SpawnReason.CUSTOM, body -> {
            own(body);
            body.setInvulnerable(true);
            body.setSilent(true);
            body.setCollidable(false);
            body.setRemoveWhenFarAway(false);
            body.setCanPickupItems(false);
            if (body instanceof Mob mob) mob.setAware(false);
            dress.accept(body);
        });
        bodies.add(made);
        return made;
    }
    /** Any other entity, such as a display. */
    protected final <T extends Entity> T thing(Class<T> type, Location at, Consumer<T> dress) {
        open();
        T made = at.getWorld().spawn(at, type, CreatureSpawnEvent.SpawnReason.CUSTOM, body -> { own(body); dress.accept(body); });
        bodies.add(made);
        return made;
    }
    protected final void dismiss(Entity body) { bodies.remove(body); body.remove(); }
    static void own(Entity entity) { entity.setPersistent(false); CrownTags.own(entity, Play.OWNER); }

    /** Takes everything away. */
    void close() {
        if (closed) return;
        closed = true;
        laters.clear();
        drawings.clear();
        play().plugin.getVfxService().cancel(owner);
        bodies.forEach(Entity::remove);
        bodies.clear(); boxes.clear(); targets.clear();
    }
}
