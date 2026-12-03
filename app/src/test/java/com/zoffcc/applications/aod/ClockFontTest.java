package com.zoffcc.applications.aod;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Host tests for the bundled clock fonts: the key-to-asset mapping and
 * the backup schema entries for the two clock font settings. The fonts
 * apply only to the clock time/date; the default stays the system face.
 * ./gradlew :app:testDebugUnitTest
 */
public class ClockFontTest
{
    private static final String[] BUNDLED = {
            "ubuntu_sans_mono", "roboto_flex", "press_start_2p", "baloo_2", "courgette"};

    @Test
    public void bundledKeysMapToTheirAssetFile()
    {
        for (String key : BUNDLED)
        {
            assertEquals("fonts/" + key + ".ttf", ClockLayout.assetFor(key));
        }
    }

    @Test
    public void builtInUnknownAndNullKeysHaveNoAsset()
    {
        String[] builtIn = {"normal", "light", "medium", "condensed", "serif", "monospace"};
        for (String key : builtIn)
        {
            assertNull(ClockLayout.assetFor(key));
        }
        assertNull(ClockLayout.assetFor("comic_sans"));
        assertNull(ClockLayout.assetFor(""));
        assertNull(ClockLayout.assetFor(null));
    }

    @Test
    public void backupAcceptsBundledFontsForBothClockLines()
    {
        SettingsSchema.Field time = SettingsSchema.find(Prefs.CLOCK_TIME_FONT);
        SettingsSchema.Field date = SettingsSchema.find(Prefs.CLOCK_DATE_FONT);
        assertNotNull(time);
        assertNotNull(date);
        for (String key : BUNDLED)
        {
            assertTrue(SettingsSchema.accepts(time, key));
            assertTrue(SettingsSchema.accepts(date, key));
        }
        // built-ins keep working, junk stays rejected
        assertTrue(SettingsSchema.accepts(time, "monospace"));
        assertTrue(SettingsSchema.accepts(date, "normal"));
        assertFalse(SettingsSchema.accepts(time, "comic_sans"));
        assertFalse(SettingsSchema.accepts(date, null));
    }

    @Test
    public void defaultClockFontStaysTheSystemFace()
    {
        assertEquals("normal", SettingsSchema.defString(Prefs.CLOCK_TIME_FONT));
        assertEquals("normal", SettingsSchema.defString(Prefs.CLOCK_DATE_FONT));
        assertNull(ClockLayout.assetFor(SettingsSchema.defString(Prefs.CLOCK_TIME_FONT)));
    }
}
