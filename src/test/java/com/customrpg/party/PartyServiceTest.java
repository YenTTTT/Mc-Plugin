package com.customrpg.party;

import com.customrpg.CustomRPG;
import com.customrpg.party.PartyService.Outcome;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PartyServiceTest {
    private final Map<UUID, Player> online = new HashMap<>();
    private final CustomRPG plugin = mock(CustomRPG.class);
    private long now = 1_000;
    private PartyService parties;

    @BeforeEach void founding() {
        var server = mock(Server.class);
        when(plugin.getServer()).thenReturn(server);
        when(server.getPlayer(any(UUID.class))).thenAnswer(call -> online.get(call.<UUID>getArgument(0)));
        parties = new PartyService(plugin, () -> now);
    }
    private Player player(String name) {
        Player player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.getName()).thenReturn(name);
        online.put(id, player);
        return player;
    }
    private void quit(Player player) { online.remove(player.getUniqueId()); parties.quit(player.getUniqueId()); }
    private boolean back(Player player) { online.put(player.getUniqueId(), player); return parties.back(player); }
    private void together(Player leader, Player... others) {
        for (Player other : others) { assertEquals(Outcome.DONE, parties.invite(leader, other)); assertEquals(Outcome.DONE, parties.accept(other, leader)); }
    }
    private UUID leader(Player member) { return parties.of(member.getUniqueId()).leader(); }

    @Test void anInvitationIsAskedOnceAndRunsOut() {
        Player a = player("a"), b = player("b");
        assertEquals(Outcome.SELF, parties.invite(a, a));
        assertEquals(Outcome.DONE, parties.invite(a, b));
        assertEquals(Outcome.WAITING, parties.invite(a, b));
        now += PartyService.INVITATION;
        assertEquals(Outcome.NO_INVITATION, parties.accept(b, a));
        assertEquals(Outcome.DONE, parties.invite(a, b), "an old question does not block a new one");
        assertEquals(Outcome.DONE, parties.accept(b, a));
        assertTrue(parties.together(a, b));
        assertEquals(Outcome.NO_INVITATION, parties.accept(b, a));
    }
    @Test void nobodyIsEverInTwoParties() {
        Player a = player("a"), b = player("b"), c = player("c"), d = player("d");
        parties.invite(a, c);
        parties.invite(b, c);
        parties.invite(c, d);
        assertEquals(List.of(a.getUniqueId(), b.getUniqueId()), parties.inviters(c.getUniqueId()));
        assertEquals(Outcome.DONE, parties.accept(c, b));
        assertEquals(Outcome.NO_INVITATION, parties.accept(c, a), "the other question is forgotten");
        assertEquals(Outcome.NO_INVITATION, parties.accept(d, c), "who follows somebody else cannot bring people along");
        assertEquals(Outcome.TAKEN, parties.invite(a, c));
        assertEquals(Outcome.NOT_LEADER, parties.invite(c, d));
    }
    @Test void twoWhoAskEachOtherEndUpInOneParty() {
        Player a = player("a"), d = player("d");
        assertEquals(Outcome.DONE, parties.invite(a, d));
        assertEquals(Outcome.DONE, parties.invite(d, a));
        assertEquals(Outcome.DONE, parties.accept(a, d));
        assertEquals(Outcome.NO_INVITATION, parties.accept(d, a));
        assertSame(parties.of(a.getUniqueId()), parties.of(d.getUniqueId()));
    }
    @Test void aLeaderOfAPartyCannotFollowSomebodyElse() {
        Player a = player("a"), b = player("b"), c = player("c");
        together(a, b);
        parties.leave(b.getUniqueId());
        parties.invite(c, a);
        together(a, b);
        assertEquals(Outcome.IN_PARTY, parties.accept(a, c));
        assertEquals(2, parties.members(a).size());
        assertNull(parties.of(c.getUniqueId()));
    }
    @Test void sixIsFullAlsoForInvitationsThatAreStillOpen() {
        Player leader = player("leader"), late = player("late"), later = player("later");
        for (int i = 0; i < 4; i++) together(leader, player("m" + i));
        assertEquals(Outcome.DONE, parties.invite(leader, late));
        assertEquals(Outcome.DONE, parties.invite(leader, later));
        assertEquals(Outcome.DONE, parties.accept(late, leader));
        assertEquals(Outcome.FULL, parties.accept(later, leader));
        assertNull(parties.of(later.getUniqueId()));
        assertEquals(Outcome.FULL, parties.invite(leader, player("more")));
    }
    @Test void leavingAndKicking() {
        Player a = player("a"), b = player("b"), c = player("c");
        together(a, b, c);
        assertEquals(Outcome.NOT_LEADER, parties.kick(b.getUniqueId(), c.getUniqueId()));
        assertEquals(Outcome.SELF, parties.kick(a.getUniqueId(), a.getUniqueId()));
        assertEquals(Outcome.STRANGER, parties.kick(a.getUniqueId(), UUID.randomUUID()));
        assertEquals(Outcome.STRANGER, parties.kick(a.getUniqueId(), null));
        assertTrue(parties.leave(a.getUniqueId()));
        assertFalse(parties.leave(a.getUniqueId()));
        assertEquals(b.getUniqueId(), leader(c), "the longest serving member follows");
        assertEquals(Outcome.DONE, parties.kick(b.getUniqueId(), c.getUniqueId()));
        assertNull(parties.of(b.getUniqueId()), "a party of one is none");
        assertNull(parties.of(c.getUniqueId()));
    }
    @Test void theInvitationsOfALeaderWhoLeftAreVoid() {
        Player a = player("a"), b = player("b"), c = player("c"), asked = player("asked");
        together(a, b, c);
        parties.invite(a, asked);
        assertEquals(Outcome.DONE, parties.lead(a.getUniqueId(), b.getUniqueId()));
        assertEquals(b.getUniqueId(), leader(a));
        assertEquals(Outcome.NO_INVITATION, parties.accept(asked, a));
        parties.invite(b, asked);
        parties.leave(b.getUniqueId());
        assertEquals(Outcome.NO_INVITATION, parties.accept(asked, b));
    }
    @Test void aPlaceIsKeptForFiveMinutes() {
        Player a = player("a"), b = player("b"), c = player("c");
        together(a, b, c);
        quit(a);
        assertEquals(b.getUniqueId(), leader(c), "somebody who is here leads");
        assertEquals(List.of(b, c), parties.members(c));
        now += PartyService.ABSENCE - 1;
        assertTrue(parties.expire().isEmpty());
        assertTrue(back(a));
        now += PartyService.ABSENCE;
        assertTrue(parties.expire().isEmpty());
        assertEquals(3, parties.members(a).size());
        assertEquals(b.getUniqueId(), leader(a));
        quit(c);
        assertEquals(Outcome.STRANGER, parties.lead(b.getUniqueId(), c.getUniqueId()), "nobody who is away may lead");
        now += PartyService.ABSENCE;
        assertEquals("c", parties.expire().getFirst().name());
        assertNull(parties.of(c.getUniqueId()));
        assertFalse(back(c));
        quit(a);
        now += PartyService.ABSENCE;
        parties.expire();
        assertNull(parties.of(b.getUniqueId()), "and the last one is alone again");
    }
    @Test void whenAllAreGoneTheFirstToReturnLeads() {
        Player a = player("a"), b = player("b"), c = player("c");
        together(a, b, c);
        quit(a); quit(b); quit(c);
        assertTrue(back(c));
        assertEquals(c.getUniqueId(), leader(c));
        now += PartyService.ABSENCE;
        parties.expire();
        assertNull(parties.of(c.getUniqueId()));
        assertFalse(parties.away(a.getUniqueId()));
        quit(c);
        now += PartyService.ABSENCE;
        assertTrue(parties.expire().isEmpty());
    }
    @Test void whenNobodyReturnsNothingIsLeft() {
        Player a = player("a"), b = player("b"), c = player("c");
        together(a, b, c);
        quit(a); quit(b); quit(c);
        now += PartyService.ABSENCE;
        parties.expire();
        for (Player each : List.of(a, b, c)) { assertNull(parties.of(each.getUniqueId())); assertFalse(parties.away(each.getUniqueId())); }
    }
    /** The server stops and starts; what the file holds comes back. */
    private void restart() {
        String text = PartyBook.write(parties.kept());
        parties = new PartyService(plugin, () -> now);
        try { parties.restore(PartyBook.read(text)); } catch (Exception error) { throw new AssertionError(error); }
    }
    @Test void aRestartKeepsThoseWhoComeBackInTime() {
        Player a = player("a"), b = player("b"), c = player("c");
        together(a, b, c);
        restart();
        assertTrue(back(b), "the place was still there");
        assertEquals(b.getUniqueId(), leader(b), "nobody who is away leads");
        assertTrue(back(a));
        assertEquals(a.getUniqueId(), leader(b), "whoever led before leads again");
        assertTrue(parties.together(a, b));
        now += PartyService.ABSENCE;
        assertEquals(List.of("c"), parties.expire().stream().map(PartyService.Expired::name).toList());
        assertEquals(2, parties.of(a.getUniqueId()).members().size());
    }
    @Test void aLeadThatWasHandedOnStaysThere() {
        Player a = player("a"), b = player("b"), c = player("c");
        together(a, b, c);
        restart();
        back(b); back(c);
        assertEquals(Outcome.DONE, parties.lead(b.getUniqueId(), c.getUniqueId()));
        back(a);
        assertEquals(c.getUniqueId(), leader(a));
    }
    @Test void nonsenseInTheFileFoundsNothing() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        parties.restore(List.of(new PartyService.Kept(a, Map.of(a, "alone")), new PartyService.Kept(a, Map.of(b, "b", UUID.randomUUID(), "c"))));
        assertNull(parties.of(a));
        assertNull(parties.of(b));
        assertThrows(Exception.class, () -> PartyBook.read("parties: [{leader: me, members: {}}]"));
    }
    /** Whatever people do in whatever order: everybody is in the party that lists them and in no other, and somebody leads it. */
    @Test void aThousandEveningsWithoutLooseEnds() {
        List<Player> all = new ArrayList<>();
        for (int i = 0; i < 9; i++) all.add(player("p" + i));
        var dice = new Random(13);
        for (int i = 0; i < 20_000; i++) {
            Player a = all.get(dice.nextInt(9)), b = all.get(dice.nextInt(9));
            UUID one = a.getUniqueId(), two = b.getUniqueId();
            now += dice.nextInt(20_000);
            if (dice.nextInt(200) == 0) { restart(); online.values().forEach(parties::back); }
            boolean here = online.containsKey(one) && online.containsKey(two);
            switch (dice.nextInt(9)) {
                case 0, 1 -> { if (here) parties.invite(a, b); }
                case 2, 3, 4 -> { if (here) parties.accept(b, a); }
                case 5 -> { if (here) { if (dice.nextBoolean()) parties.leave(one); else parties.kick(one, two); } }
                case 6 -> { if (here) parties.lead(one, two); }
                case 7 -> { if (online.containsKey(one)) quit(a); else back(a); }
                default -> parties.expire();
            }
            Map<UUID, PartyService.Party> listed = new HashMap<>();
            for (Player each : all) {
                var party = parties.of(each.getUniqueId());
                if (party == null) { assertFalse(parties.away(each.getUniqueId())); continue; }
                assertTrue(party.members().contains(each.getUniqueId()) && party.members().contains(party.leader()));
                assertTrue(party.members().size() >= 2 && party.members().size() <= PartyService.MAX_MEMBERS);
                for (UUID member : party.members()) { var before = listed.put(member, party); assertTrue(before == null || before == party); }
                if (party.members().stream().anyMatch(online::containsKey)) assertTrue(online.containsKey(party.leader()));
            }
        }
    }
}
