package com.customrpg.crown.road;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the plugin adds to a place of the map: a few props, and the boxes one can touch. Measures come from src/s5.py. */
final class Scenery {
    record Spot(Location at, double width, double height) {}
    /** A block display: position of its lower middle, size in blocks. */
    private record Piece(String block, V at, V size) {}

    private static final List<Piece> BRAZIER = List.of(
            new Piece("polished_blackstone", new V(0, 5, 0), new V(.5, .25, .5)), new Piece("polished_blackstone_wall", new V(0, 5.15, 0), new V(.7, .4, .7)),
            new Piece("cauldron", new V(0, 5.3, 0), new V(.95, .6, .95)), new Piece("coal_block", new V(0, 5.6, 0), new V(.7, .2, .7)));
    private static final List<Piece> TELESCOPE = List.of(
            new Piece("stripped_spruce_log", new V(0, 7, 1.8), new V(.14, 1.1, .14)), new Piece("polished_deepslate", new V(0, 7, 1.8), new V(.5, .1, .5)),
            new Piece("copper_block", new V(0, 8.1, 1.75), new V(.22, .22, .9)), new Piece("cut_copper", new V(0, 8.06, 2.25), new V(.3, .3, .3)),
            new Piece("light_blue_stained_glass", new V(0, 8.09, 2.41), new V(.22, .22, .04)));

    private Scenery() {}

    static List<Entity> build(CustomRPG plugin, Place place) {
        List<Entity> made = new ArrayList<>();
        var pieces = switch (place.kind()) { case TOWER -> BRAZIER; case LOOKOUT -> TELESCOPE; default -> List.<Piece>of(); };
        for (Piece piece : pieces) {
            Location at = place.at(piece.at.x(), piece.at.y(), piece.at.z()).setDirection(place.forward());
            made.add(at.getWorld().spawn(at, BlockDisplay.class, display -> {
                display.setPersistent(false);
                CrownTags.own(display, "road");
                display.setBlock(plugin.getServer().createBlockData("minecraft:" + piece.block));
                var size = new Vector3f((float) piece.size.x(), (float) piece.size.y(), (float) piece.size.z());
                display.setTransformation(new Transformation(new Vector3f(-size.x / 2, 0, -size.z / 2), new Quaternionf(), size, new Quaternionf()));
            }));
        }
        return made;
    }

    static Map<String, Spot> boxes(Place place) {
        Map<String, Spot> boxes = new LinkedHashMap<>();
        switch (place.kind()) {
            case CAMP -> boxes.put("fire", new Spot(place.at(0, 0, 0), 1.3, 1.1));
            case SHRINE -> boxes.put("altar", new Spot(place.at(0, 0, 0), 3.1, 3.2));
            case CART -> boxes.put("cart", new Spot(place.at(-.5, 0, .5), 3.7, 2.6));
            case TOWER -> boxes.put("brazier", new Spot(place.at(0, 5, 0), 1, 1.2));
            case STONES -> {
                for (int i = 0; i < 7; i++) boxes.put("" + i, new Spot(place.at(Place.stone(i).x(), 0, Place.stone(i).z()), 1.25, i < place.tops().size() ? place.tops().get(i) + .1 : 2));
                boxes.put("heart", new Spot(place.at(0, 0, 0), .9, 1.1));
            }
            case LOOKOUT -> boxes.put("glass", new Spot(place.at(0, 7, 1.9), .9, 1.5));
            case GRAVES -> { for (int i = 0; i < place.points().size(); i++) boxes.put("" + i, new Spot(place.points().get(i), 1.15, 1.7)); }
            case WELL -> boxes.put("rim", new Spot(place.at(0, 0, 0), 3.1, 2.2));
            case STATUE -> { for (int i = 0; i < 3; i++) boxes.put("" + i, new Spot(place.at((i - 1) * 1.4, 0, 2.75), .95, 1.4)); }
            case HUT, HEN -> {}
        }
        return boxes;
    }
    /** Where the eye should go. */
    static V focus(Place place) {
        return switch (place.kind()) {
            case CAMP -> new V(0, 1.4, 0); case SHRINE -> new V(0, 2.9, 0); case CART -> new V(-.5, 2.8, .5); case TOWER -> new V(0, 6.5, 0);
            case STONES -> new V(0, 1.6, 0); case LOOKOUT -> new V(0, 8.8, 1.9); case WELL -> new V(0, 1.5, 1.5); case STATUE -> new V(0, 1.3, 2.9);
            case HUT, GRAVES, HEN -> place.person() == null ? new V(0, 2, 0) : place.local(place.person()).add(new V(0, 2.6, 0));
        };
    }
}
