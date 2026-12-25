package com.customrpg.crown.npc;

import com.customrpg.crown.CrownFiles;
import com.customrpg.testing.VanillaNames;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PeopleTest {
    private final People people = new People(CrownFiles.yaml("people.yml"));

    @Test void everybodyOfTheMapHasALookAVoiceAndSomethingToSay() {
        assertEquals(List.of(), people.problems());
        var npcs = CrownFiles.data().npcs();
        var expected = new HashSet<>(npcs.keySet());
        expected.add("ferrymate"); // Brought by story.yml.
        assertEquals(expected, new HashSet<>(people.ids()));
        List<String> problems = new ArrayList<>();
        for (String id : expected) {
            Person person = people.of(id);
            if (person.title().isBlank()) problems.add(id + " has no title");
            for (String sound : List.of(person.hello().sound(), person.voice().sound())) if (!VanillaNames.sounds().contains(sound)) problems.add(id + ": no sound " + sound);
            if (person.remarks().isEmpty()) problems.add(id + " has nothing to say");
            for (String line : person.remarks()) if (line.length() > 42) problems.add(id + " talks too long: " + line);
            for (Figure figure : person.figures()) if (figure.body() == EntityType.VILLAGER && figure.trade().equals("none")) problems.add(id + " has no trade");
        }
        assertEquals(List.of(), problems);
    }
    @Test void nobodyStandsInTwoPlacesAtOnce() {
        // The same person under two ids: at home and somewhere else on the road.
        for (var pair : List.of(List.of("elder", "lastelder"), List.of("queen", "delegate_dawn"), List.of("dwarfking", "delegate_deep"), List.of("warchief", "delegate_ember")))
            for (int step = 1; step <= 41; step++) {
                // While he waits by the throne and one is on the way home, both are right; they are a journey apart.
                if (step == 40 && pair.contains("elder")) continue;
                int there = 0;
                for (String id : pair) for (Figure figure : people.of(id).figures()) if (figure.seen().contains(step)) there++;
                assertEquals(1, there, pair + " at step " + step);
            }
    }
    @Test void hisFaceIsHiddenUntilTheEnd() {
        var looks = people.of("elder").figures();
        assertEquals(2, looks.size());
        assertTrue(looks.get(0).seen().contains(38) && !looks.get(0).seen().contains(40));
        assertTrue(looks.get(1).seen().contains(40) && looks.get(1).seen().contains(41) && !looks.get(1).seen().contains(38));
        assertTrue(looks.get(0).gear().stream().anyMatch(Gear::head), "A hat and darkness under it");
        assertTrue(looks.get(1).gear().stream().noneMatch(Gear::head), "A face");
    }
    @Test void stepsAreReadAsWritten() {
        var range = StepRange.parse("1-34, 40-");
        assertTrue(range.contains(1) && range.contains(34) && range.contains(40) && range.contains(41));
        assertFalse(range.contains(35) || range.contains(39));
        assertTrue(StepRange.parse("39").contains(39));
        assertThrows(IllegalArgumentException.class, () -> StepRange.parse("5-2"));
        assertThrows(IllegalArgumentException.class, () -> StepRange.parse("later"));
    }
    @Test void aBrokenEntryIsNamedAndLeavesTheOthersAlone() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("""
                gear: {hat: {follows: foot, parts: [{block: stone, size: [1, 1, 1], at: [0, 0, 0]}]}}
                people:
                  good: {title: 好人, look: {trade: farmer}}
                  headless: {look: {head: golden_helmt}}
                  mute: {look: {trade: farmer}, voice: block.note_block.harp 9}
                  arrow: {look: {body: arrow}}
                """);
        var read = new People(yaml);
        assertEquals(Set.of("good"), read.ids());
        assertEquals(4, read.problems().size(), read.problems().toString());
        assertTrue(read.problems().stream().anyMatch(p -> p.contains("people.headless") && p.contains("golden_helmt")));
        assertSame(Person.STRANGER, read.of("headless"));
    }
}
