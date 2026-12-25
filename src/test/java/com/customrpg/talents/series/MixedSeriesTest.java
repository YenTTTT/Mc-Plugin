package com.customrpg.talents.series;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Brawl.Toy;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.stream.IntStream;

/**
 * A player may spend points in two branches, and a party has all of them. Here one hero knows everything and plays at random, see {@link Brawl}.
 * More games than usual: -Dmixed.games=300, a certain one: -Dmixed.first=17 -Dmixed.games=1
 */
class MixedSeriesTest {
    static IntStream games() { int first = Integer.getInteger("mixed.first", 1); return IntStream.range(first, first + Integer.getInteger("mixed.games", 12)); }

    @ParameterizedTest @MethodSource("games")
    void anythingGoesTogether(int game) {
        Random luck = new Random(game * 7919L);
        TalentBranch[] all = TalentBranch.values();
        // Every second game mixes only two branches, as one player can: their skills meet much more often.
        TalentBranch first = all[luck.nextInt(all.length)], second = all[luck.nextInt(all.length)];
        Arena arena = Arena.of(first).master();
        List<Toy> toys = Brawl.talents(arena, game % 2 == 0 ? List.of(all) : List.of(first, second));
        new Brawl(arena, luck, toys).run("game " + game + (game % 2 == 0 ? " of all branches" : " of " + first + " and " + second));
    }
}
