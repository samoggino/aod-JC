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
import java.util.Collections;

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

    /** Clock, date and icons are drawn exactly as without the charger,
     *  wherever they are, and the battery is always whole and above them. */
    @Test
    public void nothingElseMoves()
    {
        float d = c.getResources().getDisplayMetrics().density;
        Bitmap icon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        icon.eraseColor(Color.WHITE);
        for (String face : new String[]{Prefs.FACE_TEXT, Prefs.FACE_CHUNKY})
        for (String anchor : new String[]{Prefs.ICON_Y_CAMERA, Prefs.ICON_Y_TOP, Prefs.ICON_Y_BOTTOM})
        for (int offset : new int[]{0, 20, 40, 60, 80, 92, 120, 262})
        for (boolean icons : new boolean[]{false, true})
        {
            GlowRendererView v = view();
            ClockLayout clock = new ClockLayout();
            clock.showTime = true;
            clock.showDate = true;
            clock.face = face;
            clock.faceSizePx = 275f * d;
            clock.timeSizePx = 50f * d;
            clock.timeOffsetPx = 61f * d;
            clock.dateOffsetPx = 12f * d;
            v.setClock(clock);
            IconLayout l = new IconLayout();
            l.sizePx = 120;
            l.centerH = true;
            l.count = false;
            l.yAnchor = anchor;
            l.offsetYPx = Math.round(offset * d);
            if (icons)
            {
                v.setIcons(Collections.singletonList(icon), new int[]{1}, l);
                v.start();
                ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
            }
            else { v.showClockOnly(l); }
            Bitmap before = draw(v);
            v.setCharge(new AodScene.Charge(60, true));
            Bitmap after = draw(v);
            String at = face + " " + anchor + " " + offset + " icons=" + icons;
            int[] a = pixels(before);
            int[] b = pixels(after);
            Rect added = null;
            for (int i = 0; i < a.length; i++)
            {
                if (a[i] == b[i]) { continue; }
                int x = i % W;
                int y = i / W;
                // the battery comes on black, and not under the camera
                assertEquals(at + " covered at " + x + "," + y, 0, a[i] & 0xFFFFFF);
                assertFalse(at + " camera", CAMERA.contains(x, y));
                if (added == null) { added = new Rect(x, y, x + 1, y + 1); }
                else { added.union(x, y, x + 1, y + 1); }
            }
            assertNotNull(at, added);
            assertTrue(at + " " + added, added.height() >= 10 * d);
            assertTrue(at + " " + added, added.top >= 0 && added.bottom <= lit(before, false).top);
            assertTrue(at + " " + added, added.left > 0 && added.right < W);
        }
    }

    /** The clock's rows; icons are drawn green here to tell them apart. */
    private Rect[] clockAndIcon(String anchor, int offsetDp, boolean charging, boolean icons)
    {
        float d = c.getResources().getDisplayMetrics().density;
        Bitmap icon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        icon.eraseColor(Color.GREEN);
        GlowRendererView v = view();
        v.setClock(ClockLayout.from(c));
        IconLayout l = new IconLayout();
        l.sizePx = Math.round(56 * d);
        l.centerH = true;
        l.count = false;
        l.yAnchor = anchor;
        l.offsetYPx = Math.round(offsetDp * d);
        if (icons)
        {
            v.setIcons(Collections.singletonList(icon), new int[]{1}, l);
            v.setClockAlone(true);
            v.start();
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        }
        else { v.showClockOnly(l); }
        v.setFingerprintSpot(true, 0.73f);
        v.setFingerprintSpot(false, 0.73f);
        v.setFingerprintSpot(true, 0.73f);
        v.setCharge(charging ? new AodScene.Charge(43, true) : null);
        int[] px = pixels(draw(v));
        Rect clock = null;
        Rect green = null;
        for (int i = 0; i < px.length; i++)
        {
            int r = Color.red(px[i]);
            int g = Color.green(px[i]);
            int b = Color.blue(px[i]);
            int x = i % W;
            int y = i / W;
            if (r == 0 && g == 255 && b == 0) { if (green == null) { green = new Rect(x, y, x + 1, y + 1); } else { green.union(x, y, x + 1, y + 1); } }
            // the pale blue of the large digits
            if (b > 240 && r > 150 && r < 230) { if (clock == null) { clock = new Rect(x, y, x + 1, y + 1); } else { clock.union(x, y, x + 1, y + 1); } }
        }
        return new Rect[]{clock, green};
    }

    /** The case of the owner's screenshot: icons moved to the bottom took
     *  the Pixel clock along, down onto the fingerprint symbol. */
    @Test
    public void thePixelClockStaysWhenTheIconsMove()
    {
        float d = c.getResources().getDisplayMetrics().density;
        Prefs.get(c).edit().clear().putString(Prefs.CLOCK_MODE, Prefs.CLOCK_TIME_DATE)
                .putString(Prefs.CLOCK_FACE, Prefs.FACE_CHUNKY).putInt(Prefs.CLOCK_FACE_SIZE_DP, 275)
                .putInt(Prefs.CLOCK_FACE_WIDTH, 30).putInt(Prefs.CLOCK_TIME_OFFSET_DP, 61)
                .putInt(Prefs.CLOCK_DATE_OFFSET_DP, 12).putInt(Prefs.CLOCK_DATE_SIZE_DP, 16).commit();
        float fpTop = H * 0.73f - (GlowRendererView.FP_SIZE_DP / 2f + GlowRendererView.FP_GAP_DP) * d;
        for (boolean charging : new boolean[]{false, true})
        for (String[] at : new String[][]{{Prefs.ICON_Y_BOTTOM, "92"}, {Prefs.ICON_Y_TOP, "437"},
                {Prefs.ICON_Y_TOP, "262"}, {Prefs.ICON_Y_TOP, "0"}, {Prefs.ICON_Y_CAMERA, "92"}})
        for (boolean icons : new boolean[]{false, true})
        {
            Rect[] r = clockAndIcon(at[0], Integer.parseInt(at[1]), charging, icons);
            String m = at[0] + at[1] + " charging=" + charging + " " + r[0] + " " + r[1];
            assertEquals(m, 262 * d, r[0].top, 4 * d);
            assertTrue(m, r[0].bottom < fpTop);
            if (icons) { assertTrue(m, r[1].top >= r[0].bottom); }
        }
        // following the icons again: never onto the symbol
        Prefs.get(c).edit().putInt(Prefs.CLOCK_Y_DP, 0).commit();
        for (boolean charging : new boolean[]{false, true})
        {
            assertTrue(clockAndIcon(Prefs.ICON_Y_BOTTOM, 92, charging, true)[0].bottom < fpTop);
        }
    }

    @Test
    public void sitsHalfwayBetweenTheCameraAndTheClock()
    {
        float d = c.getResources().getDisplayMetrics().density;
        for (int y : new int[]{150, 262, 400})
        {
            GlowRendererView v = view();
            ClockLayout clock = new ClockLayout();
            clock.showTime = true;
            clock.face = Prefs.FACE_CHUNKY;
            clock.faceSizePx = 275 * d;
            clock.yPx = y * d;
            v.setClock(clock);
            v.showClockOnly(new IconLayout());
            int top = lit(draw(v), false).top;
            v.setCharge(new AodScene.Charge(60, false));
            Rect r = lit(draw(v), false);
            assertEquals((CAMERA.bottom + top) / 2f, lit(draw(v), true).exactCenterY(), 6f);
            assertTrue(r.top - CAMERA.bottom > 8 * d);
        }
    }

    private static int[] pixels(Bitmap b)
    {
        int[] px = new int[W * H];
        b.getPixels(px, 0, W, 0, 0, W, H);
        return px;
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

    /** Burn-in: the small move reaches every item, each one alone here. */
    @Test
    public void everyItemMoves()
    {
        float d = c.getResources().getDisplayMetrics().density;
        Bitmap icon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        icon.eraseColor(Color.WHITE);
        IconLayout l = new IconLayout();
        l.sizePx = 120;
        l.centerH = true;
        l.count = false;
        l.yAnchor = Prefs.ICON_Y_TOP;
        l.offsetYPx = 900;
        ClockLayout clock = new ClockLayout();
        clock.showTime = true;
        clock.yPx = 262 * d;
        ClockLayout large = new ClockLayout();
        large.showTime = true;
        large.showDate = true;
        large.face = Prefs.FACE_CHUNKY;
        large.faceSizePx = 275 * d;
        large.yPx = 262 * d;
        for (String item : new String[]{"battery", "fingerprint", "song", "icon", "clock", "large clock"})
        {
            GlowRendererView v = view();
            if ("battery".equals(item)) { v.setCharge(new AodScene.Charge(100, false)); }
            if ("fingerprint".equals(item)) { v.setFingerprintSpot(true, 0.73f); }
            if ("song".equals(item)) { v.setNowPlaying("Song by Artist", 0.9f); }
            if ("icon".equals(item))
            {
                v.setIcons(Collections.singletonList(icon), new int[]{1}, l);
                v.start();
                ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
            }
            if (item.endsWith("clock"))
            {
                v.setClock("clock".equals(item) ? clock : large);
                v.showClockOnly(l);
            }
            Rect a = lit(draw(v), false);
            v.setShift(2 * d, -2 * d);
            Rect b = lit(draw(v), false);
            assertNotNull(item, a);
            assertEquals(item, a.left + 2 * d, b.left, 1.5f);
            assertEquals(item, a.top - 2 * d, b.top, 1.5f);
        }
    }

    /** Burn-in: the battery makes the same small moves as the clock. */
    @Test
    public void theBatteryMovesAgainstBurnIn() throws Exception
    {
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        shadowOf((android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE)).setKeyguardLocked(true);
        Prefs.get(c).edit().clear().putBoolean(Prefs.FP_SPOT, false).commit();
        plug(battery(1, BatteryManager.BATTERY_STATUS_FULL, 100));      // no balls: a still image
        overlayservice service = Robolectric.buildService(overlayservice.class).create().get();
        service.onServiceConnected();
        idle(1000);
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        idle(5000);
        GlowRendererView v = (GlowRendererView) field(service, "view");
        java.util.Set<String> places = new java.util.HashSet<>();
        for (int i = 0; i < 5; i++)
        {
            Rect r = lit(draw(v), true);
            places.add(r.left + "," + r.top);
            c.sendBroadcast(new Intent("com.zoffcc.applications.aod.ALARM_DRIFT").setPackage(c.getPackageName()));
            idle(500);
        }
        assertEquals("" + places, 5, places.size());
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
