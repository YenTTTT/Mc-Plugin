package com.customrpg.crown.quest;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.vfx.VfxShapes.*;

/** What the star compass draws on the ground. */
final class GuideVfx {
    private static final int GOLD = 0xFFD97A, STAYS = 56, MOST = 26;
    private GuideVfx() {}

    /**
     * A light runs ahead along the way, and small stars stay behind where it touched the ground.
     * @param way points on the ground, seen from the player, south being +z; @param arrives whether it ends at the goal itself
     */
    static Effect trail(List<V> way, boolean arrives) {
        int stars = Math.min(MOST, way.size() - 1);
        return new Effect() {
            @Override public int duration() { return stars * 2 + STAYS; }
            @Override public double extent() { return 32; }
            @Override public void frame(int age, Canvas canvas) {
                double head = age / 2.0;
                for (int i = 1; i <= stars; i++) {
                    double own = age - i * 2;
                    if (own < 0) break;
                    boolean last = i == stars;
                    double size = pop(span(own, 0, 7)) * (1 - in(span(own, STAYS - 14, STAYS - 1)));
                    if (size < .02) continue;
                    V at = way.get(i), step = at.sub(way.get(i - 1));
                    double turn = Math.atan2(step.x(), step.z());
                    double shine = .62 + .38 * Math.max(0, Math.cos((own - i) * .22));
                    canvas.model(i, Look.glyph(last ? "✦" : i % 3 == 0 ? "▲" : "◆", (int) (235 * shine) << 24 | (last ? 0xFFF3CF : GOLD)),
                            at.add(new V(0, .07, 0)), (last ? 1.3 : i % 3 == 0 ? .85 : .42) * size, flat(turn));
                    if (own == 0) {
                        canvas.point(Layer.BODY, Paint.trail(GOLD, new V(0, .7, 0), 16), at);
                        if (i % 3 == 0) canvas.soundAt(Layer.BODY, at, "block.amethyst_block.chime", .22f, .9f + i * .035f);
                    }
                }
                if (head < stars) {
                    int from = (int) head;
                    V at = way.get(from).lerp(way.get(from + 1), head - from).add(new V(0, .55 + .12 * Math.sin(age * .7), 0));
                    canvas.model(0, Look.block("shroomlight"), at, .2, Quat.axis(new V(.3, 1, .2), age * .35));
                    canvas.point(Layer.BODY, Paint.dust(GOLD, .6f), at);
                } else if (arrives && age == stars * 2 + 1) {
                    burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, way.get(stars).add(new V(0, .3, 0)), 8, .07);
                    canvas.soundAt(Layer.IMPACT, way.get(stars), "block.amethyst_cluster.hit", .4f, 1.5f);
                }
            }
        };
    }
}
