package com.zoffcc.applications.aod;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.BatteryManager;
import android.os.Looper;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlarmManager;
import org.robolectric.shadows.ShadowSystemClock;

import java.lang.reflect.Field;
import java.time.Duration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** The battery over the clock: when it shows, where, and when it moves. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ChargeTest
{
    private static final int W = 1080;
    private static final int H = 2424;
    private static final Rect CAMERA = new Rect(500, 40, 580, 120);
    private final Context c = ApplicationProvider.getApplicationContext();

    private static Intent battery(int plugged, int status, int level)
    {
        return new Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_PLUGGED, plugged)
                .putExtra(BatteryManager.EXTRA_STATUS, status)
                .putExtra(BatteryManager.EXTRA_LEVEL, level)
                .putExtra(BatteryManager.EXTRA_SCALE, 100);
    }

    private static Bitmap draw(GlowRendererView v)
    {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        v.onDraw(new Canvas(b));
        return b;
    }

    /** What is lit; with colored only what has the battery's green. */
    private static Rect lit(Bitmap b, boolean colored)
    {
        int[] px = new int[W * H];
        b.getPixels(px, 0, W, 0, 0, W, H);
        Rect r = null;
        for (int i = 0; i < px.length; i++)
        {
            int p = px[i] & 0xFFFFFF;
            if (p == 0 || (colored && Color.green(p) - Color.red(p) < 60)) { continue; }
            if (r == null) { r = new Rect(i % W, i / W, i % W + 1, i / W + 1); }
            else { r.union(i % W, i / W, i % W + 1, i / W + 1); }
        }
        return r;
    }

    private GlowRendererView view()
    {
        GlowRendererView v = new GlowRendererView(c);
        v.configure(Prefs.STYLE_ICONS, Prefs.ANIM_STEADY, Color.RED, false, 1600, 12f, 50);
        v.setGeometry(CAMERA, new Point(W, H));
        v.setBlackoutFull(true);
        v.setBlackout(true);
        return v;
    }

    @Test
    public void readsTheCharger()
    {
        assertNull(AodScene.charge((Intent) null));
        assertNull(AodScene.charge(battery(0, BatteryManager.BATTERY_STATUS_DISCHARGING, 50)));
        AodScene.Charge a = AodScene.charge(battery(1, BatteryManager.BATTERY_STATUS_CHARGING, 50));
        assertEquals(50, a.pct);
        assertTrue(a.flowing);
        // full, or held at a level by the phone: no balls
        assertFalse(AodScene.charge(battery(1, BatteryManager.BATTERY_STATUS_FULL, 100)).flowing);
        assertFalse(AodScene.charge(battery(1, BatteryManager.BATTERY_STATUS_CHARGING, 100)).flowing);
        assertFalse(AodScene.charge(battery(4, BatteryManager.BATTERY_STATUS_NOT_CHARGING, 80)).flowing);
    }

    @Test
    public void sitsBetweenTheCameraAndTheClock()
    {
        for (String anchor : new String[]{Prefs.ICON_Y_CAMERA, Prefs.ICON_Y_TOP, Prefs.ICON_Y_BOTTOM})
        {
            for (int offset : new int[]{0, 700})
            {
                GlowRendererView v = view();
                ClockLayout clock = new ClockLayout();
                clock.showTime = true;
                clock.timeSizePx = 120f;
                clock.timeOffsetPx = 40f;
                v.setClock(clock);
                IconLayout l = new IconLayout();
                l.sizePx = 120;
                l.yAnchor = anchor;
                l.offsetYPx = offset;
                v.showClockOnly(l);
                Rect alone = lit(draw(v), false);
                v.setCharge(new AodScene.Charge(60, false));
                Rect charge = lit(draw(v), true);
                Rect all = lit(draw(v), false);
                String at = anchor + offset + " " + charge + " " + all;
                assertNotNull(at, charge);
                assertTrue(at, charge.top > CAMERA.bottom);
                assertTrue(at, all.bottom - alone.height() >= charge.bottom);
                if (offset == 700) { assertEquals(at, alone.bottom, all.bottom); }   // had the room already
                v.setCharge(null);
                assertEquals(alone, lit(draw(v), false));
            }
        }
    }

    @Test
    public void onlyOnTheBlackField()
    {
        GlowRendererView v = view();
        v.setCharge(new AodScene.Charge(60, true));
        assertNotNull(lit(draw(v), true));
        v.setTransparentOff(true);
        assertNull(lit(draw(v), true));
        v.setTransparentOff(false);
        v.setBlackout(false);
        assertNull(lit(draw(v), true));
    }

    @Test
    public void ballsMoveOnlyWhileCharging()
    {
        GlowRendererView v = view();
        v.setCharge(new AodScene.Charge(60, true));
        Bitmap a = draw(v);
        ShadowSystemClock.advanceBy(Duration.ofMillis(300));
        assertFalse(a.sameAs(draw(v)));
        v.setCharge(new AodScene.Charge(100, false));
        a = draw(v);
        ShadowSystemClock.advanceBy(Duration.ofMillis(300));
        assertTrue(a.sameAs(draw(v)));
    }

    // ---- the overlay --------------------------------------------------------

    private static void idle(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }

    private static Object field(Object o, String name) throws Exception
    {
        Field f = overlayservice.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    @SuppressWarnings("deprecation")
    private void plug(Intent battery)
    {
        c.sendStickyBroadcast(battery);
        idle(500);
    }

    @Test
    public void followsTheChargerOnTheDarkScreen() throws Exception
    {
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        Prefs.get(c).edit().clear().putBoolean(Prefs.FP_SPOT, false).commit();
        shadowOf((android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE)).setKeyguardLocked(true);
        plug(battery(0, BatteryManager.BATTERY_STATUS_DISCHARGING, 50));
        overlayservice service = Robolectric.buildService(overlayservice.class).create().get();
        service.onServiceConnected();
        idle(1000);
        plug(battery(1, BatteryManager.BATTERY_STATUS_CHARGING, 50));
        assertFalse((Boolean) field(service, "chargeMoving"));      // the screen is on
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        idle(5000);
        GlowRendererView v = (GlowRendererView) field(service, "view");
        android.os.PowerManager.WakeLock cpu = (android.os.PowerManager.WakeLock) field(service, "chargeCpuLock");
        assertNotNull(lit(draw(v), true));
        assertTrue(cpu.isHeld());

        plug(battery(1, BatteryManager.BATTERY_STATUS_FULL, 100));
        assertNotNull(lit(draw(v), true));
        assertFalse(cpu.isHeld());

        plug(battery(1, BatteryManager.BATTERY_STATUS_CHARGING, 90));
        assertTrue(cpu.isHeld());
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));
        idle(1000);
        assertFalse(cpu.isHeld());
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        idle(5000);
        assertTrue(cpu.isHeld());
        plug(battery(0, BatteryManager.BATTERY_STATUS_DISCHARGING, 90));
        assertNull(lit(draw(v), true));
        assertFalse(cpu.isHeld());

        plug(battery(2, BatteryManager.BATTERY_STATUS_CHARGING, 90));
        assertTrue(cpu.isHeld());
        Prefs.get(c).edit().putBoolean(Prefs.CHARGE_ANIM, false).commit();
        idle(500);
        assertNull(lit(draw(v), true));
        assertFalse(cpu.isHeld());
    }
}
