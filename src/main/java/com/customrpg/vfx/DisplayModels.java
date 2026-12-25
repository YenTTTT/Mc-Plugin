package com.customrpg.vfx;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.*;

/** Turns model requests into display entities. They carry no hitbox, are never saved, and the client interpolates them. */
public final class DisplayModels {
    static final NamespacedKey VISUAL=new NamespacedKey("customrpg","vfx_model");
    /** The background of a one-space text is this far from a unit square at the origin. */
    private static final float PANEL_X=8,PANEL_Y=4,PANEL_SHIFT=.1f,GLYPH=4;
    private static final Quat HALF_TURN=Quat.axis(V.UP,Math.PI);
    private final Plugin plugin;
    private final Map<String,BlockData> blocks=new HashMap<>();
    private final Map<String,ItemStack> items=new HashMap<>();
    DisplayModels(Plugin plugin){this.plugin=plugin;}

    /** Anything tagged like this is removed when it is found after a restart. */
    public static void mark(Entity entity){entity.getPersistentDataContainer().set(VISUAL,org.bukkit.persistence.PersistentDataType.BYTE,(byte)1);}
    static boolean tagged(Entity entity){
        return (entity instanceof Display||entity instanceof Mob)&&entity.getPersistentDataContainer().has(VISUAL,PersistentDataType.BYTE);
    }
    /** Where a model sits relative to its entity, before any Bukkit type is involved. */
    record Placement(V translation,Quat rotation,V scale){
        static Placement of(Look look,V offset,V scale,Quat rotation){
            return switch(look.kind()){
                case BLOCK->new Placement(offset.sub(rotation.rotate(scale.mul(.5))),rotation,scale);
                // The client draws item displays facing backwards; turning them keeps local +Z the front.
                case ITEM->new Placement(offset,rotation.mul(HALF_TURN),scale);
                case GLYPH,RUNE->new Placement(offset.sub(rotation.rotate(new V(0,scale.y()*.5,0))),rotation,new V(scale.x()*GLYPH,scale.y()*GLYPH,1));
                case PANEL,SHEET->new Placement(offset.sub(rotation.rotate(new V(scale.x()*PANEL_SHIFT,scale.y()*.5,0))),rotation,
                        new V(scale.x()*PANEL_X,scale.y()*PANEL_Y,1));
                case ACTOR->throw new IllegalArgumentException("a living body has no transformation");
            };
        }
        Transformation bukkit(){
            return new Transformation(new Vector3f((float)translation.x(),(float)translation.y(),(float)translation.z()),
                    new Quaternionf((float)rotation.x(),(float)rotation.y(),(float)rotation.z(),(float)rotation.w()),
                    new Vector3f((float)scale.x(),(float)scale.y(),(float)scale.z()),new Quaternionf());
        }
    }
    Model spawn(Player owner,World world,Mode mode,V anchor,Look look,V at,V scale,Quat rotation){
        if(look.kind()==Look.Kind.ACTOR)return actor(owner,world,mode,look,at,scale,rotation);
        var location=new Location(world,anchor.x(),Math.clamp(anchor.y(),world.getMinHeight(),world.getMaxHeight()-1),anchor.z());
        if(!world.isChunkLoaded(location.getBlockX()>>4,location.getBlockZ()>>4))return null;
        var origin=new V(location.getX(),location.getY(),location.getZ());
        var front=one(owner,location,mode,look,Placement.of(look,at.sub(origin),scale,rotation));
        if(front==null)return null;
        if(look.kind()!=Look.Kind.PANEL)return new Single(origin,front);
        // Text backgrounds are drawn from one side only, so a panel needs a twin facing the other way.
        var back=one(owner,location,mode,look,Placement.of(look,at.sub(origin),scale,rotation.mul(HALF_TURN)));
        if(back==null){front.remove();return null;}
        var first=new Single(origin,front);var second=new Single(origin,back);
        return new Model(){
            public void update(Look next,V position,V size,Quat turn,int ticks){first.update(next,position,size,turn,ticks);second.update(next,position,size,turn.mul(HALF_TURN),ticks);}
            public void remove(){first.remove();second.remove();}
        };
    }
    /** A creature that is only there to be looked at: no will, weight, voice or hitbox that pushes, and the plugin leaves it alone like the people of the story. */
    private Model actor(Player owner,World world,Mode mode,Look look,V at,V scale,Quat rotation){
        var costume=Costume.of(look.id());
        if(costume==null)throw new IllegalArgumentException("特效要用的「"+look.id()+"」不是已知的身體");
        var place=place(world,at,rotation);
        if(!world.isChunkLoaded(place.getBlockX()>>4,place.getBlockZ()>>4))return null;
        Mob body=world.spawn(place,costume.body(),org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM,false,mob->{
            // The marks must be there before any spawn listener looks at it.
            mark(mob);com.customrpg.utils.VisualActors.mark(mob);
            mob.setPersistent(false);mob.setRemoveWhenFarAway(false);mob.setAI(false);mob.setGravity(false);mob.setCollidable(false);
            mob.setInvulnerable(true);mob.setSilent(true);
            if(mode==Mode.PREVIEW)mob.setVisibleByDefault(false);
            costume.dress(mob);size(mob,scale);mob.setAggressive(look.aims());
        });
        if(body==null||!body.isValid()){if(body!=null)body.remove();return null;}
        if(mode==Mode.PREVIEW)owner.showEntity(plugin,body);
        return new Living(body,look);
    }
    private static Location place(World world,V at,Quat rotation){
        V sight=rotation.rotate(V.FORWARD);
        return new Location(world,at.x(),Math.clamp(at.y(),world.getMinHeight(),world.getMaxHeight()-1),at.z(),
                (float)Math.toDegrees(Math.atan2(-sight.x(),sight.z())),(float)-Math.toDegrees(Math.asin(Math.clamp(sight.y(),-1,1))));
    }
    private static void size(Mob body,V scale){
        var size=body.getAttribute(org.bukkit.attribute.Attribute.SCALE);
        if(size!=null&&Math.abs(size.getBaseValue()-scale.y())>.004)size.setBaseValue(Math.clamp(scale.y(),.0625,16));
    }
    private static final class Living implements Model {
        private final Mob body;private Look look;
        Living(Mob body,Look look){this.body=body;this.look=look;}
        public void update(Look next,V at,V scale,Quat rotation,int ticks){
            if(!body.isValid())return;
            if(!next.id().equals(look.id()))Costume.of(next.id()).wear(body);
            if(next.aims()!=look.aims())body.setAggressive(next.aims());
            if(next.swings()!=look.swings())body.swingMainHand();
            look=next;size(body,scale);
            body.teleport(place(body.getWorld(),at,rotation));
        }
        public void remove(){body.remove();}
    }
    private Display one(Player owner,Location at,Mode mode,Look look,Placement placement){
        Class<? extends Display> type=switch(look.kind()){case BLOCK->BlockDisplay.class;case ITEM->ItemDisplay.class;default->TextDisplay.class;};
        Display display=at.getWorld().spawn(at,type,org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM,entity->{
            entity.setPersistent(false);
            entity.getPersistentDataContainer().set(VISUAL,PersistentDataType.BYTE,(byte)1);
            if(mode==Mode.PREVIEW)entity.setVisibleByDefault(false);
            if(entity instanceof TextDisplay text){text.setBillboard(Display.Billboard.FIXED);text.setShadowed(false);text.setLineWidth(1000);}
            if(entity instanceof ItemDisplay item)item.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            dress(entity,look);
            entity.setTransformation(placement.bukkit());
        });
        if(display==null||!display.isValid()){if(display!=null)display.remove();return null;}
        if(mode==Mode.PREVIEW)owner.showEntity(plugin,display);
        return display;
    }
    private void dress(Display entity,Look look){
        if(entity instanceof BlockDisplay block)block.setBlock(blockData(look.id()));
        else if(entity instanceof ItemDisplay item)item.setItemStack(itemStack(look.id()));
        else if(entity instanceof TextDisplay text){
            if(look.kind().flat()){text.text(Component.text(" "));text.setBackgroundColor(Color.fromARGB(look.color()));}
            else{
                var line=Component.text(look.id(),TextColor.color(look.color()&0xFFFFFF));
                text.text(look.kind()==Look.Kind.RUNE?line.font(Key.key("minecraft","alt")):line);
                text.setBackgroundColor(Color.fromARGB(0));
                text.setTextOpacity((byte)(look.color()>>>24));
            }
        }
        entity.setBrightness(look.light()<0?null:new Display.Brightness(look.light(),look.light()));
        entity.setGlowing(look.glow()>=0);
        if(look.glow()>=0)entity.setGlowColorOverride(Color.fromRGB(look.glow()));
    }
    BlockData blockData(String state){
        return blocks.computeIfAbsent(state,id->Bukkit.createBlockData("minecraft:"+id));
    }
    ItemStack itemStack(String id){
        return items.computeIfAbsent(id,key->{
            var material=Material.matchMaterial(key);
            if(material==null||!material.isItem())throw new IllegalArgumentException("特效要用的「"+key+"」不是物品");
            return new ItemStack(material);
        });
    }
    private final class Single implements Model {
        private final V origin;private final Display entity;private Look look;
        Single(V origin,Display entity){this.origin=origin;this.entity=entity;}
        public void update(Look next,V at,V scale,Quat rotation,int ticks){
            if(!entity.isValid())return;
            if(!next.equals(look)){dress(entity,next);look=next;}
            entity.setInterpolationDelay(0);entity.setInterpolationDuration(ticks);
            entity.setTransformation(Placement.of(next,at.sub(origin),scale,rotation).bukkit());
        }
        public void remove(){entity.remove();}
    }
}
