package com.customrpg.talents.runtime;

import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import java.util.*;

/** Changes to a player's body that last as long as a skill holds them: size, reach, steps. They are never saved with the player. */
public final class Physique {
    private static final double WIDTH = .6, HEIGHT = 1.8;
    private record Loan(String name, Attribute attribute) {}
    private static final long OPEN = Long.MAX_VALUE;
    private final Server server;
    /** What everybody has borrowed, and when it has to be back. */
    private final Map<UUID, Map<Loan, Long>> loans = new HashMap<>();
    private long now;
    Physique(Server server) { this.server = server; }

    /** Lending the same attribute under the same name again replaces the amount. */
    public void lend(Player player, String name, Attribute attribute, double amount, AttributeModifier.Operation operation) { lend(player, name, attribute, amount, operation, OPEN); }
    /** Goes back by itself after so many ticks, also when whoever lent it is gone by then. Lending it again renews the time. */
    public void lend(Player player, String name, Attribute attribute, double amount, AttributeModifier.Operation operation, int ticks) { lend(player, name, attribute, amount, operation, now + ticks); }
    private void lend(Player player, String name, Attribute attribute, double amount, AttributeModifier.Operation operation, long until) {
        AttributeInstance own = player.getAttribute(attribute);
        if (own == null) return;
        own.removeModifier(key(name));
        own.addTransientModifier(new AttributeModifier(key(name), amount, operation));
        loans.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(new Loan(name, attribute), until);
    }
    public void giveBack(Player player, String name) { giveBack(player, (loan, until) -> loan.name.equals(name)); }
    void giveBack(Player player) { giveBack(player, (loan, until) -> true); }
    private void giveBack(Player player, java.util.function.BiPredicate<Loan, Long> which) {
        Map<Loan, Long> own = loans.get(player.getUniqueId());
        if (own == null) return;
        own.entrySet().removeIf(loan -> {
            if (!which.test(loan.getKey(), loan.getValue())) return false;
            AttributeInstance instance = player.getAttribute(loan.getKey().attribute);
            if (instance != null) instance.removeModifier(key(loan.getKey().name));
            return true;
        });
        if (own.isEmpty()) loans.remove(player.getUniqueId());
    }
    void tick(long tick) {
        now = tick;
        for (var own : List.copyOf(loans.entrySet())) {
            if (own.getValue().values().stream().noneMatch(until -> until <= now)) continue;
            Player player = server.getPlayer(own.getKey());
            if (player == null) loans.remove(own.getKey()); else giveBack(player, (loan, until) -> until <= now);
        }
    }
    /** Whether a body so many times as large as usual finds room where the player stands. */
    public boolean fits(Player player, double scale) {
        Location feet = player.getLocation();
        double half = WIDTH * scale / 2;
        return !player.getWorld().hasCollisionsIn(new BoundingBox(feet.getX() - half, feet.getY() + .02, feet.getZ() - half, feet.getX() + half, feet.getY() + HEIGHT * scale, feet.getZ() + half));
    }
    void clear() { for (UUID id : List.copyOf(loans.keySet())) { Player player = server.getPlayer(id); if (player != null) giveBack(player); } loans.clear(); }
    private static NamespacedKey key(String name) { return new NamespacedKey("customrpg", "body_" + name); }
}
