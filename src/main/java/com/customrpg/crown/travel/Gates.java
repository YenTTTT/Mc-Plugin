package com.customrpg.crown.travel;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.crown.CrownData.*;
import com.customrpg.vfx.VfxRuntime.Effect;
import com.customrpg.vfx.VisualStage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Seals that only open at a certain step of the story, and short ways that only those see who have come far enough.
 * A seal that can be jumped over still guards the place behind it.
 */
final class Gates implements Listener {
    /** @param behind the place nobody may be in before; @param shut what the seal says; @param opens what it says once, later */
    record Seal(Gate gate, Place behind, String shut, String opens) {}
    /** A way from one spot to another, for players who have done a step. */
    record Door(String id, int step, Point from, Point to, String label, String welcome) {}
    private static final String PASSED = "gate.";
    private static final double WAKES = 40;
    private static final long PAUSE = 3000;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Journey journey;
    private final List<Seal> seals = new ArrayList<>();
    private final List<Door> doors = new ArrayList<>();
    private final Map<Door, List<Entity>> stage = new HashMap<>();
    private final Map<UUID, Long> told = new HashMap<>();
    private int seconds;

    Gates(CustomRPG plugin, CrownModule crown, Journey journey) { this.plugin = plugin; this.crown = crown; this.journey = journey; }

    void read(YamlConfiguration story) {
        clear();
        for (Gate gate : crown.data().gates().values()) {
            String at = "gates." + gate.id() + ".";
            Place behind = crown.data().places().get(story.getString(at + "behind", ""));
            seals.add(new Seal(gate, behind, story.getString(at + "shut", "封印還沒有打開。"), story.getString(at + "opens", "封印讓開了。")));
        }
        var rows = story.getConfigurationSection("doors");
        if (rows != null) for (String id : rows.getKeys(false)) {
            var row = rows.getConfigurationSection(id);
            var from = row == null ? List.<Double>of() : row.getDoubleList("from");
            var to = row == null ? List.<Double>of() : row.getDoubleList("to");
            if (from.size() != 3 || to.size() < 3) { plugin.getLogger().warning("[Crown] story.yml：doors." + id + " 要有 from: [x, y, z] 和 to: [x, y, z, yaw]"); continue; }
            doors.add(new Door(id, row.getInt("step"), new Point(from.get(0), from.get(1), from.get(2), 0),
                    new Point(to.get(0), to.get(1), to.get(2), to.size() > 3 ? to.get(3).floatValue() : 0), row.getString("label", id), row.getString("welcome", "")));
        }
    }
    void clear() {
        stage.values().forEach(bodies -> bodies.forEach(Entity::remove));
        stage.clear(); seals.clear(); doors.clear();
    }
    List<Seal> seals() { return List.copyOf(seals); }
    List<Door> doors() { return List.copyOf(doors); }

    // ---- seals

    private boolean held(Player player, Seal seal) {
        return crown.progress().of(player).step() < seal.gate.unlockStep() && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true) public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock() || !crown.world().is(event.getTo().getWorld())) return;
        Location to = event.getTo();
        for (Seal seal : seals) if (seal.gate.contains(to.getX(), to.getY(), to.getZ())) {
            if (held(event.getPlayer(), seal)) { event.setTo(seal.gate.back().in(to.getWorld())); refuse(event.getPlayer(), seal); }
            else if (crown.progress().of(event.getPlayer()).mark(PASSED + seal.gate.id())) {
                show(seal, "gate_opened", TravelVfx.opened());
                event.getPlayer().sendMessage(Component.text("　" + seal.opens, NamedTextColor.GRAY, TextDecoration.ITALIC));
            }
            return;
        }
    }
    private void refuse(Player player, Seal seal) {
        Long last = told.get(player.getUniqueId());
        if (last != null && System.currentTimeMillis() - last < PAUSE) return;
        told.put(player.getUniqueId(), System.currentTimeMillis());
        show(seal, "gate_sealed", TravelVfx.sealed());
        player.sendMessage(Component.text(seal.shut, NamedTextColor.RED));
        player.playSound(player.getLocation(), "block.vault.reject_rewarded_player", .8f, .6f);
    }
    private void show(Seal seal, String id, Effect effect) {
        if (plugin.getVfxService() == null) return;
        Gate gate = seal.gate;
        Location at = new Location(crown.world().world(), (gate.min().x() + gate.max().x() + 1) / 2, gate.min().y(), (gate.min().z() + gate.max().z() + 1) / 2);
        // The wheel stands across the narrow side.
        boolean along = gate.max().x() - gate.min().x() < gate.max().z() - gate.min().z();
        plugin.getVfxService().show(UUID.randomUUID(), id, at, along ? new Vector(1, 0, 0) : new Vector(0, 0, 1), effect, 0, VisualStage.SKILL);
    }

    // ---- once a second

    void second(List<Player> players) {
        seconds++;
        for (Player player : players) for (Seal seal : seals) {
            Location at = player.getLocation();
            if (seal.behind == null || player.isDead() || !held(player, seal) || !seal.behind.area().contains(at.getX(), at.getY(), at.getZ())) continue;
            player.teleport(seal.gate.back().in(at.getWorld()));
            refuse(player, seal);
        }
        for (Door door : doors) keep(door, players.stream().filter(player -> crown.progress().of(player).done(door.step)
                && player.getLocation().distance(door.from.in(player.getWorld())) <= WAKES).toList());
    }
    private void keep(Door door, List<Player> guests) {
        var bodies = stage.get(door);
        if (bodies != null && (guests.isEmpty() || bodies.stream().anyMatch(body -> !body.isValid()))) { bodies.forEach(Entity::remove); stage.remove(door); bodies = null; }
        if (guests.isEmpty()) return;
        Location at = door.from.in(crown.world().world());
        if (bodies == null) {
            if (!at.getWorld().isPositionLoaded(at)) return;
            stage.put(door, bodies = List.of(label(door, at), box(at)));
        }
        for (Player player : guests) for (Entity body : bodies) player.showEntity(plugin, body);
        if (seconds % 2 == 0 && plugin.getVfxService() != null)
            plugin.getVfxService().show(UUID.randomUUID(), "door_lamp", at, new Vector(0, 0, 1), TravelVfx.lamp(), 0, VisualStage.AMBIENT);
    }
    private static Entity label(Door door, Location at) {
        return at.getWorld().spawn(at.clone().add(0, 2.2, 0), TextDisplay.class, text -> {
            own(text);
            text.text(Component.text(door.label, TextColor.color(0x5FD3D3)));
            text.setBillboard(Display.Billboard.CENTER);
            text.setBackgroundColor(Color.fromARGB(0));
            text.setShadowed(true);
            text.setViewRange(.3f);
        });
    }
    private static Entity box(Location at) {
        return at.getWorld().spawn(at, Interaction.class, made -> {
            own(made);
            made.setInteractionWidth(1);
            made.setInteractionHeight(2);
            made.setResponsive(true);
        });
    }
    private static void own(Entity entity) {
        entity.setPersistent(false);
        entity.setVisibleByDefault(false);
        CrownTags.own(entity, "door");
    }
    @EventHandler public void onTouch(PlayerInteractEntityEvent event) {
        for (var entry : stage.entrySet()) if (entry.getValue().stream().anyMatch(body -> body.getUniqueId().equals(event.getRightClicked().getUniqueId()))) {
            event.setCancelled(true);
            Door door = entry.getKey();
            if (event.getHand() == EquipmentSlot.HAND && crown.progress().of(event.getPlayer()).done(door.step))
                journey.begin(event.getPlayer(), door.to.in(crown.world().world()), 0, Journey.Style.LAMPS, door.welcome);
            return;
        }
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { told.remove(event.getPlayer().getUniqueId()); }
}
