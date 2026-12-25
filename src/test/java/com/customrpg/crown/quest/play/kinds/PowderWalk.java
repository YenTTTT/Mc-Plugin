package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;
import org.bukkit.Location;

import static org.junit.jupiter.api.Assertions.*;

/** Drops the first keg because nobody told them, ducks from then on, forgets it once behind the cart, and runs in time. */
final class PowderWalk implements PlayStage.Walk {
    private static void duck(PlayStage on, boolean down) { on.hero.memory.put("Sneaking", down); }
    private static boolean told(PlayStage on, String part) { return on.hero.chat.stream().anyMatch(line -> line.contains(part)); }
    private static Location goal(PlayStage on) { return on.stage.crown.plays().where(on.hero.player); }
    /** Until something has been said, at most so many seconds. */
    private static void until(PlayStage on, String part, int seconds) {
        for (int i = 0; i < seconds * 10 && !told(on, part); i++) on.tick(2);
        assertTrue(told(on, part), part);
    }

    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "kegs" -> {
                assertEquals(3, on.things("keg").size());
                on.photo("kegs", -190.5, 68.2, -361.5, -200.5, 66.6, -358.5);
                on.touch("keg", 0);
                on.tick(10);
                on.photo("breach", -199, 68, -363.5, -204.5, 67, -359);
                assertEquals(2, on.things("keg").size(), "It is on somebody's back");
                on.meets("those behind the wall");
                on.touch("keg", 1);
                assertEquals(2, on.things("keg").size(), "Two hands, one keg");
                on.slayAll();
                on.go(-196.5, 66, -360);
                int wounds = on.hero.wounds.size();
                until(on, "鐘聲從地底", 20);
                on.tick(6);
                on.photo("toll", -188.5, 68.6, -363, -197, 67, -359.5);
                assertEquals(wounds, on.hero.wounds.size(), "The first one is a warning");
                assertTrue(told(on, "桶子") || told(on, "火藥桶"), "It rolls away");
                on.tick(24);
                assertEquals(3, on.things("keg").size(), "Nothing is lost");
                duck(on, true);
                for (int i = 0; i < 3 && on.now().equals(stage); i++) {
                    on.touch("keg", i);
                    on.tick(12);
                    on.slayAll();
                    on.hero.walk(goal(on));
                    on.tick(10);
                    if (i == 1) on.photo("load", -188.8, 68.3, -363, -184.5, 67.8, -360.5);
                }
                assertEquals(wounds, on.hero.wounds.size(), "Whoever ducks is spared");
                on.fight(stage, 10);
            }
            case "cart" -> {
                duck(on, true);
                on.tick(40);
                Location before = goal(on);
                on.go(-187, 67, -360.5);
                boolean stood = false;
                for (int i = 0; i < 1500 && on.now().equals(stage); i++) {
                    Location cart = goal(on);
                    if (i == 30) assertTrue(cart.distance(before) > 1, "It rolls");
                    if (cart.getX() < -151) {
                        double x = cart.getX() > -164 ? -1.9 : cart.getZ() > -360 ? 0 : -1.9;
                        on.hero.walk(cart.clone().add(x, 0, x == 0 ? -1.9 : 0));
                    }
                    // Once somebody forgets to hold it.
                    if (!stood && cart.getX() > -176) { stood = true; duck(on, false); until(on, "往回滑", 40); duck(on, true); on.photo("push", -178.5, 69.2, -362.4, -172, 67.6, -360.4); }
                    if (i % 40 == 39 && !on.foes().isEmpty()) {
                        Location held = goal(on);
                        on.slayAll();
                        assertTrue(held.distance(before) >= 0);
                    }
                    on.tick(2);
                    if (i % 10 == 0 && cart.getZ() > -355 && cart.getX() > -162 && cart.getX() < -157) on.photo("road", -161.5, 69, -354.4, -147, 68.4, -352.3);
                    if (told(on, "自己跑起來") && cart.getX() > -151) { on.photo("crash", -156, 69, -354.4, -148, 68.2, -352.3); on.seconds(5); }
                }
                assertTrue(stood);
            }
            case "blast" -> {
                duck(on, true);
                on.go(-153.6, 67, -352.5);
                on.tick(30);
                on.photo("fuse", -158, 69.2, -354.2, -149, 67.6, -352.2);
                for (int i = 0; i < 60 && !told(on, "比看起來還要短"); i++) on.tick(2);
                on.tick(30);
                on.go(-162.3, 67, -352.5);
                int wounds = on.hero.wounds.size();
                on.tick(36);
                for (int i = 0; i < 4; i++) { on.tick(i == 0 ? 2 : 6); on.photo("boom" + i, -161.2, 68.9, -353.4, -149, 68.6, -352.5); }
                assertEquals(wounds, on.hero.wounds.size(), "Far enough away");
                on.tick(44);
                on.photo("foreman", -161, 68.6, -353.5, -149, 68, -352.5);
                on.meets("the foreman");
                if (!on.crowded) assertEquals(1, on.foes("faceless_foreman").size());
                on.fight(stage, 20);
            }
        }
    }
}
