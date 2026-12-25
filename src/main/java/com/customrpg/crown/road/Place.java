package com.customrpg.crown.road;

import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.UUID;

/**
 * One roadside spot. Its own axes are those of the map generator and of the effects: z points to the road, x to the left
 * of somebody who looks there, y counts from where one stands.
 * @param id unique, also part of the keys in the progress of players; @param middle of the thing that stands there
 * @param person where somebody of this place stands, or null; @param points gravestones, or where an ambush comes from
 * @param tops heights of the standing stones; @param stage owner of the effects that outlast one encounter
 */
record Place(String id, Kind kind, String name, Location middle, Vector forward, Location person, List<Location> points, List<Integer> tops, int level, UUID stage) {
    enum Kind {
        CAMP("旅人營地"), SHRINE("路旁小祠"), CART("翻倒的貨車"), TOWER("廢棄哨塔"), HUT("獨居小屋"), STONES("立石圈"), LOOKOUT("瞭望台"),
        GRAVES("無主墓地"), WELL("路邊水井"), STATUE("無名石像"), HEN("金雞聖殿");
        final String label;
        Kind(String label) { this.label = label; }
        String key() { return name().toLowerCase(java.util.Locale.ROOT); }
        static Kind of(String label) {
            for (Kind kind : values()) if (kind.label.equals(label)) return kind;
            return null;
        }
    }
    Location at(double x, double y, double z) {
        return middle.clone().add(x * forward.getZ() + z * forward.getX(), y, -x * forward.getX() + z * forward.getZ());
    }
    /** The same place in the space of an effect that is shown at the middle. */
    V local(Location at) {
        double x = at.getX() - middle.getX(), z = at.getZ() - middle.getZ();
        return new V(x * forward.getZ() - z * forward.getX(), at.getY() - middle.getY(), x * forward.getX() + z * forward.getZ());
    }
    double away(Location at) { return at.getWorld() != middle.getWorld() ? Double.MAX_VALUE : at.distance(middle); }
    /** The middle of standing stone number i on the ground, as the map generator rounds it. */
    static V stone(int i) { double angle = Math.toRadians(i * 51); return new V(Math.round(5 * Math.sin(angle)), 0, Math.round(-5 * Math.cos(angle))); }
}
