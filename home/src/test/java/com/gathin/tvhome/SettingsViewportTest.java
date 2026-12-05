package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class SettingsViewportTest {
    @Test public void sameLogicalWidthUsesSameColumnsAtDifferentDensities() {
        assertTrue(SettingsViewport.showAppearanceSideBySide(1192, 1.5f, 1f));
        assertTrue(SettingsViewport.showAppearanceSideBySide(1588, 2f, 1f));
        assertTrue(SettingsViewport.showAppearanceSideBySide(3176, 4f, 1f));
    }

    @Test public void narrowContentOrLargeTextStackThePreview() {
        assertFalse(SettingsViewport.showAppearanceSideBySide(1300, 2f, 1f));
        assertFalse(SettingsViewport.showAppearanceSideBySide(1920, 2f, 1.5f));
        assertFalse(SettingsViewport.showAppearanceSideBySide(0, 2f, 1f));
    }
}
