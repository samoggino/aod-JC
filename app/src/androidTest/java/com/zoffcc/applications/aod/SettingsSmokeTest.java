package com.zoffcc.applications.aod;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import android.content.pm.ServiceInfo;
import androidx.lifecycle.Lifecycle;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Device smoke test: the settings screen and every settings page open, both
 * app pickers open, the backup round-trips, and the two services the app
 * depends on are declared. Run with ./gradlew :app:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4.class)
public class SettingsSmokeTest
{
    private Context target()
    {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test
    public void packageNameIsTheOneWeExpect()
    {
        assertEquals("com.zoffcc.applications.aod", target().getPackageName());
    }

    @Test
    public void bothServicesAreDeclared() throws Exception
    {
        Context c = target();
        ServiceInfo listener = c.getPackageManager().getServiceInfo(
                new ComponentName(c, notificationobserver.class), 0);
        assertTrue("notification listener must not be exported", !listener.exported);

        ServiceInfo overlay = c.getPackageManager().getServiceInfo(
                new ComponentName(c, overlayservice.class), 0);
        assertNotNull(overlay);
    }

    @Test
    public void settingsScreenStarts()
    {
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(MainActivity.class))
        {
            assertEquals(Lifecycle.State.RESUMED, s.getState());
        }
    }

    @Test
    public void everySettingsPageOpens()
    {
        for (Page p : Page.values())
        {
            Intent i = new Intent(target(), MainActivity.class);
            i.putExtra(MainActivity.EXTRA_PAGE, p.name().toLowerCase(java.util.Locale.ROOT));
            try (ActivityScenario<MainActivity> s = ActivityScenario.launch(i))
            {
                assertEquals("page " + p + " must open", Lifecycle.State.RESUMED, s.getState());
            }
        }
    }

    @Test
    public void bothPickersOpen()
    {
        try (ActivityScenario<AppPickerActivity> s = ActivityScenario.launch(AppPickerActivity.class))
        {
            assertEquals(Lifecycle.State.RESUMED, s.getState());
        }
        Intent i = new Intent(target(), AppPickerActivity.class);
        i.putExtra(AppPickerActivity.EXTRA_MODE, AppPickerActivity.MODE_PERSISTENT);
        try (ActivityScenario<AppPickerActivity> s = ActivityScenario.launch(i))
        {
            assertEquals(Lifecycle.State.RESUMED, s.getState());
        }
    }

    @Test
    public void stockAodModeIsOffByDefault()
    {
        assertFalse(SettingsSchema.defBool(Prefs.SHOW_STOCK_AOD));
    }

    @Test
    public void callsSurviveTheDefaultPersistentPolicy()
    {
        // the default must not swallow a call, and must still hide a player
        String mode = Prefs.persistentMode(target());
        assertEquals(PersistentPolicy.CALLS_APPS, mode);
        assertTrue(PersistentPolicy.allow(mode, true, false));
        assertFalse(PersistentPolicy.allow(mode, false, false));
    }

    @Test
    public void settingsBackupRoundTrips()
    {
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(MainActivity.class))
        {
            s.onActivity(a -> {
                SharedPreferences p = Prefs.get(a);
                int oldTimeout = Prefs.timeoutSec(a);
                String oldStyle = p.getString(Prefs.STYLE, Prefs.STYLE_ICONS);
                Set<String> oldApps = new HashSet<>(p.getStringSet(Prefs.FILTER_APPS, new HashSet<>()));
                try
                {
                    p.edit().putInt(Prefs.TIMEOUT_SEC, 900)
                            .putString(Prefs.STYLE, Prefs.STYLE_EDGE)
                            .putStringSet(Prefs.FILTER_APPS,
                                    new HashSet<>(Arrays.asList("org.example.a", "a.b.c"))).commit();

                    String text = SettingsIo.export(a);
                    assertTrue("the file must name its format", text.contains("aod-settings"));
                    assertTrue("the file must be readable text", text.contains("\n"));
                    assertTrue("the app list must be in the file", text.contains("a.b.c"));

                    p.edit().putInt(Prefs.TIMEOUT_SEC, 60)
                            .putString(Prefs.STYLE, Prefs.STYLE_DOT)
                            .putStringSet(Prefs.FILTER_APPS, new HashSet<>()).commit();

                    SettingsIo.Result r = SettingsIo.apply(a, text);
                    assertTrue("import failed: " + r.error, r.ok());
                    assertEquals(900, Prefs.timeoutSec(a));
                    assertEquals(Prefs.STYLE_EDGE, p.getString(Prefs.STYLE, ""));
                    assertTrue(p.getStringSet(Prefs.FILTER_APPS, new HashSet<>()).contains("a.b.c"));
                }
                catch (Exception e)
                {
                    throw new RuntimeException(e);
                }
                finally
                {
                    p.edit().putInt(Prefs.TIMEOUT_SEC, oldTimeout)
                            .putString(Prefs.STYLE, oldStyle)
                            .putStringSet(Prefs.FILTER_APPS, oldApps).commit();
                }
            });
        }
    }

    @Test
    public void importRejectsForeignFiles()
    {
        assertFalse("plain JSON is not a settings file",
                SettingsIo.apply(target(), "{\"hello\":1}").ok());
        assertFalse("rubbish is not a settings file",
                SettingsIo.apply(target(), "not json at all").ok());
        assertTrue("a newer file must still import what this version knows",
                SettingsIo.apply(target(),
                        "{\"format\":\"aod-settings\",\"version\":99,\"settings\":{}}").ok());
        assertFalse("a file without a version is refused",
                SettingsIo.apply(target(),
                        "{\"format\":\"aod-settings\",\"settings\":{}}").ok());
    }

    @Test
    public void exportWritesUntouchedSettingsToo()
    {
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(MainActivity.class))
        {
            s.onActivity(a -> {
                SharedPreferences p = Prefs.get(a);
                Map<String, ?> saved = new HashMap<>(p.getAll());
                try
                {
                    p.edit().clear().commit();
                    String text = SettingsIo.export(a);
                    JSONObject settings = new JSONObject(text).getJSONObject("settings");
                    for (SettingsSchema.Field f : SettingsSchema.FIELDS)
                    {
                        assertTrue("untouched setting missing from the backup: " + f.key,
                                settings.has(f.key));
                    }
                    assertEquals(SettingsSchema.defInt(Prefs.TIMEOUT_SEC),
                            settings.getInt(Prefs.TIMEOUT_SEC));
                    assertEquals(SettingsSchema.defInt(Prefs.AOD_VISIBILITY),
                            settings.getInt(Prefs.AOD_VISIBILITY));
                    assertEquals(SettingsSchema.defBool(Prefs.AWAKE_PANEL),
                            settings.getBoolean(Prefs.AWAKE_PANEL));
                    assertEquals(SettingsSchema.defString(Prefs.STYLE),
                            settings.getString(Prefs.STYLE));
                }
                catch (Exception e)
                {
                    throw new RuntimeException(e);
                }
                finally
                {
                    restore(p, saved);
                }
            });
        }
    }

    @Test
    public void importKeepsValidSettingsAndIgnoresRemovedOnes()
    {
        String file = "{\"format\":\"aod-settings\",\"version\":99,\"settings\":{"
                + "\"timeout_sec\":900,\"a_setting_from_the_future\":true,"
                + "\"another_removed_one\":\"x\"}}";
        SharedPreferences p = Prefs.get(target());
        int old = Prefs.timeoutSec(target());
        try
        {
            SettingsIo.Result r = SettingsIo.apply(target(), file);
            assertTrue("import failed: " + r.error, r.ok());
            assertEquals("the known setting must be applied", 1, r.applied);
            assertEquals("removed settings must be ignored", 2, r.unknown);
            assertEquals(900, Prefs.timeoutSec(target()));
        }
        finally
        {
            p.edit().putInt(Prefs.TIMEOUT_SEC, old).commit();
        }
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences p, Map<String, ?> saved)
    {
        SharedPreferences.Editor ed = p.edit().clear();
        for (Map.Entry<String, ?> e : saved.entrySet())
        {
            Object v = e.getValue();
            if (v instanceof Boolean) { ed.putBoolean(e.getKey(), (Boolean) v); }
            else if (v instanceof Integer) { ed.putInt(e.getKey(), (Integer) v); }
            else if (v instanceof String) { ed.putString(e.getKey(), (String) v); }
            else if (v instanceof Set) { ed.putStringSet(e.getKey(), new HashSet<>((Set<String>) v)); }
        }
        ed.commit();
    }
}
