package com.customrpg.crown.road;

import com.customrpg.crown.npc.NpcService.Choice;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The travellers' camp: somebody sits at the fire and is glad not to sit there alone. */
final class Camp {
    private Camp() {}

    private abstract static class AtTheFire extends Encounter {
        private boolean talked;
        AtTheFire(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        protected final void tells(List<String> lines, Runnable then) {
            talked = false;
            road.crown().npcs().say(player, RoadsideEvents.guest(place), lines, () -> { talked = true; if (!over()) then.run(); });
        }
        @Override void tick() {
            if (!talked && age > 4 && !road.crown().npcs().talking(player)) { road.end(this, ""); return; }
            if (age % 20 == 0) plugin.getCombatBalance().heal(player, player.getAttribute(Attribute.MAX_HEALTH).getValue() * .03);
        }
        @Override double reach() { return 11; }
    }

    /** A tale, and the fire shows what it is about. */
    static final class Tale extends AtTheFire {
        Tale(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            var tale = Encounters.turn(this, road.book().tales);
            say("camp.sit");
            after(30, () -> show("figure", RoadVfx.figure(tale.figure())));
            tells(tale.lines(), () -> { road.bless(player, "fire"); win(); });
        }
    }

    /** Something is missing in the pot. What goes in decides what comes out. */
    static final class Pot extends AtTheFire {
        Pot(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            tells(List.of(text("camp.pot")), () -> {
                List<RoadBook.Dish> dishes = new ArrayList<>(road.book().dishes);
                Collections.shuffle(dishes);
                road.crown().npcs().ask(player, RoadsideEvents.guest(place), dishes.stream().limit(3).map(dish -> new Choice(text("camp.put", dish.name()), "", () -> cook(dish))).toList());
            });
        }
        private void cook(RoadBook.Dish dish) {
            if (over()) return;
            finale("pot", place.middle(), RoadVfx.pot(dish.item(), dish.colour()));
            after(64, () -> {
                player.sendMessage(net.kyori.adventure.text.Component.text("　" + dish.line(), net.kyori.adventure.text.format.NamedTextColor.GRAY, net.kyori.adventure.text.format.TextDecoration.ITALIC));
                road.bless(player, dish.blessing());
                win();
            });
        }
    }
}
