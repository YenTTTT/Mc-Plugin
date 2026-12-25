package com.customrpg.worldevent.kinds;

import com.customrpg.mobs.combat.*;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.worldevent.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.util.*;
import org.bukkit.util.Vector;
import org.joml.*;

import java.lang.Math;
import java.util.*;

/**
 * A star crosses the whole sky and strikes the land. What lived in it climbs out in three waves, then the one who holds
 * its heart gets up. He cannot be hurt until people stand on the crystals that feed him.
 */
public final class Meteor extends WorldEvent {
    private static final double FAR = 440, HIGH = 290, SHOWN = 44, REACH = 2.6, DEEP = 3;
    private static final int WAVES = 3;
    private static final Theme THEME = new Theme(0x8E7BFF, 0xFFFFFF, "crying_obsidian");
    private static final String[] BODY = {"magma_block", "crying_obsidian", "shroomlight", "magma_block", "netherrack"};
    /** The star as one player sees it: near the eye in the right direction, so that it can be seen from the other end of the map. */
    private record Sight(Location anchor, List<BlockDisplay> parts) {}
    private final Map<UUID, Sight> sights = new HashMap<>();
    private final Anchor crater = new Anchor(VisualStage.v(site().at())), heart = new Anchor(VisualStage.v(site().at()));
    private final Vector from;
    private final int fall;
    private final List<Feed> feeds = new ArrayList<>();
    private record Feed(Location at, Anchor anchor) {}
    private Location ground;
    private LivingEntity guardian;
    private int age, wave, rest = 4;
    private boolean landed, again;

    public Meteor(Start start) {
        super(start);
        double angle = random.nextDouble(Math.PI * 2);
        from = new Vector(Math.sin(angle) * FAR, HIGH, Math.cos(angle) * FAR);
        fall = Math.clamp(spec.number("fall-seconds", 22), 5, 60) * 20;
    }
    private Vector path(int tick) { return from.clone().multiply(1 - Math.min(1, tick / (double) fall)); }

    // ---- the sky

    @Override protected void tick() {
        age++;
        if (landed) { if (guardian != null && guardian.isValid()) heart.move(VisualStage.v(guardian.getLocation())); return; }
        if (age % 2 == 0) for (Player player : site().world().getPlayers()) see(player);
        if (age % 40 == 1) for (Player player : site().world().getPlayers())
            player.playSound(player.getLocation(), "item.elytra.flying", SoundCategory.AMBIENT, (float) (.1 + .4 * age / fall), .5f);
        if (age == fall - MeteorVfx.FALL && loaded()) show("fall", floor(), from.clone().multiply(-1).setY(0), new MeteorVfx.Fall());
        if (age >= fall) land();
    }
    private void see(Player player) {
        Location star = site().at().add(path(age)), eye = player.getEyeLocation();
        Sight sight = sights.get(player.getUniqueId());
        // The last thirty blocks belong to the close-up.
        boolean close = age >= fall - MeteorVfx.FALL && flat(player.getLocation(), site().at()) < 70 && loaded();
        if (close || sight != null && (!sight.anchor.getWorld().equals(eye.getWorld()) || sight.anchor.distanceSquared(eye) > 48 * 48)) { forget(player); sight = null; }
        if (close) return;
        if (sight == null) {
            List<BlockDisplay> parts = new ArrayList<>();
            for (String block : BODY) { BlockDisplay part = sight(player, eye, block); if (part != null) parts.add(part); }
            sights.put(player.getUniqueId(), sight = new Sight(eye, parts));
        }
        Vector way = star.toVector().subtract(eye.toVector());
        double distance = way.length(), drawn = Math.min(SHOWN, distance), size = 5.5 * drawn / distance * Math.clamp(distance / 150, 1, 2.6);
        Vector at = way.multiply(drawn / distance).add(eye.toVector()).subtract(sight.anchor.toVector()), back = from.clone().normalize();
        for (int i = 0; i < sight.parts.size(); i++) {
            boolean tail = i >= 2;
            double wide = size * (tail ? .85 - .2 * (i - 2) : 1), length = tail ? size * (3 + 3.2 * (i - 2)) : size;
            Quaternionf turn = tail ? new Quaternionf().rotationTo(new Vector3f(0, 0, 1), back.toVector3f()) : new Quaternionf().rotateXYZ(age * .05f + i * .8f, age * .07f, i * .8f);
            Vector3f middle = at.clone().add(back.clone().multiply(tail ? length / 2 : 0)).toVector3f().sub(new Vector3f((float) wide / 2, (float) wide / 2, (float) length / 2).rotate(turn));
            BlockDisplay part = sight.parts.get(i);
            part.setInterpolationDelay(0);
            part.setTransformation(new Transformation(middle, turn, new Vector3f((float) wide, (float) wide, (float) length), new Quaternionf()));
        }
    }
    private void forget(Player player) {
        Sight sight = sights.remove(player.getUniqueId());
        if (sight != null) sight.parts.forEach(this::dismiss);
    }
    @Override protected void left(Player player) { forget(player); }
    private boolean loaded() { return site().world().isChunkLoaded(site().at().getBlockX() >> 4, site().at().getBlockZ() >> 4); }
    private Location floor() {
        if (ground == null) { Location found = Ground.near(site().at(), 14); if (found == null) return site().at(); ground = found; }
        return ground.clone();
    }

    private void land() {
        landed = true;
        for (Player player : site().world().getPlayers()) {
            forget(player);
            double distance = flat(player.getLocation(), site().at());
            if (distance > 40) later((int) Math.min(50, distance / 12), () -> player.playSound(player.getLocation(), "entity.generic.explode", SoundCategory.AMBIENT, (float) Math.max(.15, .9 - distance / 900), .5f));
        }
        if (loaded()) struck();
    }
    private void struck() {
        Location at = floor();
        crater.move(VisualStage.v(at));
        crater.value = 1;
        show("impact", at, new Vector(0, 0, 1), new MeteorVfx.Impact());
        keep("crater", site().at(), new Vector(0, 0, 1), fresh -> new MeteorVfx.Crater(crater, fresh));
        // Nobody is hurt by the sky itself: whoever stood there is only thrown back.
        for (Player player : near(at, 9)) plugin.getMonsterCombat().shove(player, at, 1.1, .5);
        tell(spec.line("landed"));
    }

    // ---- the ground

    @Override protected Location place() { return ground == null ? site().at() : ground; }
    @Override protected double arrive() { return landed ? 48 : -1; }
    @Override protected void begin() { if (crater.value == 0) struck(); }
    @Override protected void second(int second) {
        crater.value = Math.max(.2, 1 - second / 150.0);
        if (guardian != null) { fight(); return; }
        if (foes() > 0) { revealLast(); return; }
        if (--rest > 0) return;
        rest = 4;
        if (wave == WAVES) { awake(); return; }
        crater.phase = ++wave;
        int crowd = crowd();
        List<String> kinds = new ArrayList<>(Collections.nCopies(wave == 2 ? crowd : 3 + crowd, "meteor_parasite"));
        if (wave >= 2) kinds.addAll(Collections.nCopies(1 + crowd, "astral_crawler"));
        if (wave == 3) { kinds.add("meteor_elite"); kinds.addAll(Collections.nCopies((1 + crowd) / 2, "fallen_guardian")); }
        wave(kinds.subList(0, Math.min(16, kinds.size())), floor(), MeteorVfx.Crater.RIM + 1, 11, MeteorVfx.Crawl.WIND, at -> show("crawl", at, new Vector(0, 0, 1), new MeteorVfx.Crawl()));
        sound(floor(), "block.heavy_core.break", 1.2f, .5f);
    }
    private void awake() {
        crater.phase = 4;
        title("隕核守護者", spec.line("core"), 64);
        sound(floor(), "block.end_portal.spawn", .7f, .6f);
        guardian = foe("meteor_core_guardian", floor(), level(), 30);
        if (guardian == null) { finish(true); return; }
        feed();
    }
    /** Two to four crystals around the crater; people stand on them, alone one after the other. */
    private void feed() {
        int count = Math.clamp(1 + crowd(), 2, 4);
        double turn = random.nextDouble(Math.PI);
        for (int i = 0; i < count; i++) {
            double angle = turn + i * Math.PI * 2 / count;
            Location at = Ground.near(floor().add(Math.sin(angle) * 11, 0, Math.cos(angle) * 11), 6);
            if (at == null) continue;
            Feed feed = new Feed(at, new Anchor(VisualStage.v(at)));
            feeds.add(feed);
            show("feeder", at, new Vector(0, 0, 1), new MeteorVfx.Feeder(feed.anchor, heart, 2400));
            circle(feed);
        }
        tell("有幾顆水晶在餵他。站上去，把它們壓回土裡。");
    }
    private void circle(Feed feed) {
        if (stage() == null || feed.anchor.ended() || !running()) return;
        plugin.getMonsterCombat().warn(id, feed.at.getWorld(), new Shape.Circle(VisualStage.v(feed.at), REACH), 100, THEME, Danger.Tone.SOAK);
        later(104, () -> circle(feed));
    }
    private void fight() {
        if (!guardian.isValid()) return;
        for (Feed feed : List.copyOf(feeds)) {
            var people = near(feed.at, REACH);
            people.forEach(player -> contribution.add(player.getUniqueId(), 1));
            feed.anchor.value = Math.clamp(feed.anchor.value + (people.isEmpty() ? -.1 : 1 / DEEP), 0, 1);
            if (!people.isEmpty()) sound(feed.at, "block.amethyst_block.resonate", 1, (float) (.7 + .6 * feed.anchor.value));
            if (feed.anchor.value < 1) continue;
            feed.anchor.end();
            feeds.remove(feed);
            sound(feed.at, "block.amethyst_cluster.break", 1, .6f);
            if (feeds.isEmpty()) tell("光斷了。現在他只是一個很大的人。");
        }
        // At half of his strength he calls for the light once more.
        if (!again && feeds.isEmpty() && com.customrpg.managers.MobManager.getVirtualCurrentHP(guardian) < com.customrpg.managers.MobManager.getVirtualMaxHP(guardian) * .45) { again = true; feed(); }
    }
    @Override protected boolean shielded(Entity foe) { return foe == guardian && !feeds.isEmpty(); }
    @Override protected void slain(MobSlainEvent event) {
        credit(event);
        if (event.mob() == guardian) finish(true);
    }
    @Override protected void decided(boolean won) {
        feeds.forEach(feed -> feed.anchor.end());
        crater.value = won ? 0 : .6;
        if (won) sound(floor(), "block.beacon.deactivate", 1.2f, .5f);
        later(linger() * 20 - 50, crater::end);
    }
    @Override protected int linger() { return 14; }
    @Override protected void cleanUp() { sights.clear(); }

    @Override protected Component goal(Player player) {
        String text = guardian == null ? wave == 0 ? "離坑遠一點" : "第 " + wave + "/" + WAVES + " 波，剩 " + foes() : feeds.isEmpty() ? "打倒隕核守護者" : "踩住水晶，還有 " + feeds.size() + " 顆";
        return Component.text(text, NamedTextColor.WHITE);
    }
}
