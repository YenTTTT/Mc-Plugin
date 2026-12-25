package com.customrpg.crown.road.side;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.crown.road.side.Errands.Now;
import com.customrpg.crown.road.side.SideQuest.Carry;
import com.customrpg.gui.ActionBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.util.Transformation;
import org.joml.*;

import java.util.*;

/**
 * Loads on the backs of players. A load is no item, so it cannot be sold, dropped or forgotten in a chest. Whoever falls,
 * travels by magic or leaves the game loses it, and fetches it again where it came from.
 */
final class Burdens implements Listener {
    private static final double FAR = 24, REACH = 4;
    private static final class Load {
        private final Now now;
        private final Carry carry;
        private ItemDisplay body;
        private int left, care;
        private boolean hurt;
        private Load(Now now, Carry carry) { this.now = now; this.carry = carry; left = carry.seconds(); care = carry.care(); }
    }
    private final CustomRPG plugin;
    private final Errands errands;
    private final Map<UUID, Load> loads = new HashMap<>();
    Burdens(CustomRPG plugin, Errands errands) { this.plugin = plugin; this.errands = errands; }

    boolean holds(Player player, SideQuest quest) { Load load = loads.get(player.getUniqueId()); return load != null && load.now.quest().id().equals(quest.id()); }
    void begin(Player player, Now now) {
        if (!errands.still(player, now) || holds(player, now.quest())) return;
        Load other = loads.get(player.getUniqueId());
        if (other != null) { player.sendMessage(Component.text("你背上已經有" + other.carry.load() + "了。先送完那一件。", NamedTextColor.RED)); return; }
        Load load = new Load(now, (Carry) now.task());
        loads.put(player.getUniqueId(), load);
        var rules = new StringJoiner("，");
        if (load.left > 0) rules.add(load.left + " 秒內送到");
        if (load.care > 0) rules.add("走穩一點，別跑、別挨打");
        if (load.carry.dry()) rules.add("別碰水");
        rules.add("傳送石帶不走它");
        player.sendMessage(Component.text("你背起了" + load.carry.load() + "。", Errands.SKY).append(Component.text(rules + "。", NamedTextColor.GRAY)));
        player.playSound(player.getLocation(), "item.armor.equip_leather", 1, .8f);
        show(player, load);
        errands.crown().quests().guide().refresh(player);
    }
    private void show(Player player, Load load) {
        if (load.body != null && load.body.isValid()) return;
        load.body = player.getWorld().spawn(back(player), ItemDisplay.class, body -> {
            body.setPersistent(false);
            CrownTags.own(body, "side");
            body.setItemStack(plugin.getItemRefs().create("vanilla:" + load.carry.look(), 1));
            body.setTeleportDuration(3);
            body.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(.65f), new Quaternionf()));
        });
    }
    private static Location back(Player player) {
        Location at = player.getLocation();
        double turn = java.lang.Math.toRadians(at.getYaw());
        at.add(java.lang.Math.sin(turn) * .42, player.isSneaking() ? .95 : 1.2, -java.lang.Math.cos(turn) * .42);
        at.setPitch(0);
        return at;
    }
    /** What the side panel says about it. */
    String state(Player player, SideQuest quest) {
        if (!holds(player, quest)) return "先去拿東西";
        Load load = loads.get(player.getUniqueId());
        String text = load.carry.seconds() > 0 ? "剩 " + load.left + " 秒" : "背在身上";
        return load.carry.care() > 0 ? text + "　" + "▮".repeat(load.care) : text;
    }
    /** Every other tick: the load stays on the back. */
    void tick() {
        loads.forEach((id, load) -> {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null && load.body != null && load.body.isValid()) load.body.teleport(back(player));
        });
    }
    void second(Player player, List<Now> active) {
        Load load = loads.get(player.getUniqueId());
        if (load == null) {
            // What nobody hands over lies where it was left.
            for (Now now : active) if (now.task() instanceof Carry carry && carry.giver().isEmpty() && !player.isDead() && errands.in(carry.from()).distance(player.getLocation()) <= REACH) { begin(player, now); return; }
            return;
        }
        if (!errands.still(player, load.now)) { drop(player, load.now.quest()); return; }
        show(player, load);
        if (load.carry.dry() && player.isInWater()) { lose(player); return; }
        if (load.carry.seconds() > 0) {
            if (--load.left <= 0) { lose(player); return; }
            if (load.left == 30 || load.left == 10) player.sendMessage(Component.text("剩 " + load.left + " 秒。", NamedTextColor.GOLD));
        }
        if (load.carry.care() > 0 && (load.hurt || player.isSprinting())) {
            if (--load.care <= 0) { lose(player); return; }
            ActionBar.say(player, Component.text(load.carry.load() + "晃了一下　" + "▮".repeat(load.care), NamedTextColor.GOLD));
            player.playSound(player.getLocation(), "block.decorated_pot.hit", .8f, 1.2f);
        }
        load.hurt = false;
        if (load.carry.to().isEmpty() && errands.in(load.carry.there()).distance(player.getLocation()) <= REACH) errands.reached(player, load.now, false);
    }
    private void lose(Player player) {
        Load load = loads.get(player.getUniqueId());
        if (load == null) return;
        put(player.getUniqueId());
        player.sendMessage(Component.text(load.carry.lost(), NamedTextColor.RED));
        player.playSound(player.getLocation(), "block.decorated_pot.shatter", 1, .9f);
        errands.crown().quests().guide().refresh(player);
    }
    /** Takes the load away without a word. */
    void drop(Player player, SideQuest quest) { if (holds(player, quest)) put(player.getUniqueId()); }
    private void put(UUID player) { Load load = loads.remove(player); if (load != null && load.body != null) load.body.remove(); }
    void clear() { List.copyOf(loads.keySet()).forEach(this::put); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onHurt(EntityDamageEvent event) {
        Load load = loads.get(event.getEntity().getUniqueId());
        if (load != null && event.getFinalDamage() > 0) load.hurt = true;
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onDeath(PlayerDeathEvent event) { lose(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onTeleport(PlayerTeleportEvent event) {
        Location from = event.getFrom(), to = event.getTo();
        if (!Objects.equals(from.getWorld(), to.getWorld()) || from.distance(to) > FAR) lose(event.getPlayer());
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { put(event.getPlayer().getUniqueId()); }
}
