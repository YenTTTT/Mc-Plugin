package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.npc.NpcService.Choice;
import com.customrpg.crown.quest.play.*;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * The camp of the black flags. Three piles of stolen armour have to burn down; the bandits come out of their tents, and one
 * of them always has a bucket. When nothing is left to defend, their bookkeeper waves a white cloth and answers questions.
 */
public final class Raid extends Play {
    public static final List<String> STAGES = List.of("fires", "clerk");
    private static final double[][] PILES = {{456.5, 74, -133.5}, {458.5, 73, -126.5}, {457.5, 73, -118.5}}, TENTS = {{451.5, 74, -128}, {459, 73, -128.5}, {452.5, 74, -122.5}};
    private static final int LIGHT = 80, BURNS = 320, FETCH = 50, EMBERS = 90;
    private static final double REACH = 2.6;
    private static final Theme FIRE = new Theme(0xF08A2C, 0xFFE2A0, "magma_block");

    static final class Pile {
        final V at;
        final Hold torch;
        /** Ticks it has been burning, or -1. */
        int burning = -1;
        Way bucket;
        Pile(Location at) { this.at = new V(at.getX(), at.getY(), at.getZ()); torch = new Hold(at, REACH, LIGHT); }
        boolean ashes() { return burning >= BURNS; }
        double left() { return burning < 0 ? 1 : Math.max(0, 1 - burning / (double) BURNS); }
    }
    public Raid(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Fires(), new Clerk()); }
    private Location spot(double[] at) { return at(at[0], at[1], at[2]); }

    private final class Fires extends Stage {
        private final List<Pile> piles = new ArrayList<>();
        /** How many fires at once the camp has woken up for. */
        private int woken;
        Fires() { super("fires"); }
        @Override protected void begin() {
            for (double[] at : PILES) piles.add(new Pile(spot(at)));
            Location middle = spot(PILES[1]);
            live("piles", middle, RaidVfx.piles(piles, new V(middle.getX(), middle.getY(), middle.getZ())));
            wave("watch", spot(PILES[1]).add(-2, 0, 3));
            tally(0, piles.size());
        }
        @Override protected void tick() {
            for (Pile pile : piles) if (pile.burning >= 0 && !pile.ashes()) burn(pile); else if (pile.burning < 0) light(pile);
        }
        private void light(Pile pile) {
            if (!pile.torch.tick(people())) { if (!pile.torch.busy().isEmpty() && age() % 16 == 0) sound(pile.torch.at(), "item.flintandsteel.use", .6, 1); return; }
            pile.burning = 0;
            int number = (int) piles.stream().filter(other -> other.burning >= 0).count();
            sound(pile.torch.at(), "item.firecharge.use", 1, .8);
            say("lit");
            // A fire that has to be lit again brings nobody new, or those who struggle would get more and more of them.
            if (number > woken) { woken = number; wave("fire_" + number, Arrays.stream(TENTS).map(Raid.this::spot).toArray(Location[]::new)); }
            after(FETCH, () -> fetch(pile));
        }
        private void burn(Pile pile) {
            pile.burning += 2;
            Location at = pile.torch.at();
            if (pile.burning % 24 == 0) sound(at, "block.campfire.crackle", 1, .9);
            if (pile.burning % EMBERS == 0) embers(at);
            if (pile.bucket != null && pile.bucket.tick()) { douse(pile); return; }
            if (!pile.ashes()) return;
            sound(at, "block.wood.break", 1, .6);
            int done = (int) piles.stream().filter(Pile::ashes).count();
            say("ashes_" + done);
            tally(done, piles.size());
            if (done == piles.size()) after(20, () -> { if (foes().isEmpty()) next(); });
        }
        /** Somebody runs for the fire with water, from the tent that is farthest from it. */
        private void fetch(Pile pile) {
            if (pile.burning < 0 || pile.ashes()) return;
            Location tent = Arrays.stream(TENTS).map(Raid.this::spot).max(Comparator.comparingDouble(at -> at.distanceSquared(pile.torch.at()))).orElseThrow();
            Mob carrier = foe("bandit_cutter", tent);
            if (carrier == null) return;
            lead(carrier);
            carrier.setGlowing(true);
            if (carrier.getEquipment() != null) carrier.getEquipment().setItemInMainHand(new ItemStack(Material.WATER_BUCKET));
            pile.bucket = new Way(carrier, 1.15, List.of(pile.torch.at()));
            hint("bucket");
            sound(tent, "item.bucket.fill", 1, 1);
        }
        /** One blow is enough. He looks into the empty bucket and runs. */
        @Override protected void hurt(Player who, LivingEntity foe, boolean skill) {
            for (Pile pile : piles) if (pile.bucket != null && pile.bucket.walker().equals(foe)) spill(pile);
        }
        private void spill(Pile pile) {
            Mob carrier = pile.bucket.walker();
            pile.bucket = null;
            progress();
            sound(carrier.getLocation(), "item.bucket.empty", 1, 1);
            sound(carrier.getLocation(), "entity.villager.no", .8, 1.2);
            flash("spill", carrier.getLocation(), new RaidVfx.Spill());
            hint("spilled");
            after(4, () -> vanish(carrier));
            after(FETCH * 2, () -> fetch(pile));
        }
        private void douse(Pile pile) {
            Location at = pile.torch.at();
            sound(at, "block.fire.extinguish", 1, 1);
            flash("steam", at, new RaidVfx.Steam());
            vanish(pile.bucket.walker());
            pile.bucket = null;
            pile.burning = -1;
            pile.torch.reset();
            say("doused");
        }
        /** The wind carries burning rags to where somebody stands. */
        private void embers(Location fire) {
            for (int i = 0; i < Math.min(3, people().size() + 1); i++) {
                Player near = i < people().size() ? people().get(i) : null;
                Location to = near == null ? fire.clone().add(dice.nextDouble(-5, 5), 0, dice.nextDouble(-5, 5)) : near.getLocation();
                if (to.distance(fire) > 10) continue;
                var circle = new Shape.Circle(new V(to.getX(), to.getY(), to.getZ()), 1.7);
                flash("ember", to, new RaidVfx.Ember(new V(fire.getX() - to.getX(), 2.4 + fire.getY() - to.getY(), fire.getZ() - to.getZ()), 26));
                blow(circle, 26, .7, FIRE, player -> {});
            }
        }
        @Override protected void cleared() { if (piles.stream().allMatch(Pile::ashes)) next(); }
        @Override protected Location goal(Player who) {
            Location here = who.getLocation();
            return piles.stream().filter(pile -> pile.burning < 0).map(pile -> pile.torch.at()).min(Comparator.comparingDouble(here::distanceSquared)).orElse(null);
        }
    }

    private final class Clerk extends Stage {
        private static final List<String> QUESTIONS = List.of("who", "what", "pay");
        private final Set<String> asked = new LinkedHashSet<>();
        private String clerk;
        Clerk() { super("clerk"); }
        @Override protected void begin() {
            clerk = guest("clerk", text("name"), at(460.5, 73, -121.5));
            tally(0, QUESTIONS.size());
        }
        @Override protected boolean meet(Player who, String npc) {
            if (!npc.equals("clerk")) return false;
            crown.npcs().say(who, clerk, List.of(text(asked.isEmpty() ? "hello" : "more")), () -> ask(who));
            return true;
        }
        private void ask(Player who) {
            if (closed()) return;
            crown.npcs().ask(who, clerk, QUESTIONS.stream().filter(question -> !asked.contains(question)).map(question -> new Choice(text("ask_" + question), "", () -> answer(who, question))).toList());
        }
        private void answer(Player who, String question) {
            if (closed()) return;
            crown.npcs().say(who, clerk, lines("tell_" + question), () -> {
                if (closed() || !asked.add(question)) return;
                tally(asked.size(), QUESTIONS.size());
                if (question.equals("pay")) { flash("coin", at(460.5, 74.4, -121.5), new RaidVfx.Coin()); sound(who.getLocation(), "block.amethyst_block.chime", 1, .7); }
                if (asked.size() < QUESTIONS.size()) ask(who); else after(50, Raid.this::next);
            });
        }
        @Override protected Location goal(Player who) { return at(460.5, 73, -121.5); }
    }
}
