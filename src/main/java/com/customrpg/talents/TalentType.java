package com.customrpg.talents;

/** ACTIVE talents go into slots 1-4 and F, the single ULTIMATE onto Shift+F, and a PASSIVE works once learned. */
public enum TalentType {
    ACTIVE, ULTIMATE, PASSIVE;

    public boolean castable() { return this != PASSIVE; }
}
