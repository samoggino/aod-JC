package com.zoffcc.applications.aod;

import android.app.Notification;
import android.service.notification.StatusBarNotification;

import java.util.Locale;

/**
 * The song the Pixel recognised ("Now Playing"), for the dark screen.
 *
 * PRIVACY EXCEPTION, opt-in (Prefs.NOW_PLAYING, off by default): this is the
 * only place in the app that reads a notification title, and only after
 * isSource() said that the phone's own song recognition posted it. The title
 * ("Song by Artist") stays in this process: never stored, logged, parcelled
 * or broadcast, and dropped with its notification. The build guard keeps the
 * read inside this file and allows it once. See PRIVACY.md.
 */
final class NowPlaying
{
    private NowPlaying() {}

    /** The Now Playing app of 2026. */
    static final String PKG_APP = "com.google.android.apps.pixel.nowplaying";
    /** Android System Intelligence and its predecessor post other things too. */
    static final String PKG_SYSTEM = "com.google.android.as";
    private static final String PKG_OLD = "com.google.intelligence.sense";

    /** The phone does not say when a song ends: show it this long at most. */
    static final long MAX_AGE_MS = 6L * 60000L;

    private static String title = null;
    private static String key = null;
    private static long postTime = 0L;

    /** Did anything arrive from these packages, for the line in the settings:
     *  when, on which channel (an id, not content), and was it a song. */
    static volatile long seenAt = 0L;
    static volatile String seenChannel = "";
    static volatile boolean seenSong = false;

    static void saw(String channel, boolean song, long now)
    {
        // one of the system app's other notifications does not hide a song
        if (seenSong && !song) { return; }
        seenAt = now;
        seenChannel = channel == null ? "" : channel;
        seenSong = song;
    }

    static boolean isSourcePackage(String pkg)
    {
        return PKG_APP.equals(pkg) || PKG_SYSTEM.equals(pkg) || PKG_OLD.equals(pkg);
    }

    /** Package, channel id and flags only; the content is not opened here. */
    static boolean isSource(String pkg, String channel, int flags)
    {
        int not = Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_FOREGROUND_SERVICE;
        if (!isSourcePackage(pkg) || (flags & not) != 0) { return false; }
        if (PKG_APP.equals(pkg)) { return true; }
        String c = channel == null ? "" : channel.toLowerCase(Locale.ROOT);
        return c.contains("ambientmusic") || c.contains("ambient_music")
                || c.contains("nowplaying") || c.contains("now_playing");
    }

    /** Take the song from a notification. False when it is not a Now Playing one. */
    static synchronized boolean take(StatusBarNotification sbn)
    {
        Notification n = sbn.getNotification();
        if (n == null || !isSource(sbn.getPackageName(), n.getChannelId(), n.flags)) { return false; }
        CharSequence t = n.extras == null ? null : n.extras.getCharSequence("android.title");
        if (t == null || t.toString().trim().isEmpty()) { return true; }
        if (key != null && sbn.getPostTime() < postTime) { return true; }   // an older one
        title = t.toString().trim();
        key = sbn.getKey();
        postTime = sbn.getPostTime();
        return true;
    }

    /** The notification is gone. True when it was the song on show. */
    static synchronized boolean remove(String gone)
    {
        if (key == null || !key.equals(gone)) { return false; }
        clear();
        return true;
    }

    static synchronized void clear()
    {
        title = null;
        key = null;
        postTime = 0L;
    }

    /** What to draw now, or null. */
    static synchronized String current(long now)
    {
        return remainingMs(now) > 0L ? title : null;
    }

    /** How long the song stays on show, 0 without one. */
    static synchronized long remainingMs(long now)
    {
        if (title == null) { return 0L; }
        return Math.max(0L, Math.min(MAX_AGE_MS, postTime + MAX_AGE_MS - now));
    }
}
