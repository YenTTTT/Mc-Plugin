package com.customrpg.crown.road;

import org.bukkit.entity.Player;

import java.util.List;

/** What can happen at each kind of place. With every visit it is the turn of the next one. */
final class Encounters {
    interface Maker { Encounter make(RoadsideEvents road, Place place, Player player); }
    private Encounters() {}

    static List<Maker> of(Place.Kind kind) {
        return switch (kind) {
            case CAMP -> List.of(Camp.Tale::new, Camp.Pot::new);
            case SHRINE -> List.of(Shrine.Offer::new, Shrine.Bow::new);
            case CART -> List.of(Cart.Lift::new, Cart.Ambush::new);
            case TOWER -> List.of(Tower.Signal::new, Tower.Keep::new);
            case HUT -> List.of(Hut.Riddle::new, Hut.Pots::new);
            case STONES -> List.of(Stones.Song::new, Stones.Wrong::new);
            case LOOKOUT -> List.of(Lookout.Stars::new, Lookout.Kite::new);
            case GRAVES -> List.of(Graves.Name::new, Graves.Candles::new);
            case WELL -> List.of(Well.Wish::new, Well.Pull::new);
            case STATUE -> List.of(Statue.Moss::new, Statue.Still::new);
            case HEN -> List.of(Hen::new);
        };
    }
    /** An entry that changes from visit to visit and from place to place. */
    static <T> T turn(Encounter encounter, List<T> all) {
        int visits = encounter.road.crown().progress().of(encounter.player).number("road.turn." + encounter.place.id());
        return all.get(Math.floorMod(visits / 2 + encounter.place.id().hashCode(), all.size()));
    }
}
