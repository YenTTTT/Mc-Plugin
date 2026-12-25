package com.customrpg.crown.road.side;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.crown.road.side.Errands.Now;
import com.customrpg.crown.road.side.SideQuest.Guard;
import com.customrpg.gui.ActionBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.*;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * Places that must be held for a while. Everybody with the same task who stands there fights together. When all of them
 * are gone, so are the monsters, and whoever comes next begins anew.
 */
final class Defences {
    private static final double JOIN = 7, FIELD = 26, STRAY = 34;
    private static final int READY = 4, DESERTED = 8, PATIENCE = 12, REST = 20, TRIES = 10;
    private static final class Stand {
        private final Now now;
        private final Guard guard;
        private final Location middle;
        private final Set<Player> people = new LinkedHashSet<>();
        private final List<String> waiting = new ArrayList<>();
        private final List<LivingEntity> foes = new ArrayList<>();
        private int wave = -1, countdown = READY, deserted, stuck;
        private Stand(Now now, Guard guard, Location middle) { this.now = now; this.guard = guard; this.middle = middle; }
    }
    private final CustomRPG plugin;
    private final Errands errands;
    private final RandomGenerator dice;
    private final Map<String, Stand> stands = new HashMap<>();
    /** Seconds until a place that was lost can be defended again. */
    private final Map<String, Integer> rests = new HashMap<>();
    Defences(CustomRPG plugin, Errands errands, RandomGenerator dice) { this.plugin = plugin; this.errands = errands; this.dice = dice; }

    private static String key(Now now) { return now.quest().id() + "." + now.index(); }
    /** The state of the fight for the side panel, or empty. */
    String state(Now now) {
        Stand stand = stands.get(key(now));
        if (stand == null) return rests.containsKey(key(now)) ? "先喘口氣" : "";
        return stand.wave < 0 ? "有東西來了" : "第 " + (stand.wave + 1) + "／" + stand.guard.waves().size() + " 波　剩 " + (stand.foes.size() + stand.waiting.size());
    }
    void second(Map<Player, List<Now>> busy) {
        rests.replaceAll((place, left) -> left - 1);
        rests.values().removeIf(left -> left <= 0);
        stands.values().forEach(stand -> stand.people.clear());
        busy.forEach((player, active) -> { if (!player.isDead()) for (Now now : active) if (now.task() instanceof Guard guard) come(player, now, guard); });
        for (var entry : List.copyOf(stands.entrySet())) if (over(entry.getValue())) stands.remove(entry.getKey());
    }
    private void come(Player player, Now now, Guard guard) {
        Location middle = errands.in(guard.at());
        double away = player.getLocation().distance(middle);
        Stand stand = stands.get(key(now));
        if (stand == null && away <= JOIN && !rests.containsKey(key(now))) {
            stands.put(key(now), stand = new Stand(now, guard, middle));
            player.playSound(middle, "item.goat_horn.sound.1", 1, .9f);
        }
        if (stand != null && away <= FIELD) stand.people.add(player);
    }
    private boolean over(Stand stand) {
        if (stand.people.isEmpty()) {
            if (++stand.deserted < DESERTED) return false;
            clear(stand);
            rests.put(key(stand.now), REST);
            return true;
        }
        stand.deserted = 0;
        if (stand.countdown > 0) {
            stand.countdown--;
            for (Player player : stand.people) ActionBar.say(player, Component.text(stand.wave < 0 ? "有東西靠過來了……" : "還有。別收刀。", NamedTextColor.GOLD));
            return false;
        }
        if (stand.waiting.isEmpty() && stand.foes.isEmpty()) next(stand);
        stand.foes.removeIf(foe -> foe.isDead() || !foe.isValid());
        for (LivingEntity foe : stand.foes) if (foe.getLocation().distance(stand.middle) > STRAY) foe.teleport(stand.middle);
        bring(stand);
        if (!stand.foes.isEmpty() || !stand.waiting.isEmpty()) return false;
        if (stand.wave + 1 < stand.guard.waves().size()) { stand.countdown = 2; return false; }
        for (Player player : List.copyOf(stand.people)) errands.reached(player, stand.now, false);
        return true;
    }
    private void next(Stand stand) {
        stand.wave++;
        stand.stuck = 0;
        for (var mob : stand.guard.waves().get(stand.wave)) for (int i = 0; i < mob.min(); i++) stand.waiting.add(mob.ref().substring(4));
    }
    private void bring(Stand stand) {
        stand.waiting.removeIf(id -> {
            LivingEntity foe = spawn(stand, id);
            if (foe != null) stand.foes.add(foe);
            return foe != null;
        });
        // Where there is no room for the last of them, the fight must not wait for ever.
        if (!stand.waiting.isEmpty() && ++stand.stuck > PATIENCE) stand.waiting.clear();
    }
    private LivingEntity spawn(Stand stand, String id) {
        for (int i = 0; i < TRIES; i++) {
            double angle = dice.nextDouble(2 * Math.PI), away = dice.nextDouble(7, 13);
            Location at = stand.middle.clone().add(Math.cos(angle) * away, dice.nextInt(-2, 4), Math.sin(angle) * away);
            Location spot = plugin.getMobManager().findSafeSpawnLocationExact(at);
            LivingEntity foe = spot == null ? null : plugin.getMobManager().spawnReservedMob(id, spot, stand.now.quest().level(), mob -> { mob.setPersistent(false); CrownTags.own(mob, "side"); });
            if (foe == null) continue;
            if (foe instanceof Mob mob) mob.setTarget(stand.people.iterator().next());
            return foe;
        }
        return null;
    }
    private static void clear(Stand stand) { stand.foes.forEach(Entity::remove); stand.foes.clear(); }
    void clear() { stands.values().forEach(Defences::clear); stands.clear(); rests.clear(); }
}
