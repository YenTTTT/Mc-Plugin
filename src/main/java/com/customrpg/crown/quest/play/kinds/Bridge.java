package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.*;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * The bridge between two armies. Eight soldiers with closed helmets fight each other, and only half of them are people: one
 * lifts their visors. Then the people hold the middle together, against empty armour from both ends and arrows from above.
 */
public final class Bridge extends Play {
    public static final List<String> STAGES = List.of("visors", "middle", "banner");
    /** Where two of them fight: blue on the eastern side, purple on the western one. */
    private static final double[][] PAIRS = {{91.5, -315.5}, {97.5, -311.8}, {105.5, -315.5}, {111.5, -311.8}};
    private static final double[] LINE = {-316.6, -313.5, -310.4};
    /** Blocks from the crown of the bridge up to which the deck has this height. */
    private static final double[][] DECK = {{6, 75}, {11, 74.5}, {15, 74}, {17, 73.5}, {20, 73}, {22, 72.5}, {24, 72}, {25, 71.5}, {27, 71}, {99, 70.5}};
    static final V CROWN = new V(101.5, 75, -313.5);
    static final double WEST = 98.6, EAST = 104.4;
    private static final double MIDDLE = 101, STRIDE = .26, WIDE = 9, RANGE = 14, GUST = 13;
    private static final int LIFT = 14, WARN = 40, VOLLEY = 180, WIND = 130, PLANT = 40;
    private static final Color BLUE = Color.fromRGB(0x2B4C9B), PURPLE = Color.fromRGB(0x5B2B86);
    private static final Theme ARROWS = new Theme(0xC8453A, 0xFFE2B8, "oak_planks"), AIR = new Theme(0x8C8FB8, 0xF2F2FF, "iron_block");

    /** Somebody in armour. People breathe; what only looks like people does not. */
    static final class Soldier {
        final boolean blue, person;
        V at, goal;
        private double yaw;
        LivingEntity body;
        /** Age at which the visor was lifted, or -1. */
        int lifted = -1;
        Soldier(boolean blue, boolean person, V at, double yaw) { this.blue = blue; this.person = person; this.at = goal = at; this.yaw = yaw; }
        V facing() { return new V(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw))); }
        /** One step towards the goal. @return false when there already */
        boolean walk() {
            V way = goal.sub(at);
            double left = Math.hypot(way.x(), way.z());
            if (left < .05) return false;
            double part = Math.min(1, STRIDE / left), x = at.x() + way.x() * part, z = at.z() + way.z() * part;
            at = new V(x, deck(x), z);
            yaw = Math.toDegrees(Math.atan2(-way.x(), way.z()));
            return true;
        }
    }
    /** The wall of shields. It belongs to the scene and stays until its last picture. */
    private final List<Soldier> line = new ArrayList<>();
    private final int face = dice.nextInt(100);
    private int raised = -1000;

    public Bridge(Setting setting) { super(setting); }
    @Override protected List<Stage> stages() { return List.of(new Visors(), new Middle(), new Banner()); }
    static double deck(double x) {
        double far = Math.abs(Math.floor(x) - MIDDLE);
        return Arrays.stream(DECK).filter(step -> far <= step[0]).findFirst().orElseThrow()[1];
    }
    private Location spot(V at) { return at(at.x(), at.y(), at.z()); }
    private Location stand(double x, double z) { return at(x, deck(x), z); }
    private Location facing(Soldier soldier) { Location at = spot(soldier.at); at.setYaw((float) soldier.yaw); return at; }

    /** @param number who it is among the people of this colour; the same one keeps the same face */
    private void dress(Mannequin body, boolean blue, int number) {
        body.setProfile(Faces.of(face + number * 2 + (blue ? 0 : 1)));
        body.setImmovable(true);
        body.setDescription(null);
        var gear = body.getEquipment();
        gear.setHelmet(new ItemStack(Material.IRON_HELMET));
        gear.setChestplate(dyed(Material.LEATHER_CHESTPLATE, blue));
        gear.setLeggings(dyed(Material.LEATHER_LEGGINGS, blue));
        gear.setBoots(new ItemStack(Material.IRON_BOOTS));
        gear.setItemInMainHand(new ItemStack(blue ? Material.IRON_SWORD : Material.IRON_AXE));
    }
    private static ItemStack dyed(Material material, boolean blue) {
        ItemStack made = new ItemStack(material);
        if (made.getItemMeta() instanceof LeatherArmorMeta meta) { meta.setColor(blue ? BLUE : PURPLE); made.setItemMeta(meta); }
        return made;
    }
    private void shout(Soldier soldier, String key) { voice(text(soldier.blue ? "blue" : "purple"), key); }

    private final class Visors extends Stage {
        private static final int BLOW = 26, INSULT = 150, INSULTS = 4;
        private final List<Soldier> soldiers = new ArrayList<>();
        private int faces;
        Visors() { super("visors"); }
        @Override protected void begin() {
            List<Boolean> people = new ArrayList<>(List.of(true, true, true, true, false, false, false, false));
            Collections.shuffle(people, new Random(dice.nextLong()));
            for (double[] pair : PAIRS) for (boolean blue : new boolean[]{true, false}) {
                double x = pair[0] + (blue ? 1.1 : -1.1);
                Soldier soldier = new Soldier(blue, people.get(soldiers.size()), new V(x, deck(x), pair[1]), blue ? 90 : -90);
                int number = (int) soldiers.stream().filter(other -> other.blue == blue && other.person).count();
                soldier.body = actor(Mannequin.class, facing(soldier), body -> dress(body, blue, number));
                box("visor", soldiers.size(), spot(soldier.at), 1.1, 2.2);
                soldiers.add(soldier);
            }
            live("visors", spot(CROWN), BridgeVfx.visors(soldiers, CROWN));
            tally(0, soldiers.size());
            after(50, () -> quarrel(1));
        }
        /** Both sides know the same words. */
        private void quarrel(int number) {
            Soldier one = soldiers.stream().filter(soldier -> soldier.lifted < 0).findFirst().orElse(null);
            if (one == null || number > INSULTS) return;
            shout(one, "insult_" + number);
            after(34, () -> voice(text(one.blue ? "purple" : "blue"), "insult_" + number));
            after(INSULT, () -> quarrel(number + 1));
        }
        @Override protected void tick() {
            for (int i = 0; i < soldiers.size(); i++) {
                Soldier soldier = soldiers.get(i);
                if (soldier.body == null) continue;
                if (soldier.lifted >= 0) { if (soldier.person && age() - soldier.lifted > LIFT * 2 && !settle(soldier)) soldier.body.teleport(facing(soldier)); }
                else if (soldiers.get(i ^ 1).lifted < 0 && (age() + i / 2 * 8 + i % 2 * BLOW / 2) % BLOW < 2) {
                    soldier.body.swingMainHand();
                    sound(spot(soldier.at), soldier.blue ? "item.shield.block" : "block.anvil.place", .35, 1.5 + .1 * (i / 2));
                }
            }
        }
        /** @return whether somebody stands at the rail and looks at the others */
        private boolean settle(Soldier soldier) {
            if (soldier.walk()) return false;
            double across = soldier.at.z() < CROWN.z() ? 0 : 180;
            if (soldier.yaw == across) return true;
            soldier.yaw = across;
            return false;
        }
        @Override protected void touch(Player who, Box box) {
            Soldier soldier = soldiers.get(box.number());
            unbox(box);
            soldier.lifted = age();
            Location at = spot(soldier.at);
            sound(at, "block.iron_trapdoor.open", 1, 1.3);
            tally((int) soldiers.stream().filter(other -> other.lifted >= 0).count(), soldiers.size());
            if (soldier.person) {
                int face = ++faces;
                soldier.goal = new V(soldier.at.x(), soldier.at.y(), soldier.at.z() < CROWN.z() ? -317.3 : -309.7);
                after(LIFT, () -> { shout(soldier, "face_" + face); sound(at, "entity.villager.ambient", .8, soldier.blue ? 1.1 : .8); over(); });
                return;
            }
            soldier.body.setInvisible(true);
            say("empty");
            sound(at, "entity.breeze.idle_ground", 1, .6);
            after(LIFT, () -> {
                dismiss(soldier.body);
                soldier.body = null;
                sound(at, "item.armor.equip_chain", 1, .6);
                foe(soldier.blue ? "faceless_soldier_blue" : "faceless_soldier_purple", at);
                over();
            });
        }
        private boolean known() { return soldiers.stream().allMatch(soldier -> soldier.lifted >= 0 && (soldier.person || soldier.body == null)); }
        private void over() { if (known() && foes().isEmpty()) after(50, () -> { if (foes().isEmpty()) next(); }); }
        @Override protected void cleared() { over(); }
        @Override protected Location goal(Player who) {
            Location here = who.getLocation();
            return foes().isEmpty() ? soldiers.stream().filter(soldier -> soldier.lifted < 0).map(soldier -> spot(soldier.at)).min(Comparator.comparingDouble(here::distanceSquared)).orElse(null) : null;
        }
    }

    /** Three of each colour, back to back, with room for you between them. */
    private void gather() {
        if (!line.isEmpty()) return;
        for (boolean blue : new boolean[]{true, false}) for (int i = 0; i < LINE.length; i++) {
            double x = blue ? EAST : WEST, z = LINE[i];
            int number = i;
            Soldier soldier = new Soldier(blue, true, new V(blue ? 106.8 : 96.2, 75, z < CROWN.z() ? -317.3 : -309.7), 0);
            soldier.lifted = 0;
            soldier.goal = new V(x, deck(x), z);
            soldier.body = actor(Mannequin.class, facing(soldier), body -> dress(body, blue, number));
            line.add(soldier);
        }
        live("wall", spot(CROWN), (age, canvas) -> BridgeVfx.wall(canvas, line, CROWN, BridgeVfx.guard(age() - raised, WARN)));
        every(2, this::march);
    }
    private void march() {
        for (Soldier soldier : line) {
            double out = soldier.blue ? -90 : 90;
            if (!soldier.walk()) { if (soldier.yaw == out) continue; soldier.yaw = out; }
            soldier.body.teleport(facing(soldier));
        }
    }

    private final class Middle extends Stage {
        private static final int WAVES = 2;
        private int sent;
        Middle() { super("middle"); }
        @Override protected void begin() {
            gather();
            tally(0, WAVES);
            after(70, this::send);
            after(150, this::volley);
        }
        private void send() {
            sent++;
            say("wave_" + sent);
            sound(stand(116.5, -313.5), "item.goat_horn.sound.2", 1, .8);
            sound(stand(86.5, -313.5), "item.goat_horn.sound.2", 1, .7);
            boolean came = !wave("east_" + sent, stand(116.5, -315.5), stand(117.5, -311.5)).isEmpty();
            came |= !wave("west_" + sent, stand(86.5, -311.5), stand(85.5, -315.5)).isEmpty();
            if (!came) progress();
        }
        /** Arrows over the whole deck, except where people hold their shields together. */
        private void volley() {
            raised = Bridge.this.age();
            hint("volley");
            sound(spot(CROWN), "item.shield.block", 1, .6);
            sound(spot(CROWN), "entity.arrow.shoot", 1, .5);
            shelter(new Shape.Lane(new V(WEST, CROWN.y(), CROWN.z()), new V(1, 0, 0), EAST - WEST, WIDE - .4), WARN, ARROWS);
            for (int side = -1; side <= 1; side += 2) {
                double from = side < 0 ? WEST : EAST;
                blow(new Shape.Lane(new V(from, CROWN.y(), CROWN.z()), new V(side, 0, 0), RANGE, WIDE), WARN, 1.2, ARROWS, player -> {});
                flash("volley", spot(new V(from + side * RANGE / 2, CROWN.y(), CROWN.z())), new BridgeVfx.Volley(WARN, RANGE, WIDE, 28, side));
            }
            flash("roof", spot(CROWN), new BridgeVfx.Volley(WARN, EAST - WEST, WIDE - 1, 14, 0));
            after(WARN, () -> { sound(spot(CROWN), "item.shield.block", 1, .8); sound(spot(CROWN), "entity.arrow.hit", 1, .7); });
            after(VOLLEY, this::volley);
        }
        @Override protected void cleared() {
            if (sent == 0) return;
            tally(sent, WAVES);
            int now = sent;
            after(50, () -> { if (now != sent || !foes().isEmpty()) return; if (sent < WAVES) send(); else next(); });
        }
        @Override protected Location goal(Player who) { return foes().isEmpty() || Bridge.this.age() - raised < WARN ? spot(CROWN) : null; }
    }

    private final class Banner extends Stage {
        private Mob bearer;
        private boolean came;
        /** Age at which the wind last turned, and where it blows since. */
        private int turned = -100;
        private boolean south = true;
        Banner() { super("banner"); }
        @Override protected void begin() {
            gather();
            tally(0, 1);
            sound(stand(116.5, -313.5), "item.goat_horn.sound.6", 1, .6);
            after(30, () -> {
                came = true;
                var all = wave("standard", stand(114.5, -313.5), stand(88.5, -315), stand(113.5, -311));
                if (all.isEmpty()) return;
                bearer = all.getFirst();
                live("banner", spot(CROWN), (age, canvas) -> {
                    if (bearer.isValid()) { Location at = bearer.getLocation(); BridgeVfx.standard(canvas, new V(at.getX(), at.getY(), at.getZ()).sub(CROWN), south, age() - turned, age); }
                });
                after(80, this::wind);
            });
        }
        /** The wind turns, and with it the side he is on. */
        private void wind() {
            if (!bearer.isValid() || !foes().contains(bearer)) return;
            south = !south;
            turned = age();
            Location from = bearer.getLocation();
            Player near = nearest(from);
            if (near != null && near.getLocation().distance(from) < GUST) {
                V at = new V(from.getX(), deck(from.getX()), from.getZ()), way = new V(near.getLocation().getX() - at.x(), 0, near.getLocation().getZ() - at.z());
                if (way.length() < .3) way = new V(0, 0, south ? 1 : -1);
                sound(from, "entity.breeze.inhale", 1, .7);
                blow(new Shape.Lane(at, way, GUST, 3.4), 26, .8, AIR, player -> plugin.getMonsterCombat().shove(player, from, 1.1, .35));
                flash("gust", spot(at), new Vector(way.x(), 0, way.z()), new BridgeVfx.Gust(26, GUST));
                hint(south ? "wind_south" : "wind_north");
            }
            after(WIND, this::wind);
        }
        @Override protected void cleared() {
            if (!came) return;
            tally(1, 1);
            say("fallen");
            for (Soldier soldier : line) if (soldier.at.z() < -313 && soldier.at.z() > -314) soldier.goal = CROWN.add(new V(soldier.blue ? 1.3 : -1.3, 0, 0));
            after(PLANT, () -> {
                flash("planted", spot(CROWN), new BridgeVfx.Planted());
                sound(spot(CROWN), "item.goat_horn.sound.0", .8, 1);
                next();
            });
        }
    }
}
