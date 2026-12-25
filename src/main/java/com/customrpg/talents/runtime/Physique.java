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
    private final Map<UUID, Set<Loan>> loans = new HashMap<>();

    /** Lending the same attribute under the same name again replaces the amount. */
    public void lend(Player player, String name, Attribute attribute, double amount, AttributeModifier.Operation operation) {
        AttributeInstance own = player.getAttribute(attribute);
        if (own == null) return;
        own.removeModifier(key(name));
        own.addTransientModifier(new AttributeModifier(key(name), amount, operation));
        loans.computeIfAbsent(player.getUniqueId(), id -> new HashSet<>()).add(new Loan(name, attribute));
    }
    public void giveBack(Player player, String name) { giveBack(player, loan -> loan.name.equals(name)); }
    void giveBack(Player player) { giveBack(player, loan -> true); }
    private void giveBack(Player player, java.util.function.Predicate<Loan> which) {
        Set<Loan> own = loans.get(player.getUniqueId());
        if (own == null) return;
        own.removeIf(loan -> {
            if (!which.test(loan)) return false;
            AttributeInstance instance = player.getAttribute(loan.attribute);
            if (instance != null) instance.removeModifier(key(loan.name));
            return true;
        });
        if (own.isEmpty()) loans.remove(player.getUniqueId());
    }
    /** Whether a body so many times as large as usual finds room where the player stands. */
    public boolean fits(Player player, double scale) {
        Location feet = player.getLocation();
        double half = WIDTH * scale / 2;
        return !player.getWorld().hasCollisionsIn(new BoundingBox(feet.getX() - half, feet.getY() + .02, feet.getZ() - half, feet.getX() + half, feet.getY() + HEIGHT * scale, feet.getZ() + half));
    }
    void clear(Server server) { for (UUID id : List.copyOf(loans.keySet())) { Player player = server.getPlayer(id); if (player != null) giveBack(player); } loans.clear(); }
    private static NamespacedKey key(String name) { return new NamespacedKey("customrpg", "body_" + name); }
}
