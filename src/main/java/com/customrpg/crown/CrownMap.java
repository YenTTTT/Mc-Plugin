package com.customrpg.crown;

import com.customrpg.crown.CrownData.*;
import com.customrpg.world.Zone;

import java.util.*;

/**
 * Names every position of the crown map. The smallest circle that holds a position wins, so a training field inside
 * a village is still a training field, and a quiet camp inside a battlefield is still quiet.
 */
public final class CrownMap {
    private record Circle(Area area, Zone zone) {}
    private final CrownData data;
    private final List<Circle> circles = new ArrayList<>();
    private final Map<String, Zone> wild = new HashMap<>();

    public CrownMap(CrownData data) {
        this.data = data;
        for (Camp camp : data.camps().values())
            circles.add(new Circle(camp.area(), new Zone("camp_" + camp.id(), camp.name(), Zone.Kind.CAMP, 1, 60, "", "")));
        for (Boss boss : data.bosses().values()) {
            var around = new Area(boss.at().x() + .5, boss.at().z() + .5, boss.radius() + 3, boss.at().y() - 5, boss.at().y() + 24);
            String place = data.places().containsKey(boss.area()) ? boss.area() : boss.id();
            circles.add(new Circle(around, new Zone("boss_" + boss.id(), named(place, boss.name()), Zone.Kind.BOSS, boss.level(), boss.level(), place, boss.area())));
        }
        for (MobArea area : data.areas().values()) {
            var place = data.places().get(area.id());
            var kind = place == null ? Zone.Kind.HUNTING : kind(place.type());
            circles.add(new Circle(area.area(), new Zone(area.id(), place == null ? hunting(area) : place.name(), kind,
                    area.levels().min(), area.levels().max(), place == null ? "" : place.id(), area.id())));
        }
        for (Place place : data.places().values()) {
            var area = data.areas().get(place.id());
            var levels = area != null ? area.levels() : data.wild(place.difficulty());
            // Where the entrance circle is smaller than the dungeon below, the dungeon still owns its own depth.
            if (area != null) circles.add(new Circle(new Area(place.area().x(), place.area().z(), place.area().radius(), area.area().minY(), area.area().maxY()),
                    new Zone(area.id(), place.name(), kind(place.type()), levels.min(), levels.max(), place.id(), area.id())));
            circles.add(new Circle(place.area(), new Zone(place.type().town() ? "town_" + place.id() : place.id(), place.name(), kind(place.type()),
                    levels.min(), levels.max(), place.id(), "")));
        }
        // Equal circles keep the order above: camps before fights, fights before the ground they stand on.
        circles.sort(Comparator.comparingDouble(c -> c.area.radius()));
        for (Place place : data.places().values()) {
            var levels = data.wild(place.difficulty());
            wild.put(place.id(), new Zone("wild_" + place.id(), place.name() + "近郊", Zone.Kind.WILD, levels.min(), levels.max(), "", ""));
        }
    }

    private static Zone.Kind kind(PlaceType type) {
        return switch (type) {
            case VILLAGE, CASTLE, REST, HIDDEN -> Zone.Kind.TOWN;
            case DUNGEON, FINAL_DUNGEON -> Zone.Kind.DUNGEON;
            case BATTLEFIELD -> Zone.Kind.BATTLEFIELD;
            case RUINED_CITY -> Zone.Kind.RUIN;
        };
    }
    private String named(String place, String fallback) {
        var known = data.places().get(place);
        return known == null ? fallback : known.name();
    }
    private static String hunting(MobArea area) {
        return switch (area.id()) {
            case "training" -> "訓練場";
            case "slime" -> "史萊姆草坡";
            case "bandit" -> "黑旗營地";
            case "spider" -> "霧蛛林";
            case "bog" -> "白骨泥沼";
            case "hunt" -> "群嘯獵場";
            case "scorch" -> "焦土";
            case "imp" -> "裂谷外緣";
            default -> area.name();
        };
    }

    public CrownData data() { return data; }

    public Zone zone(double x, double y, double z) {
        for (Circle circle : circles) if (circle.area.contains(x, y, z)) return circle.zone;
        return wild.get(data.nearestPlace(x, z).id());
    }
    /** True when no town, camp or boss arena is closer than the margin. Public events use it to find room. */
    public boolean open(double x, double y, double z, double margin) {
        for (Circle circle : circles)
            if ((circle.zone.safe() || circle.zone.kind() == Zone.Kind.BOSS) && y >= circle.area.minY() && y <= circle.area.maxY()
                    && circle.area.distance(x, z) < circle.area.radius() + margin) return false;
        return true;
    }
}
