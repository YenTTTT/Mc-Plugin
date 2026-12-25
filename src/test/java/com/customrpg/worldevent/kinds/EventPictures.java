package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.VfxRuntime.Effect;

/** Hands out effects of the events that appear too rarely to wait for. */
public final class EventPictures {
    private EventPictures() {}
    public static Effect hand() { return new BloodMoonVfx.Rise(); }
    public static Effect count() { return new BloodMoonVfx.Entrance(); }
}
