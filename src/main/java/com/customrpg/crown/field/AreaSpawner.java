package com.customrpg.crown.field;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownData.Boss;
import com.customrpg.crown.CrownData.MobArea;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownPart;
import com.customrpg.crown.CrownTags;
import com.customrpg.mobs.MobKind;
import com.customrpg.mobs.MobKind.Tier;
import com.customrpg.rewards.MobSlainEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.*;

import java.util.*;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/** Keeps the monster areas of the map populated while somebody is there, and sends the elite of an area to those who have slain enough. */
public final class AreaSpawner implements CrownPart, Listener {
    /** Tells whether the boss of an area is being fought right now. */
    @FunctionalInterface public interface Fights { boolean busy(String area); }

    private static final String OWNER = "area";
    /** Seconds between two looks at the areas. */
    private static final int BEAT = 2;
    /** Blocks around an area, and around the arena of a boss, that still belong to it. */
    private static final double EDGE = 12, ARENA_EDGE = 6;
    /** Share of the capacity that one player meets, and what everybody else adds. */
    private static final double ALONE = .6, FURTHER = .2;
    /** New monsters per look until an area is full. After that, those who were slain are replaced one by one. */
    private static final int RUSH = 3;
    /** Seconds until an area without visitors is empty, and blocks from all visitors at which a monster is of no use. */
    private static final int ABANDONED = 60;
    private static final double LOST = 56;
    private static final int ELITE_KILLS = 12, ELITE_REST = 240;
    private static final TextColor GOLD = TextColor.color(0xE8B84B), PALE = TextColor.color(0xD8D4C8);

    private static final class State {
        final MobArea area;
        final String line;
        final List<Mob> alive = new ArrayList<>();
        Mob elite;
        boolean full;
        int kills, visited, eliteFrom;
        State(MobArea area, String line) { this.area = area; this.line = line; }
    }
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Map<String, State> states = new LinkedHashMap<>();
    private final RandomGenerator dice;
    private Fights fights = area -> false;
    private Predicate<Location> scenes = at -> false;
    private Spots spots;
    private int now;

    public AreaSpawner(CustomRPG plugin, CrownModule crown) { this(plugin, crown, new Random()); }
    AreaSpawner(CustomRPG plugin, CrownModule crown, RandomGenerator dice) { this.plugin = plugin; this.crown = crown; this.dice = dice; }
    /** While the boss of an area is fought, its arena stays free and no elite shows up. */
    public void fights(Fights fights) { this.fights = fights; }
    /** Places where a scene of the main quest is being played have monsters of their own. */
    public void scenes(Predicate<Location> scenes) { this.scenes = scenes; }

    @Override public void start() {
        spots = new Spots(plugin.getMobManager(), dice);
        var story = crown.world().read("crown/story.yml");
        for (MobArea area : crown.data().areas().values()) states.put(area.id(), new State(area, story.getString("areas." + area.id() + ".elite-line", "")));
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    @Override public void shutdown() {
        HandlerList.unregisterAll(this);
        states.values().forEach(this::empty);
        states.clear();
    }
    @Override public void reload() {
        shutdown();
        start();
    }
    @Override public void second() {
        if (++now % BEAT != 0) return;
        World world = crown.world().world();
        var people = world.getPlayers().stream().filter(plugin.getMonsterCombat()::fair).toList();
        for (State state : states.values()) tend(state, world, people);
    }
    @EventHandler public void onSlain(MobSlainEvent event) {
        State state = states.get(CrownTags.area(event.mob()));
        if (state == null || state.elite != null) return;
        if (CrownTags.owner(event.mob()).equals(OWNER)) {
            if (event.tier().equals(Tier.NORMAL.name()) && !plugin.getMobManager().isSummoned(event.mob())) state.kills++;
        }
        // A scene of the main quest brings foes of its own. Nobody wants to meet its elite twice in a row.
        else if (event.tier().equals(Tier.ELITE.name())) { state.kills = 0; state.eliteFrom = now + ELITE_REST; }
    }

    private void tend(State state, World world, List<Player> people) {
        var here = people.stream().filter(player -> near(state.area, player.getLocation())).toList();
        Boss fight = fight(state.area);
        state.alive.removeIf(mob -> gone(state, mob, here, fight));
        if (state.elite != null && gone(state, state.elite, here, fight)) {
            state.elite = null;
            state.eliteFrom = now + ELITE_REST;
        }
        if (here.isEmpty()) {
            if (now - state.visited >= ABANDONED) empty(state);
            return;
        }
        state.visited = now;
        // Whoever fights the boss or plays a scene has enough to do.
        var free = here.stream().filter(player -> !closed(fight, player.getLocation())).toList();
        if (!free.isEmpty()) populate(state, world, free, fight);
        if (fight == null && !free.isEmpty()) callElite(state, world, free);
    }
    private static boolean near(MobArea area, Location at) {
        var circle = area.area();
        return circle.distance(at.getX(), at.getZ()) <= circle.radius() + EDGE && at.getY() >= circle.minY() && at.getY() <= circle.maxY();
    }
    /** The boss of this area if somebody is fighting it right now. */
    private Boss fight(MobArea area) {
        return !fights.busy(area.id()) ? null : crown.data().bosses().values().stream().filter(boss -> boss.area().equals(area.id())).findFirst().orElse(null);
    }
    private static boolean inArena(Boss boss, Location at) {
        return boss != null && boss.at().distance(at.getX(), at.getZ()) <= boss.radius() + ARENA_EDGE;
    }
    private boolean closed(Boss fight, Location at) { return inArena(fight, at) || scenes.test(at); }
    /** Dead, or taken away because visitors will not meet it any more, or because it is in the way of a boss fight or a scene. */
    private boolean gone(State state, Mob mob, List<Player> here, Boss fight) {
        if (!mob.isValid()) return true;
        Location at = mob.getLocation();
        boolean lost = !here.isEmpty() && mob.getTarget() == null && here.stream().noneMatch(player -> player.getLocation().distanceSquared(at) <= LOST * LOST);
        if (!lost && !closed(fight, at)) return false;
        mob.remove();
        state.full = false;
        return true;
    }
    private void empty(State state) {
        state.alive.forEach(Mob::remove);
        state.alive.clear();
        if (state.elite != null) state.elite.remove();
        state.full = false;
    }

    private void populate(State state, World world, List<Player> here, Boss fight) {
        int missing = (int) Math.round(state.area.capacity() * Math.min(1, ALONE + FURTHER * (here.size() - 1))) - state.alive.size();
        if (missing <= 0) { state.full = true; return; }
        // Somebody alone gets twice the time to breathe.
        if (state.full && here.size() == 1 && now % (2 * BEAT) != 0) return;
        for (int i = state.full ? 1 : Math.min(RUSH, missing); i > 0; i--) {
            MobKind kind = choose(state.area.id());
            if (kind == null) return;
            var levels = state.area.levels();
            Mob mob = put(state, world, kind, kind.clamp(between(levels.min(), levels.max())), here, fight);
            if (mob != null) state.alive.add(mob);
        }
    }
    private MobKind choose(String area) {
        var kinds = plugin.getMobManager().kinds().in(area, Tier.NORMAL);
        int left = kinds.isEmpty() ? 0 : dice.nextInt(kinds.stream().mapToInt(kind -> kind.areas().get(area)).sum());
        for (MobKind kind : kinds) if ((left -= kind.areas().get(area)) < 0) return kind;
        return null;
    }
    private int between(int from, int to) { return dice.nextInt(from, to + 1); }
    private Mob put(State state, World world, MobKind kind, int level, List<Player> here, Boss fight) {
        Location spot = spots.find(world, state.area, kind.body().swims(), here, at -> !closed(fight, at));
        var mob = spot == null ? null : plugin.getMobManager().spawnReservedMob(kind.id(), spot, level, made -> {
            made.setPersistent(false);
            CrownTags.own(made, OWNER);
            CrownTags.area(made, state.area.id());
            plugin.getMobLeashManager().recordHome(made, spot, Math.clamp(state.area.area().radius() * .8, 18, 40));
        });
        if (mob != null) world.spawnParticle(Particle.POOF, spot.add(0, mob.getHeight() / 2, 0), 10, .3, mob.getHeight() / 4, .3, .02);
        return (Mob) mob;
    }

    private void callElite(State state, World world, List<Player> here) {
        if (state.elite != null || state.kills < ELITE_KILLS || now < state.eliteFrom) return;
        var kinds = plugin.getMobManager().kinds().in(state.area.id(), Tier.ELITE);
        if (kinds.isEmpty()) return;
        MobKind kind = kinds.get(between(0, kinds.size() - 1));
        Mob elite = put(state, world, kind, between(kind.minLevel(), kind.maxLevel()), here, null);
        if (elite == null) return;
        state.elite = elite;
        state.kills = 0;
        Location at = elite.getLocation();
        elite.setTarget(here.stream().min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(at))).orElseThrow());
        var line = Component.text("◆ ", GOLD).append(Component.text(state.line.isEmpty() ? kind.name() + "來了。" : state.line, PALE));
        for (Player player : here) {
            player.sendMessage(line);
            player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 1, .8f);
        }
    }
}
