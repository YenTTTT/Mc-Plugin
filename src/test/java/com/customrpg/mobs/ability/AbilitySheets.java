package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.talents.runtime.Arena;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;

/** -Dvfx.sheets=mob-abilities draws every ability, -Dability=slam,ring only some, -Dvfx.textures=folder with real blocks. */
class AbilitySheets {
    static List<String> chosen() {
        String wanted = System.getProperty("ability", "");
        return Abilities.all().stream().map(ability -> ability.type).filter(type -> wanted.isBlank() || List.of(wanted.split(",")).contains(type)).toList();
    }
    /** What makes the second picture different from the first. */
    private static Object[] beast(String type) {
        return switch (type) {
            case "cleave" -> new Object[]{"weapon", "claw", "touch", "fire"};
            case "volley" -> new Object[]{"shot", "thorn", "touch", "fire"};
            case "mark" -> new Object[]{"from", "ground", "touch", "fire"};
            case "bolt" -> new Object[]{"shot", "rock", "touch", "fire"};
            case "snare" -> new Object[]{"form", "roots", "touch", "fire"};
            case "blink", "fade" -> new Object[]{"weapon", "claw", "touch", "fire"};
            case "burst" -> new Object[]{"kind", "ember_remnant", "touch", "fire"};
            default -> new Object[]{"touch", "fire"};
        };
    }
    @ParameterizedTest @MethodSource("chosen") @EnabledIfSystemProperty(named = "vfx.sheets", matches = "mob-abilities")
    void sheets(String type) {
        draw(type, "soldier", Duel.SOLDIER, Duel.spec(type));
        boolean touches = Abilities.of(type).keys.contains(Ability.TOUCH);
        draw(type, "beast", Duel.BEAST, touches ? Duel.spec(type, beast(type)) : Duel.spec(type));
    }
    private static void draw(String type, String name, Theme theme, AbilitySpec spec) {
        Duel duel = new Duel();
        Actor actor = duel.opponent(spec, theme);
        duel.arena.keepFrames = true;
        duel.cast(actor, spec);
        int strike = spec.windup();
        int[] frames = switch (type) {
            // These go on for a while, and shots fly far out of the picture.
            case "guard", "banner", "mend", "rage" -> new int[]{strike / 3, strike * 2 / 3, strike, strike + 5, strike + 12, strike + 25, strike + 40, strike + 55};
            case "trail" -> new int[]{strike / 2, strike, strike + 6, strike + 14, strike + 22, strike + 30, strike + 38, strike + 46};
            case "volley" -> new int[]{strike / 4, strike / 2, strike - 6, strike - 3, strike - 1, strike + 1, strike + 3, strike + 5};
            case "blink" -> new int[]{strike / 3, strike * 2 / 3, strike - 1, strike + 2, strike + 8, strike + 13, strike + 16, strike + 20};
            case "fade" -> new int[]{strike / 2, strike - 1, strike + 3, strike + 8, strike + 13, strike + 18, strike + 24, strike + 30};
            default -> new int[]{strike / 3, strike * 2 / 3, strike - 4, strike - 1, strike + 1, strike + 4, strike + 8, strike + 15};
        };
        Arena.Fighter body = duel.last;
        double width = body.width;
        for (int t = 0; t <= frames[frames.length - 1]; t++) {
            // The arena would draw a body that cannot be seen.
            boolean faded = Boolean.TRUE.equals(body.memory.get("Invisible"));
            body.width = faded ? .01 : width;
            if (type.equals("fade") && t > strike && !faded || t > strike + 34) body.walking(0, 0);
            duel.arena.tick(1);
        }
        duel.arena.picture("mob-abilities", type + "_" + name, "", frames);
    }
}
