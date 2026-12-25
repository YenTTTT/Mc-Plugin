package com.customrpg.party;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The other members in the side panel: a mark, the name, a health bar, and how far away they are. */
final class PartyPanel {
    private static final int BAR = 10, LETTERS = 8;
    private static final double DANGER = .35;
    private static final String ARROWS = "↑↗→↘↓↙←↖";

    private final CustomRPG plugin;
    private final PartyService parties;

    PartyPanel(CustomRPG plugin, PartyService parties) { this.plugin = plugin; this.parties = parties; }

    List<Component> lines(Player player) {
        var party = parties.of(player.getUniqueId());
        if (party == null) return List.of();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.text("隊伍", PartyDesk.GROUP));
        for (UUID id : party.members()) if (!id.equals(player.getUniqueId()))
            lines.add(line(player, shorten(party.name(id)), party.leader().equals(id), plugin.getServer().getPlayer(id)));
        return lines;
    }
    private static String shorten(String name) { return name.length() <= LETTERS ? name : name.substring(0, LETTERS - 1) + "…"; }

    private Component line(Player viewer, String name, boolean leads, Player member) {
        if (member == null) return Component.text("○ " + name + " 離線", NamedTextColor.DARK_GRAY);
        if (member.isDead()) return Component.text("✖ " + name + " 倒下了", NamedTextColor.RED);
        double life = Math.clamp(member.getHealth() / member.getAttribute(Attribute.MAX_HEALTH).getValue(), 0, 1);
        int full = Math.max(1, (int) Math.round(life * BAR));
        var color = life < DANGER ? NamedTextColor.RED : life < .7 ? NamedTextColor.YELLOW : NamedTextColor.GREEN;
        Component mark = life < DANGER ? Component.text("! ", NamedTextColor.RED)
                : plugin.getCombatBalance().inCombat(member) ? Component.text("⚔ ", NamedTextColor.GOLD) : Component.text(leads ? "★ " : "● ", PartyDesk.GOLD);
        return mark.append(Component.text(name + " ", NamedTextColor.WHITE)).append(Component.text("|".repeat(full), color))
                .append(Component.text("|".repeat(BAR - full), NamedTextColor.DARK_GRAY)).append(Component.text(" " + where(viewer, member), NamedTextColor.GRAY));
    }
    private static String where(Player viewer, Player member) {
        if (!viewer.getWorld().equals(member.getWorld())) return "遠方";
        Location from = viewer.getLocation(), to = member.getLocation();
        double x = to.getX() - from.getX(), z = to.getZ() - from.getZ(), far = Math.hypot(x, z);
        if (far < 6) return "旁邊";
        double turn = Math.toDegrees(Math.atan2(-x, z)) - from.getYaw();
        return ARROWS.charAt(Math.floorMod(Math.round(turn / 45), 8)) + "" + Math.round(far);
    }
}
