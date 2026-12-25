package com.customrpg.vfx;

import com.customrpg.vfx.VfxMath.*;
import java.util.*;
import java.util.function.LongSupplier;

/**
 * Pure, single-thread runtime. It can request only particles, sounds, display models and a camera nudge;
 * it has no combat or resource services.
 *
 * Models are immediate-mode: an effect draws every model it wants on every frame. A slot that is not drawn
 * disappears; a slot that moved is sent as a two-tick keyframe, which the client interpolates.
 */
public final class VfxRuntime {
    /** Five minutes. Longer lasting effects are started again by whoever owns them. */
    public static final int MAX_DURATION=6000;
    public enum Mode { COMBAT,PREVIEW }
    public enum Layer { WARNING,IMPACT,OUTLINE,BODY,DECORATION;
        boolean critical(){return ordinal()<=OUTLINE.ordinal();}
        int group(){return this==WARNING?0:critical()?1:this==BODY?2:3;}
    }
    public enum Quality { LOW(96),MEDIUM(160),HIGH(240);
        final int budget;Quality(int budget){this.budget=budget;}
        int stride(Layer layer){
            if(this==LOW)return switch(layer){case WARNING,IMPACT->1;case OUTLINE->2;case BODY->4;case DECORATION->0;};
            if(this==MEDIUM)return layer==Layer.BODY?2:layer==Layer.DECORATION?4:1;
            return 1;
        }
    }
    public enum ParticleKind {
        DUST,TRANSITION,DIRECTIONAL_SPARK,SNOWFLAKE,END_ROD,ICE_BLOCK,STONE_BLOCK,CLOUD,GROWTH,HEART,
        // No extra data. A speed above zero gives them a velocity along direction.
        FLAME,SMALL_FLAME,SOUL_FLAME,COPPER_FLAME,LAVA,SMOKE,LARGE_SMOKE,WHITE_SMOKE,ASH,WHITE_ASH,SOUL,SCULK_SOUL,ELECTRIC,
        WITCH,PORTAL,REVERSE_PORTAL,ENCHANT,GLOW,GLOW_INK,INK,WAX_ON,WAX_OFF,TOTEM,CHERRY,PALE_LEAF,CRIMSON_SPORE,WARPED_SPORE,
        FIREFLY,SWEEP,POOF,EXPLOSION,GUST,SMALL_GUST,CRIT,MAGIC_CRIT,NOTE,BUBBLE,SPLASH,FIREWORK,DAMAGE,SCULK_POP,DUST_PLUME,SONIC,
        /** A soft pale puff a block wide that hangs in the air for about five seconds. */
        MIST,
        // Tinted by color.
        LEAF,FLASH,SPELL,DRAGON,
        // Textured by material.
        BLOCK,CRUMBLE,PILLAR,FALLING,ITEM,
        /** A mote that flies from the point to point+direction in speed*100 ticks, in color. */
        TRAIL;
        boolean textured(){return ordinal()>=BLOCK.ordinal()&&ordinal()<=ITEM.ordinal();}
    }
    public record Paint(ParticleKind kind,int color,int endColor,float size,V direction,double speed,String material) {
        public Paint {
            Objects.requireNonNull(kind);Objects.requireNonNull(direction);Objects.requireNonNull(material);
            if(size<.1||size>4||!Float.isFinite(size)||speed<0||speed>1||!Double.isFinite(speed))throw new IllegalArgumentException("Unsafe particle style");
            if(kind.textured()==material.isEmpty())throw new IllegalArgumentException("Material does not fit "+kind);
        }
        public Paint(ParticleKind kind,int color,int endColor,float size,V direction,double speed){this(kind,color,endColor,size,direction,speed,"");}
        /** A still particle without extra data. */
        public static Paint of(ParticleKind kind){return new Paint(kind,0xFFFFFF,0xFFFFFF,1,V.ZERO,0);}
        public static Paint of(ParticleKind kind,int color){return new Paint(kind,color,color,1,V.ZERO,0);}
        /** A particle thrown along a local direction, in blocks per tick. */
        public static Paint moving(ParticleKind kind,V direction,double speed){return new Paint(kind,0xFFFFFF,0xFFFFFF,1,direction.length()<1e-9?V.ZERO:direction.unit(),speed);}
        public static Paint textured(ParticleKind kind,String material){return new Paint(kind,0xFFFFFF,0xFFFFFF,1,V.ZERO,0,material);}
        /** A mote that travels to a local offset. Works for gathering energy, tracers and soul streams. */
        public static Paint trail(int color,V offset,int ticks){return new Paint(ParticleKind.TRAIL,color,color,1,offset,Math.clamp(ticks,1,100)/100.0);}
        public static Paint dust(int color,float size){return new Paint(ParticleKind.DUST,color,color,size,V.ZERO,0);}
        public static Paint fade(int from,int to,float size){return new Paint(ParticleKind.TRANSITION,from,to,size,V.ZERO,0);}
        public static Paint spark(V direction){return new Paint(ParticleKind.DIRECTIONAL_SPARK,0,0,1,direction.unit(),.12);}
    }
    /** Appearance of one display model. Ids are vanilla block states or items; the transport resolves them. */
    public record Look(Kind kind,String id,int color,int glow,int light) {
        public enum Kind { BLOCK,ITEM,GLYPH,RUNE,PANEL,SHEET,ACTOR;
            boolean flat(){return this==PANEL||this==SHEET;}
        }
        public Look {
            Objects.requireNonNull(kind);Objects.requireNonNull(id);
            if(id.isEmpty()!=kind.flat()||light<-1||light>15)throw new IllegalArgumentException("Invalid model look");
        }
        /** A full cube of a block state such as "magma_block" or "campfire[lit=true]", bright by default. */
        public static Look block(String state){return new Look(Kind.BLOCK,state,0,-1,15);}
        /** An item sprite in its local XY plane, as seen in the inventory by someone standing at local +Z. */
        public static Look item(String id){return new Look(Kind.ITEM,id,0,-1,15);}
        /** Text readable from local +Z only. One line is one block high at scale 1. */
        public static Look glyph(String text,int argb){return new Look(Kind.GLYPH,text,argb,-1,15);}
        /** Like glyph, in the enchanting-table alphabet. Only letters have a shape there. */
        public static Look rune(String letters,int argb){return new Look(Kind.RUNE,letters,argb,-1,15);}
        /** A flat translucent square of one block in the local XY plane, visible from both sides. ARGB; costs two entities. */
        public static Look panel(int argb){return new Look(Kind.PANEL,"",argb,-1,15);}
        /** The same square, visible only from local +Z. Use it for ground marks and layered glows. */
        public static Look sheet(int argb){return new Look(Kind.SHEET,"",argb,-1,15);}
        /**
         * A living vanilla body by the name of its {@link Costume}, for demonstrations: in a fight real creatures stand there. The position of its
         * model is between its feet, the height of the scale is its size, and it looks along local +Z.
         * @param aims a zombie raises its arms, an archer draws the bow, any other skeleton lifts its weapon
         * @param swings whenever this number changes, the arm strikes once
         */
        public static Look actor(String costume,boolean aims,int swings){return new Look(Kind.ACTOR,costume,swings*2+(aims?1:0),-1,-1);}
        public static Look actor(String costume){return actor(costume,false,0);}
        public boolean aims(){return (color&1)==1;}
        public int swings(){return color>>1;}
        int cost(){return kind==Kind.PANEL?2:1;}
        /** Whether the entity that shows the other look can show this one as well. */
        boolean sameBody(Look other){return kind==other.kind&&(kind!=Kind.ACTOR||species().equals(other.species()))||text()&&other.text();}
        private String species(){return id.split(":",2)[0];}
        private boolean text(){return kind==Kind.GLYPH||kind==Kind.RUNE||kind==Kind.SHEET;}
        /** Outlined through walls. Use it only for something a player must find. */
        public Look glow(int rgb){return new Look(kind,id,color,rgb,light);}
        /** Use the light of the world instead of full brightness. */
        public Look shaded(){return new Look(kind,id,color,glow,-1);}
        public Look light(int level){return new Look(kind,id,color,glow,level);}
    }
    /** One spawned display. Positions are world centres. */
    public interface Model {
        void update(Look look,V at,V scale,Quat rotation,int ticks);
        void remove();
    }
    /** @param scene true when a monster or a place owns the effect, which then needs no player to stay alive */
    public record Pose(UUID owner,UUID world,V origin,V direction,double yaw,UUID target,boolean scene) {
        public Pose(UUID owner,UUID world,V origin,V direction,double yaw,UUID target){this(owner,world,origin,direction,yaw,target,false);}
        public Pose {Objects.requireNonNull(owner);Objects.requireNonNull(world);Objects.requireNonNull(origin);Objects.requireNonNull(direction);if(!Double.isFinite(yaw))throw new IllegalArgumentException("Invalid yaw");}
        public Frame frame(){return Frame.facing(origin,direction,yaw);}
    }
    public record Viewer(UUID id,UUID world,V position,Quality quality) {}
    public record Limits(int instances,int perOwner,int samples,int viewerSends,int globalSends,int deliveryChecks,int sounds,double distance,
                         int models,int ownerModels,int modelUpdates) {
        public Limits(int instances,int perOwner,int samples,int viewerSends,int globalSends,int deliveryChecks,int sounds,double distance){
            this(instances,perOwner,samples,viewerSends,globalSends,deliveryChecks,sounds,distance,640,128,400);
        }
        public Limits {
            if(models<0||models>1024||ownerModels<0||ownerModels>256||modelUpdates<1||modelUpdates>1024)throw new IllegalArgumentException("Unsafe model limits");
            if(instances<1||instances>128||perOwner<1||perOwner>16||samples<128||samples>16384||viewerSends<24||viewerSends>512||globalSends<64||globalSends>16000||deliveryChecks<128||deliveryChecks>64000||sounds<1||sounds>64||distance<8||distance>48)throw new IllegalArgumentException("Unsafe VFX limits");}
        public static Limits defaults(){return new Limits(128,16,8192,240,4000,16000,32,40,1024,128,600);}
    }
    public interface Transport {
        boolean valid(Pose pose);
        List<Viewer> viewers(Pose pose,Mode mode,double distance);
        boolean particle(UUID viewer,UUID world,V at,Paint paint);
        boolean sound(UUID viewer,UUID world,V at,String sound,float volume,float pitch);
        default void failed(String id,RuntimeException error) {}
        /** Creates a client-side model, or returns null when it cannot exist here. */
        default Model model(Pose pose,Mode mode,V anchor,Look look,V at,V scale,Quat rotation){return null;}
        /** A short camera tilt without damage. */
        default void shake(UUID viewer,UUID world,float yaw){}
    }
    public interface Effect {
        int duration();
        default V offset(){return V.ZERO;}
        default V direction(){return null;}
        default double extent(){return 20;}
        default int sampleBudget(){return 384;}
        /** Display models this effect may show at once. */
        default int modelBudget(){return 48;}
        /** True once nothing more will be drawn, so an effect that ended early frees its place at once. */
        default boolean done(int age){return false;}
        void frame(int age,Canvas canvas);
    }
    private record Sample(Instance instance,Layer layer,Paint paint,V at,int index) {}
    private record Cue(Instance instance,Layer layer,V at,String sound,float volume,float pitch) {}
    private static final class Drawn {
        Look look;V at,scale;Quat rotation;Model model;Look sentLook;V sentAt,sentScale;Quat sentRotation;long seen;int cost;boolean refused;
    }
    private record Nudge(Instance instance,V at,double radius,float yaw) {}
    private static final class Instance {
        final Map<Integer,Drawn> models=new LinkedHashMap<>();
        final UUID id=UUID.randomUUID();final String skill;final Pose anchor;Pose pose;final Mode mode;final Effect effect;final long seed,start,deadline,order;final int priority;final boolean mirrored;
        Instance(String skill,Pose pose,Mode mode,Effect effect,long seed,long start,long deadline,long order,int priority,boolean mirrored){this.skill=skill;this.anchor=pose;this.pose=pose;this.mode=mode;this.effect=effect;this.seed=seed;this.start=start;this.deadline=deadline;this.order=order;this.priority=priority;this.mirrored=mirrored;}
    }
    public record Stats(int active,int sampled,int sent,int rejectedSamples,int rejectedSends,int deliveryChecks,int soundSends,long frameNanos,long totalSent,
                        int models,int modelUpdates,int rejectedModels) {}
    private final Transport transport;private final Limits limits;private final LongSupplier clock;
    private final Map<UUID,Instance> active=new LinkedHashMap<>();
    private final List<Sample> critical=new ArrayList<>(),normal=new ArrayList<>();private final List<Cue> cues=new ArrayList<>();private final List<Nudge> nudges=new ArrayList<>();
    private long tick,sequence,totalSent;private boolean closed;private int rejectedSamples,models,modelUpdates,rejectedModels;
    private Stats stats=new Stats(0,0,0,0,0,0,0,0,0,0,0,0);
    public VfxRuntime(Transport transport,Limits limits,LongSupplier clock){this.transport=Objects.requireNonNull(transport);this.limits=Objects.requireNonNull(limits);this.clock=clock;}
    public Limits limits(){return limits;}
    public Stats stats(){return new Stats(active.size(),stats.sampled,stats.sent,stats.rejectedSamples,stats.rejectedSends,stats.deliveryChecks,stats.soundSends,stats.frameNanos,totalSent,models,stats.modelUpdates,stats.rejectedModels);}
    public UUID play(String skill,Pose pose,Mode mode,Effect effect,long seed,boolean mirrored,int delay,int priority){
        if(closed||delay<0||delay>200||effect.duration()<1||effect.duration()>MAX_DURATION||effect.sampleBudget()<1||effect.sampleBudget()>384||effect.modelBudget()<0||effect.modelBudget()>64||!Double.isFinite(effect.extent())||effect.extent()<1||effect.extent()>32||!valid(pose))return null;
        Instance replaced=null;
        // A boss arena shows more at once than one player: warnings for everybody, hazards and the attack itself.
        if(active.values().stream().filter(i->i.pose.owner.equals(pose.owner)).count()>=limits.perOwner*(pose.scene?2:1)){
            replaced=active.values().stream().filter(i->i.pose.owner.equals(pose.owner)&&i.priority<priority)
                    .min(Comparator.comparingInt(i->i.priority)).orElse(null);
            if(replaced==null)return null;
        }
        if(active.size()>=limits.instances&&replaced==null){
            replaced=active.values().stream().filter(i->i.priority<priority).min(Comparator.comparingInt(i->i.priority)).orElse(null);
            if(replaced==null)return null;
        }
        if(replaced!=null)retire(replaced);
        var instance=new Instance(skill,pose,mode,effect,seed,tick+delay,clock.getAsLong()+(delay+effect.duration())*50L+2000,sequence++,priority,mirrored);
        active.put(instance.id,instance);return instance.id;
    }
    public void cancel(UUID owner,Mode mode){retireIf(i->i.pose.owner.equals(owner)&&(mode==null||mode==i.mode));}
    public void cancelInstance(UUID id){var instance=active.get(id);if(instance!=null)retire(instance);}
    private void retireIf(java.util.function.Predicate<Instance> test){for(var instance:new ArrayList<>(active.values()))if(test.test(instance))retire(instance);}
    /** Every way an effect can end passes here, so no display can outlive its effect. */
    private void retire(Instance instance){
        active.remove(instance.id);
        for(var drawn:instance.models.values())discard(instance,drawn);
        instance.models.clear();
    }
    private void discard(Instance instance,Drawn drawn){
        if(drawn.model==null)return;
        var model=drawn.model;drawn.model=null;models-=drawn.cost;
        try{model.remove();}catch(RuntimeException error){transport.failed(instance.skill,error);}
    }
    public boolean active(UUID id){return active.containsKey(id);}
    public void clear(Mode mode){retireIf(i->mode==null||i.mode==mode);}
    public void shutdown(){closed=true;clear(null);critical.clear();normal.clear();cues.clear();nudges.clear();}
    public void tick(){
        if(closed)return;long began=System.nanoTime();critical.clear();normal.clear();cues.clear();nudges.clear();rejectedSamples=0;modelUpdates=0;rejectedModels=0;
        var instances=new ArrayList<>(active.values());int count=Math.max(1,instances.size());
        instances.sort(Comparator.<Instance>comparingInt(i->i.priority).reversed().thenComparingLong(i->(i.order+tick)%count));
        for(var instance:instances){
            int age=(int)(tick-instance.start);
            try {var at=instance.anchor.origin.add(instance.effect.offset());instance.pose=new Pose(instance.anchor.owner,instance.anchor.world,at,instance.effect.direction()==null?instance.anchor.direction:instance.effect.direction(),instance.anchor.yaw,instance.anchor.target,instance.anchor.scene);}
            catch(RuntimeException error){retire(instance);transport.failed(instance.skill,error);continue;}
            if(clock.getAsLong()>instance.deadline||!valid(instance.pose)||age>=instance.effect.duration()){retire(instance);continue;}
            if(age<0)continue;
            if(age>0&&instance.effect.done(age)){retire(instance);continue;}
            try{instance.effect.frame(age,new Canvas(instance));showModels(instance);}
            catch(RuntimeException error){retire(instance);nudges.removeIf(n->n.instance==instance);critical.removeIf(s->s.instance==instance);normal.removeIf(s->s.instance==instance);cues.removeIf(c->c.instance==instance);transport.failed(instance.skill,error);}
        }
        List<Sample> samples=new ArrayList<>(critical);samples.addAll(normal);
        samples.sort(Comparator.<Sample>comparingInt(s->s.layer.group()).thenComparingInt(s->-s.instance.priority).thenComparingInt(s->s.layer.ordinal()));
        Map<UUID,List<Viewer>> audiences=new HashMap<>();Map<UUID,Integer> sentTo=new HashMap<>();
        int sent=0,checks=0,rejected=0,soundSends=0;
        for(var sample:samples){
            if(sent>=limits.globalSends||checks>=limits.deliveryChecks){rejected++;continue;}
            for(var viewer:audiences.computeIfAbsent(sample.instance.id,id->audience(sample.instance))){
                if(checks>=limits.deliveryChecks||sent>=limits.globalSends){rejected++;break;}checks++;
                double distance=viewer.position.sub(sample.at).length();if(distance>limits.distance)continue;
                int stride=viewer.quality.stride(sample.layer);if(stride==0)continue;
                if(distance>16)stride*=2;
                if(sample.index%stride!=0)continue;
                int budget=Math.min(limits.viewerSends,viewer.quality.budget);
                if(sentTo.getOrDefault(viewer.id,0)>=budget){rejected++;continue;}
                try{if(!transport.particle(viewer.id,sample.instance.pose.world,sample.at,sample.paint))continue;}
                catch(RuntimeException error){transport.failed(sample.instance.skill,error);continue;}
                sent++;sentTo.merge(viewer.id,1,Integer::sum);
            }
        }
        cues.sort(Comparator.comparingInt(c->c.layer.ordinal()));
        soundLoop:for(var cue:cues)for(var viewer:audiences.computeIfAbsent(cue.instance.id,id->audience(cue.instance))){
            if(soundSends>=limits.sounds||checks>=limits.deliveryChecks)break soundLoop;checks++;
            if(viewer.position.sub(cue.at).length()>limits.distance||viewer.quality==Quality.LOW&&cue.layer==Layer.DECORATION)continue;
            try{if(transport.sound(viewer.id,cue.instance.pose.world,cue.at,cue.sound,cue.volume,cue.pitch))soundSends++;}
            catch(RuntimeException error){transport.failed(cue.instance.skill,error);}
        }
        Set<UUID> shaken=new HashSet<>();
        for(var nudge:nudges)for(var viewer:audiences.computeIfAbsent(nudge.instance.id,id->audience(nudge.instance)))
            if(viewer.quality!=Quality.LOW&&viewer.position.sub(nudge.at).length()<=nudge.radius&&shaken.add(viewer.id))
                try{transport.shake(viewer.id,nudge.instance.pose.world,nudge.yaw);}catch(RuntimeException error){transport.failed(nudge.instance.skill,error);}
        totalSent+=sent;stats=new Stats(active.size(),samples.size(),sent,rejectedSamples,rejected,checks,soundSends,System.nanoTime()-began,totalSent,models,modelUpdates,rejectedModels);tick++;
    }
    private void showModels(Instance instance){
        // All parts of one effect move on the same beat; otherwise the pieces of one body drift apart by a tick.
        boolean beat=(tick-instance.start)%KEYFRAME==0;
        for(var iterator=instance.models.values().iterator();iterator.hasNext();){
            var drawn=iterator.next();
            if(drawn.seen!=tick){discard(instance,drawn);iterator.remove();continue;}
            // A part that turns from a block into a sheet of light needs another entity.
            if(drawn.model!=null&&!drawn.look.sameBody(drawn.sentLook))discard(instance,drawn);
            if(drawn.model==null){
                int cost=drawn.look.cost();
                if(drawn.refused||models+cost>limits.models||ownedModels(instance.pose.owner)+cost>share(instance.pose)){rejectedModels++;continue;}
                Model model=null;
                try{model=transport.model(instance.pose,instance.mode,instance.anchor.origin,drawn.look,drawn.at,drawn.scale,drawn.rotation);}
                catch(RuntimeException error){transport.failed(instance.skill,error);}
                if(model==null){drawn.refused=true;rejectedModels++;continue;}
                drawn.model=model;drawn.cost=cost;models+=cost;sent(drawn);continue;
            }
            boolean sameLook=drawn.look.equals(drawn.sentLook);
            if(sameLook&&(!beat||still(drawn)))continue;
            if(modelUpdates>=limits.modelUpdates){rejectedModels++;continue;}
            modelUpdates++;
            try{drawn.model.update(drawn.look,drawn.at,drawn.scale,drawn.rotation,KEYFRAME);}
            catch(RuntimeException error){transport.failed(instance.skill,error);}
            sent(drawn);
        }
    }
    private static final int KEYFRAME=2;
    /** How many models one owner may have. Half as many again while the stage is less than half full, so few players get whole effects. */
    private int share(Pose pose){int own=limits.ownerModels*(pose.scene?2:1);return models<limits.models/2?own*3/2:own;}
    private int ownedModels(UUID owner){int count=0;for(var instance:active.values())if(instance.pose.owner.equals(owner))for(var drawn:instance.models.values())if(drawn.model!=null)count+=drawn.cost;return count;}
    private void sent(Drawn drawn){drawn.sentLook=drawn.look;drawn.sentAt=drawn.at;drawn.sentScale=drawn.scale;drawn.sentRotation=drawn.rotation;}
    private static boolean still(Drawn d){
        var a=d.rotation;var b=d.sentRotation;
        return d.at.sub(d.sentAt).length()<.004&&d.scale.sub(d.sentScale).length()<.004&&Math.abs(a.x()*b.x()+a.y()*b.y()+a.z()*b.z()+a.w()*b.w())>.99999;
    }
    private List<Viewer> audience(Instance instance){
        try{return transport.viewers(instance.pose,instance.mode,limits.distance).stream().filter(v->v.world.equals(instance.pose.world)).limit(64).toList();}
        catch(RuntimeException error){transport.failed(instance.skill,error);return List.of();}
    }
    private boolean valid(Pose pose){
        try{return transport.valid(pose);}catch(RuntimeException error){transport.failed("pose",error);return false;}
    }
    public final class Canvas {
        private static final int CHILD_SLOTS=1000;
        private final Instance instance;private final Frame frame;private final Canvas root;private final int slots;
        private final EnumMap<Layer,Integer> indexes=new EnumMap<>(Layer.class);private int attempts;
        Canvas(Instance instance){this.instance=instance;this.frame=instance.pose.frame();this.root=this;this.slots=0;}
        /** Slots of a child are prefixed with its path, so equal numbers in different children never meet. */
        private Canvas(Canvas parent,int path,Frame frame){this.instance=parent.instance;this.frame=frame;this.root=parent.root;this.slots=path;}
        /**
         * A canvas moved to a local point and turned to a local direction, for an effect inside an effect.
         * Every child needs its own index from 0 to 62; its model slots must stay below 1000. Children may nest three deep.
         */
        public Canvas child(int index,V at,V direction){
            if(index<0||index>62||slots>=64*64)throw new IllegalArgumentException("Too many nested canvases");
            return new Canvas(this,slots*64+index+1,Frame.facing(frame.point(at),direction==null?frame.forward():frame.vector(direction),instance.pose.yaw));
        }
        public long seed(){return instance.seed;}
        public boolean mirrored(){return instance.mirrored;}
        public V origin(){return instance.pose.origin;}
        public void point(Layer layer,Paint paint,V local){
            if(++root.attempts>instance.effect.sampleBudget()){rejectedSamples++;return;}
            V at=frame.point(local);Paint worldPaint=paint.direction.equals(V.ZERO)?paint:new Paint(paint.kind,paint.color,paint.endColor,paint.size,frame.vector(paint.direction),paint.speed,paint.material);
            int index=root.indexes.merge(layer,1,Integer::sum)-1;
            if(at.sub(instance.pose.origin).length()>instance.effect.extent()){rejectedSamples++;return;}
            var destination=layer.critical()?critical:normal;
            if(destination.size()>=limits.samples/2){rejectedSamples++;return;}
            destination.add(new Sample(instance,layer,worldPaint,at,index));
        }
        public void line(Layer layer,Paint paint,V from,V to,int samples){for(V point:VfxMath.line(from,to,samples))point(layer,paint,point);}
        public void polyline(Layer layer,Paint paint,List<V> points,int samples){if(points.size()>64||(long)points.size()*samples>384)throw new IllegalArgumentException("Polyline sample limit");for(int i=1;i<points.size();i++)line(layer,paint,points.get(i-1),points.get(i),samples);}
        /** Converts a world position into the space that point() and model() use. */
        public V local(V world){return frame.local(world);}
        /**
         * Shows or moves one display model this frame. The position is its centre; the scale is its size in blocks.
         * A slot may be drawn once per frame and keeps its identity, so reuse the same number for the same thing.
         */
        public void model(int slot,Look look,V local,V scale,Quat rotation){
            Objects.requireNonNull(look);
            if(slot<0||root!=this&&slot>=CHILD_SLOTS)throw new IllegalArgumentException("Model slot out of range");
            slot+=slots*CHILD_SLOTS;
            V at=frame.point(local);
            // A beam may be as long as an effect may reach. A shot from afar or a teleport can stretch one further: that part is left out, the effect goes on.
            if(Math.abs(scale.x())>32||Math.abs(scale.y())>32||Math.abs(scale.z())>32){rejectedModels++;return;}
            if(at.sub(instance.pose.origin).length()>instance.effect.extent()){rejectedModels++;return;}
            var drawn=instance.models.get(slot);
            if(drawn==null){
                if(instance.models.values().stream().filter(d->d.seen==tick).count()>=instance.effect.modelBudget()){rejectedModels++;return;}
                drawn=new Drawn();drawn.seen=-1;instance.models.put(slot,drawn);
            }
            if(drawn.seen==tick)throw new IllegalStateException("Model slot "+slot+" drawn twice");
            drawn.seen=tick;drawn.look=look;drawn.at=at;drawn.scale=scale;drawn.rotation=frame.rotation().mul(rotation);
        }
        public void model(int slot,Look look,V local,double size,Quat rotation){model(slot,look,local,new V(size,size,size),rotation);}
        public void model(int slot,Look look,V local,double size){model(slot,look,local,size,Quat.IDENTITY);}
        /** A stretched model between two points: a beam, blade, chain link or bolt segment. */
        public void beam(int slot,Look look,V from,V to,double width){
            V d=to.sub(from);double length=d.length();if(length<1e-6)return;
            model(slot,look,from.lerp(to,.5),new V(width,width,length),Quat.look(d));
        }
        /** A camera tilt for players near the effect. Keep it for the single heaviest moment of an ultimate. */
        public void shake(double radius){
            if(nudges.size()<8&&nudges.stream().noneMatch(n->n.instance==instance))
                nudges.add(new Nudge(instance,instance.pose.origin,Math.clamp(radius,1,16),(float)(instance.seed%360)));
        }
        public void sound(Layer layer,String sound,float volume,float pitch){
            soundAt(layer,V.ZERO,sound,volume,pitch);
        }
        public void soundAt(Layer layer,V local,String sound,float volume,float pitch){
            if(cues.size()<limits.instances*3&&volume>=0&&volume<=1&&pitch>=.5&&pitch<=2)cues.add(new Cue(instance,layer,frame.point(local),sound,volume,pitch));
        }
    }
}
