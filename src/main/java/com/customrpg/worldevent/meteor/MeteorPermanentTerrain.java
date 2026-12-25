package com.customrpg.worldevent.meteor;

import com.customrpg.worldevent.core.WorldEventDefinition.Column;
import com.customrpg.worldevent.terrain.TerrainSnapshot.Position;
import java.util.*;

/** Clears a fixed combat volume and cuts/fills a flat permanent crater, regardless of original block types. */
public final class MeteorPermanentTerrain {
    public Map<Position,String> generate(Map<Column,Integer> heights,int x,int y,int z,int radius,int depth,int coreRadius,int headroom,long seed) {
        Map<Position,String> plan=new LinkedHashMap<>();
        for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
            if(Math.hypot(dx,dz)>radius) continue;
            int top=Math.max(y+headroom,Objects.requireNonNull(heights.get(new Column(x+dx,z+dz)),"Missing terrain sample"));
            for(int by=y;by<=top;by++) plan.put(new Position(x+dx,by,z+dz),"minecraft:air");
        }
        new MeteorArenaGenerator().generate(x,y,z,radius,depth,coreRadius,seed).forEach((position,data)->
                plan.put(position,data.equals("minecraft:polished_blackstone_bricks")?"minecraft:basalt[axis=y]":data));
        return Collections.unmodifiableMap(plan);
    }
}
