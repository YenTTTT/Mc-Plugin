package com.customrpg.worldevent;

import com.customrpg.CustomRPG;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.worldevent.bloodmoon.BloodMoonSky;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.*;
import java.util.logging.Level;

/** Lets something happen every now and then, runs it, and keeps the currency people earn with it. */
public final class WorldEventManager implements Listener {
    private static final long MINUTE = 60_000;
    private static final int SAVE = 100;
    private final CustomRPG plugin;
    private final Sites sites;
    private final Wallets wallets;
    private final LongSupplier clock;
    private final Blessings blessings;
    private Choices choices;
    private final Map<String, Long> last = new HashMap<>();
    private final List<WorldEvent> events = new ArrayList<>();
    private final com.customrpg.utils.Faults faults = new com.customrpg.utils.Faults();
    private EventBook book;
    private BloodMoonSky sky;
    private BukkitTask task;
    private long ticks;

    public WorldEventManager(CustomRPG plugin) { this(plugin, System::currentTimeMillis); }
    WorldEventManager(CustomRPG plugin, LongSupplier clock) {
        this.plugin = plugin;
        this.clock = clock;
        sites = new Sites(plugin);
        blessings = new Blessings(plugin, clock);
        choices = new ChoiceWindow(plugin);
        wallets = new Wallets(plugin.getDataFolder().toPath().resolve("data/world-events/state.yml"), plugin.getLogger());
    }

    public void start() {
        wallets.load();
        reload();
        sky = new BloodMoonSky(plugin, player -> plugin.getTalentRuntimes() != null && plugin.getTalentRuntimes().nights().holds(player));
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        if (plugin.getSidebar() != null) plugin.getSidebar().section("event", 40, player -> Herald.panel(player, events));
        // After a long break the first event does not wait for the players at the door.
        if (wallets.next() < clock.getAsLong() + 5 * MINUTE) wallets.next(clock.getAsLong() + pause() / 2);
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }
    public void shutdown() {
        if (task != null) task.cancel();
        task = null;
        HandlerList.unregisterAll(this);
        stopAll();
        if (sky != null) sky.close();
        wallets.close();
    }
    /** Reads the settings again. What is running goes on with the old ones. @return what is wrong with the file */
    public List<String> reload() {
        List<String> problems = new ArrayList<>();
        String broken = plugin.getConfigManager().reload("config/world_events.yml");
        book = EventBook.read(plugin.getConfigManager().getConfig("config/world_events.yml"), EventKinds.ALL.keySet(), problems::add);
        problems.forEach(problem -> plugin.getLogger().warning("[WorldEvents] " + problem));
        // This one already stands in the console.
        if (broken != null) problems.addFirst(broken);
        return problems;
    }

    // ---- time

    void tick() {
        for (WorldEvent event : List.copyOf(events)) guard(event, event::doTick);
        if (++ticks % 20 == 0) {
            for (WorldEvent event : List.copyOf(events)) guard(event, event::doSecond);
            events.removeIf(event -> event.phase() == WorldEvent.Phase.GONE);
            alone("安排下一個事件", this::schedule);
            alone("處理祝福", blessings::second);
        }
        if (ticks % SAVE == 0) wallets.flush();
    }
    /** Whatever breaks here, the money is still written. */
    private void alone(String what, Runnable action) {
        try { action.run(); } catch (RuntimeException error) { faults.report(plugin.getLogger(), "[WorldEvents] " + what + "的時候出錯，其他的照常", error); }
    }
    /** One broken event ends, the others go on. */
    private void guard(WorldEvent event, Runnable action) {
        try { action.run(); }
        catch (RuntimeException error) {
            plugin.getLogger().log(Level.SEVERE, "[WorldEvents] " + event.spec().id() + " 出錯，先收掉了", error);
            try { event.close(); } catch (RuntimeException again) { plugin.getLogger().log(Level.SEVERE, "[WorldEvents] " + event.spec().id() + " 沒有收乾淨", again); }
        }
    }
    private long pause() { return ThreadLocalRandom.current().nextLong(book.from() * MINUTE, book.to() * MINUTE + 1); }
    private void schedule() {
        if (!book.enabled() || clock.getAsLong() < wallets.next()) return;
        // Without players time stands still: the next event waits until somebody can see it.
        if (plugin.getServer().getOnlinePlayers().isEmpty()) return;
        wallets.next(clock.getAsLong() + (happen() ? pause() : MINUTE));
    }
    /** Picks by rarity among everything that has a place right now; what was just here waits its turn. */
    private boolean happen() {
        if (events.size() >= book.most()) return false;
        List<EventSpec> open = new ArrayList<>(book.events().values().stream().filter(spec -> spec.enabled() && clash(spec) == null).toList());
        while (!open.isEmpty()) {
            double left = ThreadLocalRandom.current().nextDouble() * open.stream().mapToDouble(this::weight).sum();
            EventSpec chosen = open.getLast();
            for (EventSpec spec : open) if ((left -= weight(spec)) <= 0) { chosen = spec; break; }
            Site site = sites.find(chosen, book, events.stream().map(WorldEvent::site).toList());
            if (site != null && begin(chosen, site)) return true;
            open.remove(chosen);
        }
        return false;
    }
    private double weight(EventSpec spec) { return spec.rarity().weight * (clock.getAsLong() - last.getOrDefault(spec.id(), Long.MIN_VALUE / 2) < 90 * MINUTE ? .15 : 1); }
    /** Why this one cannot start now, or null. */
    private String clash(EventSpec spec) {
        if (events.stream().anyMatch(event -> event.spec().id().equals(spec.id()))) return spec.name() + "已經在進行了。";
        return spec.large() && events.stream().anyMatch(event -> event.spec().large()) ? "一次只能有一場大的。" : null;
    }
    private boolean begin(EventSpec spec, Site site) {
        WorldEvent event = EventKinds.ALL.get(spec.id()).apply(new WorldEvent.Start(plugin, spec, site));
        events.add(event);
        last.put(spec.id(), clock.getAsLong());
        guard(event, () -> { Herald.call(event); event.called(); });
        return event.phase() != WorldEvent.Phase.GONE;
    }

    // ---- for administrators and players

    public Collection<EventSpec> specs() { return book.events().values(); }
    public List<WorldEvent> running() { return List.copyOf(events); }
    /** Minutes until something may happen, 0 when it is due. */
    public long minutes() { return Math.max(0, (wallets.next() - clock.getAsLong() + MINUTE / 2) / MINUTE); }
    /** @param here the place of this player instead of a suitable one; may be null. @return why it did not work, or null */
    public String start(String id, Player here) {
        EventSpec spec = book.events().get(id);
        if (spec == null) return "沒有這個事件：" + id;
        String clash = clash(spec);
        if (clash != null) return clash;
        Site site = here != null ? sites.here(here, spec) : sites.find(spec, book, events.stream().map(WorldEvent::site).toList());
        if (site == null) return here != null ? "這裡沒有路可以走，換個方向再試。" : "現在沒有合適的地點，或是沒有人在線上。";
        return begin(spec, site) ? null : "開始的時候出錯了，原因在主控台。";
    }
    public int stopAll() {
        int count = events.size();
        for (WorldEvent event : List.copyOf(events)) guard(event, event::close);
        events.clear();
        return count;
    }
    public Blessings blessings() { return blessings; }
    public Choices choices() { return choices; }
    /** Tests answer for the players. */
    void choices(Choices other) { choices = other; }
    static String where(Player player, WorldEvent event) { return Herald.where(player, event.site()); }
    /** The red sky belongs to everybody in a world, so there is one of it. Null before the start. */
    public BloodMoonSky sky() { return sky; }

    // ---- currency

    public long balance(Player player, String currency) { return wallets.balance(player.getUniqueId(), currency); }
    public Map<String, Long> balance(Player player) { return wallets.all(player.getUniqueId()); }
    /** Takes the whole price or nothing. */
    public boolean spend(Player player, Map<String, Long> price) { return wallets.spend(player.getUniqueId(), price); }
    boolean earn(UUID player, String currency, long amount) { return wallets.add(player, currency, amount); }

    // ---- what the server tells

    private void told(Entity entity, BiConsumer<WorldEvent, Entity> action) {
        for (WorldEvent event : List.copyOf(events)) if (event.actor(entity)) { guard(event, () -> action.accept(event, entity)); return; }
    }
    @EventHandler public void onSlain(MobSlainEvent slain) {
        blessings.slain(slain);
        for (WorldEvent event : List.copyOf(events)) if (event.foe(slain.mob())) guard(event, () -> event.fell(slain));
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onDamage(EntityDamageEvent damage) {
        told(damage.getEntity(), (event, actor) -> {
            damage.setCancelled(true);
            if (damage instanceof EntityDamageByEntityEvent blow && com.customrpg.balance.CombatBalance.playerSource(blow.getDamager()) instanceof Player player) event.struck(player, actor);
        });
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onFoe(EntityDamageEvent damage) {
        for (WorldEvent event : List.copyOf(events)) if (event.foe(damage.getEntity()) && event.shielded(damage.getEntity())) damage.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onStrike(io.papermc.paper.event.player.PrePlayerAttackEntityEvent blow) {
        // Invulnerable bodies get no damage event, but a slap is a slap.
        told(blow.getAttacked(), (event, actor) -> { blow.setCancelled(true); event.struck(blow.getPlayer(), actor); });
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onClick(PlayerInteractEntityEvent click) {
        told(click.getRightClicked(), (event, actor) -> {
            click.setCancelled(true);
            if (click.getHand() == org.bukkit.inventory.EquipmentSlot.HAND) event.clicked(click.getPlayer(), actor);
        });
    }
    @EventHandler public void onTarget(EntityTargetEvent target) { if (target.getTarget() != null) told(target.getTarget(), (event, actor) -> target.setCancelled(true)); }
    @EventHandler public void onLeash(PlayerLeashEntityEvent leash) { told(leash.getEntity(), (event, actor) -> leash.setCancelled(true)); }
    @EventHandler public void onTransform(EntityTransformEvent change) { told(change.getEntity(), (event, actor) -> change.setCancelled(true)); }
    @EventHandler public void onQuit(PlayerQuitEvent quit) {
        for (WorldEvent event : List.copyOf(events)) guard(event, () -> event.left(quit.getPlayer()));
        if (sky != null) sky.restore(quit.getPlayer());
    }
    @EventHandler public void onDeath(PlayerDeathEvent death) { for (WorldEvent event : List.copyOf(events)) guard(event, () -> event.left(death.getPlayer())); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onUnload(WorldUnloadEvent unload) {
        World world = unload.getWorld();
        for (WorldEvent event : List.copyOf(events)) if (event.site().world().equals(world)) guard(event, event::close);
    }
    /** The event this player is in the middle of, or null. One that has a place goes before one that is everywhere. */
    public WorldEvent around(Player player) {
        return events.stream().filter(event -> event.running() && event.site().world().equals(player.getWorld()) && event.around(player))
                .min(Comparator.comparing(event -> event.site().everywhere())).orElse(null);
    }
    /** For others who look for room: an event is going on close to this place. */
    public boolean busy(Location at, double radius) {
        return events.stream().anyMatch(event -> !event.site().everywhere() && event.site().world().equals(at.getWorld()) && event.site().distance(at) < radius);
    }
}
