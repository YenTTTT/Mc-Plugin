package com.customrpg.balance;

import com.customrpg.equipment.*;
import com.customrpg.managers.WeaponManager;
import com.customrpg.players.*;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BalanceItemRulesTest {
    @Test void sixPiecesComeToTheKitOfTheirLevelAndEveryOneHasAShare() {
        for(int level=1;level<=60;level++) {
            var total=new EnumMap<EquipmentAttribute,Double>(EquipmentAttribute.class);
            for(var slot:List.of(EquipmentSlot.HELMET,EquipmentSlot.CHESTPLATE,EquipmentSlot.LEGGINGS,EquipmentSlot.BOOTS,EquipmentSlot.RING_1,EquipmentSlot.NECKLACE)) {
                var attrs=BalanceItemRules.equipment(level,slot,EquipmentAttribute.STRENGTH);
                assertTrue(attrs.size()>=(slot.isArmor()?3:2)&&attrs.values().stream().allMatch(value->value>=1),slot+" of level "+level+attrs);
                attrs.forEach((key,value)->total.merge(key,value,Double::sum));
            }
            var expected=BalanceItemRules.kit(level); var measured=InitialBalanceModel.referenceGear(level);
            assertTrue(expected.primary()>measured.primary()&&expected.vitality()>measured.vitality()&&expected.defense()>=measured.defense(),"whoever dresses is ahead of the monsters");
            assertEquals(expected.primary(),total.getOrDefault(EquipmentAttribute.STRENGTH,0.0));
            assertEquals(expected.vitality(),total.getOrDefault(EquipmentAttribute.VITALITY,0.0));
            assertEquals(expected.defense(),total.getOrDefault(EquipmentAttribute.DEFENSE,0.0));
        }
    }
    @Test void ancientHighDamageWeaponsRetainIdentityAndMechanicsButUseCanonicalAttackAndSpeed() {
        var old=new WeaponManager.WeaponData("ancient","Name",Material.DIAMOND_SWORD,100,"burn",List.of("lore"),7,true,
                new HashMap<>(Map.of("base-damage",99999.0,"attack-speed",30,"two-handed",true)),58,
                WeaponManager.WeaponRarity.MYTHIC,WeaponManager.WeaponCategory.TWO_HAND_SWORD);
        var balanced=BalanceItemRules.normalize(old);
        assertEquals("ancient",balanced.getKey());
         assertEquals(-3.1,balanced.getDoubleExtra("attack-speed",0),1e-9);
        assertEquals(InitialBalanceModel.weaponAttack(58,InitialBalanceModel.Weapon.GREATSWORD),balanced.getDoubleExtra("base-damage",0));
        assertEquals(99999,old.getDoubleExtra("base-damage",0)); // The config object is not mutated.
    }
    @Test void whatIsHeldAndWornAddsMoreWithLevelAndRarity() {
        var both=List.of(Stat.MAGIC,Stat.SPIRIT);
        assertEquals(Map.of(Stat.MAGIC,3,Stat.SPIRIT,2),BalanceItemRules.held(1,WeaponManager.WeaponRarity.COMMON,both));
        assertEquals(Map.of(Stat.MAGIC,27,Stat.SPIRIT,13),BalanceItemRules.held(60,WeaponManager.WeaponRarity.MYTHIC,both));
        for (var rarity:WeaponManager.WeaponRarity.values()) for (int level=2;level<=60;level++) {
            var now=BalanceItemRules.held(level,rarity,both); var before=BalanceItemRules.held(level-1,rarity,both);
            assertTrue(now.get(Stat.MAGIC)>=before.get(Stat.MAGIC)&&now.get(Stat.MAGIC)>now.get(Stat.SPIRIT),rarity+" "+level+" "+now);
        }
        for (var slot:EquipmentSlot.values()) if (!slot.isWeapon()) for (int level=1;level<=60;level++) for (var rarity:EquipmentRarity.values()) {
            int own=BalanceItemRules.own(level,slot,rarity);
            assertTrue(own>=(slot.isArmor()?1:2)&&own<=(slot.isArmor()?6:8),slot+" "+level+" "+rarity+" adds "+own); assertTrue(level==1||own>=BalanceItemRules.own(level-1,slot,rarity));
        }
    }
    @Test void theAttributeOfAWeaponIsTheOneItHitsWith() {
        for (var category:WeaponManager.WeaponCategory.values()) assertEquals(PointAdvice.of(BalanceItemRules.weapon(category).primary),BalanceItemRules.main(category));
        assertEquals(Stat.MAGIC,BalanceItemRules.main(WeaponManager.WeaponCategory.STAFF)); assertEquals(Stat.AGILITY,BalanceItemRules.main(WeaponManager.WeaponCategory.BOW)); assertEquals(Stat.STRENGTH,BalanceItemRules.main(WeaponManager.WeaponCategory.AXE));
    }
    @Test void vanillaMaterialProgressionDoesNotScaleAutomaticallyWithItsHolder() {
        assertEquals(1,BalanceItemRules.vanillaLevel("WOODEN_SWORD")); assertEquals(18,BalanceItemRules.vanillaLevel("IRON_SWORD"));
        assertEquals(38,BalanceItemRules.vanillaLevel("DIAMOND_SWORD")); assertEquals(58,BalanceItemRules.vanillaLevel("NETHERITE_SWORD"));
        assertTrue(BalanceItemRules.equipment(60,EquipmentSlot.MAIN_HAND,EquipmentAttribute.STRENGTH).isEmpty());
    }
}
