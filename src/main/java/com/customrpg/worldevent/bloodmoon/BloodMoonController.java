package com.customrpg.worldevent.bloodmoon;

import com.customrpg.CustomRPG;
import com.customrpg.worldevent.core.*;
import com.customrpg.worldevent.mob.EventMobSpawner;
import com.customrpg.worldevent.persistence.WorldEventRepository;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.*;
import org.bukkit.persistence.PersistentDataType;
import java.io.*;
import java.util.*;

/** World-wide content, driven by the existing world-event ticker. No terrain or chunk tickets. */
public final class BloodMoonController implements Listener {
    private static final class Night {
        final WorldEventInstance event;
        final BloodMoonProgress progress=new BloodMoonProgress();
        final long dawn;
        int seconds,phase=-1,cursor;
        final Set<Integer> elitePhases=new HashSet<>();
        Night(WorldEventInstance event,long dawn) { this.event=event; this.dawn=dawn; }
    }
    private final CustomRPG plugin;
    private final WorldEventRepository repository;
    private final WorldEventManager manager;
    private final BloodMoonSettings settings;
    private final BloodMoonSky sky;
    private final Map<UUID,Night> nights=new LinkedHashMap<>();
    private final Random random=new Random();
    public BloodMoonController(CustomRPG plugin,WorldEventRepository repository,WorldEventManager manager,BloodMoonSettings settings) {
        this.plugin=plugin; this.repository=repository; this.manager=manager; this.settings=settings;
        sky=new BloodMoonSky(plugin);
    }
    public boolean enabled() { return settings.enabled(); }
    public int activeCount() { return nights.size(); }
    public boolean eligibleWorld(World world) {
        return world.getEnvironment()==World.Environment.NORMAL&&world.getDifficulty()!=Difficulty.PEACEFUL&&settings.night(world.getTime());
    }
    public String start(Location exact) throws IOException {
        World world=exact==null?plugin.getServer().getWorlds().stream().filter(this::eligibleWorld)
                .filter(w->w.getPlayers().stream().anyMatch(this::eligiblePlayer)).findFirst().orElse(null):exact.getWorld();
        if(world==null||!eligibleWorld(world)) return "§c血月只會在非和平難度主世界的夜晚降臨（"+settings.start()+"～"+settings.end()+" Tick）。";
        if(nights.containsKey(world.getUID())) return "§e這個世界已經處於血月。";
        long now=System.currentTimeMillis(),full=world.getFullTime();
        Location center=exact==null?world.getSpawnLocation():exact;
        var event=new WorldEventInstance(UUID.randomUUID(),"blood_moon",world.getUID(),world.getName(),center.getBlockX(),center.getBlockY(),center.getBlockZ(),
                1,1,60,1,random.nextLong(),now,now+20*60_000);
        event.rarity=EventRarity.EPIC;
        event.state=WorldEventState.ACTIVE;
        event.diagnostic="Blood moon active; no terrain changes";
        repository.events.put(event.id,event);
        try { repository.save(); } catch(IOException error) { repository.events.remove(event.id); throw error; }
        nights.put(world.getUID(),new Night(event,full-Math.floorMod(full,24000)+settings.end()));
        announce(world,"§4§l血月降臨 §5[史詩 Epic] §c野外怪物增生；守住性命或討伐血月精英可取得獎勵！\n§7事件 ID："+event.id
                +(sky.available()?"":"\n§e天空資料包尚未載入，請重啟以啟用暗紅天空。"));
        sky.update(nights.keySet());
        return "§c血月已降臨於 "+world.getName()+"；黎明結算，使用 /events info 查看。";
    }
    public void tick() throws IOException {
        for(Night night:new ArrayList<>(nights.values())) {
            World world=plugin.getServer().getWorld(night.event.world);
            if(world==null||world.getDifficulty()==Difficulty.PEACEFUL||System.currentTimeMillis()>=night.event.expiresAt) { finish(night,world,false); continue; }
            if(world.getFullTime()>=night.dawn||!settings.night(world.getTime())) { finish(night,world,true); continue; }
            var players=world.getPlayers().stream().filter(this::eligiblePlayer).toList();
            night.progress.tick(ids(players)); night.seconds++;
            int phase=settings.phase(world.getTime());
            if(phase!=night.phase) { night.phase=phase; announce(world,switch(phase) {
                case 0 -> "§c[血月] 初夜：受血月侵蝕的怪物開始出現。";
                case 1 -> "§4[血月] 血潮：血月精英加入狩獵！";
                default -> "§4§l[血月] 終夜：精英怪物持續逼近，撐到黎明！";
            }); }
            if(night.seconds%settings.waveSeconds()==0) wave(night,world,players);
        }
        sky.update(nights.keySet());
    }
    private Set<UUID> ids(List<Player> players) { var ids=new HashSet<UUID>(); players.forEach(p->ids.add(p.getUniqueId())); return ids; }
    private boolean eligiblePlayer(Player player) {
        return !player.isDead()&&(player.getGameMode()==GameMode.SURVIVAL||player.getGameMode()==GameMode.ADVENTURE)
                &&!player.isInsideVehicle()&&manager.protection().rejectionForSpawning(player.getLocation())==null;
    }
    private void wave(Night night,World world,List<Player> players) throws IOException {
        if(players.isEmpty()) return;
        long alive=night.event.mobs.values().stream().filter(m->m.state==WorldEventInstance.MobState.ALIVE||m.state==WorldEventInstance.MobState.UNLOADED).count();
        int budget=(int)Math.min(12,settings.maxAlive()-alive);
        int attempts=0;
        // Rotate players, bounded work per wave even with many online players.
        for(int i=0;i<players.size()&&budget>0&&attempts<12;i++) {
            Player player=players.get(Math.floorMod(night.cursor+i,players.size()));
            if(world.getNearbyEntities(player.getLocation(),48,24,48,e->e instanceof Enemy).size()>=16) continue;
            for(int j=0;j<Math.min(4,settings.perPlayer()+night.phase)&&budget>0&&attempts<12;j++) {
                attempts++;
                boolean elite=night.phase>0&&!night.elitePhases.contains(night.phase);
                int reserve=night.phase<2?4:0;
                if(night.event.mobs.size()>=settings.maxSpawns()-(elite?0:reserve)) break;
                String template=elite?"blood_moon_elite":random.nextDouble()<Math.min(0.8,settings.empoweredChance()+night.phase*0.1)?"blood_moon_empowered":"blood_moon_thrall";
                Location location=findSpawn(player,world);
                if(location==null) continue;
                int level=plugin.getWorldZoneManager().rollLevel(location);
                var mob=new WorldEventInstance.EventMob(UUID.randomUUID(),template,elite?"ELITE":"NORMAL",level);
                night.event.mobs.put(mob.id,mob); mob.beginSpawn(); repository.save();
                LivingEntity entity=plugin.getMobManager().spawnEventMob(template,location,level,living->{
                    EventMobSpawner.tag(living,night.event);
                    living.getPersistentDataContainer().set(EventMobSpawner.MOB_ID,PersistentDataType.STRING,mob.id.toString());
                    living.getPersistentDataContainer().set(EventMobSpawner.EVENT_RANK,PersistentDataType.STRING,mob.rank);
                    mob.entity=living.getUniqueId();
                    mob.chunkX=location.getBlockX()>>4; mob.chunkZ=location.getBlockZ()>>4;
                    try { repository.save(); } catch(IOException error) { throw new UncheckedIOException(error); }
                });
                if(entity==null||!entity.isValid()||entity.isDead()) { if(entity!=null) entity.remove(); mob.state=WorldEventInstance.MobState.REMOVED_BY_CLEANUP; }
                else {
                    mob.state=WorldEventInstance.MobState.ALIVE; budget--;
                    entity.setPersistent(false); entity.setRemoveWhenFarAway(true);
                    plugin.getMobManager().setMobTier(entity,mob.rank);
                    if(elite) {
                        entity.setGlowing(true); night.elitePhases.add(night.phase);
                        announce(world,"§6[血月精英] 出現在 X:"+location.getBlockX()+" Z:"+location.getBlockZ()+"！");
                    }
                    if(entity instanceof Mob ai) ai.setTarget(player);
                }
                repository.save();
            }
        }
        night.cursor=(night.cursor+Math.max(1,attempts))%players.size();
    }
    private Location findSpawn(Player player,World world) {
        for(int i=0;i<6;i++) {
            double angle=random.nextDouble()*Math.PI*2,distance=24+random.nextDouble()*16;
            int x=player.getLocation().getBlockX()+(int)Math.round(Math.cos(angle)*distance),z=player.getLocation().getBlockZ()+(int)Math.round(Math.sin(angle)*distance);
            if(!world.isChunkLoaded(x>>4,z>>4)) continue;
            Location at=new Location(world,x+0.5,world.getHighestBlockYAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES)+1,z+0.5);
            if(!world.getWorldBorder().isInside(at)||at.getBlock().getLightFromBlocks()>7||manager.at(at)!=null
                    ||manager.protection().rejectionForSpawning(at)!=null) continue;
            Location safe=plugin.getMobManager().findSafeSpawnLocationExact(at);
            if(safe!=null) return safe;
        }
        return null;
    }
    private void finish(Night night,World world,boolean success) throws IOException {
        if(success) {
            var present=world==null?Set.<UUID>of():ids(world.getPlayers().stream().filter(this::eligiblePlayer).toList());
            night.progress.finish(night.event,present,settings);
            night.event.transition(WorldEventState.COMPLETED);
            night.event.diagnostic="Dawn: survival and elite combat rewards settled";
        } else { night.event.transition(WorldEventState.FAILED); night.event.diagnostic="Blood moon cancelled; no completion rewards"; }
        night.event.transition(WorldEventState.CLEANING); night.event.transition(WorldEventState.CLOSED);
        nights.remove(night.event.world);
        cleanup(night.event);
        repository.save();
        if(world!=null) announce(world,success?"§a血月退去！存活與精英討伐獎勵已結算，使用 /events claim "+night.event.id+" 領取。":"§e血月已中止，本次不結算完成獎勵。");
    }
    public boolean stop(UUID id) throws IOException {
        for(Night n:new ArrayList<>(nights.values())) if(n.event.id.equals(id)) { finish(n,plugin.getServer().getWorld(n.event.world),false); sky.update(nights.keySet()); return true; }
        return false;
    }
    public void death(WorldEventInstance event,WorldEventInstance.EventMob mob) {
        if(mob!=null) mob.die(); // Natural/environmental deaths never abort a world-wide night.
    }
    public void cleanup(WorldEventInstance event) {
        for(var mob:event.mobs.values()) {
            if(mob.entity!=null) { Entity entity=plugin.getServer().getEntity(mob.entity); if(entity!=null) entity.remove(); }
            if(mob.state!=WorldEventInstance.MobState.DEAD) mob.state=WorldEventInstance.MobState.REMOVED_BY_CLEANUP;
        }
    }
    public void shutdown() {
        for(Night n:new ArrayList<>(nights.values())) try { finish(n,plugin.getServer().getWorld(n.event.world),false); }
        catch(IOException error) { plugin.getLogger().severe("[BloodMoon] Save failed: "+error.getMessage()); }
        sky.close();
    }
    private void announce(World world,String message) { world.getPlayers().forEach(p->p.sendMessage(message)); }
    public String diagnostic() { return "BloodMoon: active="+nights.size()+", red-sky="+sky.available(); }
    @EventHandler public void quit(PlayerQuitEvent e) { reset(e.getPlayer()); sky.restore(e.getPlayer()); }
    @EventHandler public void death(PlayerDeathEvent e) { reset(e.getEntity()); }
    @EventHandler public void change(PlayerChangedWorldEvent e) { reset(e.getPlayer()); sky.restore(e.getPlayer()); sky.update(nights.keySet()); }
    @EventHandler public void join(PlayerJoinEvent e) { sky.update(nights.keySet()); }
    private void reset(Player p) { nights.values().forEach(n->n.progress.reset(p.getUniqueId())); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void unload(WorldUnloadEvent e) throws IOException {
        Night night=nights.get(e.getWorld().getUID()); if(night!=null) finish(night,e.getWorld(),false);
    }
}
