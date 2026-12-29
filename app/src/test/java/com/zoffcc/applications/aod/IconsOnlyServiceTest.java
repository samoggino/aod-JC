package com.zoffcc.applications.aod;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlarmManager;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** The running overlay service while "icons only" is switched on and off. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class IconsOnlyServiceTest
{
    private Context c;
    private overlayservice service;

    @Before
    public void setUp()
    {
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        c = ApplicationProvider.getApplicationContext();
        Prefs.get(c).edit().clear()
                .putString(Prefs.CLOCK_MODE, Prefs.CLOCK_TIME_DATE)
                .putString(Prefs.CLOCK_FACE, Prefs.FACE_CHUNKY)
                .putBoolean(Prefs.CLOCK_ALWAYS, true).commit();
        shadowOf((android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE)).setKeyguardLocked(true);
        service = Robolectric.buildService(overlayservice.class).create().get();
        service.onServiceConnected();
        idle(1000);
        assertTrue(shown() != null);
    }

    private static void idle(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }

    private GlowRendererView shown()
    {
        try
        {
            Field f = overlayservice.class.getDeclaredField("view");
            f.setAccessible(true);
            return (GlowRendererView) f.get(service);
        }
        catch (Exception e) { throw new AssertionError(e); }
    }

    private void notification()
    {
        NotificationItem n = new NotificationItem();
        n.pkg = c.getPackageName();
        n.key = "k";
        n.color = 0xFF00FF00;
        ArrayList<NotificationItem> l = new ArrayList<>();
        l.add(n);
        c.sendBroadcast(new Intent(notificationobserver.ACTION_ITEMS).setPackage(c.getPackageName())
                .putParcelableArrayListExtra(notificationobserver.EXTRA_ITEMS, l));
        idle(100);
    }

    private void screen(boolean on)
    {
        c.sendBroadcast(new Intent(on ? Intent.ACTION_SCREEN_ON : Intent.ACTION_SCREEN_OFF));
        idle(5000);
    }

    private void iconsOnly(boolean on)
    {
        Prefs.get(c).edit().putBoolean(Prefs.ICONS_ONLY, on).commit();
        idle(1000);
    }

    /** Lit pixels of what the overlay draws. */
    private int lit()
    {
        GlowRendererView v = shown();
        assertEquals(android.view.View.VISIBLE, v.getVisibility());
        Bitmap b = Bitmap.createBitmap(1080, 2424, Bitmap.Config.ARGB_8888);
        v.onDraw(new Canvas(b));
        int[] px = new int[1080 * 2424];
        b.getPixels(px, 0, 1080, 0, 0, 1080, 2424);
        int n = 0;
        assertEquals("black field", 0xFF, px[1080 * 1200 + 100] >>> 24);
        for (int p : px)
        {
            if ((p & 0xFFFFFF) != 0) { n++; }
        }
        return n;
    }

    @Test
    public void iconsShowOnTheBlackField()
    {
        for (boolean stock : new boolean[]{false, true})
        {
            Prefs.get(c).edit().putBoolean(Prefs.SHOW_STOCK_AOD, stock).commit();
            screen(true);
            iconsOnly(false);
            notification();
            iconsOnly(true);
            screen(false);
            int icons = lit();
            assertTrue("icons, stock=" + stock, icons > 0);
            if (!stock)
            {
                iconsOnly(false);           // also while the screen is dark
                assertTrue(lit() > icons);
                iconsOnly(true);
                assertEquals(icons, lit());
            }
        }
    }

    @Test
    public void theServiceStaysOn()
    {
        notification();
        for (int i = 0; i < 3; i++)
        {
            iconsOnly(true);
            screen(false);
            iconsOnly(false);
            screen(true);
        }
        assertTrue(Prefs.enabled(c));
        screen(false);
        assertTrue(lit() > 0);
    }

    /** Off takes the window away, on brings it back, in the same service. */
    @Test
    public void switchedOffAndOnAgain()
    {
        notification();
        Prefs.get(c).edit().putBoolean(Prefs.ENABLED, false).commit();
        idle(1000);
        assertNull(shown());
        screen(false);
        screen(true);
        notification();
        assertNull(shown());
        Prefs.get(c).edit().putBoolean(Prefs.ENABLED, true).commit();
        idle(1000);
        notification();
        screen(false);
        assertTrue(lit() > 0);
    }
}
