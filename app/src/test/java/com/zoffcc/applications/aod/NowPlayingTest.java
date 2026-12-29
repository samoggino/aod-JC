package com.zoffcc.applications.aod;

import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Looper;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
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
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** Whose title is read, how long it is kept and where it is drawn. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NowPlayingTest
{
    private static final String APP = "com.google.android.apps.pixel.nowplaying";
    private static final String AS = "com.google.android.as";
    private static final int W = 1080;
    private static final int H = 2424;
    private final Context c = ApplicationProvider.getApplicationContext();

    @Before
    @After
    public void forget()
    {
        NowPlaying.clear();
        NowPlaying.seenAt = 0L;
        NowPlaying.seenChannel = "";
        NowPlaying.seenSong = false;
    }

    @Test
    public void remembersWhatArrivedForTheSettings()
    {
        NowPlaying.saw("other", false, 5L);
        assertEquals("other", NowPlaying.seenChannel);
        NowPlaying.saw("ambientmusic", true, 6L);
        NowPlaying.saw("other", false, 7L);     // does not hide the song
        assertTrue(NowPlaying.seenSong);
        assertEquals(6L, NowPlaying.seenAt);
    }

    /** A song that was posted while the listener was away, or right now. */
    @Test
    public void theListenerPicksTheSongUp() throws Exception
    {
        Prefs.get(c).edit().clear().putBoolean(Prefs.NOW_PLAYING, true).commit();
        notificationobserver o = Robolectric.buildService(notificationobserver.class).create().get();
        long now = System.currentTimeMillis();
        o.onNotificationPosted(post(APP, "x", 1, "A by B", Notification.FLAG_ONGOING_EVENT, now));
        idle(500);
        assertEquals("A by B", NowPlaying.current(now));
        assertTrue(NowPlaying.seenSong);
        assertTrue(notificationobserver.latest.isEmpty());      // a line, not an icon
    }

    private StatusBarNotification post(String pkg, String channel, int id, String title, int flags, long at)
    {
        Notification n = new Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(title).build();
        n.flags |= flags;
        return new StatusBarNotification(pkg, pkg, id, null, 1000, 1, 0, n, Process.myUserHandle(), at);
    }

    @Test
    public void onlyTheSongRecognitionIsRead()
    {
        long now = System.currentTimeMillis();
        assertFalse(NowPlaying.take(post("com.whatsapp", "ambientmusic", 1, "secret", 0, now)));
        assertFalse(NowPlaying.take(post(AS, "smart_replies", 1, "secret", 0, now)));
        assertFalse(NowPlaying.take(post(APP, "x", 1, "service", Notification.FLAG_FOREGROUND_SERVICE, now)));
        assertNull(NowPlaying.current(now));
        assertTrue(NowPlaying.take(post(AS, "com.google.android.as.AmbientMusic.v1", 1, "A by B", 0, now)));
        assertEquals("A by B", NowPlaying.current(now));
        assertTrue(NowPlaying.take(post(APP, "x", 2, "C by D", 0, now + 1)));
        assertEquals("C by D", NowPlaying.current(now + 1));
    }

    @Test
    public void goesWithItsNotificationOrWithAge()
    {
        long now = System.currentTimeMillis();
        StatusBarNotification n = post(APP, "x", 1, "A by B", 0, now);
        NowPlaying.take(n);
        assertFalse(NowPlaying.remove("another"));
        assertNotNull(NowPlaying.current(now + NowPlaying.MAX_AGE_MS - 1));
        assertNull(NowPlaying.current(now + NowPlaying.MAX_AGE_MS));
        assertTrue(NowPlaying.remove(n.getKey()));
        assertNull(NowPlaying.current(now));
    }

    @Test
    public void splitsSongAndArtist()
    {
        java.util.List<String> en = Collections.singletonList("%1$s by %2$s");
        org.junit.Assert.assertArrayEquals(new String[]{"Stand by Me", "Ben E. King"},
                SongText.split("Stand by Me by Ben E. King", en));
        org.junit.Assert.assertArrayEquals(new String[]{"Umbrella", null}, SongText.split("Umbrella", en));
        org.junit.Assert.assertArrayEquals(new String[]{"Song", "Artist"},      // artist first
                SongText.split("Artist: Song", Collections.singletonList("%2$s: %1$s")));
        org.junit.Assert.assertArrayEquals(new String[]{"99 Luftballons", "Nena"},
                SongText.split("\u201e99 Luftballons\u201c von Nena",
                        Collections.singletonList("\u201e%1$s\u201c von %2$s")));
        java.util.Locale before = java.util.Locale.getDefault();
        java.util.Locale.setDefault(java.util.Locale.ITALY);
        try
        {
            org.junit.Assert.assertArrayEquals(new String[]{"La canzone di Marinella", "Fabrizio De Andr\u00e9"},
                    SongText.split(c, "La canzone di Marinella di Fabrizio De Andr\u00e9"));
        }
        finally { java.util.Locale.setDefault(before); }
    }

    // ---- drawing ------------------------------------------------------------

    private static Rect lit(GlowRendererView v, boolean greenToo)
    {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        v.onDraw(new Canvas(b));
        int[] px = new int[W * H];
        b.getPixels(px, 0, W, 0, 0, W, H);
        Rect r = null;
        for (int i = 0; i < px.length; i++)
        {
            int p = px[i] & 0xFFFFFF;
            if (p == 0 || (!greenToo && (p >> 16) == 0)) { continue; }
            if (r == null) { r = new Rect(i % W, i / W, i % W + 1, i / W + 1); }
            else { r.union(i % W, i / W, i % W + 1, i / W + 1); }
        }
        return r;
    }

    private GlowRendererView view()
    {
        GlowRendererView v = new GlowRendererView(c);
        v.configure(Prefs.STYLE_ICONS, Prefs.ANIM_STEADY, Color.RED, false, 1600, 12f, 50);
        v.setGeometry(new Rect(500, 40, 580, 120), new Point(W, H));
        v.setBlackoutFull(true);
        v.setBlackout(true);
        return v;
    }

    @Test
    public void isCenteredAtItsHeightAndFitsThePanel()
    {
        GlowRendererView v = view();
        v.setNowPlaying("Song by Artist", 0.9f);
        Rect r = lit(v, true);
        assertEquals(W / 2, r.centerX(), 12);
        assertEquals(H * 0.9f, r.centerY(), 12);
        v.setNowPlaying("A very long title that goes on and on and on, by an artist with a name as long as that", 0.9f);
        r = lit(v, true);
        assertTrue(r.left >= 40 && r.right <= W - 40);
        v.setTransparentOff(true);
        assertNull(lit(v, true));
        v.setTransparentOff(false);
        v.setNowPlaying(null, 0.9f);
        assertNull(lit(v, true));
    }

    @Test
    public void movesOffTheIconsAndTheFingerprint()
    {
        GlowRendererView v = view();
        v.setNowPlaying("Song by Artist", 0.9f);
        Bitmap icon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        icon.eraseColor(Color.GREEN);
        IconLayout l = new IconLayout();
        l.sizePx = 168;
        l.yAnchor = Prefs.ICON_Y_TOP;
        l.offsetYPx = 2100;
        l.centerH = true;
        l.count = false;
        v.setIcons(Collections.singletonList(icon), new int[]{1}, l);
        v.start();
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        Rect r = lit(v, false);
        assertTrue("" + r, r.bottom <= 2100 || r.top >= 2268);
        v.clearIcons();
        v.setFingerprintSpot(true, 0.9f);
        r = lit(v, true);       // the symbol and the song, one above the other
        assertTrue("" + r, r.height() > 130);
    }

    // ---- the overlay --------------------------------------------------------

    private static void idle(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }

    @Test
    public void showsOnTheDarkScreenWhileSwitchedOn() throws Exception
    {
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        Prefs.get(c).edit().clear().putBoolean(Prefs.FP_SPOT, false).putBoolean(Prefs.NOW_PLAYING, true).commit();
        shadowOf((android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE)).setKeyguardLocked(true);
        overlayservice service = Robolectric.buildService(overlayservice.class).create().get();
        service.onServiceConnected();
        idle(1000);
        c.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        idle(5000);
        Field f = overlayservice.class.getDeclaredField("view");
        f.setAccessible(true);
        GlowRendererView v = (GlowRendererView) f.get(service);
        assertNull(lit(v, true));

        NowPlaying.take(post(APP, "x", 1, "Song by Artist", 0, System.currentTimeMillis()));
        song();
        assertNotNull(lit(v, true));
        Prefs.get(c).edit().putBoolean(Prefs.ICONS_ONLY, true).commit();
        idle(1000);
        assertNull(lit(v, true));
        Prefs.get(c).edit().putBoolean(Prefs.ICONS_ONLY, false).commit();
        idle(1000);
        assertNotNull(lit(v, true));
        NowPlaying.clear();
        song();
        assertNull(lit(v, true));
    }

    private void song()
    {
        c.sendBroadcast(new Intent(notificationobserver.ACTION_SONG).setPackage(c.getPackageName()));
        idle(500);
    }
}
