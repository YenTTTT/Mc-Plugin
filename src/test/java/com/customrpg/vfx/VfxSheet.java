package com.customrpg.vfx;

import com.customrpg.vfx.BlockShapes.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * Draws effects without a game client: real block models and item sprites, a ground, and figures for scale.
 * It shows shape, size, timing and colour. It does not show the client's interpolation, lighting or exact
 * particle sprites.
 */
public final class VfxSheet {
    /** A box person standing on its feet. Angles in radians; a positive pitch looks down. */
    public record Figure(V feet, double width, double height, double yaw, double pitch, int rgb) {
        public Figure(V feet, double width, double height, double yaw, int rgb) { this(feet, width, height, yaw, 0, rgb); }
        V sight() { return Quat.axis(V.UP, yaw).rotate(new V(0, -Math.sin(pitch), Math.cos(pitch))); }
        V eyes() { return feet.add(new V(0, height * .9, 0)); }
    }
    public record Body(Look look, V at, V scale, Quat rotation) {}
    public record Mote(V at, int argb, double size) {}
    public record Frame(int age, List<Body> bodies, List<Mote> motes, List<Figure> figures) {}

    /** Receives what a real client would, and remembers it. */
    public static final class Recorder implements Transport {
        private final class Live implements Model {
            Look look; V at, scale; Quat rotation;
            Live(Look look, V at, V scale, Quat rotation) { update(look, at, scale, rotation, 0); }
            public void update(Look look, V at, V scale, Quat rotation, int ticks) { String strange = com.customrpg.testing.VanillaNames.unknown(look); if (strange != null) unknown.add(strange); this.look = look; this.at = at; this.scale = scale; this.rotation = rotation; }
            public void remove() { live.remove(this); }
        }
        private record Flying(Paint paint, V at, int born) {}
        private final Set<Live> live = Collections.newSetFromMap(new LinkedHashMap<>());
        private final List<Flying> flying = new ArrayList<>();
        public final List<String> failures = new ArrayList<>(), sounds = new ArrayList<>();
        /** Sounds, blocks and items the game does not know. */
        public final Set<String> unknown = new TreeSet<>();
        private final UUID viewer = UUID.randomUUID();
        private int age;
        public int shakes;
        public boolean valid(Pose pose) { return true; }
        public List<Viewer> viewers(Pose pose, Mode mode, double distance) { return List.of(new Viewer(viewer, pose.world(), pose.origin(), Quality.HIGH)); }
        public boolean particle(UUID viewer, UUID world, V at, Paint paint) { flying.add(new Flying(paint, at, age)); return true; }
        public boolean sound(UUID viewer, UUID world, V at, String sound, float volume, float pitch) { sounds.add(age + " " + sound); if (!com.customrpg.testing.VanillaNames.sounds().contains(sound)) unknown.add("sound " + sound); return true; }
        public void failed(String id, RuntimeException error) { failures.add(id + " at " + age + ": " + error + (error.getStackTrace().length > 0 ? " @ " + Arrays.stream(error.getStackTrace()).filter(e -> e.getClassName().contains("series")).findFirst().orElse(error.getStackTrace()[0]) : "")); }
        public Model model(Pose pose, Mode mode, V anchor, Look look, V at, V scale, Quat rotation) { Live made = new Live(look, at, scale, rotation); live.add(made); return made; }
        public void shake(UUID viewer, UUID world, float yaw) { shakes++; }
        public int models() { return live.size(); }
        /** Call once after every runtime tick. */
        public Frame capture(List<Figure> figures) {
            List<Mote> motes = new ArrayList<>();
            for (Iterator<Flying> iterator = flying.iterator(); iterator.hasNext(); ) {
                Flying mote = iterator.next();
                int t = age - mote.born; Style style = style(mote.paint);
                int life = mote.paint.kind() == ParticleKind.TRAIL ? Math.max(1, (int) (mote.paint.speed() * 100)) : style.life;
                if (t >= life) { iterator.remove(); continue; }
                double drag = mote.paint.kind() == ParticleKind.TRAIL ? t / (double) life : mote.paint.speed() * (1 - Math.pow(.92, t)) / .08, done = t / (double) life;
                V at = mote.at.add(mote.paint.direction().mul(drag)).add(new V(0, style.rise * t - style.fall * t * t, 0));
                int rgb = mote.paint.kind() == ParticleKind.TRANSITION ? mix(mote.paint.color(), mote.paint.endColor(), done) : style.rgb;
                motes.add(new Mote(at, (int) (235 * (1 - done * .6)) << 24 | rgb & 0xFFFFFF, style.size * (1 - done * .5)));
            }
            return new Frame(age++, live.stream().map(m -> new Body(m.look, m.at, m.scale, m.rotation)).toList(), motes, figures);
        }
    }
    private record Style(int rgb, double size, int life, double rise, double fall) {}
    private static int mix(int a, int b, double t) {
        int r = 0;
        for (int shift = 0; shift < 24; shift += 8) r |= (int) ((a >> shift & 255) * (1 - t) + (b >> shift & 255) * t) << shift;
        return r;
    }
    private static Style style(Paint paint) {
        return switch (paint.kind()) {
            case DUST, TRANSITION -> new Style(paint.color(), .15 * paint.size(), 10, 0, 0);
            case TRAIL -> new Style(paint.color(), .12, 10, 0, 0);
            case SPELL, DRAGON, LEAF -> new Style(paint.color(), .2, 14, 0, 0);
            case FLASH -> new Style(paint.color(), 3.2, 2, 0, 0);
            case FLAME -> new Style(0xFFB347, .2, 12, 0, 0);
            case SMALL_FLAME -> new Style(0xFFB347, .11, 10, 0, 0);
            case SOUL_FLAME -> new Style(0x4FE3EE, .2, 12, 0, 0);
            case COPPER_FLAME -> new Style(0x5FE08A, .2, 12, 0, 0);
            case LAVA -> new Style(0xFF7A1E, .15, 14, .12, .012);
            case SMOKE -> new Style(0x2E2E2E, .16, 14, .02, 0);
            case LARGE_SMOKE -> new Style(0x333333, .42, 16, .03, 0);
            case WHITE_SMOKE, POOF, CLOUD, DUST_PLUME -> new Style(0xE8E8E8, .35, 12, .01, 0);
            case MIST -> new Style(0xD4DADA, 1.05, 105, .0015, 0);
            case ASH -> new Style(0x4A4A4A, .08, 20, 0, 0);
            case WHITE_ASH, SNOWFLAKE -> new Style(0xF2FAFF, .13, 16, 0, .001);
            case SOUL, SCULK_SOUL -> new Style(0x5CE0D8, .28, 16, .03, 0);
            case ELECTRIC -> new Style(0xA8E4FF, .13, 5, 0, 0);
            case WITCH, PORTAL, REVERSE_PORTAL -> new Style(0xB04BE0, .14, 14, .01, 0);
            case ENCHANT -> new Style(0xD9C8FF, .12, 14, 0, 0);
            case GLOW, GLOW_INK -> new Style(0x7FF0DC, .14, 14, 0, 0);
            case INK -> new Style(0x101018, .25, 14, 0, 0);
            case WAX_ON, TOTEM -> new Style(0xFFD94A, .16, 14, 0, .002);
            case WAX_OFF -> new Style(0xD8FFF4, .16, 12, 0, 0);
            case CHERRY -> new Style(0xFFB7D8, .14, 24, 0, .002);
            case PALE_LEAF -> new Style(0xD6DAD2, .14, 24, 0, .002);
            case CRIMSON_SPORE, DAMAGE -> new Style(0xC01830, .14, 14, 0, .001);
            case WARPED_SPORE -> new Style(0x18A0A0, .1, 18, 0, 0);
            case FIREFLY -> new Style(0xE6FF7A, .12, 18, .01, 0);
            case SWEEP -> new Style(0xF4F4F4, 1.0, 4, 0, 0);
            case EXPLOSION, SONIC -> new Style(paint.kind() == ParticleKind.SONIC ? 0x49D6D6 : 0xEFEFEF, 1.3, 6, 0, 0);
            case GUST, SMALL_GUST -> new Style(0xDDEBFA, paint.kind() == ParticleKind.GUST ? 1.2 : .5, 6, 0, 0);
            case CRIT, DIRECTIONAL_SPARK -> new Style(0xFFF2C0, .13, 9, 0, .004);
            case MAGIC_CRIT -> new Style(0x7FE8FF, .13, 9, 0, .004);
            case NOTE -> new Style(0x4FD04F, .22, 12, .04, 0);
            case HEART -> new Style(0xFF3B4E, .24, 14, .03, 0);
            case GROWTH -> new Style(0x55DD55, .13, 14, 0, 0);
            case BUBBLE, SPLASH -> new Style(0x7FB8FF, .1, 10, .02, .004);
            case FIREWORK, END_ROD -> new Style(0xFFFFFF, .14, 16, 0, 0);
            case ICE_BLOCK -> new Style(0x9CC4FF, .14, 14, .06, .012);
            case STONE_BLOCK -> new Style(0x808080, .14, 14, .06, .012);
            default -> new Style(paint.kind().textured() ? hash(paint.material()) : 0xFFFFFF, .14, 14, 0, paint.kind().textured() ? .008 : 0);
        };
    }
    private static int hash(String name) {
        if (shapes != null) { var faces = shapes.block(name); if (!faces.isEmpty()) { long r = 0, g = 0, b = 0; int n = 0; for (int p : faces.getFirst().texture().argb()) if (p >>> 24 > 100) { r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255; n++; } if (n > 0) return (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n); } }
        return 0x606060 + (name.hashCode() & 0x1F1F1F);
    }

    private static BlockShapes shapes;
    /** The unpacked data folder of minecraft-assets, from -Dvfx.textures. */
    static synchronized BlockShapes shapes() {
        if (shapes == null) {
            String folder = System.getProperty("vfx.textures", "");
            if (folder.isBlank()) throw new IllegalStateException("Give the unpacked minecraft-assets version folder with -Dvfx.textures=...");
            shapes = new BlockShapes(Path.of(folder));
        }
        return shapes;
    }

    /** Block states and textures the previews could not find; most are typing mistakes. */
    public static Set<String> unknownShapes() { return shapes == null ? Set.of() : shapes.unknown; }

    /** What somebody sees who looks from a place into a direction, with the field of view the game starts with. */
    public static BufferedImage look(Frame frame, V eye, V forward, double groundY, int w, int h) { return new Raster(w, h, Camera.at(eye, forward, w, h), groundY).draw(frame); }
    /** Through the eyes of the first figure, the caster. As in the game, its own body is not drawn. */
    private static BufferedImage look(Frame frame, double groundY, int w, int h) {
        Figure who = frame.figures.getFirst();
        return look(new Frame(frame.age, frame.bodies, frame.motes, frame.figures.subList(1, frame.figures.size())), who.eyes(), who.sight(), groundY, w, h);
    }

    /** How much of the caster's picture is hidden by what is closer to their eyes than a distance: of the whole picture, and of its middle, where the crosshair and the enemy are. */
    public static double[] hidden(Frame frame, double groundY, double near) {
        int w = 96, h = 54; Figure who = frame.figures.getFirst(); V eye = who.eyes(), sight = who.sight();
        List<Body> close = frame.bodies.stream().filter(body -> distance(body, eye) < near).toList();
        List<Mote> motes = frame.motes.stream().filter(mote -> mote.at.sub(eye).length() < near).toList();
        if (close.isEmpty() && motes.isEmpty()) return new double[2];
        BufferedImage with = look(new Frame(0, close, motes, List.of()), eye, sight, groundY, w, h), without = look(new Frame(0, List.of(), List.of(), List.of()), eye, sight, groundY, w, h);
        int all = 0, middle = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int a = with.getRGB(x, y), b = without.getRGB(x, y), changed = 0;
            for (int shift = 0; shift < 24; shift += 8) changed += Math.abs((a >> shift & 255) - (b >> shift & 255));
            if (changed < 45) continue;
            all++; if (x >= w / 3 && x < w * 2 / 3 && y >= h / 3 && y < h * 2 / 3) middle++;
        }
        return new double[]{all / (double) (w * h), middle / (w * h / 9.0)};
    }
    private static double distance(Body body, V eye) {
        Quat q = body.rotation; V local = new Quat(-q.x(), -q.y(), -q.z(), q.w()).rotate(eye.sub(body.at)), half = body.scale.mul(.5);
        V on = new V(Math.clamp(local.x(), -Math.abs(half.x()), Math.abs(half.x())), Math.clamp(local.y(), -Math.abs(half.y()), Math.abs(half.y())), Math.clamp(local.z(), -Math.abs(half.z()), Math.abs(half.z())));
        return local.sub(on).length();
    }

    /** Renders chosen frames in a grid. The camera stands behind the right shoulder of the caster, or where view says; "eye" is what the caster sees. */
    public static void write(Path file, String title, List<Frame> all, int[] wanted, String view, double groundY) throws IOException {
        List<Frame> frames = new ArrayList<>();
        if (wanted != null && wanted.length > 0) { for (int age : wanted) if (age >= 0 && age < all.size()) frames.add(all.get(age)); }
        else {
            List<Frame> full = all.stream().filter(f -> !f.bodies.isEmpty() || !f.motes.isEmpty()).toList();
            int count = Math.min(12, full.size());
            for (int i = 0; i < count; i++) frames.add(full.get(count == 1 ? 0 : (int) Math.round(i * (full.size() - 1) / (double) (count - 1) * .97)));
        }
        if (frames.isEmpty()) throw new IllegalArgumentException(title + " draws nothing");
        int columns = frames.size() <= 1 ? 1 : frames.size() <= 4 ? 2 : frames.size() <= 6 ? 3 : 4, rows = (frames.size() + columns - 1) / columns;
        int w = 1640 / columns, h = w * 3 / 4;
        BufferedImage sheet = new BufferedImage(w * columns, h * rows, BufferedImage.TYPE_INT_RGB);
        boolean eye = "eye".equals(view);
        Camera camera = eye ? null : Camera.fit(all, view, groundY);
        Graphics2D pen = sheet.createGraphics();
        pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        for (int i = 0; i < frames.size(); i++) {
            Frame frame = frames.get(i);
            BufferedImage cell = eye ? look(frame, groundY, w, h) : new Raster(w, h, camera, groundY).draw(frame);
            int x = i % columns * w, y = i / columns * h;
            pen.drawImage(cell, x, y, null);
            pen.setColor(Color.BLACK); pen.drawRect(x, y, w - 1, h - 1);
            String label = (i == 0 ? title + "  " : "") + "t=" + frame.age + "  models " + frame.bodies.size() + "  motes " + frame.motes.size();
            pen.drawString(label, x + 9, y + 19); pen.setColor(Color.WHITE); pen.drawString(label, x + 8, y + 18);
        }
        pen.dispose();
        Files.createDirectories(file.toAbsolutePath().getParent());
        ImageIO.write(sheet, "png", file.toFile());
    }

    private record Camera(V eye, V right, V up, V forward, double zoom) {
        private static final double HALF_FIELD = Math.tan(Math.toRadians(35));
        static Camera at(V eye, V forward, int w, int h) {
            V ahead = forward.unit(), right = ahead.cross(V.UP).unit();
            return new Camera(eye, right, right.cross(ahead).unit(), ahead, h / (w * HALF_FIELD));
        }
        static Camera fit(List<Frame> frames, String view, double groundY) {
            List<V> points = new ArrayList<>();
            for (Frame frame : frames) {
                for (Body body : frame.bodies) { double r = Math.min(3, body.scale.length() / 2); points.add(body.at.add(new V(0, r * .5, 0))); points.add(body.at.sub(new V(0, r * .5, 0))); points.add(body.at.add(new V(r * .5, 0, 0))); points.add(body.at.sub(new V(0, 0, r * .5))); }
                for (int i = 0; i < frame.motes.size(); i += 6) points.add(frame.motes.get(i).at);
                for (Figure figure : frame.figures) { points.add(figure.feet); points.add(figure.feet.add(new V(0, figure.height, 0))); }
            }
            V middle = new V(median(points, 0), Math.max(groundY + 1, median(points, 1)), median(points, 2));
            V forward = (switch (view == null ? "" : view) {
                case "top" -> new V(0, -1, .12); case "side" -> new V(-1, -.25, 0); case "front" -> new V(.35, -.3, -1); case "back" -> new V(0, -.3, 1);
                default -> new V(.62, -.42, .8); // from behind the caster's right shoulder; +x is the caster's left
            }).unit();
            V right = forward.cross(V.UP).unit(), up = right.cross(forward).unit();
            double far = 4;
            List<Double> needed = new ArrayList<>();
            for (V point : points) { V d = point.sub(middle); needed.add(Math.max(Math.abs(d.dot(right)) / .62, Math.abs(d.dot(up)) / .46) - d.dot(forward)); }
            Collections.sort(needed);
            if (!needed.isEmpty()) far = Math.clamp(needed.get((int) (needed.size() * .985)), 4.5, 60);
            return new Camera(middle.sub(forward.mul(far)), right, up, forward, 1 / .66);
        }
        private static double median(List<V> points, int axis) {
            double[] values = points.stream().mapToDouble(p -> axis == 0 ? p.x() : axis == 1 ? p.y() : p.z()).sorted().toArray();
            return values.length == 0 ? 0 : (values[(int) (values.length * .03)] + values[(int) (values.length * .97)]) / 2;
        }
        V see(V world) { V d = world.sub(eye); return new V(d.dot(right), d.dot(up), d.dot(forward)); }
    }
    private static final class Raster {
        private record Quad(V[] corners, double[][] uv, Texture texture, int tint, double light, double depth) {}
        private final int w, h; private final Camera camera; private final int[] color; private final double[] depth; private final double groundY;
        private final List<Quad> solid = new ArrayList<>(), soft = new ArrayList<>();
        Raster(int w, int h, Camera camera, double groundY) { this.w = w; this.h = h; this.camera = camera; this.groundY = groundY; color = new int[w * h]; depth = new double[w * h]; }
        BufferedImage draw(Frame frame) {
            ground();
            for (Figure figure : frame.figures) person(figure);
            for (Body body : frame.bodies) body(body);
            for (Mote mote : frame.motes) mote(mote);
            solid.forEach(quad -> fill(quad, false));
            soft.sort(Comparator.comparingDouble(Quad::depth).reversed());
            soft.forEach(quad -> fill(quad, true));
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            image.setRGB(0, 0, w, h, color, 0, w);
            return image;
        }
        private void ground() {
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                double sx = (x + .5 - w / 2.0) / (w / 2.0) / camera.zoom, sy = -(y + .5 - h / 2.0) / (w / 2.0) / camera.zoom;
                V ray = camera.forward.add(camera.right.mul(sx)).add(camera.up.mul(sy));
                int i = y * w + x;
                double t = ray.y() < -1e-4 ? (groundY - camera.eye.y()) / ray.y() : -1;
                depth[i] = t > 0 ? t : 1e9;
                if (t <= 0) { color[i] = mix(0x2B3140, 0x141824, Math.clamp(sy * 1.4, 0, 1)); continue; }
                V at = camera.eye.add(ray.mul(t));
                boolean check = (Math.floorMod((int) Math.floor(at.x()), 2) ^ Math.floorMod((int) Math.floor(at.z()), 2)) == 0;
                color[i] = mix(check ? 0x3E4A3A : 0x37422F, 0x2B3140, Math.clamp((t - 18) / 50, 0, 1));
            }
        }
        private void person(Figure f) {
            Quat turn = Quat.axis(V.UP, f.yaw); double s = f.height / 1.8;
            part(f, turn, new V(.12 * s, .375 * s, 0), new V(.23 * s, .75 * s, .23 * s), .8); part(f, turn, new V(-.12 * s, .375 * s, 0), new V(.23 * s, .75 * s, .23 * s), .7);
            part(f, turn, new V(0, 1.08 * s, 0), new V(.48 * s, .68 * s, .25 * s), 1); part(f, turn, new V(0, 1.62 * s, 0), new V(.42 * s, .42 * s, .42 * s), 1.15);
            part(f, turn, new V(.34 * s, 1.08 * s, 0), new V(.2 * s, .68 * s, .22 * s), .85); part(f, turn, new V(-.34 * s, 1.08 * s, 0), new V(.2 * s, .68 * s, .22 * s), .75);
        }
        private void part(Figure f, Quat turn, V at, V scale, double tone) {
            int rgb = 0; for (int shift = 0; shift < 24; shift += 8) rgb |= (int) Math.clamp((f.rgb >> shift & 255) * tone, 0, 255) << shift;
            faces(BlockShapes.solid(0xFF000000 | rgb), f.feet.add(turn.rotate(at)), scale, turn, true);
        }
        private void body(Body b) {
            switch (b.look.kind()) {
                case BLOCK -> faces(shapes().block(b.look.id()), b.at, b.scale, b.rotation, b.look.light() < 8);
                case ACTOR -> actor(b);
                case ITEM -> {
                    // A skull lies in the hand of the game's item model as a cube of half a block, a little below the middle.
                    if (b.look.id().endsWith("_skull") || b.look.id().endsWith("_head")) { box(b.look.id().startsWith("zombie") ? 0x5C8A4E : 0xC9C9C2, b.at.add(b.rotation.rotate(new V(0, -.25, 0).scale(b.scale))), b.scale.mul(.5), b.rotation); return; }
                    Texture sprite = shapes().item(b.look.id());
                    if (sprite == null) { faces(shapes().block(b.look.id()), b.at, b.scale.mul(.5), b.rotation, false); return; }
                    flat(b, sprite, .5, .5, .031, false); flat(b, sprite, .5, .5, -.031, false);
                }
                case GLYPH, RUNE -> {
                    Texture text = text(b.look.id(), b.look.color(), b.look.kind() == Look.Kind.RUNE);
                    flat(b, text, .5 * text.size() / text.height(), .5, 0, true);
                }
                case PANEL, SHEET -> flat(b, Texture.plain(b.look.color()), .5, .5, 0, b.look.kind() == Look.Kind.SHEET);
            }
        }
        private void box(int rgb, V at, V scale, Quat turn) { faces(BlockShapes.solid(0xFF000000 | rgb), at, scale, turn, true); }
        /** A figure of boxes with the size and the colours of the vanilla body, enough to judge where it stands and what it holds. */
        private void actor(Body b) {
            Costume wears = Costume.of(b.look.id()); boolean zombie = wears.zombie(), bow = wears.hand == org.bukkit.Material.BOW, aims = b.look.aims();
            double s = b.scale.y() * 1.95 / 32; // one pixel of the model
            V sight = b.rotation.rotate(V.FORWARD);
            Quat body = Quat.look(new V(sight.x(), 0, sight.z()).length() < 1e-6 ? V.FORWARD : new V(sight.x(), 0, sight.z())), head = b.rotation;
            int skin = zombie ? 0x5C8A4E : 0xC9C9C2, shirt = zombie ? 0x2E9C9C : 0xB4B4AC, legs = zombie ? 0x3B3E8C : 0xB4B4AC; double limb = zombie ? 4 : 2;
            for (int side = -1; side <= 1; side += 2) box(legs, b.at.add(body.rotate(new V(side * 2 * s, 6 * s, 0))), new V(limb, 12, limb).mul(s), body);
            box(shirt, b.at.add(body.rotate(new V(0, 18 * s, 0))), new V(8, 12, zombie ? 4 : 3).mul(s), body);
            if (wears.chest != null) box(metal(wears.chest), b.at.add(body.rotate(new V(0, 18.5 * s, 0))), new V(9.4, 11, 5.4).mul(s), body);
            V neck = b.at.add(new V(0, 24 * s, 0));
            box(skin, neck.add(head.rotate(new V(0, 4 * s, 0))), new V(8, 8, 8).mul(s), head);
            for (int side = -1; side <= 1; side += 2) box(0x15181A, neck.add(head.rotate(new V(side * 2 * s, 4 * s, 4 * s))), new V(2, 1.6, .4).mul(s), head);
            if (wears.head == org.bukkit.Material.CYAN_BANNER) {
                box(0x7A5A30, neck.add(head.rotate(new V(0, 10 * s, -5 * s))), new V(1, 24, 1).mul(s), head);
                box(0x169C9C, neck.add(head.rotate(new V(0, 6 * s, -6 * s))), new V(12, 26, .8).mul(s), head);
            } else if (wears.head != null) box(metal(wears.head), neck.add(head.rotate(new V(0, 6.6 * s, 0))), new V(9.6, 4.6, 9.6).mul(s), head);
            for (int side = -1; side <= 1; side += 2) {
                // Zombies always stretch their arms out; the rest does it when it aims.
                double angle = zombie ? aims ? 2.1 : 1.4 : aims ? Math.PI / 2 : .08;
                V arm = body.rotate(new V(0, -Math.cos(angle), Math.sin(angle))), shoulder = b.at.add(body.rotate(new V(side * (zombie ? 6 : 5) * s, 22 * s, 0))), hand = shoulder.add(arm.mul(10 * s));
                box(skin, shoulder.add(arm.mul(5 * s)), new V(limb, 12, limb).mul(s), Quat.stand(arm));
                org.bukkit.Material held = side < 0 ? wears.hand : wears.off;
                if (held == null) continue;
                if (held == org.bukkit.Material.SHIELD) { box(0x7A5A30, hand.add(body.rotate(new V(side * 2.5 * s, 0, 0))), new V(1, 20, 11).mul(s), body); continue; }
                V up = body.rotate(new V(0, Math.sin(angle), Math.cos(angle)));
                if (bow) { box(0x7A5A30, hand, new V(1, 20, 1.6).mul(s), Quat.stand(aims ? V.UP : arm.cross(body.rotate(new V(1, 0, 0))))); continue; }
                box(0x7A5A30, hand.add(up.mul(5 * s)), new V(1.2, 12, 1.2).mul(s), Quat.stand(up));
                box(metal(held), hand.add(up.mul(13 * s)), (held == org.bukkit.Material.MACE ? new V(6, 6, 6) : new V(1.2, 11, 3)).mul(s), Quat.stand(up));
            }
        }
        private static int metal(org.bukkit.Material made) {
            String name = made.name();
            return name.startsWith("NETHERITE") ? 0x3F3A3C : name.startsWith("CHAIN") ? 0x7F8486 : name.startsWith("STONE") ? 0x808080 : name.equals("MACE") ? 0x4C5058 : 0xD8D8D8;
        }
        /** A square in the local XY plane; u grows with x, v downward. */
        private void flat(Body b, Texture texture, double halfX, double halfY, double z, boolean oneSided) {
            V normal = b.rotation.rotate(V.FORWARD);
            if (oneSided && normal.dot(b.at.sub(camera.eye)) >= 0) return;
            V[] corners = {new V(-halfX, halfY, z), new V(-halfX, -halfY, z), new V(halfX, -halfY, z), new V(halfX, halfY, z)};
            for (int i = 0; i < 4; i++) corners[i] = b.at.add(b.rotation.rotate(corners[i].scale(b.scale)));
            quad(corners, new double[][]{{0, 0}, {0, 1}, {1, 1}, {1, 0}}, texture, 0xFFFFFF, 1);
        }
        private void faces(List<Face> faces, V at, V scale, Quat rotation, boolean dim) {
            for (Face face : faces) {
                V[] corners = new V[4];
                for (int i = 0; i < 4; i++) corners[i] = at.add(rotation.rotate(face.corners()[i].sub(new V(.5, .5, .5)).scale(scale)));
                V normal = corners[1].sub(corners[0]).cross(corners[2].sub(corners[1]));
                if (normal.length() < 1e-9) continue;
                normal = normal.unit();
                // Mirrored scales flip the outside of a face.
                if (scale.x() * scale.y() * scale.z() < 0) normal = normal.mul(-1);
                if (normal.dot(corners[0].sub(camera.eye)) >= 0) continue;
                double light = face.shaded() ? .62 + .26 * normal.y() + .12 * Math.abs(normal.z()) : 1;
                quad(corners, face.uv(), face.texture(), face.tint(), dim ? light * .9 : Math.min(1, light + .1));
            }
        }
        private void quad(V[] corners, double[][] uv, Texture texture, int tint, double light) {
            V middle = corners[0].add(corners[2]).mul(.5);
            (texture.translucent() ? soft : solid).add(new Quad(corners, uv, texture, tint, light, camera.see(middle).z()));
        }
        private void mote(Mote mote) {
            V seen = camera.see(mote.at);
            if (seen.z() < .1) return;
            double half = mote.size / 2;
            V[] corners = {mote.at.sub(camera.right.mul(half)).add(camera.up.mul(half)), mote.at.sub(camera.right.mul(half)).sub(camera.up.mul(half)),
                    mote.at.add(camera.right.mul(half)).sub(camera.up.mul(half)), mote.at.add(camera.right.mul(half)).add(camera.up.mul(half))};
            soft.add(new Quad(corners, new double[][]{{0, 0}, {0, 1}, {1, 1}, {1, 0}}, new Texture(8, 8, dot(mote.argb), true), 0xFFFFFF, 1, seen.z()));
        }
        private static int[] dot(int argb) {
            int[] pixels = new int[64];
            for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
                double d = Math.hypot(x - 3.5, y - 3.5) / 4;
                pixels[y * 8 + x] = d >= 1.05 ? 0 : (int) ((argb >>> 24) * Math.min(1, 1.5 - d * 1.2)) << 24 | argb & 0xFFFFFF;
            }
            return pixels;
        }
        private static Texture text(String text, int argb, boolean rune) {
            Font font = new Font(Font.SANS_SERIF, Font.BOLD, 34);
            var metrics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics().getFontMetrics(font);
            int width = Math.max(4, metrics.stringWidth(text));
            BufferedImage image = new BufferedImage(width, 44, BufferedImage.TYPE_INT_ARGB);
            Graphics2D pen = image.createGraphics();
            pen.setFont(font); pen.setColor(new Color(argb, true));
            if (!rune) pen.drawString(text, 0, 34);
            else {
                // The client draws the enchanting alphabet; strokes of the same weight stand in for it here.
                pen.setStroke(new BasicStroke(5));
                for (int i = 0; i < text.length(); i++) {
                    int x = i * width / text.length() + 3, s = width / text.length() - 6; Random random = new Random(text.charAt(i) * 77L);
                    for (int k = 0; k < 3; k++) pen.drawLine(x + random.nextInt(3) * s / 2, 8 + random.nextInt(3) * 14, x + random.nextInt(3) * s / 2, 8 + random.nextInt(3) * 14);
                }
            }
            pen.dispose();
            return Texture.of(image, false);
        }
        private void fill(Quad quad, boolean blend) {
            List<double[]> polygon = new ArrayList<>();
            for (int i = 0; i < 4; i++) { V s = camera.see(quad.corners[i]); polygon.add(new double[]{s.x(), s.y(), s.z(), quad.uv[i][0], quad.uv[i][1]}); }
            List<double[]> cut = new ArrayList<>();
            for (int i = 0; i < polygon.size(); i++) {
                double[] a = polygon.get(i), b = polygon.get((i + 1) % polygon.size()); double near = .08;
                if (a[2] >= near) cut.add(a);
                if (a[2] >= near != b[2] >= near) { double t = (near - a[2]) / (b[2] - a[2]); double[] m = new double[5]; for (int k = 0; k < 5; k++) m[k] = a[k] + (b[k] - a[k]) * t; cut.add(m); }
            }
            for (int i = 1; i + 1 < cut.size(); i++) triangle(quad, blend, cut.getFirst(), cut.get(i), cut.get(i + 1));
        }
        private void triangle(Quad quad, boolean blend, double[]... p) {
            double[] x = new double[3], y = new double[3], iz = new double[3];
            for (int i = 0; i < 3; i++) { iz[i] = 1 / p[i][2]; x[i] = w / 2.0 + p[i][0] * iz[i] * camera.zoom * w / 2; y[i] = h / 2.0 - p[i][1] * iz[i] * camera.zoom * w / 2; }
            double area = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0]);
            if (Math.abs(area) < 1e-9) return;
            int x0 = (int) Math.max(0, Math.floor(Math.min(x[0], Math.min(x[1], x[2])))), x1 = (int) Math.min(w - 1, Math.ceil(Math.max(x[0], Math.max(x[1], x[2]))));
            int y0 = (int) Math.max(0, Math.floor(Math.min(y[0], Math.min(y[1], y[2])))), y1 = (int) Math.min(h - 1, Math.ceil(Math.max(y[0], Math.max(y[1], y[2]))));
            Texture texture = quad.texture;
            for (int py = y0; py <= y1; py++) for (int px = x0; px <= x1; px++) {
                double cx = px + .5, cy = py + .5;
                double b1 = ((cx - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (cy - y[0])) / area, b2 = ((x[1] - x[0]) * (cy - y[0]) - (cx - x[0]) * (y[1] - y[0])) / area, b0 = 1 - b1 - b2;
                if (b0 < 0 || b1 < 0 || b2 < 0) continue;
                double z = 1 / (b0 * iz[0] + b1 * iz[1] + b2 * iz[2]);
                int i = py * w + px;
                if (z >= depth[i] - 1e-6) continue;
                double u = (b0 * p[0][3] * iz[0] + b1 * p[1][3] * iz[1] + b2 * p[2][3] * iz[2]) * z, v = (b0 * p[0][4] * iz[0] + b1 * p[1][4] * iz[1] + b2 * p[2][4] * iz[2]) * z;
                int texel = texture.argb()[(int) Math.clamp(Math.floor(v * texture.height()), 0, texture.height() - 1) * texture.size() + (int) Math.clamp(Math.floor(u * texture.size()), 0, texture.size() - 1)];
                int a = texel >>> 24;
                if (a < 20) continue;
                int rgb = 0;
                for (int shift = 0; shift < 24; shift += 8) rgb |= (int) ((texel >> shift & 255) * (quad.tint >> shift & 255) / 255.0 * quad.light) << shift;
                if (blend) color[i] = mix(color[i], rgb, a / 255.0); else { color[i] = rgb; depth[i] = z; }
            }
        }
    }
}
