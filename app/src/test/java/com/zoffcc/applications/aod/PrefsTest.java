package com.zoffcc.applications.aod;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Color;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Prefs on a real (Robolectric) SharedPreferences: defaults, the two legacy
 * migrations, and the small helpers the engine relies on.
 * ./gradlew :app:testDebugUnitTest
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PrefsTest
{
    private Context c;
    private SharedPreferences p;

    @Before
    public void setUp()
    {
        c = ApplicationProvider.getApplicationContext();
        p = Prefs.get(c);
        p.edit().clear().commit();
    }

    // ---- defaults ---------------------------------------------------------

    @Test
    public void anUntouchedStoreReadsTheSchemaDefaults()
    {
        assertEquals(SettingsSchema.defBool(Prefs.ENABLED), Prefs.enabled(c));
        assertEquals(SettingsSchema.defBool(Prefs.SHOW_STOCK_AOD), Prefs.showStockAod(c));
        assertEquals(SettingsSchema.defInt(Prefs.TIMEOUT_SEC), Prefs.timeoutSec(c));
        assertEquals(SettingsSchema.defInt(Prefs.ICON_SIZE_DP), Prefs.iconSizeDp(c));
        assertEquals(SettingsSchema.defInt(Prefs.COLOR), Prefs.color(c));
        assertEquals(SettingsSchema.defString(Prefs.STYLE), Prefs.style(c));
        assertEquals(SettingsSchema.defString(Prefs.CLOCK_MODE), Prefs.clockMode(c));
        assertEquals(SettingsSchema.defInt(Prefs.AOD_VISIBILITY), Prefs.visibility(c));
        assertEquals(SettingsSchema.defString(Prefs.PERSISTENT_MODE), Prefs.persistentMode(c));
    }

    @Test
    public void readingDefaultsWritesNothing()
    {
        Prefs.visibility(c);
        Prefs.persistentMode(c);
        Prefs.timeoutSec(c);
        assertFalse(p.contains(Prefs.AOD_VISIBILITY));
        assertFalse(p.contains(Prefs.PERSISTENT_MODE));
        assertFalse(p.contains(Prefs.TIMEOUT_SEC));
    }

    // ---- icon visibility ---------------------------------------------------

    @Test
    public void iconsFollowTheCommonVisibilityUntilTheyHaveTheirOwn()
    {
        p.edit().putInt(Prefs.AOD_VISIBILITY, 30).putInt(Prefs.ICON_VISIBILITY, 90).commit();
        assertEquals(30, Prefs.iconVisibility(c));
        p.edit().putBoolean(Prefs.ICON_VISIBILITY_OWN, true).commit();
        assertEquals(90, Prefs.iconVisibility(c));
        assertEquals(30, Prefs.visibility(c));
    }

    // ---- legacy brightness -> aod_visibility -----------------------------

    @Test
    public void legacyBrightnessMigratesOnceToVisibility()
    {
        p.edit().putInt(Prefs.BRIGHTNESS, 30).commit();
        assertEquals(30, Prefs.visibility(c));
        assertEquals(30, p.getInt(Prefs.AOD_VISIBILITY, -1));
        // once migrated, the legacy key no longer matters
        p.edit().putInt(Prefs.BRIGHTNESS, 80).commit();
        assertEquals(30, Prefs.visibility(c));
    }

    @Test
    public void legacyBrightnessIsClampedTo0To100()
    {
        p.edit().putInt(Prefs.BRIGHTNESS, 250).commit();
        assertEquals(100, Prefs.visibility(c));
        p.edit().clear().putInt(Prefs.BRIGHTNESS, -5).commit();
        assertEquals(0, Prefs.visibility(c));
    }

    @Test
    public void theNewVisibilityKeyWinsOverLegacyBrightness()
    {
        p.edit().putInt(Prefs.AOD_VISIBILITY, 70).putInt(Prefs.BRIGHTNESS, 10).commit();
        assertEquals(70, Prefs.visibility(c));
    }

    // ---- legacy ignore_persistent -> persistent_mode ---------------------

    @Test
    public void legacyIgnoreOnMigratesToCallsAndApps()
    {
        p.edit().putBoolean(Prefs.IGNORE_PERSISTENT, true).commit();
        assertEquals(PersistentPolicy.CALLS_APPS, Prefs.persistentMode(c));
        assertEquals(PersistentPolicy.CALLS_APPS, p.getString(Prefs.PERSISTENT_MODE, null));
        assertTrue(Prefs.ignorePersistent(c));
    }

    @Test
    public void legacyIgnoreOffMigratesToAll()
    {
        p.edit().putBoolean(Prefs.IGNORE_PERSISTENT, false).commit();
        assertEquals(PersistentPolicy.ALL, Prefs.persistentMode(c));
        assertEquals(PersistentPolicy.ALL, p.getString(Prefs.PERSISTENT_MODE, null));
        assertFalse(Prefs.ignorePersistent(c));
    }

    @Test
    public void aStoredModeWinsOverTheLegacySwitch()
    {
        p.edit().putString(Prefs.PERSISTENT_MODE, PersistentPolicy.NONE)
                .putBoolean(Prefs.IGNORE_PERSISTENT, false).commit();
        assertEquals(PersistentPolicy.NONE, Prefs.persistentMode(c));
    }

    @Test
    public void aGarbageModeFallsBackToTheDefault()
    {
        p.edit().putString(Prefs.PERSISTENT_MODE, "whatever").commit();
        assertEquals(SettingsSchema.defString(Prefs.PERSISTENT_MODE), Prefs.persistentMode(c));
    }

    // ---- always-allow list -------------------------------------------------

    @Test
    public void theAlwaysAllowListIsSeededWithTheDialerOnce()
    {
        Intent dial = new Intent(Intent.ACTION_DIAL);
        ResolveInfo ri = new ResolveInfo();
        ri.activityInfo = new ActivityInfo();
        ri.activityInfo.packageName = "com.example.dialer";
        ri.activityInfo.name = "com.example.dialer.Dial";
        shadowOf(c.getPackageManager()).addResolveInfoForIntent(dial, ri);

        assertEquals(new HashSet<>(Arrays.asList("com.example.dialer")), Prefs.persistentApps(c));
        assertTrue(p.contains(Prefs.PERSISTENT_APPS));
        // the user removes it: it is not seeded again
        Prefs.setPersistentApp(c, "com.example.dialer", false);
        assertTrue(Prefs.persistentApps(c).isEmpty());
    }

    @Test
    public void theAlwaysAllowListIsACopy()
    {
        Prefs.setPersistentApp(c, "a.b", true);
        Set<String> copy = Prefs.persistentApps(c);
        copy.add("x.y");
        assertFalse(Prefs.persistentAppListed(c, "x.y"));
        assertTrue(Prefs.persistentAppListed(c, "a.b"));
        assertFalse(Prefs.persistentAppListed(c, null));
    }

    // ---- app filter, seen packages, colors -------------------------------

    @Test
    public void theAppFilterOnlyBitesInSelectedMode()
    {
        assertTrue(Prefs.appAllowed(c, "any.app"));
        p.edit().putString(Prefs.FILTER_MODE, "selected")
                .putStringSet(Prefs.FILTER_APPS, new HashSet<>(Arrays.asList("ok.app"))).commit();
        assertTrue(Prefs.appAllowed(c, "ok.app"));
        assertFalse(Prefs.appAllowed(c, "any.app"));
    }

    @Test
    public void priorityOnlyIsOffUntilAnAppIsChosen()
    {
        assertFalse(Prefs.priorityOnly(c, "chat.app"));
        p.edit().putStringSet(Prefs.PRIORITY_ONLY_APPS,
                new HashSet<>(Arrays.asList("chat.app"))).commit();
        assertTrue(Prefs.priorityOnly(c, "chat.app"));
        assertFalse(Prefs.priorityOnly(c, "other.app"));
        assertTrue(Prefs.appAllowed(c, "chat.app"));   // the app itself stays on
    }

    @Test
    public void seenPackagesAreBounded()
    {
        for (int i = 0; i < 450; i++) { Prefs.rememberSeenPackage(c, "pkg." + i); }
        Prefs.rememberSeenPackage(c, "");
        Prefs.rememberSeenPackage(c, null);
        assertEquals(400, Prefs.seenPackages(c).size());
        assertTrue(Prefs.seenPackages(c).contains("pkg.0"));
    }

    @Test
    public void appColorsRoundTripAndCanBeCleared()
    {
        assertEquals(Color.TRANSPARENT, Prefs.appColor(c, "a.b"));
        Prefs.setAppColor(c, "a.b", 0xFF112233);
        Prefs.setAppColor(c, "c.d", 0x80FFFFFF);
        assertEquals(0xFF112233, Prefs.appColor(c, "a.b"));
        assertEquals(0x80FFFFFF, Prefs.appColor(c, "c.d"));
        Prefs.setAppColor(c, "a.b", 0xFF445566);   // replace, not append
        assertEquals(0xFF445566, Prefs.appColor(c, "a.b"));
        Prefs.setAppColor(c, "a.b", Color.TRANSPARENT);
        assertEquals(Color.TRANSPARENT, Prefs.appColor(c, "a.b"));
        assertEquals(0x80FFFFFF, Prefs.appColor(c, "c.d"));
    }

    @Test
    public void aBrokenColorEntryIsIgnored()
    {
        p.edit().putString(Prefs.APP_COLORS, "a.b=notacolor;;=#FF000000;").commit();
        assertEquals(Color.TRANSPARENT, Prefs.appColor(c, "a.b"));
    }

    // ---- night window -----------------------------------------------------

    @Test
    public void theNightWindowHandlesMidnight()
    {
        assertFalse(Prefs.inNightWindow(c, 0));   // off by default
        p.edit().putBoolean(Prefs.NIGHT, true)
                .putInt(Prefs.NIGHT_START, 23 * 60).putInt(Prefs.NIGHT_END, 7 * 60).commit();
        assertTrue(Prefs.inNightWindow(c, 23 * 60));
        assertTrue(Prefs.inNightWindow(c, 0));
        assertTrue(Prefs.inNightWindow(c, 7 * 60 - 1));
        assertFalse(Prefs.inNightWindow(c, 7 * 60));
        assertFalse(Prefs.inNightWindow(c, 12 * 60));
    }

    @Test
    public void aDaytimeWindowAndAnEmptyOne()
    {
        p.edit().putBoolean(Prefs.NIGHT, true)
                .putInt(Prefs.NIGHT_START, 13 * 60).putInt(Prefs.NIGHT_END, 14 * 60).commit();
        assertTrue(Prefs.inNightWindow(c, 13 * 60 + 30));
        assertFalse(Prefs.inNightWindow(c, 14 * 60));
        p.edit().putInt(Prefs.NIGHT_END, 13 * 60).commit();
        assertFalse(Prefs.inNightWindow(c, 13 * 60));
    }

    // ---- reset position ---------------------------------------------------

    @Test
    public void resetPositionLeavesLooksAlone()
    {
        p.edit().putInt(Prefs.ICON_OFFSET_Y_DP, 300).putInt(Prefs.ICON_GAP_DP, 40)
                .putInt(Prefs.ICON_SIZE_DP, 60).putBoolean(Prefs.ICON_PLATE, true).commit();
        Prefs.resetIconLayout(c);
        assertEquals(SettingsSchema.defInt(Prefs.ICON_OFFSET_Y_DP), Prefs.iconOffsetYDp(c));
        assertEquals(SettingsSchema.defInt(Prefs.ICON_GAP_DP), Prefs.iconGapDp(c));
        assertEquals(60, Prefs.iconSizeDp(c));
        assertTrue(Prefs.iconPlate(c));
    }
}
