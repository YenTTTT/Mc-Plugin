package com.customrpg.party;

import com.customrpg.CustomRPG;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * Small groups of friends. Members never hurt each other, share experience and quest kills nearby, and are valid targets
 * of helpful skills. These are the rules; {@link PartyDesk} talks to the players, {@link PartyBook} remembers who
 * belonged together when the server starts again.
 */
public final class PartyService {
    public static final int MAX_MEMBERS = 6;
    /** Blocks within which members have a part in what one of them earns. */
    public static final double REACH = 48;
    static final long INVITATION = 60_000, ABSENCE = 5 * 60_000;

    /** How an attempt ended. */
    public enum Outcome { DONE, SELF, NOT_LEADER, FULL, TAKEN, WAITING, NO_INVITATION, IN_PARTY, STRANGER }

    public static final class Party {
        private UUID leader;
        /** In the order they joined, with the names they had. */
        private final Map<UUID, String> members = new LinkedHashMap<>();
        /** Who led before the server stopped, until they are back. */
        private UUID awaited;
        private Party(Player leader) { this.leader = leader.getUniqueId(); members.put(this.leader, leader.getName()); }
        private Party(Kept kept) { leader = awaited = kept.leader(); members.putAll(kept.members()); }
        public UUID leader() { return leader; }
        public Set<UUID> members() { return Collections.unmodifiableSet(members.keySet()); }
        public String name(UUID member) { return members.getOrDefault(member, "？"); }
        public boolean full() { return members.size() >= MAX_MEMBERS; }
    }

    /** A party as a file remembers it. */
    record Kept(UUID leader, Map<UUID, String> members) {}
    /** Somebody whose place ran out while they were away, and who is left in that party. */
    record Expired(String name, Set<UUID> others) {}

    private final CustomRPG plugin;
    private final LongSupplier clock;
    private final Map<UUID, Party> parties = new HashMap<>();
    /** Who was asked, by whom, and until when the question stands. The newest is last. */
    private final Map<UUID, LinkedHashMap<UUID, Long>> invitations = new HashMap<>();
    private final Map<UUID, Long> absent = new HashMap<>();
    /** Grows whenever somebody joins, leaves or takes the lead. */
    private long changes;

    public PartyService(CustomRPG plugin) { this(plugin, System::currentTimeMillis); }
    PartyService(CustomRPG plugin, LongSupplier clock) { this.plugin = plugin; this.clock = clock; }

    /** Null when the player is alone. */
    public Party of(UUID player) { return parties.get(player); }
    public boolean together(Player a, Player b) {
        var party = parties.get(a.getUniqueId());
        return party != null && party == parties.get(b.getUniqueId());
    }
    /** Online members, the player included; only the player when there is no party. */
    public List<Player> members(Player player) {
        var party = parties.get(player.getUniqueId());
        return party == null ? List.of(player) : party.members.keySet().stream().map(plugin.getServer()::getPlayer).filter(Objects::nonNull).toList();
    }
    /** The player and the members who are close enough to have a part in what he earns. */
    public List<Player> companions(Player player) {
        return members(player).stream().filter(member -> member.equals(player) || member.isOnline() && member.getWorld().equals(player.getWorld())
                && member.getLocation().distanceSquared(player.getLocation()) <= REACH * REACH).toList();
    }
    private boolean leads(UUID player) { var party = parties.get(player); return party == null || party.leader.equals(player); }

    // ---- joining
    public Outcome invite(Player from, Player to) {
        UUID asked = to.getUniqueId(), asking = from.getUniqueId();
        if (asked.equals(asking)) return Outcome.SELF;
        if (!leads(asking)) return Outcome.NOT_LEADER;
        var party = parties.get(asking);
        if (party != null && party.full()) return Outcome.FULL;
        if (parties.containsKey(asked)) return Outcome.TAKEN;
        if (inviters(asked).contains(asking)) return Outcome.WAITING;
        var open = invitations.computeIfAbsent(asked, id -> new LinkedHashMap<>());
        open.remove(asking);
        open.put(asking, clock.getAsLong() + INVITATION);
        return Outcome.DONE;
    }
    /** Whose questions still stand, the newest last. */
    public List<UUID> inviters(UUID asked) {
        long now = clock.getAsLong();
        return invitations.getOrDefault(asked, new LinkedHashMap<>()).entrySet().stream().filter(open -> open.getValue() > now).map(Map.Entry::getKey).toList();
    }
    public Outcome accept(Player asked, Player from) {
        UUID id = asked.getUniqueId(), asking = from.getUniqueId();
        if (!inviters(id).contains(asking)) return Outcome.NO_INVITATION;
        if (parties.containsKey(id)) return Outcome.IN_PARTY;
        decline(id, asking);
        return join(from, asked) ? Outcome.DONE : Outcome.FULL;
    }
    public boolean decline(UUID asked, UUID from) {
        boolean known = inviters(asked).contains(from);
        var open = invitations.get(asked);
        if (open != null && open.remove(from) != null && open.isEmpty()) invitations.remove(asked);
        return known;
    }
    /** Puts a player into the party of another one, which is founded when there is none. */
    public boolean join(Player leader, Player joining) {
        UUID id = joining.getUniqueId();
        if (leader.equals(joining) || parties.containsKey(id)) return false;
        var party = parties.get(leader.getUniqueId());
        if (party == null) parties.put(leader.getUniqueId(), party = new Party(leader));
        if (party.full()) return false;
        party.members.put(id, joining.getName());
        parties.put(id, party);
        changes++;
        invitations.remove(id);
        withdraw(id);
        return true;
    }
    /** What somebody asked no longer counts: they left, follow somebody, or do not lead any more. */
    private void withdraw(UUID asking) {
        invitations.values().forEach(open -> open.remove(asking));
        invitations.values().removeIf(Map::isEmpty);
    }

    // ---- leaving
    /** Takes a player out. A party of one ends, and the longest serving member who is online follows a leader who left. */
    public boolean leave(UUID player) {
        var party = parties.remove(player);
        if (party == null) return false;
        party.members.remove(player);
        if (player.equals(party.awaited)) party.awaited = null;
        absent.remove(player);
        withdraw(player);
        changes++;
        if (party.members.size() < 2) {
            party.members.keySet().forEach(last -> { parties.remove(last); absent.remove(last); });
            party.members.clear();
        } else if (party.leader.equals(player)) handOver(party);
        return true;
    }
    private void handOver(Party party) {
        withdraw(party.leader);
        changes++;
        party.leader = party.members.keySet().stream().filter(id -> !absent.containsKey(id)).findFirst().orElse(party.members.keySet().iterator().next());
    }
    /** What the leader may do with a member: DONE, or why not. */
    Outcome rules(UUID leader, UUID member) {
        var party = parties.get(leader);
        if (party == null || member == null || !party.members.containsKey(member)) return Outcome.STRANGER;
        return !party.leader.equals(leader) ? Outcome.NOT_LEADER : leader.equals(member) ? Outcome.SELF : Outcome.DONE;
    }
    public Outcome kick(UUID leader, UUID member) {
        Outcome allowed = rules(leader, member);
        if (allowed == Outcome.DONE) leave(member);
        return allowed;
    }
    /** Nobody who is away may lead. */
    public Outcome lead(UUID leader, UUID next) {
        Outcome allowed = absent.containsKey(next) ? Outcome.STRANGER : rules(leader, next);
        if (allowed != Outcome.DONE) return allowed;
        withdraw(leader);
        var party = parties.get(leader);
        party.leader = next;
        party.awaited = null;
        changes++;
        return allowed;
    }

    // ---- coming and going of the connection
    /** The place is kept for a while, the lead is not. */
    public void quit(UUID player) {
        invitations.remove(player);
        withdraw(player);
        var party = parties.get(player);
        if (party == null) return;
        absent.put(player, clock.getAsLong() + ABSENCE);
        if (party.leader.equals(player)) handOver(party);
    }
    /** @return true when the place in the party was still there */
    public boolean back(Player player) {
        UUID id = player.getUniqueId();
        boolean kept = absent.remove(id) != null;
        var party = parties.get(id);
        if (party == null) return false;
        party.members.put(id, player.getName());
        if (id.equals(party.awaited)) { party.leader = id; party.awaited = null; changes++; }
        else if (absent.containsKey(party.leader)) handOver(party);
        return kept;
    }
    public boolean away(UUID player) { return absent.containsKey(player); }
    /** Gives up the places nobody came back to, and forgets old invitations. */
    List<Expired> expire() {
        long now = clock.getAsLong();
        invitations.values().forEach(open -> open.values().removeIf(until -> until <= now));
        invitations.values().removeIf(Map::isEmpty);
        List<Expired> gone = new ArrayList<>();
        for (UUID id : List.copyOf(absent.keySet())) {
            if (absent.getOrDefault(id, Long.MAX_VALUE) > now) continue;
            var party = parties.get(id);
            String name = party.name(id);
            var others = new LinkedHashSet<>(party.members.keySet());
            others.remove(id);
            leave(id);
            gone.add(new Expired(name, others));
        }
        return gone;
    }
    public void clear() { parties.clear(); invitations.clear(); absent.clear(); }

    // ---- a restart of the server
    long changes() { return changes; }
    List<Kept> kept() { return parties.values().stream().distinct().map(party -> new Kept(party.leader, new LinkedHashMap<>(party.members))).toList(); }
    /** Everybody has the usual time to come back, and the lead goes back to whoever had it. */
    void restore(List<Kept> remembered) {
        long until = clock.getAsLong() + ABSENCE;
        for (Kept kept : remembered) {
            var people = kept.members().keySet();
            if (people.size() < 2 || people.size() > MAX_MEMBERS || !people.contains(kept.leader()) || people.stream().anyMatch(parties::containsKey)) continue;
            var party = new Party(kept);
            for (UUID id : people) { parties.put(id, party); absent.put(id, until); }
        }
    }
}
