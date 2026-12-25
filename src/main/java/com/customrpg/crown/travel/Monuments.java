package com.customrpg.crown.travel;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.crown.quest.Narrator;
import com.customrpg.crown.quest.StepDoneEvent;
import com.customrpg.talents.TalentBranch;
import com.customrpg.vfx.VisualStage;
import com.customrpg.vfx.VfxRuntime;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Predicate;

/**
 * The pedestals in the hall of fate and the steles of the star garden. Who stands before one that still has something to give, or
 * touches any of them, reads the page of that race or that branch of talents. The hall answers when somebody has chosen.
 */
public final class Monuments implements Listener {
    private static final double WAKES = 48, SLEEPS = 64, BEFORE = 1.6, GLIMMERS = 3.4;
    private static final TextColor GOLD = TextColor.color(0xFFD97A);
    /** The stone nobody explains until the end: the first free pedestal. */
    private static final int THIRTEENTH = 12;
    /** @param id of a race, or empty; @param number counted from 1; @param foot middle of the block; @param stand where one reads it */
    private record Stone(boolean race, String id, int number, String name, Location foot, Location stand) {
        boolean free() { return name.startsWith("（"); }
    }
    private static final class Circle {
        private final UUID owner = UUID.randomUUID();
        private final List<Stone> stones = new ArrayList<>();
        private final List<Entity> actors = new ArrayList<>();
        private final double radius;
        private final Location middle;
        private Circle(Location middle, double radius) { this.middle = middle; this.radius = radius; }
    }
    private static final class Visit {
        private final Stone stone;
        private int seconds;
        private Visit(Stone stone) { this.stone = stone; }
    }
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final List<Circle> circles = new ArrayList<>();
    private final Map<UUID, Stone> touched = new HashMap<>();
    private final Map<UUID, Visit> visits = new HashMap<>();
    /** Players who were in the hall without a race. */
    private final Set<UUID> undecided = new HashSet<>();
    private final Map<UUID, Entity> epitaphs = new HashMap<>();
    private Predicate<Player> epitaph = player -> false;
    private String thirteenth = "";
    private int seconds;

    Monuments(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    void start() {
        read(crown.world().read("crown/story.yml"));
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    void shutdown() {
        HandlerList.unregisterAll(this);
        circles.forEach(this::sleep);
        circles.clear(); visits.clear(); undecided.clear();
    }
    void reload() {
        circles.forEach(this::sleep);
        circles.clear();
        read(crown.world().read("crown/story.yml"));
    }
    private void read(YamlConfiguration story) {
        thirteenth = story.getString("thirteenth", "");
        circle(story, "races", crown.data().pedestals().stream().map(p -> new Stone(true, p.race(), crown.data().pedestals().indexOf(p) + 1, p.name(), null, p.at().in(crown.world().world()))).toList());
        circle(story, "talents", crown.data().steles().stream().map(s -> new Stone(false, "", s.number(), s.name(), null, s.at().in(crown.world().world()))).toList());
    }
    private void circle(YamlConfiguration story, String kind, List<Stone> stones) {
        var row = story.getConfigurationSection("monuments." + kind);
        var center = row == null ? List.<Double>of() : row.getDoubleList("center");
        if (center.size() != 2) { plugin.getLogger().warning("[Crown] story.yml：monuments." + kind + " 要有 center、first、step 和 radius"); return; }
        double radius = row.getDouble("radius"), ground = stones.getFirst().stand.getY();
        var circle = new Circle(new Location(crown.world().world(), center.get(0) + .5, ground, center.get(1) + .5), radius);
        for (Stone stone : stones) {
            double angle = Math.toRadians(row.getDouble("first") + row.getDouble("step") * (stone.number - 1));
            Location foot = circle.middle.clone().add(Math.rint(Math.sin(angle) * radius), 0, -Math.rint(Math.cos(angle) * radius));
            circle.stones.add(new Stone(stone.race, stone.id, stone.number, stone.name, foot, stone.stand));
        }
        circles.add(circle);
    }
    /**
     * Asked when a player touches the thirteenth pedestal, before it says anything itself. True when that was an answer.
     * Whoever collects the pages of the thirteenth people may put their ending here.
     */
    public void onThirteenth(Predicate<Player> epitaph) { this.epitaph = epitaph; }
    /** The foot of the thirteenth pedestal, or null when the map has none. */
    public Location thirteenth() { return circles.isEmpty() || circles.getFirst().stones.size() <= THIRTEENTH ? null : circles.getFirst().stones.get(THIRTEENTH).foot.clone(); }
    /** The name that was scratched out everywhere. */
    public String lostName() { return thirteenth; }
    /** Where somebody who still has to choose should go: the middle of the hall, or of the garden. */
    public Location middle(boolean races) { return circles.get(races ? 0 : 1).middle.clone(); }

    // ---- once a second

    void second() {
        seconds++;
        var players = crown.world().world().getPlayers();
        for (Circle circle : circles) {
            double nearest = players.stream().mapToDouble(player -> player.getLocation().distance(circle.middle)).min().orElse(Double.MAX_VALUE);
            if (circle.actors.stream().anyMatch(actor -> !actor.isValid()) || nearest > SLEEPS) sleep(circle);
            if (circle.actors.isEmpty() && nearest <= WAKES && circle.middle.getWorld().isPositionLoaded(circle.middle)) circle.stones.forEach(stone -> wake(circle, stone));
        }
        for (Player player : players) if (!player.isDead() && player.getGameMode() != GameMode.SPECTATOR) visit(player);
        if (!circles.isEmpty()) for (Player player : players) decide(player, circles.getFirst());
    }
    private void wake(Circle circle, Stone stone) {
        boolean small = stone.free();
        circle.actors.add(stone.foot.getWorld().spawn(stone.foot.clone().add(0, small ? 2.5 : 3.45, 0), TextDisplay.class, text -> {
            own(text);
            text.text(small ? Component.text("空著", NamedTextColor.DARK_GRAY) : Component.text(stone.name, GOLD));
            text.setBillboard(Display.Billboard.CENTER);
            text.setBackgroundColor(Color.fromARGB(0));
            text.setShadowed(true);
            text.setViewRange(.16f);
            text.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(small ? .8f : 1.3f), new org.joml.Quaternionf()));
        }));
        Interaction box = stone.foot.getWorld().spawn(stone.foot, Interaction.class, made -> {
            own(made);
            made.setInteractionWidth(1.3f);
            made.setInteractionHeight(small ? 2.2f : 3.2f);
            made.setResponsive(true);
        });
        circle.actors.add(box);
        touched.put(box.getUniqueId(), stone);
    }
    private static void own(Entity entity) {
        entity.setPersistent(false);
        CrownTags.own(entity, "hall");
    }
    private void sleep(Circle circle) {
        circle.actors.forEach(actor -> { touched.remove(actor.getUniqueId()); actor.remove(); });
        circle.actors.clear();
        if (!circles.isEmpty() && circle == circles.getFirst()) { epitaphs.values().forEach(Entity::remove); epitaphs.clear(); }
        if (plugin.getVfxService() != null) plugin.getVfxService().cancel(circle.owner);
    }
    private void visit(Player player) {
        Stone nearest = null;
        Circle where = null;
        double distance = GLIMMERS;
        for (Circle circle : circles) {
            if (player.getLocation().distance(circle.middle) > circle.radius + 4) continue;
            for (Stone stone : circle.stones) {
                double away = player.getLocation().distance(stone.stand);
                if (away < distance) { nearest = stone; distance = away; where = circle; }
            }
        }
        if (nearest == null) { visits.remove(player.getUniqueId()); return; }
        if (!nearest.free() && seconds % 2 == 0) show(where, "glimmer", nearest, HallVfx.glimmer(0xFFD97A));
        if (distance > BEFORE) { visits.remove(player.getUniqueId()); return; }
        Visit visit = visits.get(player.getUniqueId());
        if (visit == null || visit.stone != nearest) { visits.put(player.getUniqueId(), new Visit(nearest)); return; }
        // Opened once per visit; who closes it keeps standing there in peace.
        if (++visit.seconds == 1 && gives(player, nearest) && idle(player)) open(player, nearest);
    }
    private static boolean idle(Player player) { return player.getOpenInventory() == null || player.getOpenInventory().getType() == InventoryType.CRAFTING || player.getOpenInventory().getType() == InventoryType.CREATIVE; }
    private boolean gives(Player player, Stone stone) {
        if (stone.free()) return false;
        return stone.race ? plugin.getRaceManager().isPlayerDataAvailable(player) && !plugin.getRaceManager().hasRace(player)
                : plugin.getPlayerStatsManager().getStats(player).getTalentPoints() > 0;
    }
    private void show(Circle circle, String what, Stone stone, VfxRuntime.Effect effect) {
        if (plugin.getVfxService() == null) return;
        Vector inwards = circle.middle.toVector().subtract(stone.foot.toVector()).setY(0).normalize();
        plugin.getVfxService().show(circle.owner, "hall_" + what, stone.foot, inwards, effect, 0, VisualStage.AMBIENT);
    }

    // ---- touching one

    private void open(Player player, Stone stone) {
        if (stone.free()) { silent(player, stone); return; }
        if (stone.race) plugin.getRaceGUI().openRace(player, stone.id);
        else if (stone.number <= TalentBranch.values().length) plugin.getTalentTreeGUI().open(player, TalentBranch.values()[stone.number - 1]);
    }
    private void silent(Player player, Stone stone) {
        boolean last = stone.race && stone.number == THIRTEENTH + 1;
        if (last && epitaph.test(player)) return;
        boolean known = last && crown.quests().finished(player);
        player.sendMessage(Component.text(!stone.race ? "石頭沒有反應。也許下一顆流星會認得它。"
                : known ? thirteenth + "。刻得有點歪，可是每個路過的人都會念一次。"
                : last ? "基座是空的。灰塵底下有字，被人刮掉了。" : "這一座還空著。世界還沒數完它的孩子。", NamedTextColor.GRAY, TextDecoration.ITALIC));
        player.playSound(stone.foot, "block.stone.hit", .6f, .6f);
    }
    @EventHandler public void onTouch(PlayerInteractEntityEvent event) {
        Stone stone = touched.get(event.getRightClicked().getUniqueId());
        if (stone == null) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) open(event.getPlayer(), stone);
    }
    @EventHandler public void onHit(PrePlayerAttackEntityEvent event) {
        Stone stone = touched.get(event.getAttacked().getUniqueId());
        if (stone == null) return;
        event.setCancelled(true);
        open(event.getPlayer(), stone);
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        visits.remove(event.getPlayer().getUniqueId());
        undecided.remove(event.getPlayer().getUniqueId());
        Optional.ofNullable(epitaphs.remove(event.getPlayer().getUniqueId())).ifPresent(Entity::remove);
    }

    // ---- the answer

    private void decide(Player player, Circle hall) {
        UUID id = player.getUniqueId();
        boolean here = player.getLocation().distance(hall.middle) <= hall.radius + 5;
        if (here && crown.quests().finished(player)) remember(player, hall);
        else Optional.ofNullable(epitaphs.remove(id)).ifPresent(Entity::remove);
        if (!plugin.getRaceManager().isPlayerDataAvailable(player)) return;
        if (!plugin.getRaceManager().hasRace(player)) { if (here) undecided.add(id); }
        else if (undecided.remove(id) && here) chosen(player, hall);
    }
    private void chosen(Player player, Circle hall) {
        String race = plugin.getRaceManager().getPlayerRaceId(player);
        for (Stone stone : hall.stones) if (stone.id.equals(race)) {
            if (plugin.getVfxService() != null)
                plugin.getVfxService().show(hall.owner, "hall_chosen", hall.middle, new Vector(0, 0, 1), HallVfx.chosen(stone.number - 1, hall.stones.size(), hall.radius), 0, VisualStage.SKILL);
            Narrator.title(player, Component.text(stone.name, GOLD), Component.text("基座記住你了", NamedTextColor.WHITE), 60);
            crown.quests().narrator().later(player, 150, () -> player.sendMessage(Component.text("　第十三座基座亮了一下，又暗了。小蘭低頭寫字，假裝沒看見。", NamedTextColor.GRAY, TextDecoration.ITALIC)));
        }
    }
    @EventHandler public void onStep(StepDoneEvent event) {
        // The first talent of their life: the star that fits comes down once more.
        if (circles.size() < 2 || event.step().number() != 3) return;
        Circle garden = circles.get(1);
        garden.stones.stream().min(Comparator.comparingDouble(stone -> stone.stand.distance(event.getPlayer().getLocation())))
                .ifPresent(stone -> show(garden, "starfall", stone, HallVfx.starfall()));
    }
    /** Only those who have been below can read the thirteenth name. */
    private void remember(Player player, Circle hall) {
        Location foot = thirteenth();
        if (foot == null || epitaphs.containsKey(player.getUniqueId()) && epitaphs.get(player.getUniqueId()).isValid()) return;
        Entity made = foot.getWorld().spawn(foot.clone().add(0, 2.95, 0), TextDisplay.class, text -> {
            own(text);
            text.setVisibleByDefault(false);
            text.text(Component.text(thirteenth, TextColor.color(0x5FD3D3)));
            text.setBillboard(Display.Billboard.CENTER);
            text.setBackgroundColor(Color.fromARGB(0));
            text.setShadowed(true);
            text.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(1.5f), new org.joml.Quaternionf()));
        });
        player.showEntity(plugin, made);
        // Every stone has two actors, its label and the box to touch.
        if (hall.actors.size() > THIRTEENTH * 2) player.hideEntity(plugin, hall.actors.get(THIRTEENTH * 2));
        epitaphs.put(player.getUniqueId(), made);
    }
    /** The moment the name is cut into the stone, for everybody who stands in the hall. */
    void carve() {
        if (thirteenth() == null) return;
        Circle hall = circles.getFirst();
        show(hall, "carved", hall.stones.get(THIRTEENTH), HallVfx.carved(thirteenth));
    }
    /** Every pedestal gives its splinter back, and above the thirteenth stone the crown is whole for a moment. */
    void crown() {
        if (thirteenth() == null || plugin.getVfxService() == null) return;
        Circle hall = circles.getFirst();
        plugin.getVfxService().show(hall.owner, "hall_crown", hall.middle, new Vector(0, 0, 1), SceneVfx.crown(hall.stones.size(), hall.radius), 0, VisualStage.SKILL);
    }
}
