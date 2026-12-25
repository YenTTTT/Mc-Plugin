package com.customrpg.crown;

/** One feature of the story world. It is started only while that world is loaded, and leaves nothing behind when it stops. */
public interface CrownPart {
    void start();
    void shutdown();
    /** Every second, on the main thread. */
    default void second() {}
    /** Data files were read again. */
    default void reload() {}
}
