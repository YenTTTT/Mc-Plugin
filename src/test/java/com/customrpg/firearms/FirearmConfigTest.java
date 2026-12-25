package com.customrpg.firearms;

import com.customrpg.CustomRPG;
import com.customrpg.balance.*;
import com.customrpg.managers.*;
import com.customrpg.players.PlayerStats;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FirearmConfigTest {
    @TempDir Path directory;
    CustomRPG plugin; ConfigManager config; WeaponManager weapons;
    @BeforeEach void load() throws Exception {
        plugin=mock(CustomRPG.class); when(plugin.getName()).thenReturn("CustomRPG"); when(plugin.namespace()).thenReturn("customrpg");
        when(plugin.getDataFolder()).thenReturn(directory.toFile()); var logger=java.util.logging.Logger.getAnonymousLogger();
        logger.setLevel(java.util.logging.Level.OFF); when(plugin.getLogger()).thenReturn(logger);
        doAnswer(i->{String path=i.getArgument(0); Path to=directory.resolve(path);Files.createDirectories(to.getParent());Files.copy(Path.of("src/main/resources").resolve(path),to);return null;}).when(plugin).saveResource(anyString(),eq(false));
        config=new ConfigManager(plugin); weapons=spy(new WeaponManager(plugin,config)); when(plugin.getWeaponManager()).thenReturn(weapons);
    }
    @Test void existingInstallationsLoadSixNewWeaponsWithIncreasingLevelsDamageAndRangeWithoutReplacingConfig() throws Exception {
        int[] levels={1,10,20,30,45,60}; double[] damage={12.16,18.316,25.156,31.996,42.256,52.516};
        String[] ids={"musket_recruit","musket_copper","musket_steel","musket_runic","musket_starhunter","musket_dawn"};
        assertEquals(6,config.getAllWeapons().keySet().stream().filter(id->id.startsWith("musket_")).count());
        double lastRange=0;
        for(int i=0;i<ids.length;i++) {
            var weapon=weapons.getWeaponData(ids[i]); assertNotNull(weapon); assertEquals(Material.CROSSBOW,weapon.getMaterial());
            assertEquals(WeaponManager.WeaponCategory.FIREARM,weapon.getCategory()); assertEquals(levels[i],weapon.getMinLevel());
            assertEquals(damage[i],weapon.getDoubleExtra("base-damage",0),1e-8);
            double range=weapon.getDoubleExtra("firearm-range",0); assertTrue(range>lastRange); lastRange=range;
        }
        Path file=directory.resolve("config/weapons/types/firearms.yml");
        String customized=Files.readString(file).replace("range: 24","range: 25"); Files.writeString(file,customized);
        new ConfigManager(plugin); assertEquals(customized,Files.readString(file));
        assertEquals(WeaponManager.WeaponCategory.BOW,WeaponManager.WeaponCategory.detectFromMaterial(Material.CROSSBOW,false));
    }
    @Test void actualCombatCalculatorUsesWeaponLevelAndAgilityWhileStrengthAndMagicDoNotIncreaseGunDamage() {
        Player player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID()); var stats=new PlayerStats(); stats.setLevel(60);
        var sm=mock(PlayerStatsManager.class); when(plugin.getPlayerStatsManager()).thenReturn(sm); when(sm.getStats(player)).thenReturn(stats);
        var item=mock(ItemStack.class); when(item.getType()).thenReturn(Material.CROSSBOW);
        var balance=new CombatBalance(plugin,()->1);
        double previous=0;
        for(String id:List.of("musket_recruit","musket_copper","musket_steel","musket_runic","musket_starhunter","musket_dawn")) {
            doReturn(id).when(weapons).getWeaponKey(item); var attack=balance.calculate(player,item,1,1);
            assertEquals(InitialBalanceModel.Weapon.FIREARM,attack.weapon()); assertTrue(attack.damage()>previous); previous=attack.damage();
        }
        doReturn("musket_recruit").when(weapons).getWeaponKey(item);
        double base=balance.calculate(player,item,1,1).damage(); stats.setAgility(50);
        double agile=balance.calculate(player,item,1,1).damage(); assertEquals(base+19,agile,1e-8);
        stats.setStrength(10000); stats.setMagic(10000); assertEquals(agile,balance.calculate(player,item,1,1).damage(),1e-8);
    }
}
