package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;

import java.util.*;
import java.util.function.Function;

/** Disappears and comes closer. Only eyes and footprints show until it strikes, or until somebody strikes it. */
final class Fade extends Ability {
    private static final Key.Number TIME = new Key.Number("time", 5, 3, 10), SPEED = new Key.Number("speed", .3, 0, .6), RADIUS = new Key.Number("radius", 3, 2, 5);
    private static final int NOTICE = 8, VIEW = 48;
    private static final double ARC = 110;
    Fade() { super("fade", new Usual(16, 3, 16, 12, 1.2), TIME, SPEED, RADIUS, Swing.WEAPON, TOUCH); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override public void use(Cast c) {
        c.hold();
        c.pose("fade", new Pose.Shroud(c));
        c.act.later(c.windup, () -> {
            Veil veil = new Veil(c.self.body);
            c.last("fade_out", VisualStage.v(c.self.body.getLocation()), c.facing(), new Pose.Scatter(c, 12, false, "entity.illusioner.mirror_move"));
            c.act.onEnd(finished -> veil.lift());
            c.whenStruck(from -> { if (veil.down) c.fail(); });
            c.hold(-SPEED.of(c.spec));
            c.pose("fade_eyes", new Traces(c, veil, TIME.ticks(c.spec)));
            lurk(c, veil, TIME.ticks(c.spec));
        });
    }
    private static void lurk(Cast c, Veil veil, int left) {
        double radius = RADIUS.of(c.spec);
        Location own = c.self.body.getLocation(), prey = c.target.getLocation();
        boolean near = c.combat.fair(c.target) && Math.hypot(own.getX() - prey.getX(), own.getZ() - prey.getZ()) <= radius - .7 && Math.abs(own.getY() - prey.getY()) < 2;
        if (!near && left > 0) {
            if (left % 20 == 0) veil.undress();
            c.act.later(1, () -> lurk(c, veil, left - 1));
            return;
        }
        veil.lift();
        c.last("fade_in", VisualStage.v(own), c.facing(), new Pose.Scatter(c, 7, true, "entity.enderman.teleport"));
        if (!near) return;
        c.hold();
        Swing.cut(c, radius, ARC, Math.max(13, Cast.notice(radius - 1.5)), NOTICE, 1, area -> {
            c.swing();
            c.strike(area, 1, victim -> c.shove(victim, .3));
            c.recover(10);
        });
    }

    /** Takes a body out of sight and gives it back once. */
    private static final class Veil {
        private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};
        private final Mob body;
        private final boolean unseen, named;
        boolean down = true;
        Veil(Mob body) {
            this.body = body;
            unseen = body.isInvisible();
            named = body.isCustomNameVisible();
            body.setInvisible(true);
            body.setCustomNameVisible(false);
            undress();
        }
        /** What it wears would float in the air. Only the clients are told, so nothing can get lost. */
        void undress() { show(slot -> null); }
        void lift() {
            if (!down) return;
            down = false;
            body.setInvisible(unseen);
            body.setCustomNameVisible(named);
            show(body.getEquipment()::getItem);
        }
        private void show(Function<EquipmentSlot, ItemStack> worn) {
            Map<EquipmentSlot, ItemStack> all = new EnumMap<>(EquipmentSlot.class);
            for (EquipmentSlot slot : WORN) all.put(slot, worn.apply(slot));
            for (Player viewer : body.getWorld().getNearbyPlayers(body.getLocation(), VIEW)) viewer.sendEquipmentChange(body, all);
        }
    }
    /** Two eyes that blink now and then, and the last steps it took. 8 models. */
    private static final class Traces extends TrackedEffect {
        private static final int STEP = 5, STAY = 30;
        private final Palette palette;
        private final double size, tall;
        private final Veil veil;
        private final V[] steps = new V[STAY / STEP];
        Traces(Cast c, Veil veil, int time) { super(c.anchor, time + 4, 3); palette = c.palette; size = c.self.size(); tall = c.self.body.getHeight(); this.veil = veil; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (!veil.down) return;
            if (age % 40 > 3) for (int side = -1; side <= 1; side += 2)
                c.model(side < 0 ? 0 : 1, palette.bright(), new V(side * .13 * size, tall * .86, .28 * size), new V(.11, .06, .04).mul(size), Quat.axis(V.FORWARD, side * .25));
            if (age % STEP == 0) {
                steps[age / STEP % steps.length] = anchor.at();
                c.sound(Layer.DECORATION, "block.gravel.step", .25f, 1.2f);
            }
            for (int i = 0; i < steps.length; i++) {
                if (steps[i] == null) continue;
                int old = Math.floorMod(age - i * STEP, STAY);
                c.model(2 + i, palette.glass(), c.local(steps[i]).add(new V((i % 2 == 0 ? .14 : -.14) * size, .03, 0)), new V(.17, .03, .28).mul(size * (1 - old / (double) STAY) + .01), Quat.IDENTITY);
            }
        }
    }
}
