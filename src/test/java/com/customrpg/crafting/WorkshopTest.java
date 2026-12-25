package com.customrpg.crafting;

import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static com.customrpg.crafting.Workshop.Answer.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WorkshopTest {
    @TempDir Path folder;
    private CraftStage stage;
    private Workshop workshop;
    @BeforeEach void build() { stage = new CraftStage(folder); workshop = stage.module.workshop(); }
    private Formula formula(String id) { return Objects.requireNonNull(stage.module.formulas().get(id), id); }
    private void bring(Formula formula) { formula.needs().forEach(need -> stage.give(need.refs().getFirst(), need.amount())); }

    @Test void everyRecipeTakesExactlyItsIngredientsAndGivesItsResult() {
        for (Formula formula : stage.module.formulas().all().values()) {
            Arrays.fill(stage.bag, null);
            bring(formula);
            stage.give("vanilla:bone", 3);
            assertEquals(DONE, workshop.make(stage.player, formula), formula.id());
            assertEquals(2, Arrays.stream(stage.bag).filter(Objects::nonNull).count(), formula.id());
            assertEquals(3, stage.count("vanilla:bone"));
            if (formula.result().startsWith("gear:")) assertEquals(1, stage.count(formula.result()), formula.id() + " is not known for what it is");
            if (formula.id().endsWith("_ring")) assertTrue(Arrays.stream(stage.bag).anyMatch(item -> item != null && item.getType() == com.customrpg.equipment.EquipmentItems.TRINKET), "A right click puts it on");
            assertEquals(MISSING, workshop.make(stage.player, formula));
        }
    }
    @Test void nothingIsTakenWhenSomethingIsMissingOrTheBagIsFull() {
        Formula sword = formula("dawn_t1_sword");
        stage.give("material:dawn_essence_t1", 3);
        String before = stage.content();
        assertEquals(MISSING, workshop.make(stage.player, sword));
        assertEquals(before, stage.content());
        stage.give("material:binding_t1", 60);
        stage.bag[0].setAmount(64);
        for (int i = 0; i < stage.bag.length; i++) if (stage.bag[i] == null) stage.bag[i] = TestItems.of(Material.BONE, 64);
        before = stage.content();
        assertEquals(FULL, workshop.make(stage.player, sword));
        assertEquals(before, stage.content());
    }
    @Test void aFifthTierTakesEitherOfItsTwoCores() {
        for (String core : List.of("core_arena", "core_forge")) {
            Arrays.fill(stage.bag, null);
            stage.give("material:ember_essence_t5", 10).give("material:binding_t5", 10).give("material:" + core, 1);
            assertEquals(DONE, workshop.make(stage.player, formula("ember_t5_sword")), core);
            assertEquals(0, stage.count("material:" + core));
        }
    }
    @Test void aNamedEmeraldOrPotionIsNoIngredient() {
        bring(formula("potion_health_crude"));
        for (ItemStack item : stage.bag) if (item != null && item.getType() == Material.WHEAT) item.editMeta(meta -> meta.displayName(net.kyori.adventure.text.Component.text("獎狀")));
        assertEquals(MISSING, workshop.make(stage.player, formula("potion_health_crude")));
    }
    @Test void upgradingKeepsHalfOfTheEnhancement() {
        stage.bag[7] = stage.module.items().product("dawn_t2_sword", 5);
        var next = workshop.next(stage.module.catalog().gear().get("dawn_t2_sword"));
        assertEquals("dawn_t3_sword", next.id());
        assertEquals(MISSING, workshop.upgrade(stage.player, 7, "dawn_t2_sword"));
        workshop.price(next).forEach(need -> stage.give(need.refs().getFirst(), need.amount()));
        assertEquals(GONE, workshop.upgrade(stage.player, 8, "dawn_t2_sword"), "Somebody moved it");
        assertEquals(DONE, workshop.upgrade(stage.player, 7, "dawn_t2_sword"));
        assertEquals("dawn_t3_sword", stage.module.items().productId(stage.bag[7]));
        assertEquals(3, CraftingItems.enhanced(stage.bag[7]));
        assertEquals(1, Arrays.stream(stage.bag).filter(Objects::nonNull).count(), "The price is gone, nothing else is");
    }
    @Test void theSixthTierForgetsItsPeopleAndTheSeventhIsTheEnd() {
        var gear = stage.module.catalog().gear();
        for (String line : List.of("dawn", "deep", "ember")) assertEquals("nameless_t7_bow", workshop.next(gear.get(line + "_t6_bow")).id());
        assertNull(workshop.next(gear.get("nameless_t7_bow")));
        // Upgrading never costs more than making the thing anew.
        for (var piece : gear.values()) if (workshop.next(piece) != null) {
            var next = workshop.next(piece);
            int anew = formula(next.id()).needs().stream().filter(need -> need.refs().contains("material:" + next.essence())).mapToInt(Need::amount).sum();
            assertTrue(workshop.price(next).getFirst().amount() <= anew);
        }
    }

    // ---- the book

    @Test void theBookMakesThingsWithOneClick() {
        stage.level(1).give("material:dawn_essence_t1", 3).give("material:binding_t1", 2);
        new CraftingBrowser(stage.plugin, stage.player, stage.module).open();
        stage.click(stage.find("麵包長刀"), ClickType.LEFT);
        stage.click(stage.find("動手"), ClickType.LEFT);
        assertEquals(1, stage.count("gear:dawn_t1_sword"));
        stage.click(stage.find("動手"), ClickType.LEFT);
        assertEquals(1, stage.count("gear:dawn_t1_sword"), "There is nothing left to make a second one of");
        assertTrue(stage.told.getLast().startsWith("材料不夠"));
    }
    @Test void everyPageOfTheBookOpens() {
        stage.level(60).give("gear:dawn_t2_sword", 1).give("gear:deep_t6_ring", 1);
        for (var tab : CraftingBrowser.Tab.values()) {
            new CraftingBrowser(stage.plugin, stage.player, stage.module).on(tab).open();
            assertTrue(java.util.stream.IntStream.range(9, 45).anyMatch(slot -> stage.open.getItem(slot) != null), tab.name());
        }
        stage.click(stage.find("城衛長劍"), ClickType.LEFT);
        stage.click(stage.find("升階"), ClickType.LEFT);
        assertEquals(1, stage.count("gear:dawn_t2_sword"));
    }
    @Test void noClickMovesAnything() {
        stage.level(20);
        var dice = new Random(13);
        new CraftingBrowser(stage.plugin, stage.player, stage.module).open();
        ClickType[] odd = Arrays.stream(ClickType.values()).filter(type -> type != ClickType.LEFT && type != ClickType.RIGHT && type != ClickType.SHIFT_LEFT && type != ClickType.SHIFT_RIGHT).toArray(ClickType[]::new);
        stage.give("material:dawn_essence_t3", 30).give("material:binding_t3", 30);
        String before = stage.content();
        for (int i = 0; i < 600; i++) verify(stage.click(dice.nextInt(90), odd[dice.nextInt(odd.length)])).setCancelled(true);
        verify(stage.drag()).setCancelled(true);
        assertEquals(before, stage.content());
        // Clicks on our own buttons may make something, but only out of what was there.
        for (int i = 0; i < 1500 && stage.open != null; i++) stage.click(dice.nextInt(90), dice.nextBoolean() ? ClickType.LEFT : ClickType.SHIFT_LEFT);
        int worth = stage.count("material:dawn_essence_t3") + stage.ground.size() * 1000;
        for (ItemStack item : stage.bag) {
            String id = stage.module.items().productId(item);
            if (id != null) for (Need need : formula(id).needs()) if (need.refs().contains("material:dawn_essence_t3")) worth += need.amount();
        }
        assertEquals(30, worth, stage.content());
    }

    // ---- the bench

    @Test void theBenchLearnsAllRecipesAtOnce() {
        stage.module.recipes().register();
        verify(stage.server, times(stage.module.formulas().all().size())).addRecipe(any(), eq(false));
        verify(stage.server, times(1)).updateRecipes();
        verify(stage.server, never()).addRecipe(any(), eq(true));
        assertEquals(List.of(), stage.warnings);
        assertEquals(stage.module.formulas().all().size(), stage.module.recipes().count());
    }
    private PrepareItemCraftEvent lay(Recipe recipe, ItemStack... grid) {
        var event = mock(PrepareItemCraftEvent.class);
        var bench = mock(CraftingInventory.class);
        when(bench.getMatrix()).thenReturn(grid);
        when(event.getInventory()).thenReturn(bench);
        when(event.getRecipe()).thenReturn(recipe);
        stage.module.recipes().onPrepare(event);
        return event;
    }
    @Test void vanillaRecipesNeverEatWhatIsOurs() {
        stage.module.recipes().register();
        ItemStack essence = stage.module.items().material("dawn_essence_t1", 1), sword = stage.module.items().product("dawn_t1_sword");
        var vanilla = mock(ShapedRecipe.class);
        when(vanilla.getKey()).thenReturn(org.bukkit.NamespacedKey.minecraft("recovery_compass"));
        verify(lay(vanilla, essence).getInventory()).setResult(null);
        verify(lay(vanilla, sword, sword).getInventory()).setResult(null);
        verify(lay(vanilla, TestItems.of(Material.WHEAT, 1)).getInventory(), never()).setResult(null);
        var ours = mock(ShapedRecipe.class);
        when(ours.getKey()).thenReturn(CraftingRecipes.key(formula("dawn_t1_sword")));
        verify(lay(ours, essence).getInventory(), never()).setResult(null);
        verify(lay(ours, essence, sword).getInventory()).setResult(null);
    }
    /** Nine disc fragments make a record. Nine of our essences are disc fragments to the crafter. */
    @Test void theCrafterSwallowsNothingOfOurs() {
        stage.module.recipes().register();
        ItemStack essence = stage.module.items().material("dawn_essence_t1", 9);
        for (boolean ours : new boolean[]{false, true}) {
            var recipe = mock(ShapedRecipe.class);
            when(recipe.getKey()).thenReturn(ours ? CraftingRecipes.key(formula("dawn_t1_sword")) : org.bukkit.NamespacedKey.minecraft("music_disc_5"));
            var crafter = mock(org.bukkit.block.Crafter.class);
            var inside = mock(org.bukkit.inventory.Inventory.class);
            when(crafter.getInventory()).thenReturn(inside);
            when(inside.getContents()).thenReturn(new ItemStack[]{essence, null});
            var block = mock(org.bukkit.block.Block.class);
            when(block.getState()).thenReturn(crafter);
            var event = new org.bukkit.event.block.CrafterCraftEvent(block, recipe, TestItems.of(Material.STONE, 1));
            stage.module.recipes().onCrafter(event);
            assertEquals(!ours, event.isCancelled());
        }
    }
    @Test void oneLearnsWhatOneCarriesTheIngredientsOf() {
        stage.module.recipes().register();
        stage.give("material:dawn_essence_t1", 1).give("material:binding_t1", 1);
        stage.module.recipes().learn(stage.player);
        verify(stage.player).discoverRecipes(argThat(keys -> keys.size() == 16 && keys.contains(CraftingRecipes.key(formula("dawn_t1_bow"))) && keys.contains(CraftingRecipes.key(formula("twist_binding_t2")))));
    }
    @Test void oldMaterialsComeAlongWithTheirNumberAndTheirMark() {
        ItemStack old = TestItems.of(Material.STRING, 17);
        old.editMeta(meta -> meta.getPersistentDataContainer().set(CraftingItems.MATERIAL, PersistentDataType.STRING, "monster_binding_t3"));
        var crafts = new OldCrafts(stage.module.catalog(), stage.module.items());
        ItemStack fresh = crafts.renew(old);
        assertEquals("binding_t3", stage.module.items().materialId(fresh));
        assertEquals(17, fresh.getAmount());
        assertNull(crafts.renew(fresh), "What is right stays as it is");
        assertNull(crafts.renew(TestItems.of(Material.STRING, 3)));
    }
    @Test void theToolThatMarkedZonesIsTakenBack() {
        ItemStack tool = TestItems.of(Material.BREEZE_ROD, 1), rod = TestItems.of(Material.BREEZE_ROD, 4);
        tool.editMeta(meta -> meta.getPersistentDataContainer().set(OldCrafts.ZONE_TOOL, PersistentDataType.BOOLEAN, true));
        rod.editMeta(meta -> meta.displayName(net.kyori.adventure.text.Component.text("風棒")));
        ItemStack[] all = everything();
        all[2] = tool;
        all[3] = rod;
        new OldCrafts(stage.module.catalog(), stage.module.items()).onJoin(new org.bukkit.event.player.PlayerJoinEvent(stage.player, net.kyori.adventure.text.Component.empty()));
        assertNull(all[2]);
        assertSame(rod, all[3], "An ordinary rod stays");
    }
    @Test void oldArmourIsExchangedOnTheBodyTooAndOldThingsFromAChestWhenItCloses() {
        ItemStack[] all = everything();
        var crafts = new OldCrafts(stage.module.catalog(), stage.module.items());
        all[38] = old(CraftingItems.PRODUCT, "forge_plains_t2_chestplate");
        all[40] = old(CraftingItems.PRODUCT, "forge_plains_t2_sword");
        crafts.onJoin(new org.bukkit.event.player.PlayerJoinEvent(stage.player, net.kyori.adventure.text.Component.empty()));
        assertEquals("dawn_t2_chestplate", stage.module.items().productId(all[38]));
        assertEquals("dawn_t2_sword", stage.module.items().productId(all[40]));
        all[3] = old(CraftingItems.MATERIAL, "boss_core_t1");
        var closed = mock(org.bukkit.event.inventory.InventoryCloseEvent.class);
        when(closed.getPlayer()).thenReturn(stage.player);
        crafts.onClose(closed);
        assertEquals("core_mill", stage.module.items().materialId(all[3]));
    }
    @Test void theFrozenMerchantsOfOldLeaveAndVillagersStay() {
        var merchant = mock(org.bukkit.entity.Villager.class);
        var villager = mock(org.bukkit.entity.Villager.class);
        var mark = TestItems.container();
        var none = TestItems.container();
        mark.set(new org.bukkit.NamespacedKey("customrpg", "village_merchant"), PersistentDataType.STRING, "v");
        when(merchant.getPersistentDataContainer()).thenReturn(mark);
        when(villager.getPersistentDataContainer()).thenReturn(none);
        new OldCrafts(stage.module.catalog(), stage.module.items()).onLoad(new org.bukkit.event.world.EntitiesLoadEvent(mock(org.bukkit.Chunk.class), java.util.List.of(merchant, villager)));
        verify(merchant).remove();
        verify(villager, never()).remove();
    }
    /** The bag with what is worn and held in the other hand. */
    private ItemStack[] everything() {
        ItemStack[] all = new ItemStack[41];
        var inventory = mock(org.bukkit.inventory.PlayerInventory.class);
        when(inventory.getContents()).thenAnswer(call -> all.clone());
        doAnswer(call -> all[call.<Integer>getArgument(0)] = call.getArgument(1)).when(inventory).setItem(anyInt(), any());
        when(stage.player.getInventory()).thenReturn(inventory);
        return all;
    }
    private static ItemStack old(org.bukkit.NamespacedKey key, String id) {
        ItemStack item = TestItems.of(Material.STRING, 1);
        item.editMeta(meta -> meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, id));
        return item;
    }
    @Test void aFileNobodyCanReadIsReplacedByTheOneInTheJar() throws Exception {
        java.nio.file.Files.writeString(folder.resolve("config/potions.yml"), "potions: [oops\n  x: {");
        var again = new CraftingModule(stage.plugin);
        assertEquals(10, again.potions().catalog().potions().size());
        assertTrue(stage.warnings.stream().anyMatch(text -> text.contains("potions.yml")));
    }
}
