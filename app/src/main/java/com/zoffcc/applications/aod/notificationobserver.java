package com.zoffcc.applications.aod;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Notification source of the app. A system-bound NotificationListenerService:
 * it needs no foreground service, no overlay permission and no root.
 *
 * It keeps an ordered map of actionable notifications, enriches them with a
 * light color (per-app override -> icon dominant color -> default), injects
 * synthetic battery events, and broadcasts the resulting list to the overlay
 * renderer and to the UI.
 *
 * Suppression rules applied here: foreground/persistent notifications,
 * progress updates, media sessions, group summaries, system packages,
 * the app filter, and Do-Not-Disturb. Night hours are applied by the
 * overlay service (it also owns the screen state).
 *
 * PRIVACY BOUNDARY. This is the only class that ever touches a notification
 * object, and it reads metadata only: package name, key, post time, the
 * clearable/foreground/group flags, Notification.number, Notification.smallIcon
 * (a resource id, never a bitmap), Notification.color (an accent), and - out of the
 * extras bundle - the progress numbers, the media-session token and the
 * style class name. With the priority-conversation option on it also asks
 * the system ranking whether the conversation is marked as priority, takes
 * its conversation/shortcut id (hashed to a number at once) and its large
 * icon, i.e. the contact picture, kept in memory only. The one title the app
 * can read, the song of Now Playing (opt-in), is read in NowPlaying, not here.
 * It never reads, parses, copies, logs or stores any
 * notification title or message text: not EXTRA_TITLE, EXTRA_TEXT,
 * EXTRA_BIG_TEXT, EXTRA_SUB_TEXT, EXTRA_INFO_TEXT, EXTRA_SUMMARY_TEXT,
 * EXTRA_TEXT_LINES, EXTRA_MESSAGES, tickerText or anything similar. No such
 * value is ever put in a variable, a field, a parcel or a log line, so it
 * cannot leak later by accident. A build task (verifyNoMessageTextAccess,
 * see gradle/privacy-guard.gradle) fails the build if that ever changes.
 * See PRIVACY.md.
 */
public class notificationobserver extends NotificationListenerService
{
    private static final String TAG = Dbg.TAG_PREFIX + "Notifications";

    public static final String ACTION_ITEMS = "com.zoffcc.applications.aod.ITEMS";
    public static final String ACTION_TEST = "com.zoffcc.applications.aod.TEST";
    public static final String ACTION_HIDE = "com.zoffcc.applications.aod.HIDE";
    public static final String ACTION_CLEAR = "com.zoffcc.applications.aod.CLEAR";
    public static final String ACTION_REEVAL = "com.zoffcc.applications.aod.REEVAL";
    public static final String ACTION_AOD_SHOWN = "com.zoffcc.applications.aod.AOD_SHOWN";
    public static final String ACTION_AOD_GONE = "com.zoffcc.applications.aod.AOD_GONE";
    public static final String ACTION_WAKE = "com.zoffcc.applications.aod.WAKE";
    /** any notification was posted: another app may have just put its own
     *  AOD overlay above ours (e.g. Essentials when music starts) */
    public static final String ACTION_RAISE = "com.zoffcc.applications.aod.RAISE";
    /** the song in NowPlaying changed; carries no text */
    public static final String ACTION_SONG = "com.zoffcc.applications.aod.SONG";
    public static final String EXTRA_ITEMS = "items";
    public static final String EXTRA_APP_NUMBERS = "app_numbers";
    /** true while a screen-takeover notification (incoming call, alarm) is active */
    public static final String EXTRA_TAKEOVER = "takeover";


    public static final String PKG_CHARGING = "aod.battery.charging";
    public static final String PKG_FULL = "aod.battery.full";
    public static final String PKG_LOW = "aod.battery.low";

    /** Latest snapshot, also used by the UI. Never null. */
    public static volatile List<NotificationItem> latest = new ArrayList<>();
    /** The counters that go with {@link #latest}. */
    public static volatile HashMap<String, Integer> latestNumbers = new HashMap<>();

    private final LinkedHashMap<String, NotificationItem> items = new LinkedHashMap<>();
    // screen-takeover notifications, tracked before any app filtering
    private final TakeoverGate takeover = new TakeoverGate();
    /** Group summaries: never shown as an icon, but their Notification.number
     *  is often the only place an app publishes its app-wide unread total. */
    private final LinkedHashMap<String, NotificationItem> summaries = new LinkedHashMap<>();
    /** Notification key -> was it a priority conversation when last checked.
     *  Filled only while an option needs it; tells a ranking update that
     *  changes something from the many that do not. Main thread only. */
    private final HashMap<String, Boolean> priorityChecked = new HashMap<>();
    /** Where priorityAvatar() found the last picture, one of ChatSeen's values. */
    private int photoFrom = ChatSeen.NONE;
    private final HashMap<String, Integer> iconColorCache = new HashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock briefLock;
    private battery_receiver batteryReceiver;
    private command_receiver commandReceiver;
    private focus_receiver focusReceiver;
    /** Focus mode (apps paused) seen on the last scan; only kept while the option is on */
    private volatile boolean focusActive = false;
    private String batteryState = "";
    /** Battery below the "pause on low battery" level and not plugged in: nothing is drawn */
    private volatile boolean lowBatPaused = false;
    private boolean connected = false;

    private final Runnable publishRunnable = new Runnable()
    {
        @Override
        public void run() { publish(); }
    };

    // ---- lifecycle ---------------------------------------------------------

    @Override
    public void onListenerConnected()
    {
        super.onListenerConnected();
        connected = true;
        Log.i(TAG, "onListenerConnected");
        Dbg.log("observer", "onListenerConnected");

        briefLock = ((PowerManager) getSystemService(POWER_SERVICE))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aod:notifications");
        briefLock.setReferenceCounted(false);

        syncBatteryReceiver();
        syncFocusReceiver();

        commandReceiver = new command_receiver();
        IntentFilter cf = new IntentFilter();
        cf.addAction(ACTION_CLEAR);
        cf.addAction(ACTION_REEVAL);
        androidx.core.content.ContextCompat.registerReceiver(this, commandReceiver, cf,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);

        reloadActive();
        publish();
        scheduleNightBoundary();
    }

    @Override
    public void onListenerDisconnected()
    {
        Dbg.log("observer", "onListenerDisconnected");
        connected = false;
        NowPlaying.clear();
        songChanged();
        super.onListenerDisconnected();
        // The system can unbind this listener on its own (update, crash, ROM
        // housekeeping). Without asking to be rebound the app would silently
        // stop seeing notifications until the user toggled the setting again.
        requestRebind(this);
        try { if (batteryReceiver != null) { unregisterReceiver(batteryReceiver); } }
        catch (Exception ignored) {}
        batteryReceiver = null;
        try { if (commandReceiver != null) { unregisterReceiver(commandReceiver); } }
        catch (Exception ignored) {}
        commandReceiver = null;
        try { if (focusReceiver != null) { unregisterReceiver(focusReceiver); } }
        catch (Exception ignored) {}
        focusReceiver = null;
        scheduleAgeAlarm(Long.MAX_VALUE);
    }

    @Override
    public void onDestroy()
    {
        handler.removeCallbacksAndMessages(null);
        scheduleAgeAlarm(Long.MAX_VALUE);
        super.onDestroy();
    }

    // ---- notification events -------------------------------------------------

    @Override
    public void onNotificationPosted(StatusBarNotification sbn)
    {
        acquireBrief();
        boolean accepted = consider(sbn);
        Notification posted = sbn.getNotification();
        boolean summary = posted != null && (posted.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
        Dbg.log("observer", "posted pkg=" + sbn.getPackageName() + " key=" + sbn.getKey()
                + " number=" + (posted == null ? 0 : posted.number)
                + " accepted=" + accepted + (summary ? " (summary: counter only, no icon)" : ""));
        if (accepted)
        {
            handler.removeCallbacks(publishRunnable);
            handler.post(publishRunnable);
        }
        if (Prefs.stayOnTop(this) && !getPackageName().equals(sbn.getPackageName()))
        {
            // package-free signal: the overlay decides (screen off only)
            Intent raise = new Intent(ACTION_RAISE);
            raise.setPackage(getPackageName());
            sendBroadcast(raise);
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn)
    {
        acquireBrief();
        boolean changed;
        synchronized (items)
        {
            changed = items.remove(sbn.getKey()) != null;
        }
        synchronized (summaries)
        {
            if (summaries.remove(sbn.getKey()) != null) { changed = true; }
        }
        priorityChecked.remove(sbn.getKey());
        if (NowPlaying.remove(sbn.getKey())) { songChanged(); }
        boolean takeoverChanged = takeover.remove(sbn.getKey());
        if (takeoverChanged)
        {
            Dbg.log("observer", "screen takeover ended key=" + sbn.getKey());
        }
        Dbg.log("observer", "removed pkg=" + sbn.getPackageName() + " key=" + sbn.getKey()
                + " changed=" + changed);
        if (changed || takeoverChanged)
        {
            handler.removeCallbacks(publishRunnable);
            handler.postDelayed(publishRunnable, 300); // coalesce removal bursts
        }
    }

    /**
     * The user can mark a chat as priority (or stop) while its notification is
     * already there: nothing is posted again, only the ranking changes.
     */
    @Override
    public void onNotificationRankingUpdate(RankingMap map)
    {
        if (Build.VERSION.SDK_INT < 30 || priorityChecked.isEmpty()) { return; }
        for (java.util.Map.Entry<String, Boolean> e : priorityChecked.entrySet())
        {
            Ranking r = new Ranking();
            if (map == null || !map.getRanking(e.getKey(), r)) { continue; }
            android.app.NotificationChannel ch = r.getChannel();
            boolean now = ch != null && ch.isImportantConversation();
            if (now == e.getValue()) { continue; }
            Dbg.log("observer", "priority changed key=" + e.getKey() + " now=" + now);
            reloadActive();
            handler.removeCallbacks(publishRunnable);
            handler.post(publishRunnable);
            return;
        }
    }

    @Override
    public void onInterruptionFilterChanged(int interruptionFilter)
    {
        // DND state changed -> re-publish so the light reacts immediately
        handler.removeCallbacks(publishRunnable);
        handler.post(publishRunnable);
    }

    /**
     * Focus mode pauses apps; the system announces it with
     * ACTION_PACKAGES_SUSPENDED / UNSUSPENDED (protected broadcasts, delivered
     * to runtime receivers even when not exported). The receiver exists only
     * while "Hide in Focus mode" is on.
     */
    private void syncFocusReceiver()
    {
        boolean want = Prefs.hideInFocus(this);
        if (want && focusReceiver == null)
        {
            focusReceiver = new focus_receiver();
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_PACKAGES_SUSPENDED);
            f.addAction(Intent.ACTION_PACKAGES_UNSUSPENDED);
            androidx.core.content.ContextCompat.registerReceiver(this, focusReceiver, f,
                    androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
            Dbg.log("observer", "focus receiver: registered");
        }
        else if (!want && focusReceiver != null)
        {
            try { unregisterReceiver(focusReceiver); } catch (Exception ignored) {}
            focusReceiver = null;
            Dbg.log("observer", "focus receiver: unregistered");
        }
        focusActive = want && FocusMode.anyAppPaused(this);
    }

    private class focus_receiver extends BroadcastReceiver
    {
        @Override
        public void onReceive(Context context, Intent intent)
        {
            boolean now = FocusMode.anyAppPaused(context);
            Dbg.log("observer", "focus: " + intent.getAction() + " active=" + now);
            if (now != focusActive)
            {
                focusActive = now;
                handler.removeCallbacks(publishRunnable);
                handler.post(publishRunnable);
            }
        }
    }

    /**
     * ACTION_BATTERY_CHANGED is broadcast on every level and charge change.
     * Listening to it while the battery light is switched off only wakes this
     * process for nothing, so the receiver exists only when it is used.
     */
    private void syncBatteryReceiver()
    {
        boolean want = Prefs.batteryLight(this) || Prefs.lowBatPause(this) > 0;
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        if (want && batteryReceiver == null)
        {
            batteryReceiver = new battery_receiver();
            Intent sticky = registerReceiver(batteryReceiver, f);
            if (sticky != null) { handleBattery(sticky); }
            Dbg.log("observer", "battery receiver: registered");
        }
        else if (want)
        {
            // options changed: apply them to the last known battery state now
            Intent sticky = registerReceiver(null, f);
            if (sticky != null) { handleBattery(sticky); }
        }
        else if (batteryReceiver != null)
        {
            try { unregisterReceiver(batteryReceiver); } catch (Exception ignored) {}
            batteryReceiver = null;
            batteryState = "";
            lowBatPaused = false;
            // take any battery light that is on screen off again
            synchronized (items)
            {
                items.remove(PKG_CHARGING);
                items.remove(PKG_FULL);
                items.remove(PKG_LOW);
            }
            Dbg.log("observer", "battery receiver: unregistered (battery light off)");
        }
    }

    private void acquireBrief()
    {
        try
        {
            if (briefLock != null) { briefLock.acquire(1000L); }
        }
        catch (Exception ignored) {}
    }

    /**
     * Is this a call? Three pieces of metadata, no content: the category the
     * app sets ("call"), whether it takes over the screen (an incoming call
     * does, and on Android 14+ mainly calls and alarms may), and whether it
     * uses the system call layout. The AOSP dialer tags only its incoming
     * call, so its ongoing call is recognised through the always-allow list
     * instead -- which is seeded with the default dialer for that reason.
     */
    private static boolean isCall(Notification n, String template)
    {
        if (Notification.CATEGORY_CALL.equals(n.category)) { return true; }
        if (n.fullScreenIntent != null) { return true; }
        return template != null && template.contains("CallStyle");
    }

    /** Does this notification own the screen right now? See TakeoverGate. */
    private boolean ownsScreen(StatusBarNotification sbn)
    {
        Notification n = sbn.getNotification();
        if (n == null || n.fullScreenIntent == null)
        {
            return false;
        }
        boolean service = (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0;
        boolean clearable = sbn.isClearable() && !service;
        // off by default: then every such notification counts as a call
        boolean limited = clearable && Prefs.takeoverLimit(this);
        long ageMs = System.currentTimeMillis() - sbn.getPostTime();
        long remainingMs = TakeoverGate.remainingMs(limited, ageMs);
        if (remainingMs <= 0L)
        {
            return false;
        }
        if (limited)
        {
            scheduleTakeoverEnd(remainingMs);
        }
        return true;
    }

    /** Check all notifications again when the time is over. This has to be an
     *  alarm: a Handler timer stands still while the phone sleeps. */
    private void scheduleTakeoverEnd(long remainingMs)
    {
        try
        {
            Intent i = new Intent(this, autostart_service.class);
            i.setAction(ACTION_REEVAL);
            PendingIntent pi = PendingIntent.getBroadcast(this, 78, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            // half a second more, so the time is really over by then
            long when = SystemClock.elapsedRealtime() + remainingMs + 500L;
            boolean exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            if (exact)
            {
                am.setExactAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, when, pi);
            }
            else
            {
                am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, when, pi);
            }
        }
        catch (Exception e)
        {
            Log.w(TAG, "takeover alarm: " + e);
        }
    }

    /** @return true when the map changed. */
    private boolean consider(StatusBarNotification sbn)
    {
        try
        {
            if (sbn == null) { return false; }
            String pkg = sbn.getPackageName();
            if (pkg == null || pkg.equals(getPackageName()) || pkg.equals("android")) { return false; }
            // A screen-takeover notification (incoming call, alarm) owns the
            // screen regardless of the app filters: remember it before any
            // filtering so the overlay steps aside even for an excluded app.
            boolean takeoverChanged;
            if (ownsScreen(sbn))
            {
                takeoverChanged = takeover.add(sbn.getKey());
            }
            else
            {
                takeoverChanged = takeover.remove(sbn.getKey());
            }
            if (takeoverChanged)
            {
                Dbg.log("observer", "screen takeover " + (takeover.active() ? "ACTIVE" : "ended")
                        + " key=" + sbn.getKey());
                handler.removeCallbacks(publishRunnable);
                handler.post(publishRunnable);
            }
            // remembered before any filtering, so the picker can offer this
            // app even while a filter is active (package name only)
            Prefs.rememberSeenPackage(this, pkg);
            // the recognised song is a line of its own, not an icon
            if (Prefs.nowPlaying(this) && NowPlaying.isSourcePackage(pkg))
            {
                boolean song = NowPlaying.take(sbn);
                Dbg.log("observer", "now playing pkg=" + pkg + " channel="
                        + (sbn.getNotification() == null ? "-" : sbn.getNotification().getChannelId())
                        + " song=" + song);
                NowPlaying.saw(sbn.getNotification() == null ? "" : sbn.getNotification().getChannelId(),
                        song, sbn.getPostTime());
                songChanged();
                if (song) { return false; }
            }
            if (!Prefs.appAllowed(this, pkg)) { return false; }

            Notification n = sbn.getNotification();
            if (n == null) { return false; }

            // "Only priority conversations", chosen per app. The group summary
            // goes too: its counter would include the chats that are hidden.
            if (Build.VERSION.SDK_INT >= 30 && Prefs.priorityOnly(this, pkg))
            {
                boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
                if (summary || priorityChannel(sbn) == null)
                {
                    Dbg.log("observer", "not a priority conversation, dropped key=" + sbn.getKey());
                    // an update of a chat that was priority until now
                    synchronized (items) { return items.remove(sbn.getKey()) != null; }
                }
            }

            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0)
            {
                return rememberSummary(sbn.getKey(), pkg, n.number);
            }
            // Metadata only. The bundle is opened for non-text values; no
            // title, body or message key is ever requested from it.
            Bundle extras = n.extras;
            // the style class name, e.g. "android.app.Notification$CallStyle":
            // a class name, not content, used inline and never kept
            String template = extras != null ? extras.getString("android.template") : null;

            // Persistent notifications: players, downloads, navigation -- and
            // calls, which are persistent too. The policy decides which ones
            // still light up; see PersistentPolicy.
            boolean persistent = (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0
                    || (n.flags & Notification.FLAG_NO_CLEAR) != 0 || !sbn.isClearable();
            if (persistent)
            {
                String mode = Prefs.persistentMode(this);
                boolean call = isCall(n, template);
                boolean listed = PersistentPolicy.usesAppList(mode)
                        && Prefs.persistentAppListed(this, pkg);
                boolean show = PersistentPolicy.allow(mode, call, listed);
                Dbg.log("observer", "persistent " + pkg + " mode=" + mode
                        + " call=" + call + " listed=" + listed + " -> " + (show ? "show" : "drop"));
                if (!show) { return false; }
            }

            if (extras != null)
            {
                // skip download/progress notifications
                if (extras.containsKey("android.progress"))
                {
                    int p = extras.getInt("android.progress", -1);
                    int max = extras.getInt("android.progressMax", 0);
                    if (max > 0 && p > 0 && p < max) { return false; }
                }
                // skip media players
                if (extras.getParcelable("android.mediaSession") != null) { return false; }
                if (template != null && template.contains("MediaStyle")) { return false; }
            }

            NotificationItem item = new NotificationItem();
            item.pkg = pkg;
            item.key = sbn.getKey();
            item.postTime = sbn.getPostTime();
            item.number = Math.max(0, n.number);
            // Two more numbers, never content: which status-bar symbol the
            // app posted, and the accent color it chose for it. Only a
            // resource id is accepted - an app-supplied bitmap or URI icon is
            // ignored, so no image data of unknown provenance is ever loaded.
            android.graphics.drawable.Icon small = n.getSmallIcon();
            item.iconRes = (small != null
                    && small.getType() == android.graphics.drawable.Icon.TYPE_RESOURCE)
                    ? small.getResId() : 0;
            item.accent = n.color;
            item.color = resolveColor(pkg);
            if (Build.VERSION.SDK_INT >= 30 && Prefs.iconPriorityConvo(this))
            {
                item.convo = priorityConversation(sbn, n);
                int photo = ChatSeen.NONE;
                if (item.convo != 0)
                {
                    android.graphics.Bitmap avatar = priorityAvatar(n);
                    ConversationAvatars.put(item.convo, avatar);
                    photo = photoFrom;
                }
                String shortcut = n.getShortcutId();
                if (item.convo != 0 || (shortcut != null && !shortcut.isEmpty()))
                {
                    ChatSeen.saw(pkg, new ChatSeen(System.currentTimeMillis(), item.convo != 0, photo));
                }
            }

            synchronized (items)
            {
                items.put(item.key, item);
            }
            return true;
        }
        catch (Exception e)
        {
            Log.w(TAG, "consider: " + e);
            return false;
        }
    }

    /**
     * Is this notification part of a conversation the user marked as
     * priority (Android 11+, long press on a chat notification)? Answered by
     * the system's own ranking: the conversation's channel says so. Returns
     * that channel, or null when it is not a priority conversation.
     */
    @androidx.annotation.RequiresApi(30)
    private android.app.NotificationChannel priorityChannel(StatusBarNotification sbn)
    {
        android.app.NotificationChannel ch = null;
        try
        {
            RankingMap map = getCurrentRanking();
            Ranking r = new Ranking();
            if (map != null && map.getRanking(sbn.getKey(), r)) { ch = r.getChannel(); }
            if (ch != null && !ch.isImportantConversation()) { ch = null; }
        }
        catch (Exception e) { ch = null; }
        priorityChecked.put(sbn.getKey(), ch != null);
        return ch;
    }

    /**
     * A hash of package and conversation id (never kept as text) for a
     * priority conversation, or 0 for anything else.
     */
    @androidx.annotation.RequiresApi(30)
    private int priorityConversation(StatusBarNotification sbn, Notification n)
    {
        try
        {
            android.app.NotificationChannel ch = priorityChannel(sbn);
            if (ch == null) { return 0; }
            String id = ch.getConversationId();
            if (id == null || id.isEmpty()) { id = n.getShortcutId(); }
            if (id == null || id.isEmpty()) { id = ch.getId(); }
            if (id == null || id.isEmpty()) { return 0; }
            int h = (sbn.getPackageName() + '|' + id).hashCode();
            return h == 0 ? 1 : h;
        }
        catch (Exception e) { return 0; }
    }

    /**
     * PRIVACY EXCEPTION: the avatar of a priority conversation is the
     * notification's large icon (the contact or group picture) or, without a
     * usable one, the icon of the sender (see ChatPhoto). It is
     * read only for conversations the user marked as priority, only while
     * the option is on, rounded and kept in memory (ConversationAvatars). It
     * is an image, never text, and is never stored, logged or parcelled.
     * null when the app sets no picture: the app icon is used instead.
     */
    private android.graphics.Bitmap priorityAvatar(Notification n)
    {
        android.graphics.drawable.Icon large = n.getLargeIcon();
        android.graphics.Bitmap b = avatarOf(large);
        photoFrom = b != null ? ChatSeen.LOADED : large != null ? ChatSeen.FAILED : ChatSeen.NONE;
        if (b != null) { return b; }
        android.graphics.drawable.Icon sender = null;
        try { sender = ChatPhoto.sender(n.extras); }
        catch (Throwable ignored) {}
        b = avatarOf(sender);
        if (sender != null)
        {
            Notification.BubbleMetadata bubble = n.getBubbleMetadata();
            photoFrom = b == null ? ChatSeen.FAILED
                    : bubble != null && bubble.getIcon() != null ? ChatSeen.SENDER_OR_BUBBLE : ChatSeen.SENDER;
        }
        return b;
    }

    private android.graphics.Bitmap avatarOf(android.graphics.drawable.Icon pic)
    {
        try { return pic == null ? null : ConversationAvatars.round(pic.loadDrawable(this)); }
        catch (Throwable t) { return null; }
    }

    /**
     * Store a group summary's counter. Returns true when the value changed, so
     * a new app-wide total republishes even though no icon changes.
     */
    private boolean rememberSummary(String key, String pkg, int number)
    {
        int value = Math.max(0, number);
        synchronized (summaries)
        {
            NotificationItem old = summaries.get(key);
            if (old != null && old.number == value && old.pkg.equals(pkg)) { return false; }
            NotificationItem s = new NotificationItem();
            s.pkg = pkg;
            s.key = key;
            s.number = value;
            summaries.put(key, s);
        }
        Dbg.log("observer", "summary counter pkg=" + pkg + " number=" + value);
        return true;
    }

    /** Highest summary counter per package, for the icon counts. */
    private HashMap<String, Integer> summaryNumbers()
    {
        HashMap<String, Integer> out = new HashMap<>();
        synchronized (summaries)
        {
            for (NotificationItem s : summaries.values())
            {
                Integer have = out.get(s.pkg);
                if (have == null || s.number > have) { out.put(s.pkg, s.number); }
            }
        }
        return out;
    }

    private int resolveColor(String pkg)
    {
        int override = Prefs.appColor(this, pkg);
        if (override != android.graphics.Color.TRANSPARENT) { return override; }

        int def = Prefs.color(this);
        if (!Prefs.autoColor(this)) { return def; }

        Integer cached = iconColorCache.get(pkg);
        if (cached != null) { return cached; }

        int color = def;
        try
        {
            Drawable icon = getPackageManager().getApplicationIcon(AppLookup.find(this, pkg));
            color = ColorUtil.dominantColor(icon, def);
        }
        catch (Exception ignored) {}
        iconColorCache.put(pkg, color);
        return color;
    }

    // ---- battery events --------------------------------------------------------

    private class battery_receiver extends BroadcastReceiver
    {
        @Override
        public void onReceive(Context context, Intent intent)
        {
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction()))
            {
                handleBattery(intent);
            }
        }
    }

    private void handleBattery(Intent intent)
    {
        try
        {
            int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            int pct = scale > 0 ? level * 100 / scale : 0;
            boolean charging = plugged != 0 && status == BatteryManager.BATTERY_STATUS_CHARGING;
            boolean full = plugged != 0 && (status == BatteryManager.BATTERY_STATUS_FULL || pct >= 100);
            boolean low = plugged == 0 && pct <= 15;
            int pauseAt = Prefs.lowBatPause(this);
            boolean paused = pauseAt > 0 && plugged == 0 && pct < pauseAt;
            if (paused != lowBatPaused)
            {
                lowBatPaused = paused;
                Dbg.log("observer", "lowBatPaused=" + paused + " (" + pct + "% < " + pauseAt + "%)");
                handler.removeCallbacks(publishRunnable);
                handler.post(publishRunnable);
            }

            String newState = !Prefs.batteryLight(this) ? "" : full ? PKG_FULL : charging ? PKG_CHARGING : low ? PKG_LOW : "";
            if (newState.equals(batteryState)) { return; }
            batteryState = newState;
            Dbg.log("observer", "batteryState=" + (newState.isEmpty() ? "(none)" : newState));

            synchronized (items)
            {
                items.remove(PKG_CHARGING);
                items.remove(PKG_FULL);
                items.remove(PKG_LOW);
                if (!newState.isEmpty())
                {
                    NotificationItem b = new NotificationItem();
                    b.pkg = newState;
                    b.key = newState;
                    b.batteryEvent = true;
                    b.postTime = System.currentTimeMillis();
                    if (PKG_FULL.equals(newState)) { b.color = 0xFF7CFC00; }
                    else if (PKG_CHARGING.equals(newState)) { b.color = 0xFF00E676; }
                    else { b.color = 0xFFFF3D00; }
                    items.put(b.key, b);
                }
            }
            handler.removeCallbacks(publishRunnable);
            handler.post(publishRunnable);
        }
        catch (Exception e) { Log.w(TAG, "battery: " + e); }
    }

    // ---- publishing ---------------------------------------------------------------

    private boolean dndSuppressed()
    {
        try
        {
            return Prefs.respectDnd(this) &&
                   getCurrentInterruptionFilter() != INTERRUPTION_FILTER_ALL;
        }
        catch (Exception e) { return false; }
    }

    /** Re-read every notification the system currently holds and re-apply
     *  the app filters and persistent policy; the caller publishes afterwards.
     *  Used on connect and on REEVAL so a fresh install or update picks up the
     *  notifications that were already there before the listener existed. */
    private void reloadActive()
    {
        synchronized (items) { items.clear(); }
        synchronized (summaries) { summaries.clear(); }
        priorityChecked.clear();
        ConversationAvatars.clear();
        takeover.clear();
        NowPlaying.clear();
        songChanged();
        if (!connected) { return; }
        try
        {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null)
            {
                for (StatusBarNotification sbn : active) { consider(sbn); }
            }
            Dbg.log("observer", "reloadActive: " + (active == null ? 0 : active.length) + " active");
        }
        catch (Exception e) { Log.w(TAG, "reload active: " + e); }
    }

    /** Tell the overlay and the preview; they ask NowPlaying for the text. */
    private void songChanged()
    {
        sendBroadcast(new Intent(ACTION_SONG).setPackage(getPackageName()));
    }

    private void publish()
    {
        ArrayList<NotificationItem> list = new ArrayList<>();
        if (!dndSuppressed() && !focusActive && !lowBatPaused)
        {
            synchronized (items)
            {
                list.addAll(items.values());
            }
            dropOld(list);
            // newest first
            java.util.Collections.sort(list, (a, b) -> Long.compare(b.postTime, a.postTime));
        }
        latest = list;
        java.util.HashSet<Integer> convos = new java.util.HashSet<>();
        synchronized (items)
        {
            for (NotificationItem i : items.values()) { if (i.convo != 0) { convos.add(i.convo); } }
        }
        ConversationAvatars.retain(convos);

        HashMap<String, Integer> numbers = summaryNumbers();
        latestNumbers = numbers;
        Intent intent = new Intent(ACTION_ITEMS);
        intent.setPackage(getPackageName());
        intent.putParcelableArrayListExtra(EXTRA_ITEMS, list);
        intent.putExtra(EXTRA_APP_NUMBERS, numbers);
        intent.putExtra(EXTRA_TAKEOVER, takeover.active());
        sendBroadcast(intent);
        Log.i(TAG, "publish: " + list.size() + " item(s)");
        Dbg.log("observer", "publish n=" + list.size() + " takeover=" + takeover.active()
                + " dnd=" + dndSuppressed()
                + " focus=" + focusActive
                + " lowBat=" + lowBatPaused
                + " convos=" + convos.size()
                + " newest=" + (list.isEmpty() ? "-" : list.get(0).key)
                + " summaryNumbers=" + numbers);
    }

    // ---- icon age limit -----------------------------------------------------------------

    private final android.app.AlarmManager.OnAlarmListener ageAlarm = this::publish;
    private boolean ageAlarmSet = false;

    /**
     * Optional (off by default): leave out notifications posted more than N
     * hours ago. Only the post time is read. Battery events never expire.
     * An alarm re-publishes when the next icon reaches the limit.
     */
    private void dropOld(ArrayList<NotificationItem> list)
    {
        long maxAge = Prefs.iconMaxAgeH(this) * 3600000L;
        long next = Long.MAX_VALUE;
        if (maxAge > 0)
        {
            long now = System.currentTimeMillis();
            java.util.Iterator<NotificationItem> it = list.iterator();
            while (it.hasNext())
            {
                NotificationItem i = it.next();
                if (i.batteryEvent || i.postTime <= 0) { continue; }
                long expires = i.postTime + maxAge;
                if (expires <= now) { it.remove(); }
                else if (expires < next) { next = expires; }
            }
        }
        scheduleAgeAlarm(next);
    }

    private void scheduleAgeAlarm(long at)
    {
        try
        {
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            if (ageAlarmSet) { am.cancel(ageAlarm); ageAlarmSet = false; }
            if (at == Long.MAX_VALUE) { return; }
            // a few minutes late is fine; no exact-alarm permission needed
            am.setWindow(android.app.AlarmManager.RTC_WAKEUP, at + 1000, 5 * 60 * 1000L,
                    "aod:icon-age", ageAlarm, handler);
            ageAlarmSet = true;
        }
        catch (Exception e) { Log.w(TAG, "age alarm: " + e); }
    }

    // ---- night boundary alarm ---------------------------------------------------------

    private void scheduleNightBoundary()
    {
        try
        {
            if (!Prefs.night(this)) { return; }
            Calendar now = Calendar.getInstance();
            int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
            int start = Prefs.nightStart(this);
            int end = Prefs.nightEnd(this);
            int next = nextBoundary(minute, start, end);
            if (next < 0) { return; }
            Calendar target = (Calendar) now.clone();
            target.set(Calendar.HOUR_OF_DAY, next / 60);
            target.set(Calendar.MINUTE, next % 60);
            target.set(Calendar.SECOND, 0);
            if (!target.after(now)) { target.add(Calendar.DAY_OF_YEAR, 1); }

            Intent i = new Intent(this, autostart_service.class);
            i.setAction(ACTION_REEVAL);
            PendingIntent pi = PendingIntent.getBroadcast(this, 77, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + (target.getTimeInMillis() - now.getTimeInMillis()), pi);
        }
        catch (Exception e) { Log.w(TAG, "night alarm: " + e); }
    }

    private static int nextBoundary(int minute, int start, int end)
    {
        int best = -1;
        for (int b : new int[]{start, end})
        {
            int delta = (b - minute + 1440) % 1440;
            if (delta == 0) { delta = 1440; }
            if (best < 0 || delta < best) { best = delta; }
        }
        return best < 0 ? -1 : (minute + best) % 1440;
    }

    // ---- commands from the overlay / UI ------------------------------------------------

    private class command_receiver extends BroadcastReceiver
    {
        @Override
        public void onReceive(Context context, Intent intent)
        {
            String a = intent.getAction();
            Dbg.log("observer", "recv cmd " + a);
            if (ACTION_CLEAR.equals(a))
            {
                clearAllNotifications();
            }
            else if (ACTION_REEVAL.equals(a))
            {
                batteryState = "";
                syncBatteryReceiver();
                syncFocusReceiver();
                iconColorCache.clear();
                reloadActive();
                handler.removeCallbacks(publishRunnable);
                handler.post(publishRunnable);
                scheduleNightBoundary();
            }
        }
    }

    /** Registered by the overlay service; handled here via a static helper. */
    public void clearAllNotifications()
    {
        Dbg.log("observer", "clearAllNotifications");
        try
        {
            cancelAllNotifications();
            synchronized (items) { items.clear(); }
            publish();
        }
        catch (Exception e) { Log.w(TAG, "clearAll: " + e); }
    }

    public static void requestRebind(Context c)
    {
        try
        {
            android.content.ComponentName cn =
                    new android.content.ComponentName(c, notificationobserver.class);
            NotificationListenerService.requestRebind(cn);
        }
        catch (Exception e) { Log.w(TAG, "rebind: " + e); }
    }
}
