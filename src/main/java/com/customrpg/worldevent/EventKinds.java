package com.customrpg.worldevent;

import com.customrpg.worldevent.kinds.*;

import java.util.*;
import java.util.function.Function;

/** Every event the plugin knows. The ids are the blocks in config/world_events.yml. */
final class EventKinds {
    static final Map<String, Function<WorldEvent.Start, WorldEvent>> ALL = all();
    private EventKinds() {}
    private static Map<String, Function<WorldEvent.Start, WorldEvent>> all() {
        Map<String, Function<WorldEvent.Start, WorldEvent>> kinds = new LinkedHashMap<>();
        kinds.put("faceless_raid", FacelessRaid::new);
        kinds.put("caravan", Caravan::new);
        kinds.put("lamp_run", LampRun::new);
        kinds.put("star_night", StarNight::new);
        kinds.put("fog_bell", FogBell::new);
        kinds.put("hen_parade", HenParade::new);
        kinds.put("meteor", Meteor::new);
        kinds.put("blood_moon", BloodMoon::new);
        return Collections.unmodifiableMap(kinds);
    }
}
