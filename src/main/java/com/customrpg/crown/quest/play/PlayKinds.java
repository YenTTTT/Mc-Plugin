package com.customrpg.crown.quest.play;

import com.customrpg.crown.quest.play.kinds.*;

import java.util.*;
import java.util.function.Function;

/** Every kind of scene the plugin knows. One line each; the names are written in crown/plays.yml. */
final class PlayKinds {
    /** @param stages names of its stages, in their order */
    record Kind(List<String> stages, Function<Play.Setting, Play> maker) {}
    static final Map<String, Kind> ALL = Map.ofEntries(
            Map.entry("drill", new Kind(Drill.STAGES, Drill::new)),
            Map.entry("knocking", new Kind(Knocking.STAGES, Knocking::new)),
            Map.entry("breakfast", new Kind(Breakfast.STAGES, Breakfast::new)),
            Map.entry("raid", new Kind(Raid.STAGES, Raid::new)),
            Map.entry("roots", new Kind(Roots.STAGES, Roots::new)),
            Map.entry("trial", new Kind(Trial.STAGES, Trial::new)),
            Map.entry("bridge", new Kind(Bridge.STAGES, Bridge::new)),
            Map.entry("powder", new Kind(Powder.STAGES, Powder::new)),
            Map.entry("melody", new Kind(Melody.STAGES, Melody::new)),
            Map.entry("riddles", new Kind(Riddles.STAGES, Riddles::new)),
            Map.entry("catapult", new Kind(Catapult.STAGES, Catapult::new)),
            Map.entry("tracks", new Kind(Tracks.STAGES, Tracks::new)),
            Map.entry("furnace", new Kind(Furnace.STAGES, Furnace::new)),
            Map.entry("thrones", new Kind(Thrones.STAGES, Thrones::new)),
            Map.entry("lamps", new Kind(Lamps.STAGES, Lamps::new)),
            Map.entry("carving", new Kind(Carving.STAGES, Carving::new))
    );
    private PlayKinds() {}
    static Play make(Play.Setting setting) { return ALL.get(setting.plan().kind()).maker.apply(setting); }
}
