package org.mockito.internal.debugging;

import org.mockito.invocation.Location;

/**
 * Takes the place of Mockito's own class of this name, because the test classes come first on the class path. Mockito looks up the line
 * of every single call to a mock, and that was four fifths of the time of our tests: an arena asks its mocks millions of times.
 * The line is only of interest after a test has failed. Run that test once more with -Dmockito.lines=true to see it.
 * If a newer Mockito does not get along with this file, delete it: nothing changes except the time.
 */
public final class LocationFactory {
    private static final boolean LINES = Boolean.getBoolean("mockito.lines");
    private static final Location UNKNOWN = new Location() {
        @Override public String getSourceFile() { return "unknown"; }
        @Override public String toString() { return "-> at a line that -Dmockito.lines=true shows"; }
    };
    private LocationFactory() {}
    public static Location create() { return create(false); }
    public static Location create(boolean inline) { return LINES ? new LocationImpl(inline) : UNKNOWN; }
}
