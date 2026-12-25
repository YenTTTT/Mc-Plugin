package com.customrpg.rewards;

import com.customrpg.CustomRPG;
import com.customrpg.managers.PlayerStatsManager;
import com.customrpg.party.PartyService;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RewardsTest {
    private final CustomRPG plugin = mock(CustomRPG.class);
    private final Server server = mock(Server.class);
    private final World world = mock(World.class);
    private PartyService parties;
    private KillCredit credit;
    private LivingEntity mob;

    @BeforeEach void setup() {
        when(plugin.getServer()).thenReturn(server);
        when(server.getPluginManager()).thenReturn(mock(org.bukkit.plugin.PluginManager.class));
        parties = new PartyService(plugin);
        when(plugin.getParties()).thenReturn(parties);
        credit = new KillCredit(plugin);
        mob = mock(LivingEntity.class);
        when(mob.getUniqueId()).thenReturn(UUID.randomUUID());
        when(mob.getWorld()).thenReturn(world);
        when(mob.getLocation()).thenReturn(new Location(world, 0, 64, 0));
    }
    private Player player(double x) {
        Player player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenReturn(new Location(world, x, 64, 0));
        when(server.getPlayer(id)).thenReturn(player);
        return player;
    }

    @Test void everybodyWhoFoughtSharesTheKillAndABystandersArrowDoesNotCount() {
        Player strong = player(5), weak = player(6), bystander = player(7), far = player(90);
        credit.record(mob, strong, 900);
        credit.record(mob, weak, 80);
        credit.record(mob, bystander, 20);
        credit.record(mob, far, 500);
        assertEquals(List.of(strong, weak), credit.fighters(mob, strong));
        assertTrue(credit.fighters(mob, bystander).contains(bystander), "the one who struck last always counts");
    }
    /** Somebody fell in the last phase and is on the way back from the village. */
    @Test void aBossBelongsToEverybodyWhoFoughtItWhereverTheyAreNow() {
        Player last = player(5), fallen = player(400), spectator = player(6);
        credit.record(mob, last, 500); credit.record(mob, fallen, 400); credit.record(mob, spectator, 10);
        assertEquals(List.of(last, fallen), credit.slain(mob, "boss_mill", "BOSS", 10, last).credited());
        assertEquals(List.of(last), credit.slain(mob, "grain_thief", "ELITE", 10, last).credited());
    }
    @Test void partyMembersNearbyAreCreditedEvenWhenTheyOnlyHealed() {
        Player fighter = player(5), healer = player(20), absent = player(60), stranger = player(10);
        assertTrue(parties.join(fighter, healer));
        assertTrue(parties.join(fighter, absent));
        credit.record(mob, fighter, 100);
        var event = credit.slain(mob, "faceless_scout", "NORMAL", 4, fighter);
        assertEquals(List.of(fighter), event.fighters());
        assertEquals(Set.of(fighter, healer), Set.copyOf(event.credited()));
        assertFalse(event.credited().contains(stranger));
        verify(server.getPluginManager()).callEvent(event);
    }
    /** Chests, places by the road and events. Quests pay everybody on his own. */
    @Test void aPartySharesTheExperienceOfWhatItFinds() {
        Map<Player, Long> learned = new HashMap<>();
        var stats = mock(PlayerStatsManager.class);
        when(plugin.getPlayerStatsManager()).thenReturn(stats);
        doAnswer(call -> learned.merge(call.getArgument(0), call.getArgument(1), Long::sum)).when(stats).addExp(any(), anyLong());
        Player finder = player(0), friend = player(40), far = player(100), stranger = player(1);
        parties.join(finder, friend); parties.join(finder, far);

        new Reward(300, 0, List.of()).share(plugin, finder);
        assertEquals(Map.of(finder, 150L, friend, 150L), learned);
        verify(friend).sendMessage(argThat((Component line) -> PlainTextComponentSerializer.plainText().serialize(line).equals("隊友分你 經驗 +150")));
        learned.clear();
        Reward.share(plugin, Map.of(finder, new Reward(100, 0, List.of()), friend, new Reward(50, 0, List.of()), stranger, new Reward(70, 0, List.of())));
        assertEquals(Map.of(finder, 75L, friend, 75L, stranger, 70L), learned, "whoever earned something at the same moment is paid once");
        verify(friend, times(2)).sendMessage(any(Component.class));
        learned.clear();
        new Reward(300, 0, List.of()).grant(plugin, finder);
        assertEquals(Map.of(finder, 300L), learned, "a quest is not shared");
        learned.clear();
        new Reward(0, 0, List.of()).share(plugin, finder);
        assertEquals(Map.of(), learned); verify(friend, times(2)).sendMessage(any(Component.class));
    }
    @Test void partiesHaveALimitALeaderAndEndWhenOneIsLeft() {
        Player leader = player(0), second = player(0);
        assertFalse(parties.join(leader, leader));
        assertTrue(parties.join(leader, second));
        assertFalse(parties.join(leader, second), "already inside");
        for (int i = 2; i < PartyService.MAX_MEMBERS; i++) assertTrue(parties.join(leader, player(0)));
        assertFalse(parties.join(leader, player(0)), "full");
        assertTrue(parties.together(leader, second));
        assertTrue(parties.leave(leader.getUniqueId()));
        assertEquals(second.getUniqueId(), parties.of(second.getUniqueId()).leader());
        assertFalse(parties.together(leader, second));
        Player a = player(0), b = player(0);
        parties.join(a, b);
        parties.leave(b.getUniqueId());
        assertNull(parties.of(a.getUniqueId()), "a party of one is no party");
        assertEquals(List.of(a), parties.members(a));
    }
    @Test void rewardsAreWrittenInOneLineEach() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("r: {xp: 120, talent-points: 1, items: ['vanilla:emerald*4-6', 'weapon:bell_hammer@0.25', 'gear:dawn_t1_sword']}");
        var reward = Reward.parse(yaml.getConfigurationSection("r"));
        assertEquals(new Reward(120, 1, List.of(new Reward.Entry("vanilla:emerald", 4, 6, 1), new Reward.Entry("weapon:bell_hammer", 1, 1, .25),
                new Reward.Entry("gear:dawn_t1_sword", 1, 1, 1))), reward);
        assertEquals(60, reward.scaled(.5).xp());
        for (int i = 0; i < 200; i++) assertTrue(reward.items().get(0).roll(ThreadLocalRandom.current()) >= 4);
        assertTrue(Reward.parse(null).empty());
        for (String bad : List.of("emerald", "vanilla:emerald*0", "vanilla:emerald*6-4", "vanilla:emerald@2", ""))
            assertThrows(IllegalArgumentException.class, () -> Reward.Entry.parse(bad), bad);
    }
}
