package com.zoffcc.applications.aod;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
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

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** The next alarm of the phone under the clock. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NextAlarmTest
{
    private static final long HOUR = 3600000L;
    private Context c;
    private PendingIntent rings;

    @Before
    public void setUp()
    {
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        c = ApplicationProvider.getApplicationContext();
        Prefs.get(c).edit().clear().putString(Prefs.CLOCK_MODE, Prefs.CLOCK_TIME_DATE)
                .putString(Prefs.CLOCK_FACE, Prefs.FACE_CHUNKY)
                .putBoolean(Prefs.CLOCK_ALWAYS, true).commit();
        rings = PendingIntent.getBroadcast(c, 1, new Intent("test.RING").setPackage(c.getPackageName()),
                PendingIntent.FLAG_IMMUTABLE);
    }

    private void alarmIn(long ms)
    {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (ms <= 0L) { am.cancel(rings); }
        else { am.setAlarmClock(new AlarmManager.AlarmClockInfo(System.currentTimeMillis() + ms, null), rings); }
        c.sendBroadcast(new Intent(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED));
        idle(100);
    }

    private static void idle(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }

    @Test
    public void onlyInTheHoursBefore()
    {
        long at = 100 * HOUR;
        assertFalse(NextAlarm.near(0L, at, 12));
        assertFalse(NextAlarm.near(at, at - 12 * HOUR - 1, 12));
        assertTrue(NextAlarm.near(at, at - 12 * HOUR, 12));
        assertFalse(NextAlarm.near(at, at, 12));
        assertEquals(HOUR, NextAlarm.changeInMs(at, at - 13 * HOUR, 12));
        assertEquals(12 * HOUR, NextAlarm.changeInMs(at, at - 12 * HOUR, 12));
        assertEquals(0L, NextAlarm.changeInMs(at, at, 12));
        assertEquals(0L, NextAlarm.changeInMs(0L, at, 12));
    }

    private GlowRendererView preview(List<NotificationItem> items)
    {
        GlowRendererView v = new GlowRendererView(c);
        PrefStore store = new PrefStore(c);
        AodScene.preview(c, v, Prefs.showStockAod(c), AodModes.INSTANCE.place(store, Prefs.showStockAod(c)), items,
                Collections.emptyMap(), false, false);
        return v;
    }

    private RectF box(GlowRendererView v, int item)
    {
        RectF r = new RectF();
        return v.itemBounds(item, r) ? r : null;
    }

    @Test
    public void underTheClockOrUnderTheIcons()
    {
        alarmIn(8 * HOUR);
        GlowRendererView v = preview(Collections.emptyList());
        RectF clock = box(v, GlowRendererView.ITEM_CLOCK);
        RectF alarm = box(v, GlowRendererView.ITEM_ALARM);
        float d = c.getResources().getDisplayMetrics().density;
        assertEquals(clock.bottom + 4f * d, alarm.top, 2f);
        assertEquals(clock.centerX(), alarm.centerX(), 2f);
        shot(v, "alarm_clock");

        NotificationItem n = new NotificationItem();
        n.pkg = c.getPackageName();
        n.key = "k";
        n.color = 0xFF00FF00;
        overlayservice.burstPending = true;
        v = preview(Collections.singletonList(n));
        RectF icons = box(v, GlowRendererView.ITEM_ICONS);
        alarm = box(v, GlowRendererView.ITEM_ALARM);
        assertTrue(icons + " " + alarm, alarm.top >= icons.bottom && alarm.top < icons.bottom + 20f * d);
        assertEquals(clock.top, box(v, GlowRendererView.ITEM_CLOCK).top, 1f);
        shot(v, "alarm_icons");
    }

    @Test
    public void notWhereItDoesNotBelong()
    {
        alarmIn(13 * HOUR);
        assertEquals(null, box(preview(Collections.emptyList()), GlowRendererView.ITEM_ALARM));
        alarmIn(8 * HOUR);
        for (String key : new String[]{Prefs.SHOW_STOCK_AOD, Prefs.ICONS_ONLY})
        {
            Prefs.get(c).edit().putBoolean(key, true).commit();
            assertEquals(key, null, box(preview(Collections.emptyList()), GlowRendererView.ITEM_ALARM));
            Prefs.get(c).edit().remove(key).commit();
        }
        Prefs.get(c).edit().putBoolean(Prefs.NEXT_ALARM, false).commit();
        assertEquals(null, box(preview(Collections.emptyList()), GlowRendererView.ITEM_ALARM));
    }

    /** The running service, with no clock that ticks: it wakes up by itself. */
    @Test
    public void comesAndGoesOnTheDarkScreen() throws Exception
    {
        Prefs.get(c).edit().putString(Prefs.CLOCK_MODE, Prefs.CLOCK_NONE).putBoolean(Prefs.FP_SPOT, false).commit();
        shadowOf((android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE)).setKeyguardLocked(true);
        overlayservice service = Robolectric.buildService(overlayservice.class).create().get();
        service.onServiceConnected();
        idle(1000);
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        idle(5000);
        Field f = overlayservice.class.getDeclaredField("view");
        f.setAccessible(true);
        GlowRendererView v = (GlowRendererView) f.get(service);
        assertEquals(null, box(v, GlowRendererView.ITEM_ALARM));
        alarmIn(13 * HOUR);
        assertEquals(null, box(v, GlowRendererView.ITEM_ALARM));
        assertEquals(HOUR, wakeIn(), 10000d);
        alarmIn(5 * HOUR);
        assertTrue(box(v, GlowRendererView.ITEM_ALARM) != null);
        assertEquals(5 * HOUR, wakeIn(), 10000d);
        Prefs.get(c).edit().putInt(Prefs.NEXT_ALARM_HOURS, 4).commit();
        idle(100);
        assertEquals(null, box(v, GlowRendererView.ITEM_ALARM));
        Prefs.get(c).edit().putInt(Prefs.NEXT_ALARM_HOURS, 12).commit();
        idle(100);
        assertTrue(box(v, GlowRendererView.ITEM_ALARM) != null);
        alarmIn(0L);
        assertEquals(null, box(v, GlowRendererView.ITEM_ALARM));
        assertEquals(-1L, wakeIn());
        service.onDestroy();
    }

    /** When the service has itself woken for the alarm line; -1 = never. */
    private long wakeIn()
    {
        for (ShadowAlarmManager.ScheduledAlarm a
                : new ArrayList<>(shadowOf((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).getScheduledAlarms()))
        {
            PendingIntent p = a.operation;
            if (p != null && "com.zoffcc.applications.aod.ALARM_NEXT".equals(shadowOf(p).getSavedIntent().getAction()))
            {
                return a.triggerAtTime - android.os.SystemClock.elapsedRealtime();
            }
        }
        return -1L;
    }

    private void shot(GlowRendererView v, String name)
    {
        String dir = System.getenv("AOD_SHOTS");
        if (dir == null) { return; }
        android.os.SystemClock.sleep(1000);
        android.graphics.Point p = CutoutLocator.realSize(c);
        Bitmap b = Bitmap.createBitmap(p.x, p.y, Bitmap.Config.ARGB_8888);
        v.layout(0, 0, p.x, p.y);
        v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png")))
        {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        catch (java.io.IOException e) { throw new AssertionError(e); }
    }
}
