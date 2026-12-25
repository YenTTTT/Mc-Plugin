package com.customrpg;

import com.customrpg.balance.*;
import com.customrpg.commands.*;
import com.customrpg.config.ContentFiles;
import com.customrpg.config.ContentRelease;
import com.customrpg.crafting.CraftingModule;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownWorld;
import com.customrpg.equipment.EquipmentManager;
import com.customrpg.equipment.effect.GearEffects;
import com.customrpg.gui.*;
import com.customrpg.hud.Sidebar;
import com.customrpg.items.ItemRefs;
import com.customrpg.items.Menu;
import com.customrpg.items.shop.Shops;
import com.customrpg.items.weapon.WeaponService;
import com.customrpg.listeners.*;
import com.customrpg.managers.*;
import com.customrpg.mobs.*;
import com.customrpg.mobs.combat.MonsterCombat;
import com.customrpg.party.PartyDesk;
import com.customrpg.party.PartyService;
import com.customrpg.players.LevelUp;
import com.customrpg.races.RaceManager;
import com.customrpg.races.RacialSkillManager;
import com.customrpg.rewards.KillCredit;
import com.customrpg.talents.runtime.TalentRuntimes;
import com.customrpg.talents.series.AllSeries;
import com.customrpg.vfx.BukkitVfxService;
import com.customrpg.vfx.VfxCommand;
import com.customrpg.world.ZoneListener;
import com.customrpg.worldevent.bloodmoon.BloodMoonSky;
import com.customrpg.worldevent.WorldEventCommand;
import com.customrpg.worldevent.WorldEventManager;
import com.customrpg.utils.Explain;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.logging.Level;

/**
 * Builds every service once, in the order they depend on each other, and takes them down in reverse.
 * A service registers its own clean-up with {@link #onStop} next to the line that starts it.
 */
public class CustomRPG extends JavaPlugin {
    private final Deque<Runnable> stops = new ArrayDeque<>();

    private ConfigManager configManager;
    private PlayerStatsManager statsManager;
    private CombatBalance combatBalance;
    private CrownWorld crownWorld;
    private WorldZoneManager worldZoneManager;
    private ProtectionAreaManager protectionAreaManager;
    private MobLeashManager mobLeashManager;
    private PartyService parties;
    private PartyDesk partyDesk;
    private KillCredit killCredit;
    private ItemRefs itemRefs;
    private WeaponManager weaponManager;
    private WeaponService weaponService;
    private EquipmentManager equipmentManager;
    private GearEffects gearEffects;
    private EquipmentGUI equipmentGUI;
    private CraftingModule craftingModule;
    private Shops shops;
    private Sidebar sidebar;
    private MobBrains mobBrains;
    private MobManager mobManager;
    private MobRewards mobRewards;
    private MonsterCombat monsterCombat;
    private Herd herd;
    private BossBarManager bossBarManager;
    private DamageNumbers damageNumbers;
    private ManaManager manaManager;
    private ManaDisplayManager manaDisplayManager;
    private RaceManager raceManager;
    private RaceGUI raceGUI;
    private RacialSkillManager racialSkillManager;
    private TalentManager talentManager;
    private TalentTreeGUI talentTreeGUI;
    private TalentMainMenuGUI talentMainMenuGUI;
    private TalentRuntimes talentRuntimes;
    private TalentSkillManager talentSkillManager;
    private SkillBarManager skillBarManager;
    private SkillBarListener skillBarListener;
    private StatsGUI statsGUI;
    private MenuGUI menuGUI;
    private BukkitVfxService vfxService;
    private BalanceCombatListener balanceCombatListener;
    private BalanceItemRefresh balanceItemRefresh;
    private WorldEventManager worldEventManager;
    private CrownModule crownModule;

    @Override
    public void onLoad() {
        try { BloodMoonSky.install(this); }
        catch (java.io.IOException error) { getLogger().warning("[BloodMoon] 裝不上紅色天空的資料包：" + Explain.why(error)); }
    }

    @Override
    public void onEnable() {
        if (!renewContent()) return;
        followJar();
        createServices();
        registerListeners();
        registerCommands();

        worldEventManager = new WorldEventManager(this);
        startPart("世界事件", worldEventManager::start, worldEventManager::shutdown);
        var events = new WorldEventCommand(this, worldEventManager);
        command("events", events);
        command("mmorpg", events);

        crownModule = new CrownModule(this, crownWorld);
        startPart("碎冠紀元的劇情", crownModule::start, crownModule::shutdown);
        command("quest", crownModule.quests().journal());

        getLogger().info("CustomRPG " + getDescription().getVersion() + " 準備好了：" + weaponManager.getWeaponCount() + " 把武器、"
                + mobManager.getMobTypeCount() + " 種怪物、" + raceManager.getRaceCount() + " 個種族，"
                + (crownWorld.active() ? "故事世界是 " + crownWorld.world().getName() : "沒有載入故事世界"));
    }

    /** Old and new content files must never load together, so the plugin rather stays off when the old ones cannot be moved. */
    private boolean renewContent() {
        try {
            var old = ContentRelease.apply(getDataFolder().toPath(), java.time.LocalDateTime.now());
            if (old != null) getLogger().info("設定與內容檔已換成這一版。舊檔沒有刪除，放在 " + old);
            return true;
        } catch (java.io.IOException error) {
            getLogger().log(Level.SEVERE, "舊的內容檔搬不走，為了不讓新舊資料混在一起，插件先不啟動", error);
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
    }

    /** Without this a number changed in the sources would never reach a server that already has its files. What the owner changed stays. */
    private void followJar() {
        try { ContentFiles.apply(getDataFolder().toPath(), ContentFiles.bundled(getFile().toPath()), java.time.LocalDateTime.now()).lines().forEach(getLogger()::info); }
        catch (java.io.IOException error) { getLogger().warning("設定檔沒有跟著這一版更新，先用伺服器上原本的：" + Explain.why(error)); }
    }

    /** What started last stops first. One service that fails must not keep the others from saving. */
    @Override
    public void onDisable() {
        while (!stops.isEmpty()) {
            try { stops.pop().run(); }
            catch (RuntimeException error) { getLogger().log(Level.SEVERE, "有一個部分沒有收乾淨", error); }
        }
    }
    private void onStop(Runnable stop) { stops.push(stop); }
    /** Events and the story stand on top of everything else: a fault in one of them must not take fights, items and saved data down with it. */
    private void startPart(String name, Runnable start, Runnable stop) {
        onStop(stop);
        try { start.run(); }
        catch (RuntimeException error) { getLogger().log(Level.SEVERE, name + " 沒有啟動，其他部分照常", error); }
    }

    private void createServices() {
        configManager = new ConfigManager(this);
        statsManager = new PlayerStatsManager(this);
        statsManager.start();
        statsManager.onAscent(new LevelUp(this));
        onStop(statsManager::shutdown);
        combatBalance = new CombatBalance(this);

        crownWorld = new CrownWorld(this);
        crownWorld.start();
        worldZoneManager = new WorldZoneManager(this);
        protectionAreaManager = new ProtectionAreaManager(this);
        mobLeashManager = new MobLeashManager(this);
        parties = new PartyService(this);
        killCredit = new KillCredit(this);
        itemRefs = new ItemRefs(this);

        weaponManager = new WeaponManager(this);
        mobBrains = new MobBrains(this);
        mobManager = new MobManager(this, () -> MobKinds.load(new File(getDataFolder(), "config/mobs"), mobBrains::validate));
        mobRewards = new MobRewards(this);
        onStop(mobRewards::shutdown);

        statsGUI = new StatsGUI(this);
        onStop(() -> Window.Guard.closeAll(getServer().getOnlinePlayers()));
        equipmentManager = new EquipmentManager(this);
        equipmentGUI = new EquipmentGUI(this, equipmentManager);
        onStop(equipmentGUI::cleanup);
        manaManager = new ManaManager(this, statsManager);
        onStop(manaManager::stopRegenTask);

        talentManager = new TalentManager(this);
        onStop(talentManager::shutdown);
        talentRuntimes = new TalentRuntimes(this, AllSeries::create);
        talentManager.reloadConfigurations();
        talentRuntimes.targeting().party(parties::together);
        talentRuntimes.start();
        onStop(talentRuntimes::shutdown);
        talentTreeGUI = new TalentTreeGUI(this, talentManager);
        talentMainMenuGUI = new TalentMainMenuGUI(this, talentManager, talentTreeGUI);
        onStop(() -> { talentMainMenuGUI.cleanup(); talentTreeGUI.cleanup(); });
        talentSkillManager = new TalentSkillManager(this);
        weaponService = new WeaponService(this, weaponManager);
        gearEffects = talentRuntimes.add(new GearEffects(talentRuntimes));
        equipmentManager.effects(gearEffects);
        racialSkillManager = new RacialSkillManager(this);
        racialSkillManager.start();
        onStop(racialSkillManager::shutdown);
        // races.yml is checked against the skills above, so it is read after them.
        raceManager = new RaceManager(this);
        raceManager.start();
        raceGUI = new RaceGUI(this, raceManager);
        onStop(() -> { raceGUI.cleanup(); raceManager.shutdown(); });
        skillBarManager = new SkillBarManager();
        onStop(skillBarManager::cleanup);

        vfxService = new BukkitVfxService(this);
        vfxService.start();
        onStop(vfxService::shutdown);

        damageNumbers = new DamageNumbers(this);
        damageNumbers.start();
        onStop(damageNumbers::shutdown);
        manaDisplayManager = new ManaDisplayManager(this, statsManager);
        onStop(manaDisplayManager::shutdown);
        menuGUI = new MenuGUI(this);
        bossBarManager = new BossBarManager(this, mobManager);
        bossBarManager.start();
        onStop(bossBarManager::shutdown);
        monsterCombat = new MonsterCombat(this);
        monsterCombat.start();
        onStop(monsterCombat::shutdown);
        mobBrains.start();
        onStop(mobBrains::shutdown);
        herd = new Herd(this, mobManager, mobBrains);
        herd.start();
        onStop(herd::shutdown);

        sidebar = new Sidebar(this);
        sidebar.start();
        onStop(sidebar::shutdown);
        partyDesk = new PartyDesk(this, parties);
        onStop(partyDesk::shutdown);
        shops = new Shops(this);
        startPart("工坊", () -> { craftingModule = new CraftingModule(this); craftingModule.start(); }, () -> { if (craftingModule != null) craftingModule.shutdown(); });
        startPart("商店", shops::reload, () -> Menu.closeAll(this));
    }

    /**
     * Listeners of one priority run in the order they are registered, and damage depends on it: the weapon decides
     * the hit, races and talents change it, the balance model settles it, virtual health shows it.
     */
    private void registerListeners() {
        listen(new Menu.Clicks());
        listen(new ProtectAreaListener(protectionAreaManager));
        listen(new TalentItemListener(talentManager, talentSkillManager));
        weaponService.listeners().forEach(this::listen);
        listen(new VisualActorListener());
        listen(new DeathMessageListener());
        listen(new StatsListener(statsManager));
        listen(racialSkillManager);
        listen(monsterCombat);
        listen(mobBrains);
        listen(herd);
        listen(bossBarManager);

        listen(new Window.Guard());
        listen(equipmentGUI);
        listen(new EquipmentSyncListener(this, equipmentManager));
        listen(gearEffects);
        listen(talentTreeGUI);
        listen(talentMainMenuGUI);
        listen(new TalentListener(talentManager));
        listen(damageNumbers);
        listen(new ZoneListener(this));
        listen(new WildSpawns(this));
        listen(raceGUI);
        listen(new RaceListener(this, raceManager));
        skillBarListener = new SkillBarListener(this, skillBarManager);
        listen(skillBarListener);
        onStop(skillBarListener::cleanup);
        for (Player player : getServer().getOnlinePlayers()) skillBarManager.prepareHeldSlot(player);

        balanceCombatListener = new BalanceCombatListener(this, combatBalance);
        listen(balanceCombatListener);
        balanceCombatListener.start();
        onStop(balanceCombatListener::shutdown);
        listen(vfxService);
        balanceItemRefresh = new BalanceItemRefresh(this);
        listen(balanceItemRefresh);
        for (Player player : getServer().getOnlinePlayers()) { balanceItemRefresh.updateSpeed(player); equipmentManager.loadPlayerEquipment(player); }
        onStop(() -> getServer().getOnlinePlayers().forEach(balanceItemRefresh::removeSpeed));
        listen(killCredit);
        listen(new MobListener(this, mobManager, mobRewards));
    }
    private void listen(Listener listener) { getServer().getPluginManager().registerEvents(listener, this); }

    private void registerCommands() {
        partyDesk.start();
        command("rpgvfx", new VfxCommand(this, vfxService));
        command("weapon", new WeaponCommand(this, weaponManager));
        command("custommob", new MobCommand(this, mobManager, herd));
        command("rpg", new RpgCommand(this, statsGUI));
        command("stats", new StatsCommand(this, statsGUI));
        command("talent", new TalentCommand(this, talentManager, talentMainMenuGUI));
        command("equipment", new EquipmentCommand(this));
        command("protectarea", new ProtectAreaCommand(this, protectionAreaManager));
        command("race", new RaceCommand(this, raceManager, raceGUI));
        var menu = new MenuCommand(this, menuGUI);
        command("menu", menu);
        listen(menu);
        command("skillbar", new SkillBarCommand(skillBarManager, skillBarListener));
        command("mana", new ManaCommand(manaManager));
        listen(new OwnCommands(this));
    }
    /** Connects a command of plugin.yml. Executors that complete arguments do so. */
    public void command(String name, CommandExecutor executor) {
        var command = getCommand(name);
        if (command == null) { getLogger().warning("plugin.yml 少了指令 /" + name); return; }
        command.setExecutor(executor);
        if (executor instanceof TabCompleter completer) command.setTabCompleter(completer);
    }

    public ConfigManager getConfigManager() { return configManager; }
    public PlayerStatsManager getPlayerStatsManager() { return statsManager; }
    public CombatBalance getCombatBalance() { return combatBalance; }
    public CrownWorld getCrownWorld() { return crownWorld; }
    public CrownModule getCrownModule() { return crownModule; }
    public WorldZoneManager getWorldZoneManager() { return worldZoneManager; }
    public ProtectionAreaManager getProtectionAreaManager() { return protectionAreaManager; }
    public MobLeashManager getMobLeashManager() { return mobLeashManager; }
    public PartyService getParties() { return parties; }
    public KillCredit getKillCredit() { return killCredit; }
    public ItemRefs getItemRefs() { return itemRefs; }
    public WeaponManager getWeaponManager() { return weaponManager; }
    public WeaponService getWeaponService() { return weaponService; }
    public EquipmentManager getEquipmentManager() { return equipmentManager; }
    public GearEffects getGearEffects() { return gearEffects; }
    public BalanceItemRefresh getBalanceItemRefresh() { return balanceItemRefresh; }
    public EquipmentGUI getEquipmentGUI() { return equipmentGUI; }
    public CraftingModule getCraftingModule() { return craftingModule; }
    public Shops getShops() { return shops; }
    public Sidebar getSidebar() { return sidebar; }
    public MobManager getMobManager() { return mobManager; }
    public MobBrains getMobBrains() { return mobBrains; }
    public Herd getHerd() { return herd; }
    public MonsterCombat getMonsterCombat() { return monsterCombat; }
    public BalanceCombatListener getBalanceCombatListener() { return balanceCombatListener; }
    public BossBarManager getBossBarManager() { return bossBarManager; }
    public DamageNumbers getDamageNumbers() { return damageNumbers; }
    public ManaManager getManaManager() { return manaManager; }
    public ManaDisplayManager getManaDisplayManager() { return manaDisplayManager; }
    public RaceManager getRaceManager() { return raceManager; }
    public RaceGUI getRaceGUI() { return raceGUI; }
    public RacialSkillManager getRacialSkillManager() { return racialSkillManager; }
    public TalentManager getTalentManager() { return talentManager; }
    public TalentTreeGUI getTalentTreeGUI() { return talentTreeGUI; }
    public TalentMainMenuGUI getTalentMainMenuGUI() { return talentMainMenuGUI; }
    public TalentRuntimes getTalentRuntimes() { return talentRuntimes; }
    public TalentSkillManager getTalentSkillManager() { return talentSkillManager; }
    public SkillBarManager getSkillBarManager() { return skillBarManager; }
    public StatsGUI getStatsGUI() { return statsGUI; }
    public MenuGUI getMenuGUI() { return menuGUI; }
    public BukkitVfxService getVfxService() { return vfxService; }
    public WorldEventManager getWorldEventManager() { return worldEventManager; }
}
