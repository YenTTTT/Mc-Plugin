package com.customrpg.crown.road;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownPart;
import com.customrpg.crown.CrownTags;
import com.customrpg.crown.npc.Conversation;
import com.customrpg.crown.npc.Person;
import com.customrpg.crown.quest.LogPage;
import com.customrpg.crown.quest.LogWriter;
import com.customrpg.crown.road.Place.Kind;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.rewards.Reward;
import com.customrpg.vfx.VfxRuntime.Effect;
import com.customrpg.vfx.VisualStage;
import com.customrpg.utils.Explain;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/**
 * Encounters at the thirty-seven roadside spots and on the island of the golden hen. Every player plays alone with a place,
 * or helps somebody who is at it; when a place has given something, it rests for that player.
 */
public final class RoadsideEvents implements CrownPart, Listener {
    static final TextColor GOLD = TextColor.color(0xFFD97A);
    private static final double WAKES = 48, SLEEPS = 64, SEEN = 14;
    private static final String READY = "road.ready.", SEEN_FLAG = "road.seen.", TURN = "road.turn.";
    private static final int LOST_MINUTES = 10;

    private record Touch(Place place, String box) {}

    private final CustomRPG plugin;
    private final CrownModule crown;
    private final LorePages lore;
    private RoadBook book;
    private final Map<String, List<Entity>> awake = new HashMap<>();
    private final Map<UUID, Touch> boxes = new HashMap<>();
    private final Map<UUID, Encounter> running = new HashMap<>();
    /** Who may hear the first hint of a place again: once per visit. */
    private final Map<UUID, String> visiting = new HashMap<>();
    /** Mouse buttons repeat and a click may arrive as two events; a place hears one per tick. */
    private final Map<UUID, Integer> lastTouch = new HashMap<>();
    private BukkitTask clock;
    private int ticks;

    public RoadsideEvents(CustomRPG plugin, CrownModule crown) {
        this.plugin = plugin;
        this.crown = crown;
        lore = new LorePages(plugin, crown);
    }
    CustomRPG plugin() { return plugin; }
    CrownModule crown() { return crown; }
    RoadBook book() { return book; }
    public LorePages lore() { return lore; }

    // ---- coming and going
    @Override public void start() {
        read();
        lore.start();
        crown.npcs().offer(20, new Meeting());
        crown.quests().journal().add("road", 40, new Map37());
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        clock = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 2, 2);
        crown.command().add("road", "road <編號|hen>　走到路邊的地方，並讓它重新準備好", (sender, words) -> {
            Place place = words.isEmpty() ? null : book.place(words.getFirst());
            if (!(sender instanceof Player player) || place == null) { sender.sendMessage(Component.text("用法：/crown road <1～37|hen>", NamedTextColor.RED)); return; }
            crown.progress().of(player).time(READY + place.id(), 0);
            player.teleport(place.kind() == Kind.HEN ? place.at(0, 0, 5) : crown.data().spots().get(Integer.parseInt(place.id()) - 1).at().in(crown.world().world()));
        }, words -> words.size() < 2 ? book.places().stream().map(Place::id).toList() : List.of());
    }
    private void read() {
        book = new RoadBook(crown.world().read("crown/roadside.yml"), crown.world().map(), crown.world().world());
        book.problems().forEach(problem -> plugin.getLogger().warning("[Crown] " + problem));
        for (Place place : book.places()) if (place.person() != null && place.kind() != Kind.HEN) {
            var look = book.people.getConfigurationSection(place.kind().key());
            try { crown.npcs().add(guest(place), book.people.getString(place.kind().key() + ".name", place.name()), place.person(), look == null ? Person.STRANGER : crown.npcs().people().read(look)); }
            catch (RuntimeException broken) { plugin.getLogger().warning("[Crown] roadside.yml 的 people." + place.kind().key() + "：" + Explain.why(broken)); }
        }
    }
    @Override public void shutdown() {
        if (clock != null) { clock.cancel(); clock = null; }
        HandlerList.unregisterAll(this);
        tidy();
        lore.shutdown();
        visiting.clear();
        lastTouch.clear();
    }
    private void tidy() {
        List.copyOf(running.values()).forEach(Encounter::close);
        running.clear();
        if (book == null) return;
        for (Place place : book.places()) { sleep(place); if (place.person() != null && place.kind() != Kind.HEN) crown.npcs().dismiss(guest(place)); }
    }
    @Override public void reload() { tidy(); read(); lore.reload(); }
    static String guest(Place place) { return "road_" + place.kind().key() + "_" + place.id(); }

    // ---- places wake up when somebody comes near
    @Override public void second() {
        List<Player> players = crown.world().world().getPlayers().stream().filter(player -> player.getGameMode() != GameMode.SPECTATOR).toList();
        for (Place place : book.places()) {
            double nearest = players.stream().mapToDouble(player -> place.away(player.getLocation())).min().orElse(Double.MAX_VALUE);
            var props = awake.get(place.id());
            if (props != null && (nearest > SLEEPS || props.stream().anyMatch(prop -> !prop.isValid()))) { sleep(place); props = null; }
            if (props == null && nearest <= WAKES && place.middle().getWorld().isPositionLoaded(place.middle())) wake(place);
            if (nearest <= WAKES) for (Player player : players) visit(player, place);
        }
        for (Player player : players) {
            Place last = book.place(visiting.getOrDefault(player.getUniqueId(), ""));
            if (last != null && last.away(player.getLocation()) > SEEN * 2) visiting.remove(player.getUniqueId());
        }
        lore.second(players);
    }
    private void wake(Place place) {
        List<Entity> props = new ArrayList<>(Scenery.build(plugin, place));
        Scenery.boxes(place).forEach((name, spot) -> {
            Interaction box = place.middle().getWorld().spawn(spot.at(), Interaction.class, made -> {
                made.setPersistent(false);
                CrownTags.own(made, "road");
                made.setInteractionWidth((float) spot.width());
                made.setInteractionHeight((float) spot.height());
                made.setResponsive(true);
            });
            props.add(box);
            touchable(box, place, name);
        });
        awake.put(place.id(), props);
    }
    private void sleep(Place place) {
        var props = awake.remove(place.id());
        if (props != null) props.forEach(prop -> { boxes.remove(prop.getUniqueId()); prop.remove(); });
        if (plugin.getVfxService() != null) plugin.getVfxService().cancel(place.stage());
    }
    void touchable(Interaction box, Place place, String name) { boxes.put(box.getUniqueId(), new Touch(place, name)); }
    private void visit(Player player, Place place) {
        double away = place.away(player.getLocation());
        if (away > SEEN || player.isDead()) return;
        var log = crown.progress().of(player);
        if (log.mark(SEEN_FLAG + place.id()) && place.kind() != Kind.HEN) player.sendMessage(Component.text("記下一個地方：", NamedTextColor.GRAY).append(Component.text(place.name(), GOLD)));
        if (!ready(player, place) || running.containsKey(player.getUniqueId())) return;
        if (!place.id().equals(visiting.put(player.getUniqueId(), place.id()))) Encounter.hint(player, Component.text(book.text(place.kind().key() + ".near"), GOLD));
        if (ticks % 60 < 20 && place.kind() != Kind.HEN) show(place, "glimmer", place.middle(), RoadVfx.glimmer(Scenery.focus(place)), VisualStage.AMBIENT);
    }
    /** An effect that belongs to the place, not to one encounter. */
    void show(Place place, String id, Location at, Effect effect, int priority) {
        if (plugin.getVfxService() != null) plugin.getVfxService().show(place.stage(), "road_" + id, at, place.forward(), effect, 0, priority);
    }

    // ---- one player, one place
    private long wait(Player player, Place place) { return crown.progress().of(player).time(READY + place.id()) - System.currentTimeMillis(); }
    boolean ready(Player player, Place place) { return wait(player, place) <= 0; }
    boolean seen(Player player, Place place) { return crown.progress().of(player).has(SEEN_FLAG + place.id()); }
    void discover(Player player, Place place) { crown.progress().of(player).mark(SEEN_FLAG + place.id()); }
    Encounter running(Player player) { return running.get(player.getUniqueId()); }

    private void touched(Player player, Touch touch) {
        if (player.getGameMode() == GameMode.SPECTATOR || player.isDead()) return;
        if (Objects.equals(lastTouch.put(player.getUniqueId(), ticks), ticks)) return;
        Encounter mine = running(player);
        if (mine != null && mine.place == touch.place) { mine.touch(player, touch.box); return; }
        if (mine != null) end(mine, "");
        for (Encounter other : List.copyOf(running.values())) if (other.place == touch.place && other instanceof Cart.Lift) { other.touch(player, touch.box); return; }
        begin(player, touch.place, touch.box);
    }
    /** @return false when the place has nothing for this player right now */
    boolean begin(Player player, Place place, String box) {
        if (!ready(player, place)) {
            long minutes = Math.max(1, (wait(player, place) + 59_999) / 60_000);
            Encounter.hint(player, Component.text(book.text(place.kind().key() + ".rest", minutes), NamedTextColor.GRAY));
            return false;
        }
        var ways = Encounters.of(place.kind());
        begin(player, place, box, ways.get(Math.floorMod(crown.progress().of(player).number(TURN + place.id()) + first(place), ways.size())));
        return true;
    }
    /** Neighbours of the same kind begin with different things. */
    private static int first(Place place) { return place.id().matches("\\d+") ? Integer.parseInt(place.id()) / 10 : 0; }
    Encounter begin(Player player, Place place, String box, Encounters.Maker maker) {
        Encounter before = running(player);
        if (before != null) before.close();
        Encounter encounter = maker.make(this, place, player);
        running.put(player.getUniqueId(), encounter);
        encounter.start(box);
        return encounter;
    }
    /** @param why key of a text, or empty when there is nothing to say */
    void end(Encounter encounter, String why) {
        if (encounter.over()) return;
        encounter.close();
        running.remove(encounter.player.getUniqueId(), encounter);
        if (why.isEmpty() || !encounter.player.isOnline()) return;
        encounter.say(why.contains(".") ? why : encounter.place.kind().key() + "." + why);
        if (!why.equals("left")) pause(encounter.player, encounter.place, LOST_MINUTES);
    }
    void win(Encounter encounter) {
        if (encounter.over()) return;
        encounter.close();
        running.remove(encounter.player.getUniqueId(), encounter);
        Set<Player> winners = new LinkedHashSet<>(encounter.helpers);
        winners.add(encounter.player);
        Map<Player, Reward> earned = new LinkedHashMap<>();
        for (Player winner : winners) if (winner.isOnline() && ready(winner, encounter.place)) {
            crown.progress().of(winner).add(TURN + encounter.place.id(), 1);
            pause(winner, encounter.place, book.rest(encounter.place));
            earned.put(winner, book.bounty(encounter.place.level()));
        }
        Reward.share(plugin, earned);
    }
    private void pause(Player player, Place place, int minutes) { crown.progress().of(player).time(READY + place.id(), System.currentTimeMillis() + minutes * 60_000L); }
    void give(Player player, List<Reward.Entry> items) {
        if (items.isEmpty()) return;
        new Reward(0, 0, items).grant(plugin, player);
        crown.progress().settle(player);
    }
    void bless(Player player, String id) {
        var blessing = book.blessing(id);
        if (blessing == null) return;
        if (blessing.heal() > 0) plugin.getCombatBalance().heal(player, player.getAttribute(Attribute.MAX_HEALTH).getValue() * blessing.heal());
        for (String effect : blessing.effects()) {
            var type = Registry.MOB_EFFECT.get(NamespacedKey.minecraft(effect));
            if (type != null) player.addPotionEffect(new PotionEffect(type, blessing.seconds() * 20, 0, true, false, true));
        }
        player.sendMessage(Component.text("　" + blessing.name(), NamedTextColor.GREEN, TextDecoration.ITALIC));
    }

    private void tick() {
        ticks += 2;
        for (Encounter encounter : List.copyOf(running.values())) {
            if (encounter.over()) continue;
            if (!encounter.player.isOnline() || encounter.player.isDead() || encounter.player.getGameMode() == GameMode.SPECTATOR) end(encounter, "");
            else try { encounter.run(); }
            catch (RuntimeException error) {
                // One broken encounter ends; it must not break again every other tick.
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "[Crown] 路邊的 " + encounter.place.id() + " 出錯，先收掉了", error);
                end(encounter, "");
            }
        }
    }

    // ---- people at the roadside
    private final class Meeting implements Conversation {
        private Place of(String npc) {
            if (npc.equals("hen")) return book.place("hen");
            return npc.startsWith("road_") ? book.place(npc.substring(npc.lastIndexOf('_') + 1)) : null;
        }
        @Override public boolean talk(Player player, String npc) {
            Place place = of(npc);
            if (place == null) return false;
            Encounter mine = running(player);
            if (mine != null && mine.place == place) { mine.touch(player, "person"); return true; }
            if (!ready(player, place)) return false;
            if (mine != null) end(mine, "");
            return begin(player, place, "person");
        }
        @Override public Sign sign(Player player, String npc) {
            Place place = of(npc);
            if (place == null || !ready(player, place) || running(player) != null) return Sign.NONE;
            // Who brings what an errand asked for wants to hand it over, not to be tested first.
            return crown.sideQuests().errands().sign(player, npc) == Sign.READY ? Sign.NONE : Sign.TALK;
        }
        @Override public String topic(Player player, String npc) { return npc.equals("hen") ? "看著牠的眼睛（三項考驗）" : "坐下來待一會"; }
    }

    // ---- what has been found, in the quest book
    private final class Map37 implements LogPage {
        private long known(Player player) { return book.places().stream().filter(place -> seen(player, place)).count(); }
        @Override public String title(Player player) { return known(player) == 0 ? null : "路邊　" + known(player) + "／" + book.places().size(); }
        @Override public void write(Player player, LogWriter out) {
            out.heading("路邊").quiet("走過的地方都在這裡。每一個過一陣子都會再有事。");
            for (Kind kind : Kind.values()) {
                var found = book.places().stream().filter(place -> place.kind() == kind && seen(player, place)).toList();
                if (found.isEmpty()) continue;
                out.space().heading(kind.label);
                for (Place place : found) {
                    Location at = place.middle();
                    String near = crown.data().nearestPlace(at.getX(), at.getZ()).name();
                    out.line(Component.text((ready(player, place) ? "◆ " : "◇ ") + near, ready(player, place) ? NamedTextColor.DARK_GREEN : NamedTextColor.GRAY));
                    out.quiet("　" + at.getBlockX() + "，" + at.getBlockZ());
                }
            }
        }
    }

    // ---- events
    @EventHandler public void onTouch(PlayerInteractEntityEvent event) {
        Touch touch = boxes.get(event.getRightClicked().getUniqueId());
        if (touch == null) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) touched(event.getPlayer(), touch);
    }
    @EventHandler public void onHit(PrePlayerAttackEntityEvent event) {
        Touch touch = boxes.get(event.getAttacked().getUniqueId());
        if (touch == null) return;
        event.setCancelled(true);
        touched(event.getPlayer(), touch);
    }
    @EventHandler public void onSneak(PlayerToggleSneakEvent event) {
        Encounter mine = running(event.getPlayer());
        if (mine != null) mine.sneak(event.isSneaking());
    }
    @EventHandler public void onSlain(MobSlainEvent event) { slain(event.mob()); }
    private void slain(LivingEntity mob) { for (Encounter encounter : List.copyOf(running.values())) encounter.slain(mob); }
    private void drop(Player player) { Encounter mine = running(player); if (mine != null) end(mine, ""); }
    @EventHandler(priority = EventPriority.MONITOR) public void onDeath(PlayerDeathEvent event) { drop(event.getPlayer()); }
    @EventHandler public void onWorld(PlayerChangedWorldEvent event) { drop(event.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        drop(event.getPlayer());
        running.values().forEach(encounter -> encounter.helpers.remove(event.getPlayer()));
        visiting.remove(id);
        lastTouch.remove(id);
        lore.forget(event.getPlayer());
    }
}
