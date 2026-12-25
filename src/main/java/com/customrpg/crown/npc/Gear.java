package com.customrpg.crown.npc;

import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Things built of small blocks that belong to a character: a hat turns with the head, a lantern or a flag stays with the body. */
record Gear(boolean head, List<Part> parts) {
    /**
     * Measured in pixels of the model, like the skins of the game: 16 are one block before scaling. x is the left hand of the
     * character, y up, z forward; hats count from the neck, the rest from the feet.
     * @param at middle of the bottom; @param turn degrees around x, y and z
     */
    record Part(String block, Vector3f size, Vector3f at, Vector3f turn) {
        /** @param pixel size of one pixel in blocks */
        Transformation placed(float pixel) {
            var rotation = new Quaternionf().rotationXYZ((float) Math.toRadians(turn.x), (float) Math.toRadians(turn.y), (float) Math.toRadians(turn.z));
            var scale = new Vector3f(size).mul(pixel);
            // Blocks are drawn from their corner.
            var corner = rotation.transform(new Vector3f(-scale.x / 2, 0, -scale.z / 2));
            return new Transformation(new Vector3f(at).mul(pixel).add(corner), rotation, scale, new Quaternionf());
        }
    }
    static Gear read(ConfigurationSection row) {
        List<Part> parts = new ArrayList<>();
        for (var map : row.getMapList("parts")) {
            var part = new MemoryConfiguration().createSection("part", map);
            String block = part.getString("block", "");
            if (!Wear.material(block.replaceAll("\\[.*", "")).isBlock()) throw new IllegalArgumentException("parts 的 block：「" + block + "」不是方塊");
            parts.add(new Part(block, vector(part, "size", null), vector(part, "at", null), vector(part, "turn", new Vector3f())));
        }
        if (parts.isEmpty()) throw Explain.missing("parts");
        String follows = row.getString("follows", "body");
        if (!follows.equals("head") && !follows.equals("body")) throw new IllegalArgumentException("follows 要寫 head 或 body，現在是「" + follows + "」");
        return new Gear(follows.equals("head"), List.copyOf(parts));
    }
    private static Vector3f vector(ConfigurationSection row, String key, Vector3f fallback) {
        var numbers = row.getDoubleList(key);
        if (numbers.isEmpty() && fallback != null) return fallback;
        if (numbers.size() != 3) throw new IllegalArgumentException("parts 的 " + key + " 要寫三個數字，現在有 " + numbers.size() + " 個");
        return new Vector3f(numbers.get(0).floatValue(), numbers.get(1).floatValue(), numbers.get(2).floatValue());
    }
}
