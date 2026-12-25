package com.customrpg.worldevent;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.*;

/** Tells the world where something happens, seen from where each player stands. */
final class Herald {
    private static final String[] WINDS = {"南邊", "西南邊", "西邊", "西北邊", "北邊", "東北邊", "東邊", "東南邊"};
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
    private Herald() {}

    static String wind(double dx, double dz) { return WINDS[eighth(dx, dz, 0)]; }
    /** An arrow that points there for somebody who looks along this yaw. */
    static String arrow(float yaw, double dx, double dz) { return ARROWS[eighth(dx, dz, yaw)]; }
    private static int eighth(double dx, double dz, float yaw) { return Math.floorMod((int) Math.round((Math.toDegrees(Math.atan2(-dx, dz)) - yaw) / 45), 8); }
    /** Such as 西邊，灰燼渡口方向. */
    static String where(Player player, Site site) {
        double dx = site.at().getX() - player.getLocation().getX(), dz = site.at().getZ() - player.getLocation().getZ();
        if (Math.hypot(dx, dz) < 40) return "就在你旁邊";
        return wind(dx, dz) + "，" + (site.name().isEmpty() ? "大約 " + Math.round(Math.hypot(dx, dz) / 10) * 10 + " 格外" : site.name() + "方向");
    }
    static void call(WorldEvent event) {
        Site site = event.site();
        for (Player player : site.world().getPlayers()) {
            player.sendMessage(Component.text("◆ " + event.spec().name() + "　", event.spec().color())
                    .append(Component.text(event.spec().announce().replace("{where}", where(player, site)), NamedTextColor.WHITE)));
            player.playSound(player.getLocation(), "block.bell.use", SoundCategory.AMBIENT, .5f, .8f);
        }
    }
    /** Two lines at the edge of the screen about the event that concerns this player most. */
    static List<Component> panel(Player player, Collection<WorldEvent> events) {
        WorldEvent nearest = null;
        double best = Double.MAX_VALUE;
        for (WorldEvent event : events) {
            if (event.phase() == WorldEvent.Phase.GONE || !event.site().world().equals(player.getWorld())) continue;
            double distance = event.site().everywhere() ? 200 : WorldEvent.flat(event.place(), player.getLocation());
            if (distance < best) { best = distance; nearest = event; }
        }
        if (nearest == null) return List.of();
        Location to = nearest.place(), from = player.getLocation();
        Component head = Component.text("◆ " + nearest.spec().name(), nearest.spec().color());
        if (!nearest.site().everywhere() && best > 12)
            head = head.append(Component.text(" " + arrow(from.getYaw(), to.getX() - from.getX(), to.getZ() - from.getZ()) + " " + Math.round(best) + " 格", NamedTextColor.GRAY));
        Component goal = switch (nearest.phase()) {
            case CALLED -> Component.text("等人過去", NamedTextColor.GRAY);
            case AFTERMATH -> nearest.farewell();
            default -> nearest.goal(player);
        };
        return List.of(head, goal);
    }
}
