package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class ToolbarButtonStyleTest {
    @Test
    public void noOverrideKeepsEachThemeChoice() {
        assertTrue(ToolbarButtonStyle.parse("").iconOnly(true));
        assertFalse(ToolbarButtonStyle.parse("unknown").iconOnly(false));
    }

    @Test
    public void explicitChoiceOverridesTheTheme() {
        assertTrue(ToolbarButtonStyle.parse("ICONS").iconOnly(false));
        assertFalse(ToolbarButtonStyle.parse("LABELS").iconOnly(true));
    }
}
