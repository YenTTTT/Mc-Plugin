package com.customrpg.worldevent;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.mobs.combat.Act;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.vfx.DisplayModels;
import com.customrpg.vfx.VfxRuntime;
import com.customrpg.vfx.VisualStage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.*;

/**
 * Something that happens once, from the call to the last trace. A new event is one class that extends this, one line in
 * {@link EventKinds} and one block in config/world_events.yml.
 *
 * It is CALLED until somebody is there, RUNNING while there is something to do, in its AFTERMATH once it is decided, and
 * GONE when everything it put into the world is gone too. Nothing it does touches a block.
 */
public abstract class WorldEvent {
    public enum Phase { CALLED, RUNNING, AFTERMATH, GONE }
    /** What an event gets when it is born. */
    public record Start(CustomRPG plugin, EventSpec spec, Site site) {}
    /** Seconds without anybody nearby until it gives up. */
    private static final int LONELY = 30;

    /** Owns the effects of this event. */
    public final UUID id = UUID.randomUUID();
    protected final CustomRPG plugin;
    protected final EventSpec spec;
    protected final Contribution contribution = new Contribution();
    protected final ThreadLocalRandom random = ThreadLocalRandom.current();
    private final Site site;
    private final Map<UUID, LivingEntity> foes = new LinkedHashMap<>();
    private final List<Entity> actors = new ArrayList<>();
    private Phase phase = Phase.CALLED;
    private boolean won;
    private int seconds, arriving, lonely, aftermath;

    protected WorldEvent(Start start) { plugin = start.plugin; spec = start.spec; site = start.site; }

    // ---- what an event decides

    /** It has just been announced. Nobody may be near, so the place may not even be loaded. */
    protected void called() {}
    /** The first player is there. */
    protected abstract void begin();
    /** Once a second while it runs, counted from 1. */
    protected abstract void second(int second);
    /** Every tick from the call to the end. */
    protected void tick() {}
    /** Time is up. Most events are lost then. */
    protected void timeout() { finish(false); }
    /** The decision has fallen, rewards are paid. */
    protected void decided(boolean won) {}
    /** Once a second during the aftermath, counted from 1. */
    protected void after(int second) {}
    /** Seconds between the decision and the moment everything disappears. */
    protected int linger() { return 8; }
    /** Whatever is not an actor, a foe or an effect has to be undone here. Called exactly once, however it ended. */
    protected void cleanUp() {}
    /** One short line for the panel: what to do now. */
    protected abstract Component goal(Player player);
    /** The line of the panel after the decision. */
    protected Component farewell() { return Component.text(won ? "結束了" : "散了", NamedTextColor.GRAY); }
    /** What part of the reward somebody has earned, 1 for a whole one. */
    protected double share(UUID player) { return contribution.factor(player); }
    /** How close somebody has to come for it to begin. */
    protected double arrive() { return 42; }
    /** Where it is right now; some move. */
    protected Location place() { return site.at(); }
    protected void slain(MobSlainEvent event) { credit(event); }
    protected void clicked(Player player, Entity actor) {}
    protected void struck(Player player, Entity actor) {}
    protected void left(Player player) {}
    /** Whether this player is close enough to take part while it runs. */
    protected boolean around(Player player) { return near(64).contains(player); }
    /** True while nothing can hurt this foe. */
    protected boolean shielded(Entity foe) { return false; }

    // ---- the clock, driven by the manager

    final void doTick() { if (phase != Phase.GONE) tick(); }
    final void doSecond() {
        foes.values().removeIf(foe -> !foe.isValid());
        actors.removeIf(actor -> !actor.isValid());
        switch (phase) {
            case CALLED -> {
                seconds++;
                if (site.everywhere() || !near(arrive()).isEmpty()) {
                    phase = Phase.RUNNING;
                    seconds = 0;
                    if (!site.everywhere()) title(spec.name(), spec.settings().getString("subtitle", ""), 64);
                    begin();
                } else if (seconds >= spec.patience()) giveUp();
            }
            case RUNNING -> {
                lonely = site.everywhere() || !near(90).isEmpty() ? 0 : lonely + 1;
                if (lonely >= LONELY) giveUp();
                else if (++seconds > spec.seconds()) timeout();
                else second(seconds);
            }
            case AFTERMATH -> { if (--aftermath <= 0) close(); else after(Math.max(1, linger()) - aftermath); }
            case GONE -> {}
        }
    }
    /** Nobody came, or everybody left. */
    private void giveUp() { tell(spec.settings().getString("nobody", "")); close(); }
    /** Decides it, pays everybody and lets the place settle. Only the first call counts. */
    protected final void finish(boolean success) {
        if (phase != Phase.RUNNING) return;
        phase = Phase.AFTERMATH;
        won = success;
        aftermath = Math.max(1, linger());
        for (LivingEntity foe : List.copyOf(foes.values())) vanish(foe);
        tell(spec.line(success ? "won" : "lost"));
        new EventPay(plugin).pay(this, success);
        decided(success);
    }
    /** Takes everything away at once. Safe to call in every state and more than once. */
    public final void close() {
        if (phase == Phase.GONE) return;
        phase = Phase.GONE;
        try { cleanUp(); }
        finally {
            for (LivingEntity foe : List.copyOf(foes.values())) foe.remove();
            foes.clear();
            for (Entity actor : List.copyOf(actors)) actor.remove();
            actors.clear();
            if (stage() != null) stage().cancel(id);
        }
    }

    // ---- questions

    public final Phase phase() { return phase; }
    public final boolean running() { return phase == Phase.RUNNING; }
    public final boolean won() { return won; }
    public final EventSpec spec() { return spec; }
    public final Site site() { return site; }
    public final Contribution contribution() { return contribution; }
    public final boolean actor(Entity entity) { return actors.contains(entity); }
    public final boolean foe(Entity entity) { return foes.containsKey(entity.getUniqueId()); }
    protected final int secondsLeft() { return Math.max(0, spec.seconds() - seconds); }
    protected final String clock() { return secondsLeft() / 60 + ":" + (secondsLeft() % 60 < 10 ? "0" : "") + secondsLeft() % 60; }
    protected static double flat(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }
    protected static boolean playing(Player player) {
        return player.isOnline() && !player.isDead() && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }
    /** Everybody who may be addressed, whatever they are doing. */
    protected final List<Player> audience(double radius) {
        Location at = place();
        return at.getWorld().getPlayers().stream().filter(player -> !player.isDead() && (site.everywhere() || flat(player.getLocation(), at) <= radius)).toList();
    }
    /** Players who can take part: alive, playing, on the spot and not deep under it. */
    public final List<Player> near(double radius) { return near(place(), radius); }
    protected static List<Player> near(Location at, double radius) {
        return at.getWorld().getPlayers().stream().filter(player -> playing(player) && flat(player.getLocation(), at) <= radius
                && Math.abs(player.getLocation().getY() - at.getY()) <= 40).toList();
    }
    /** How many are counted on when a wave is made. */
    protected final int crowd() { return Math.clamp(near(64).size(), 1, 8); }

    // ---- saying something

    /** To everybody who is there. How it ended is also told to those who had a part in it and went on. */
    protected final void tell(String text) {
        if (text == null || text.isEmpty()) return;
        Set<Player> people = new LinkedHashSet<>(audience(72));
        if (phase != Phase.RUNNING) for (UUID player : contribution.players()) { Player known = plugin.getServer().getPlayer(player); if (known != null && known.isOnline()) people.add(known); }
        people.forEach(player -> player.sendMessage(Component.text(text, NamedTextColor.GRAY)));
    }
    /** Somebody in the event talks. */
    protected final void say(String who, String text) {
        if (text == null || text.isEmpty()) return;
        Component line = Component.text(who + "：", spec.color()).append(Component.text(text, NamedTextColor.WHITE));
        audience(48).forEach(player -> player.sendMessage(line));
    }
    protected final void title(String big, String small, double radius) {
        var title = Title.title(Component.text(big, spec.color()), Component.text(small, NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(2200), Duration.ofMillis(700)));
        audience(radius).forEach(player -> player.showTitle(title));
    }
    protected static void sound(Location at, String sound, float volume, float pitch) { at.getWorld().playSound(at, sound, SoundCategory.AMBIENT, volume, pitch); }

    // ---- showing something

    protected final VisualStage stage() { return plugin.getMonsterCombat() == null ? null : plugin.getMonsterCombat().stage(); }
    protected final UUID show(String name, Location at, Vector direction, VfxRuntime.Effect effect) {
        return stage() == null ? null : stage().show(id, spec.id() + "_" + name, at, direction, effect, 0, VisualStage.ULTIMATE);
    }
    /** For things that stand longer than one effect may last. @param made told whether it is new or continues the one before */
    protected final void keep(String name, Location at, Vector direction, Function<Boolean, VfxRuntime.Effect> made) {
        show(name, at, direction, made.apply(true));
        scene().every(VfxRuntime.MAX_DURATION - 2, VfxRuntime.MAX_DURATION - 2, 5, round -> show(name, at, direction, made.apply(false)));
    }
    /** Things in time, over with the event at the latest. */
    protected final Act scene() { return plugin.getMonsterCombat().scene(() -> phase != Phase.GONE); }
    protected final void later(int ticks, Runnable run) { scene().later(ticks, run); }

    // ---- bodies

    /** Somebody who plays a part. Nobody can hurt, push, lead or open him. */
    protected final <T extends LivingEntity> T actor(Class<T> type, Location at, Consumer<T> dress) {
        T made = at.getWorld().spawn(at, type, CreatureSpawnEvent.SpawnReason.CUSTOM, body -> {
            body.setPersistent(false);
            CrownTags.own(body, "event");
            body.setInvulnerable(true);
            body.setSilent(true);
            body.setCollidable(false);
            body.setRemoveWhenFarAway(false);
            body.setCanPickupItems(false);
            if (body instanceof Mob mob) mob.setAware(false);
            dress.accept(body);
        });
        if (made != null) actors.add(made);
        return made;
    }
    /** A display that only one player sees. */
    protected final BlockDisplay sight(Player viewer, Location at, String block) {
        BlockDisplay made = at.getWorld().spawn(at, BlockDisplay.class, CreatureSpawnEvent.SpawnReason.CUSTOM, body -> {
            body.setPersistent(false);
            DisplayModels.mark(body);
            body.setVisibleByDefault(false);
            body.setBlock(plugin.getServer().createBlockData("minecraft:" + block));
            body.setBrightness(new Display.Brightness(15, 15));
            body.setViewRange(8);
            body.setInterpolationDuration(2);
        });
        if (made != null) { actors.add(made); viewer.showEntity(plugin, made); }
        return made;
    }
    protected final void dismiss(Entity actor) { if (actor != null && actors.remove(actor)) actor.remove(); }

    /** Foes that live, and those still on their way. */
    protected final int foes() { return foes.size() + arriving; }
    protected final Collection<LivingEntity> foeBodies() { return Collections.unmodifiableCollection(foes.values()); }
    protected final int level() { return site.level(); }
    /**
     * A foe at this very place, or nearby when there is no room.
     * @param range how far it may hunt from the place of the event
     */
    protected final LivingEntity foe(String kind, Location at, int level, double range) {
        for (int i = 0; i < 9; i++) {
            Location spot = i == 0 ? at : Ground.near(at.clone().add(random.nextDouble(-3, 3), 0, random.nextDouble(-3, 3)), 3);
            if (spot == null) continue;
            LivingEntity made = plugin.getMobManager().spawnReservedMob(kind, spot, level, body -> {
                body.setPersistent(false);
                body.setRemoveWhenFarAway(false);
                CrownTags.own(body, "event");
            });
            if (made == null) continue;
            foes.put(made.getUniqueId(), made);
            plugin.getMobLeashManager().recordHome(made, spot, range);
            return made;
        }
        return null;
    }
    /** A group arrives around a place, one after the other, each after a sign of so many ticks where it will stand. */
    protected final void wave(List<String> kinds, Location around, double from, double to, int wind, Consumer<Location> sign) { wave(kinds, around, from, to, level(), wind, sign); }
    protected final void wave(List<String> kinds, Location around, double from, double to, int level, int wind, Consumer<Location> sign) {
        double turn = random.nextDouble(Math.PI * 2);
        for (int i = 0; i < kinds.size(); i++) {
            String kind = kinds.get(i);
            Location spot = null;
            for (int tries = 0; tries < 12 && spot == null; tries++) {
                double angle = turn + Math.PI * 2 * i / kinds.size() + random.nextDouble(-.4, .4), far = random.nextDouble(from, to);
                spot = Ground.near(around.clone().add(Math.sin(angle) * far, 0, Math.cos(angle) * far), 6);
            }
            Location at = spot == null ? around.clone() : spot;
            boolean[] here = {false};
            arriving++;
            scene().later(1 + i * 4, () -> sign.accept(at)).later(1 + i * 4 + wind, () -> {
                here[0] = true;
                arriving--;
                if (phase == Phase.RUNNING) foe(kind, at, level, 44);
            }).onEnd(done -> { if (!here[0]) arriving--; });
        }
    }
    /** A foe that leaves without being beaten. */
    protected final void vanish(LivingEntity foe) {
        foes.remove(foe.getUniqueId());
        if (!foe.isValid()) return;
        foe.getWorld().spawnParticle(Particle.POOF, foe.getLocation().add(0, 1, 0), 10, .3, .6, .3, .02);
        foe.remove();
    }
    /** The last ones shine through walls, so nobody has to search. */
    protected final void revealLast() { if (arriving == 0 && foes.size() <= 2) foes.values().forEach(foe -> foe.setGlowing(true)); }
    /** Everybody who fought has earned something, the stronger the foe the more. */
    protected final void credit(MobSlainEvent event) {
        double worth = switch (event.tier()) { case "BOSS" -> 12; case "ELITE" -> 5; default -> 1.5; };
        var dealt = plugin.getKillCredit().damage(event.mob());
        double total = dealt.values().stream().mapToDouble(Double::doubleValue).sum();
        for (Player player : event.credited())
            contribution.add(player.getUniqueId(), worth * (.35 + (total <= 0 ? 0 : .65 * dealt.getOrDefault(player.getUniqueId(), 0.0) / total)));
    }
    final void fell(MobSlainEvent event) {
        if (foes.remove(event.mob().getUniqueId()) != null && phase == Phase.RUNNING) slain(event);
    }
}
