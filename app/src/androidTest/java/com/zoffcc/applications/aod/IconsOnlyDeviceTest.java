package com.zoffcc.applications.aod;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Taps the switches of the main screen with the real accessibility service
 * running: neither "icons only" nor the master switch may take the service
 * down. A crash of the app fails the whole run.
 */
@RunWith(AndroidJUnit4.class)
public class IconsOnlyDeviceTest
{
    private Instrumentation ins;
    private UiAutomation ui;
    private Context c;
    private String component;

    @Before
    public void setUp() throws Exception
    {
        ins = InstrumentationRegistry.getInstrumentation();
        // by default a test run switches every accessibility service off
        ui = ins.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        c = ins.getTargetContext();
        component = c.getPackageName() + "/" + overlayservice.class.getName();
        Prefs.get(c).edit().clear().putBoolean(Prefs.SIM_ICONS, true)
                .putString(Prefs.CLOCK_MODE, Prefs.CLOCK_TIME_DATE)
                .putString(Prefs.CLOCK_FACE, Prefs.FACE_CHUNKY)
                .putBoolean(Prefs.CLOCK_ALWAYS, true).commit();
        sh("settings put secure enabled_accessibility_services " + component);
        sh("settings put secure accessibility_enabled 1");
        waitForService();
    }

    @After
    public void tearDown() throws Exception
    {
        sh("input keyevent KEYCODE_WAKEUP");
        sh("wm dismiss-keyguard");
        sh("settings delete secure enabled_accessibility_services");
        Prefs.get(c).edit().clear().commit();
    }

    @Test
    public void theServiceSurvivesTheSwitches() throws Exception
    {
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(MainActivity.class))
        {
            for (int i = 0; i < 2; i++)
            {
                tap(c.getString(R.string.ui_icons_only));
                assertEquals(i == 0, Prefs.iconsOnly(c));
                assertService();
            }
            tap(c.getString(R.string.ui_icons_only));
            tap(c.getString(R.string.ui_master_on));
            assertService();
            tap(c.getString(R.string.ui_master_off));
            assertTrue(Prefs.enabled(c));
            assertService();
        }
        // dark and back, with the icons on
        sh("input keyevent KEYCODE_SLEEP");
        SystemClock.sleep(4000);
        assertService();
        assertTrue(sh("dumpsys window windows").contains(c.getPackageName()));
        sh("input keyevent KEYCODE_WAKEUP");
        SystemClock.sleep(1500);
        assertService();
    }

    /** The Quick Settings tile switches "icons only" and nothing else. */
    @Test
    public void theTileSwitchesIconsOnly() throws Exception
    {
        String tile = c.getPackageName() + "/" + IconsOnlyTileService.class.getName();
        sh("cmd statusbar add-tile " + tile);
        try
        {
            SystemClock.sleep(2000);
            for (boolean on : new boolean[]{true, false})
            {
                sh("cmd statusbar click-tile " + tile);
                for (int i = 0; i < 40 && Prefs.iconsOnly(c) != on; i++) { SystemClock.sleep(250); }
                assertEquals(on, Prefs.iconsOnly(c));
                assertTrue(Prefs.enabled(c));
                assertService();
            }
        }
        finally { sh("cmd statusbar remove-tile " + tile); }
    }

    private void waitForService() throws Exception
    {
        for (int i = 0; i < 40 && !bound(); i++) { SystemClock.sleep(250); }
        assertService();
        SystemClock.sleep(1500);    // its window is built a moment later
    }

    private void assertService() throws Exception
    {
        assertTrue("accessibility permission lost",
                sh("settings get secure enabled_accessibility_services").contains(component));
        assertTrue("service not running", bound());
    }

    private boolean bound() throws Exception
    {
        return sh("dumpsys activity services " + component).contains("ServiceRecord{");
    }

    /** Taps the row with this label, scrolling down to it if needed. */
    private void tap(String label) throws Exception
    {
        AccessibilityNodeInfo hit = null;
        for (int i = 0; i < 20 && hit == null; i++)
        {
            AccessibilityNodeInfo root = ui.getRootInActiveWindow();
            hit = root == null ? null : find(root, label);
            if (hit == null)
            {
                if (i >= 6) { sh("input swipe 540 1500 540 " + (i % 8 < 4 ? 1000 : 2000) + " 300"); }
                SystemClock.sleep(500);
            }
        }
        assertNotNull("not on screen: " + label, hit);
        // the whole row is the switch; a tap by coordinates would miss it when
        // the row ends under the navigation bar
        while (hit != null && !hit.isClickable()) { hit = hit.getParent(); }
        assertNotNull("not clickable: " + label, hit);
        assertTrue(hit.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        SystemClock.sleep(1500);
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo n, String label)
    {
        if (n.getText() != null && label.contentEquals(n.getText()) && n.isVisibleToUser()) { return n; }
        for (int i = 0; i < n.getChildCount(); i++)
        {
            AccessibilityNodeInfo k = n.getChild(i);
            AccessibilityNodeInfo hit = k == null ? null : find(k, label);
            if (hit != null) { return hit; }
        }
        return null;
    }

    private String sh(String cmd) throws Exception
    {
        try (ParcelFileDescriptor p = ui.executeShellCommand(cmd);
             InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(p))
        {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) { out.write(buf, 0, n); }
            return out.toString("UTF-8");
        }
    }
}
