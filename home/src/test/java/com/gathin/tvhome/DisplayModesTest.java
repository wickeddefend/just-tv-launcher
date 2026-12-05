package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DisplayModesTest {
    @Test
    public void defaultsToCinemaWithoutAValidSelection() {
        assertEquals(DisplayModes.Mode.CINEMA, DisplayModes.modeForSelection(""));
        assertEquals(DisplayModes.Mode.CINEMA, DisplayModes.modeForSelection("UNKNOWN"));
    }

    @Test
    public void preservesAStoredNightSelection() {
        assertEquals(DisplayModes.Mode.NIGHT, DisplayModes.modeForSelection("NIGHT"));
    }
}
