package com.customrpg.vfx;

import com.customrpg.vfx.VfxMath.*;
import com.google.gson.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Reads vanilla block models from an unpacked minecraft-assets folder, so previews show the true shapes. */
final class BlockShapes {
    /** Square ARGB texture; only the first frame of an animated strip is kept. */
    record Texture(int size, int height, int[] argb, boolean translucent) {
        static Texture of(BufferedImage image, boolean strip) {
            int w = image.getWidth(), h = strip ? Math.min(image.getHeight(), w) : image.getHeight();
            int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
            boolean soft = false;
            for (int pixel : pixels) { int a = pixel >>> 24; soft |= a > 25 && a < 230; }
            return new Texture(w, h, pixels, soft);
        }
        static Texture plain(int argb) { return new Texture(1, 1, new int[]{argb}, argb >>> 24 < 230); }
    }
    /** Corners inside the unit cube: top left, bottom left, bottom right, top right as seen from outside. */
    record Face(V[] corners, V normal, double[][] uv, Texture texture, int tint, boolean shaded) {}

    private static final Map<String, String> DEFAULTS = Map.ofEntries(Map.entry("facing", "north"), Map.entry("axis", "y"), Map.entry("half", "bottom"), Map.entry("type", "bottom"),
            Map.entry("shape", "straight"), Map.entry("vertical_direction", "up"), Map.entry("thickness", "tip"), Map.entry("face", "floor"), Map.entry("age", "0"), Map.entry("layers", "1"),
            Map.entry("rotation", "0"), Map.entry("level", "0"), Map.entry("candles", "1"), Map.entry("attachment", "floor"), Map.entry("part", "head"), Map.entry("tilt", "none"));
    private static final Set<String> UPWARD = Set.of("end_rod", "lightning_rod", "amethyst_cluster", "large_amethyst_bud", "medium_amethyst_bud", "small_amethyst_bud");
    private final Path root;
    private final JsonObject states, models;
    private final Map<String, List<Face>> shapes = new HashMap<>();
    private final Map<String, Texture> textures = new HashMap<>();
    final Set<String> unknown = new TreeSet<>();

    BlockShapes(Path root) {
        this.root = root;
        try (var a = Files.newBufferedReader(root.resolve("blocks_states.json")); var b = Files.newBufferedReader(root.resolve("blocks_models.json"))) {
            states = JsonParser.parseReader(a).getAsJsonObject(); models = JsonParser.parseReader(b).getAsJsonObject();
        } catch (IOException error) { throw new IllegalStateException("No block data in " + root, error); }
    }
    List<Face> block(String state) { return shapes.computeIfAbsent(state, this::load); }
    Texture item(String id) {
        Texture sprite = texture("item/" + id);
        return sprite != null ? sprite : null;
    }
    private List<Face> load(String state) {
        int open = state.indexOf('[');
        String id = (open < 0 ? state : state.substring(0, open)).replace("minecraft:", "");
        Map<String, String> given = new HashMap<>();
        if (open >= 0) for (String pair : state.substring(open + 1, state.length() - 1).split(",")) given.put(pair.split("=")[0].trim(), pair.split("=")[1].trim());
        if (UPWARD.contains(id)) given.putIfAbsent("facing", "up");
        if (id.contains("campfire")) given.putIfAbsent("lit", "true");
        List<Face> faces = new ArrayList<>();
        JsonObject block = states.getAsJsonObject(id);
        if (block == null) { unknown.add(state); return solid(0xFFFF00FF); }
        if (block.has("variants")) {
            String best = null; int score = Integer.MIN_VALUE;
            for (String key : block.getAsJsonObject("variants").keySet()) {
                int points = 0;
                if (!key.isEmpty()) for (String pair : key.split(",")) {
                    String name = pair.split("=")[0], value = pair.split("=")[1], wanted = given.get(name);
                    points += wanted != null ? wanted.equals(value) ? 100 : -1000 : value.equals(DEFAULTS.getOrDefault(name, "false")) ? 1 : 0;
                }
                if (points > score) { score = points; best = key; }
            }
            apply(block.getAsJsonObject("variants").get(best), faces);
        } else for (JsonElement part : block.getAsJsonArray("multipart")) {
            JsonObject entry = part.getAsJsonObject();
            if (!entry.has("when") || holds(entry.getAsJsonObject("when"), given)) apply(entry.get("apply"), faces);
        }
        if (faces.isEmpty()) { unknown.add(state); return solid(0xFF9A8F80); }
        return faces;
    }
    private static boolean holds(JsonObject when, Map<String, String> given) {
        if (when.has("OR")) { for (JsonElement e : when.getAsJsonArray("OR")) if (holds(e.getAsJsonObject(), given)) return true; return false; }
        if (when.has("AND")) { for (JsonElement e : when.getAsJsonArray("AND")) if (!holds(e.getAsJsonObject(), given)) return false; return true; }
        for (var entry : when.entrySet()) {
            String value = given.getOrDefault(entry.getKey(), DEFAULTS.getOrDefault(entry.getKey(), "false"));
            if (!List.of(entry.getValue().getAsString().split("\\|")).contains(value)) return false;
        }
        return true;
    }
    private void apply(JsonElement choice, List<Face> faces) {
        JsonObject variant = (choice.isJsonArray() ? choice.getAsJsonArray().get(0) : choice).getAsJsonObject();
        int x = variant.has("x") ? variant.get("x").getAsInt() : 0, y = variant.has("y") ? variant.get("y").getAsInt() : 0;
        Quat turn = Quat.axis(V.UP, -Math.toRadians(y)).mul(Quat.axis(new V(1, 0, 0), -Math.toRadians(x)));
        model(variant.get("model").getAsString(), turn, faces);
    }
    private void model(String name, Quat turn, List<Face> faces) {
        Map<String, String> textures = new HashMap<>();
        JsonArray elements = null;
        String at = name;
        for (int depth = 0; depth < 12 && at != null; depth++) {
            JsonObject model = models.getAsJsonObject(at.replace("minecraft:", "").replace("block/", ""));
            if (model == null) break;
            if (model.has("textures")) for (var entry : model.getAsJsonObject("textures").entrySet())
                textures.putIfAbsent(entry.getKey(), entry.getValue().isJsonObject() ? entry.getValue().getAsJsonObject().get("sprite").getAsString() : entry.getValue().getAsString());
            if (elements == null && model.has("elements")) elements = model.getAsJsonArray("elements");
            at = model.has("parent") ? model.get("parent").getAsString() : null;
        }
        if (elements == null) return;
        for (JsonElement raw : elements) {
            JsonObject element = raw.getAsJsonObject();
            V from = vector(element.getAsJsonArray("from")), to = vector(element.getAsJsonArray("to"));
            boolean shaded = !element.has("shade") || element.get("shade").getAsBoolean();
            for (var face : element.getAsJsonObject("faces").entrySet()) {
                JsonObject data = face.getValue().getAsJsonObject();
                String key = data.get("texture").getAsString();
                for (int i = 0; i < 8 && key.startsWith("#"); i++) key = textures.getOrDefault(key.substring(1), "");
                Texture texture = texture(key.replace("minecraft:", ""));
                if (texture == null) { unknown.add(name + " " + key); texture = Texture.plain(0xFF808080); }
                V[] corners = corners(face.getKey(), from, to);
                if (element.has("rotation")) rotate(element.getAsJsonObject("rotation"), corners);
                for (int i = 0; i < 4; i++) corners[i] = turn.rotate(corners[i].sub(HALF)).add(HALF);
                V normal = corners[1].sub(corners[0]).cross(corners[2].sub(corners[1])).unit();
                faces.add(new Face(corners, normal, uv(face.getKey(), data, from, to), texture, data.has("tintindex") ? tint(key) : 0xFFFFFF, shaded));
            }
        }
    }
    private static final V HALF = new V(.5, .5, .5);
    private static int tint(String texture) { return texture.contains("water") ? 0x3F76E4 : texture.contains("cherry") || texture.contains("azalea") ? 0xFFFFFF : texture.contains("redstone") ? 0xFF2000 : 0x6FAE45; }
    private static V vector(JsonArray a) { return new V(a.get(0).getAsDouble() / 16, a.get(1).getAsDouble() / 16, a.get(2).getAsDouble() / 16); }
    private static V[] corners(String side, V a, V b) {
        return switch (side) {
            case "north" -> new V[]{new V(b.x(), b.y(), a.z()), new V(b.x(), a.y(), a.z()), new V(a.x(), a.y(), a.z()), new V(a.x(), b.y(), a.z())};
            case "south" -> new V[]{new V(a.x(), b.y(), b.z()), new V(a.x(), a.y(), b.z()), new V(b.x(), a.y(), b.z()), new V(b.x(), b.y(), b.z())};
            case "west" -> new V[]{new V(a.x(), b.y(), a.z()), new V(a.x(), a.y(), a.z()), new V(a.x(), a.y(), b.z()), new V(a.x(), b.y(), b.z())};
            case "east" -> new V[]{new V(b.x(), b.y(), b.z()), new V(b.x(), a.y(), b.z()), new V(b.x(), a.y(), a.z()), new V(b.x(), b.y(), a.z())};
            case "up" -> new V[]{new V(a.x(), b.y(), a.z()), new V(a.x(), b.y(), b.z()), new V(b.x(), b.y(), b.z()), new V(b.x(), b.y(), a.z())};
            default -> new V[]{new V(a.x(), a.y(), b.z()), new V(a.x(), a.y(), a.z()), new V(b.x(), a.y(), a.z()), new V(b.x(), a.y(), b.z())};
        };
    }
    private static double[][] uv(String side, JsonObject face, V a, V b) {
        double[] r;
        if (face.has("uv")) { JsonArray raw = face.getAsJsonArray("uv"); r = new double[]{raw.get(0).getAsDouble() / 16, raw.get(1).getAsDouble() / 16, raw.get(2).getAsDouble() / 16, raw.get(3).getAsDouble() / 16}; }
        else r = switch (side) {
            case "north" -> new double[]{1 - b.x(), 1 - b.y(), 1 - a.x(), 1 - a.y()};
            case "south" -> new double[]{a.x(), 1 - b.y(), b.x(), 1 - a.y()};
            case "west" -> new double[]{a.z(), 1 - b.y(), b.z(), 1 - a.y()};
            case "east" -> new double[]{1 - b.z(), 1 - b.y(), 1 - a.z(), 1 - a.y()};
            case "up" -> new double[]{a.x(), a.z(), b.x(), b.z()};
            default -> new double[]{a.x(), 1 - b.z(), b.x(), 1 - a.z()};
        };
        double[][] corners = {{r[0], r[1]}, {r[0], r[3]}, {r[2], r[3]}, {r[2], r[1]}};
        int turn = face.has("rotation") ? face.get("rotation").getAsInt() / 90 : 0;
        double[][] result = new double[4][];
        for (int i = 0; i < 4; i++) result[i] = corners[(i + turn) % 4];
        return result;
    }
    private static void rotate(JsonObject rotation, V[] corners) {
        V origin = vector(rotation.getAsJsonArray("origin"));
        String axis = rotation.has("axis") ? rotation.get("axis").getAsString() : "y";
        double angle = rotation.has("angle") ? Math.toRadians(rotation.get("angle").getAsDouble()) : 0;
        V around = axis.equals("x") ? new V(1, 0, 0) : axis.equals("y") ? V.UP : V.FORWARD;
        double grow = rotation.has("rescale") && rotation.get("rescale").getAsBoolean() ? 1 / Math.cos(Math.min(Math.abs(angle), Math.PI / 4)) : 1;
        V scale = axis.equals("x") ? new V(1, grow, grow) : axis.equals("y") ? new V(grow, 1, grow) : new V(grow, grow, 1);
        Quat turn = Quat.axis(around, angle);
        for (int i = 0; i < 4; i++) corners[i] = turn.rotate(corners[i].sub(origin).scale(scale)).add(origin);
    }
    private Texture texture(String id) {
        if (id.isEmpty()) return null;
        if (textures.containsKey(id)) return textures.get(id);
        Path file = root.resolve(id.replaceFirst("^block/", "blocks/").replaceFirst("^item/", "items/") + ".png");
        Texture made = null;
        if (Files.exists(file)) try { made = Texture.of(ImageIO.read(file.toFile()), true); } catch (IOException ignored) { }
        textures.put(id, made);
        return made;
    }
    static List<Face> solid(int argb) {
        List<Face> faces = new ArrayList<>();
        Texture texture = Texture.plain(argb);
        for (String side : List.of("north", "south", "west", "east", "up", "down")) {
            V[] corners = corners(side, V.ZERO, new V(1, 1, 1));
            faces.add(new Face(corners, corners[1].sub(corners[0]).cross(corners[2].sub(corners[1])).unit(), new double[][]{{0, 0}, {0, 1}, {1, 1}, {1, 0}}, texture, 0xFFFFFF, true));
        }
        return faces;
    }
}
