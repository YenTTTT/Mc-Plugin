package com.customrpg.crown.road.side;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.crown.road.side.Errands.Now;
import com.customrpg.crown.road.side.SideQuest.Find;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Transformation;
import org.joml.*;

import java.util.*;

/** Things lying about for one player: nobody else sees them, so nobody can take them away. */
final class Finds implements Listener {
    private static final double SHOWS = 40, REACH = 6;
    private record Thing(String quest, int index, int spot) {}
    private record Prop(ItemDisplay body, Interaction box) {
        boolean stands() { return body.isValid() && box.isValid(); }
        void remove() { body.remove(); box.remove(); }
    }
    private final CustomRPG plugin;
    private final Errands errands;
    private final Map<UUID, Map<Thing, Prop>> props = new HashMap<>();
    Finds(CustomRPG plugin, Errands errands) { this.plugin = plugin; this.errands = errands; }

    void second(Player player, List<Now> active) {
        Set<Thing> wanted = new HashSet<>();
        var mine = props.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>());
        for (Now now : active) if (now.task() instanceof Find find) for (int i = 0; i < find.at().size(); i++) {
            Location at = errands.in(find.at().get(i));
            if ((errands.count(player, now.quest()) & 1 << i) != 0 || at.distance(player.getLocation()) > SHOWS || !at.getWorld().isPositionLoaded(at)) continue;
            Thing thing = new Thing(now.quest().id(), now.index(), i);
            wanted.add(thing);
            Prop old = mine.get(thing);
            if (old != null && old.stands()) continue;
            if (old != null) old.remove();
            mine.put(thing, lay(player, at, find.look()));
        }
        mine.entrySet().removeIf(entry -> {
            if (wanted.contains(entry.getKey())) return false;
            entry.getValue().remove();
            return true;
        });
        if (mine.isEmpty()) props.remove(player.getUniqueId());
    }
    private Prop lay(Player player, Location at, String look) {
        at.setYaw(java.lang.Math.floorMod(at.getBlockX() * 37, 360));
        var body = at.getWorld().spawn(at, ItemDisplay.class, display -> {
            own(display);
            display.setItemStack(plugin.getItemRefs().create("vanilla:" + look, 1));
            display.setTransformation(new Transformation(new Vector3f(0, .35f, 0), new Quaternionf().rotateX(-.5f), new Vector3f(.75f), new Quaternionf()));
            display.setGlowing(true);
            display.setGlowColorOverride(Color.fromRGB(Errands.SKY.value()));
        });
        var box = at.getWorld().spawn(at, Interaction.class, shape -> { own(shape); shape.setInteractionWidth(1.1f); shape.setInteractionHeight(1); shape.setResponsive(true); });
        player.showEntity(plugin, body);
        player.showEntity(plugin, box);
        return new Prop(body, box);
    }
    private static void own(Entity entity) { entity.setPersistent(false); entity.setVisibleByDefault(false); CrownTags.own(entity, "side"); }

    @EventHandler public void onClick(PlayerInteractEntityEvent event) { if (event.getHand() == EquipmentSlot.HAND && take(event.getPlayer(), event.getRightClicked())) event.setCancelled(true); }
    @EventHandler public void onHit(PrePlayerAttackEntityEvent event) { if (take(event.getPlayer(), event.getAttacked())) event.setCancelled(true); }
    private boolean take(Player player, Entity entity) {
        for (var entry : props.getOrDefault(player.getUniqueId(), Map.of()).entrySet()) if (entry.getValue().box.equals(entity)) {
            Thing thing = entry.getKey();
            if (entity.getLocation().distance(player.getLocation()) <= REACH)
                errands.active(player).stream().filter(now -> now.quest().id().equals(thing.quest) && now.index() == thing.index).findFirst().ifPresent(now -> found(player, now, thing.spot));
            return true;
        }
        return false;
    }
    private void found(Player player, Now now, int spot) {
        int before = errands.count(player, now.quest()), after = before | 1 << spot;
        if (after == before || !(now.task() instanceof Find find)) return;
        errands.count(player, now.quest(), after);
        int number = Integer.bitCount(after);
        player.playSound(player.getLocation(), "entity.item.pickup", 1, .8f + number * .1f);
        if (number <= find.tell().size()) errands.crown().quests().narrator().tell(player, List.of(find.tell().get(number - 1)), 0);
        if (number >= find.need()) errands.reached(player, now, false);
        second(player, errands.active(player));
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { forget(event.getPlayer().getUniqueId()); }
    void forget(UUID player) { var mine = props.remove(player); if (mine != null) mine.values().forEach(Prop::remove); }
    void clear() { List.copyOf(props.keySet()).forEach(this::forget); }
}
