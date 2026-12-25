package com.customrpg.mobs.ability;

import com.customrpg.items.Purse;
import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;

import static com.customrpg.vfx.VfxShapes.*;

/** Grabs into the purse and hops back. Whoever beats the thief gets twice as much out of its pouch. */
final class Steal extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 3, 2, 4), MOST = new Key.Number("most", 3, 1, 10);
    private static final double ARC = 90;
    Steal() { super("steal", new Usual(15, 0, 3, 14, .6), RADIUS, MOST, TOUCH); }
    @Override double reach(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override double escape(AbilitySpec spec) { return RADIUS.of(spec) - 1.5; }
    /** A pouch holds only so much, or whoever lets it steal all day gets rich. */
    @Override public boolean ready(Actor self, Player target, AbilitySpec spec) { return carried(self) < MOST.whole(spec); }
    private static int carried(Actor self) { return self.loot.values().stream().mapToInt(Integer::intValue).sum(); }
    @Override public void use(Cast c) {
        Grab grab = new Grab(c, RADIUS.of(c.spec));
        c.hold();
        c.pose("steal", grab);
        c.aim(c.windup, Cast.notice(escape(c.spec)), () -> new Shape.Cone(c.at(), c.facing(), RADIUS.of(c.spec), ARC), area -> {
            c.swing();
            c.strike(area, 1, victim -> take(c, victim, grab));
            c.act.later(3, () -> c.push(-.5, .3));
            c.recover(12);
        });
    }
    private void take(Cast c, Player victim, Grab grab) {
        int amount = Math.min(MOST.whole(c.spec) - carried(c.self), Purse.of(victim));
        if (amount <= 0 || !Purse.pay(victim, amount)) {
            if (carried(c.self) == 0) tell(victim, c.self, " 翻了翻你的口袋，表情有點同情。");
            return;
        }
        c.self.loot.merge(victim.getUniqueId(), amount, Integer::sum);
        grab.full = true;
        tell(victim, c.self, " 摸走了你 " + amount + " 顆綠寶石。打倒就還，而且還兩倍。");
        if (!c.self.keeps(type)) c.last("pouch", VisualStage.v(c.self.body.getLocation()), c.facing(), new Pouch(c.self.wear(type), c.palette, c.self.size()));
    }
    @Override public void gone(Actor self, AbilitySpec spec, boolean beaten) {
        self.loot.forEach((id, amount) -> {
            Player owner = self.plugin.getServer().getPlayer(id);
            if (beaten) {
                Item drop = self.body.getWorld().dropItemNaturally(self.body.getLocation().add(0, .5, 0), new ItemStack(Material.EMERALD, 2 * amount));
                if (owner == null) return;
                drop.setOwner(id);
                tell(owner, self, " 連本帶利吐出了 " + 2 * amount + " 顆綠寶石。");
            } else if (owner != null) {
                self.plugin.getItemRefs().give(owner, new ItemStack(Material.EMERALD, amount));
                tell(owner, self, " 走遠了，口袋有個破洞。你撿回 " + amount + " 顆綠寶石。");
            }
        });
        self.loot.clear();
    }
    private static void tell(Player player, Actor self, String text) { player.sendMessage(Component.text(self.kind.name(), NamedTextColor.GOLD).append(Component.text(text, NamedTextColor.GRAY))); }

    /** A big hand is drawn back with wriggling fingers, shoots out on a long sleeve and comes back as a fist. 13 models. */
    private static final class Grab extends TrackedEffect {
        private static final Look EMERALD = Look.block("emerald_block");
        private final Palette palette;
        private final double size, reach;
        private final int ticks;
        boolean full;
        Grab(Cast c, double reach) { super(c.anchor, c.windup + 14, 4); palette = c.palette; size = c.self.size(); ticks = c.windup; this.reach = reach; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double back = smooth(span(age, 0, ticks - 3)), shoot = out(span(age, ticks - 2, ticks + 1)), home = smooth(span(age, ticks + 2, ticks + 9)), away = shoot * (1 - home);
            double big = 1.25 * size * pop(span(age, 0, 6)) * (1 - closing), shut = span(age, ticks, ticks + 2);
            if (big < .05) return;
            V shoulder = new V(-.36, 1.35, 0).mul(size), hand = new V(-.5 * size + .5 * size * away, (1.4 + .2 * back) * size - .45 * size * away, (.45 - .75 * back) * size * (1 - shoot) + shoot * ((reach - .4) * (1 - home) + .4 * size * home));
            c.model(0, palette.stone(), hand, new V(.4, .42, .15).mul(big), Quat.IDENTITY);
            for (int i = 0; i < 4; i++) {
                boolean thumb = i == 3;
                double wriggle = age < ticks ? .25 * Math.sin(age * .9 + i * 1.3) : 0, up = thumb ? -1 : 1;
                V root = hand.add((thumb ? new V(.1, -.2, .05) : new V((i - 1) * .15, .18, .05)).mul(big));
                V way = new V(thumb ? -.1 : (i - 1) * .25 * (1 - shut), up * (.55 * (1 - shut) - .75 * shut + wriggle), 1);
                column(c, 1 + i * 2, palette.stone(), root, way, .34 * big, .115 * big, 0);
                column(c, 2 + i * 2, palette.bright(), root.add(way.unit().mul(.3 * big)), way.sub(new V(0, up * (.5 + .6 * shut), 0)), .2 * big, .08 * big, 0);
            }
            V sleeve = hand.sub(shoulder);
            column(c, 9, palette.cloth(), shoulder, sleeve, sleeve.length(), .21 * size * Math.min(1, big), 0);
            if (full && age >= ticks) for (int i = 0; i < 3; i++)
                c.model(10 + i, EMERALD, hand.add(new V((i - 1) * .16, -.02 - .12 * (i % 2), .2).mul(big)), .17 * big, Quat.axis(scatter(c.seed(), i), i + age * .2));
            if (age == 0) c.sound(Layer.WARNING, "item.armor.equip_leather", .9f, .6f);
            if (age == ticks - 1) c.sound(Layer.IMPACT, "entity.player.attack.sweep", .7f, 1.3f);
            if (age == ticks + 2 && full) c.sound(Layer.IMPACT, "item.bundle.insert", 1, .8f);
        }
    }
    /** Hangs at its hip and is hard to overlook. 4 models. */
    private static final class Pouch extends TrackedEffect {
        private final Palette palette;
        private final double size;
        Pouch(Anchor hip, Palette palette, double size) { super(hip, 5900, 6); this.palette = palette; this.size = size; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = pop(span(age, 5, 13)) * (1 - closing) * size, swing = .12 * Math.sin(age * .45);
            V at = new V(.48 * size, .8 * size + .03 * Math.abs(Math.sin(age * .45)), -.05 * size);
            if (grow < .03) return;
            Quat turn = Quat.axis(V.FORWARD, swing);
            c.model(0, palette.cloth(), at, new V(.42, .42, .36).mul(grow), turn);
            c.model(1, Palette.WOOD, at.add(turn.rotate(new V(0, .24 * grow, 0))), new V(.22, .07, .2).mul(grow), turn);
            c.model(2, palette.cloth(), at.add(turn.rotate(new V(0, .31 * grow, 0))), new V(.3, .1, .26).mul(grow), turn);
            c.model(3, Grab.EMERALD, at.add(turn.rotate(new V(.03 * grow, .4 * grow, 0))), .17 * grow, Quat.axis(new V(1, 1, 0), .8));
            if (age % 20 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.GROWTH), at.add(new V(0, .5 * size, 0)));
        }
    }
}
