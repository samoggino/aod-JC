package com.zoffcc.applications.aod;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Settings backup: export writes every setting, import validates key by
 * key, and a round trip gives back exactly what was there.
 * ./gradlew :app:testDebugUnitTest
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingsIoTest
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

    private static String file(JSONObject settings) throws Exception
    {
        JSONObject root = new JSONObject();
        root.put("format", SettingsIo.FORMAT);
        root.put("version", SettingsIo.VERSION);
        root.put("settings", settings);
        return root.toString();
    }

    // ---- export -------------------------------------------------------------

    @Test
    public void exportWritesEverySettingAndNoState() throws Exception
    {
        p.edit().putStringSet(Prefs.SEEN_PKGS, new HashSet<>(Arrays.asList("x.y")))
                .putBoolean(Prefs.ACCESS_SEEN, true).commit();
        JSONObject root = new JSONObject(SettingsIo.export(c));
        assertEquals(SettingsIo.FORMAT, root.getString("format"));
        assertEquals(SettingsIo.VERSION, root.getInt("version"));
        JSONObject s = root.getJSONObject("settings");
        for (SettingsSchema.Field f : SettingsSchema.FIELDS)
        {
            assertTrue("missing in export: " + f.key, s.has(f.key));
        }
        assertEquals(SettingsSchema.FIELDS.length, s.length());
        assertFalse(s.has(Prefs.SEEN_PKGS));
        assertFalse(s.has(Prefs.ACCESS_SEEN));
    }

    @Test
    public void exportWritesDefaultsForUntouchedSettings() throws Exception
    {
        JSONObject s = new JSONObject(SettingsIo.export(c)).getJSONObject("settings");
        assertEquals(SettingsSchema.defInt(Prefs.TIMEOUT_SEC), s.getInt(Prefs.TIMEOUT_SEC));
        assertEquals(SettingsSchema.defString(Prefs.STYLE), s.getString(Prefs.STYLE));
        assertEquals(SettingsSchema.defBool(Prefs.SHOW_STOCK_AOD), s.getBoolean(Prefs.SHOW_STOCK_AOD));
    }

    @Test
    public void exportCarriesTheMigratedVisibility() throws Exception
    {
        p.edit().putInt(Prefs.BRIGHTNESS, 25).commit();
        JSONObject s = new JSONObject(SettingsIo.export(c)).getJSONObject("settings");
        assertEquals(25, s.getInt(Prefs.AOD_VISIBILITY));
    }

    @Test
    public void exportedSetsAreSorted() throws Exception
    {
        p.edit().putStringSet(Prefs.FILTER_APPS, new HashSet<>(Arrays.asList("c.c", "a.a", "b.b"))).commit();
        JSONArray arr = new JSONObject(SettingsIo.export(c)).getJSONObject("settings")
                .getJSONArray(Prefs.FILTER_APPS);
        assertEquals("[\"a.a\",\"b.b\",\"c.c\"]", arr.toString());
    }

    // ---- round trip -------------------------------------------------------------

    @Test
    public void aRoundTripRestoresEverything() throws Exception
    {
        p.edit()
                .putBoolean(Prefs.SHOW_STOCK_AOD, true)
                .putBoolean(Prefs.ENABLED, false)
                .putInt(Prefs.TIMEOUT_SEC, 120)
                .putInt(Prefs.COLOR, 0x80123456)
                .putInt(Prefs.ICON_OFFSET_X_DP, -50)
                .putString(Prefs.STYLE, Prefs.STYLE_RING)
                .putString(Prefs.APP_COLORS, "a.b=#FF112233;q=\"x\\y\";u=\u00e9")
                .putString(Prefs.PERSISTENT_MODE, PersistentPolicy.NONE)
                .putStringSet(Prefs.FILTER_APPS, new HashSet<>(Arrays.asList("a.a", "b.b")))
                .putStringSet(Prefs.PERSISTENT_APPS, new HashSet<>(Arrays.asList("dial.er")))
                .putInt(Prefs.AOD_VISIBILITY, 40)
                .commit();
        String backup = SettingsIo.export(c);
        Map<String, ?> before = new java.util.HashMap<>(p.getAll());

        p.edit().clear().commit();
        SettingsIo.Result r = SettingsIo.apply(c, backup);
        assertTrue(r.error, r.ok());
        assertEquals(SettingsSchema.FIELDS.length, r.applied);
        assertEquals(0, r.skipped);
        assertEquals(0, r.unknown);

        for (Map.Entry<String, ?> e : before.entrySet())
        {
            assertEquals("after round trip: " + e.getKey(), e.getValue(), p.getAll().get(e.getKey()));
        }
        // and a second export is identical apart from the time stamp
        JSONObject a = new JSONObject(backup).getJSONObject("settings");
        JSONObject b = new JSONObject(SettingsIo.export(c)).getJSONObject("settings");
        assertEquals(a.toString(), b.toString());
    }

    // ---- import: whole-file refusals ---------------------------------------------

    @Test
    public void notJsonIsRefused()
    {
        assertRefusedAndNothingWritten("this is not json");
        assertRefusedAndNothingWritten("");
    }

    @Test
    public void aForeignJsonIsRefused() throws Exception
    {
        JSONObject root = new JSONObject();
        root.put("format", "something-else");
        root.put("version", 3);
        root.put("settings", new JSONObject().put(Prefs.TIMEOUT_SEC, 120));
        assertRefusedAndNothingWritten(root.toString());
    }

    @Test
    public void aFileWithoutVersionOrSettingsIsRefused() throws Exception
    {
        JSONObject noVersion = new JSONObject();
        noVersion.put("format", SettingsIo.FORMAT);
        noVersion.put("settings", new JSONObject().put(Prefs.TIMEOUT_SEC, 120));
        assertRefusedAndNothingWritten(noVersion.toString());

        JSONObject noSettings = new JSONObject();
        noSettings.put("format", SettingsIo.FORMAT);
        noSettings.put("version", 3);
        assertRefusedAndNothingWritten(noSettings.toString());
    }

    private void assertRefusedAndNothingWritten(String text)
    {
        SettingsIo.Result r = SettingsIo.apply(c, text);
        assertFalse(r.ok());
        assertNotNull(r.error);
        assertTrue("store changed by a refused file", p.getAll().isEmpty());
    }

    // ---- import: key by key ------------------------------------------------------

    @Test
    public void aNewerVersionIsImportedKeyByKey() throws Exception
    {
        JSONObject root = new JSONObject();
        root.put("format", SettingsIo.FORMAT);
        root.put("version", SettingsIo.VERSION + 5);
        root.put("settings", new JSONObject()
                .put(Prefs.TIMEOUT_SEC, 120)
                .put("setting_from_the_future", true));
        SettingsIo.Result r = SettingsIo.apply(c, root.toString());
        assertTrue(r.ok());
        assertEquals(1, r.applied);
        assertEquals(1, r.unknown);
        assertEquals(120, Prefs.timeoutSec(c));
        assertFalse(p.contains("setting_from_the_future"));
    }

    @Test
    public void outOfRangeNumbersAreClamped() throws Exception
    {
        SettingsIo.Result r = SettingsIo.apply(c, file(new JSONObject()
                .put(Prefs.TIMEOUT_SEC, 999999)
                .put(Prefs.ICON_SIZE_DP, -3)
                .put(Prefs.AOD_VISIBILITY, 500)));
        assertEquals(3, r.applied);
        assertEquals(10800, Prefs.timeoutSec(c));
        assertEquals(5, Prefs.iconSizeDp(c));
        assertEquals(100, Prefs.visibility(c));
    }

    @Test
    public void unknownChoicesAndWrongTypesAreSkipped() throws Exception
    {
        SettingsIo.Result r = SettingsIo.apply(c, file(new JSONObject()
                .put(Prefs.STYLE, "neon")
                .put(Prefs.PERSISTENT_MODE, "whatever")
                .put(Prefs.TIMEOUT_SEC, "a lot")
                .put(Prefs.ENABLED, "maybe")
                .put(Prefs.FILTER_APPS, "not a list")
                .put(Prefs.ANIM, Prefs.ANIM_STEADY)));
        assertEquals(1, r.applied);
        assertEquals(5, r.skipped);
        assertFalse(p.contains(Prefs.STYLE));
        assertFalse(p.contains(Prefs.PERSISTENT_MODE));
        assertFalse(p.contains(Prefs.TIMEOUT_SEC));
        assertFalse(p.contains(Prefs.ENABLED));
        assertFalse(p.contains(Prefs.FILTER_APPS));
        assertEquals(Prefs.ANIM_STEADY, Prefs.anim(c));
    }

    @Test
    public void stateKeysInAFileAreNotImported() throws Exception
    {
        SettingsIo.Result r = SettingsIo.apply(c, file(new JSONObject()
                .put(Prefs.SEEN_PKGS, new JSONArray().put("x.y"))
                .put(Prefs.ACCESS_SEEN, true)
                .put("sec_open_basics", true)));
        assertEquals(0, r.applied);
        assertEquals(3, r.unknown);
        assertTrue(p.getAll().isEmpty());
    }

    @Test
    public void emptyEntriesInASetAreDropped() throws Exception
    {
        SettingsIo.apply(c, file(new JSONObject()
                .put(Prefs.FILTER_APPS, new JSONArray().put("a.a").put(""))));
        assertEquals(new HashSet<>(Arrays.asList("a.a")), p.getStringSet(Prefs.FILTER_APPS, null));
    }

    // ---- import: legacy brightness ----------------------------------------------

    @Test
    public void anOldBackupsBrightnessBecomesVisibility() throws Exception
    {
        SettingsIo.Result r = SettingsIo.apply(c, file(new JSONObject().put(Prefs.BRIGHTNESS, 35)));
        assertTrue(r.ok());
        assertEquals(1, r.applied);
        assertEquals(35, Prefs.visibility(c));
        assertFalse(p.contains(Prefs.BRIGHTNESS));
    }

    @Test
    public void theNewVisibilityKeyWinsInABackup() throws Exception
    {
        SettingsIo.apply(c, file(new JSONObject()
                .put(Prefs.BRIGHTNESS, 35).put(Prefs.AOD_VISIBILITY, 80)));
        assertEquals(80, Prefs.visibility(c));
    }

    @Test
    public void aFileWithNeitherKeyLeavesVisibilityAlone() throws Exception
    {
        p.edit().putInt(Prefs.AOD_VISIBILITY, 55).commit();
        SettingsIo.apply(c, file(new JSONObject().put(Prefs.TIMEOUT_SEC, 120)));
        assertEquals(55, Prefs.visibility(c));
        assertNull(p.getAll().get(Prefs.BRIGHTNESS));
    }
}
