package com.zoffcc.applications.aod;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

/**
 * What the dark screen shows, decided from the settings and the current
 * notifications. The overlay and the previews in the settings both ask here
 * and both draw with GlowRendererView, so a preview is what the always-on
 * screen would show at that moment.
 */
final class AodScene
{
    private AodScene() {}

    /** Everything GlowRendererView.setIcons needs. */
    static final class Icons
    {
        ArrayList<android.graphics.Bitmap> list;
        int[] counts;
        int batteryDot;
        IconLayout cfg;
        String log;
    }

    // ---- when ---------------------------------------------------------------

    /** Quiet hours, right now. */
    static boolean quietNow(Context c)
    {
        // the simulation is for testing at any hour
        if (Prefs.simIcons(c)) { return false; }
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        return Prefs.inNightWindow(c, minute);
    }

    /** The low battery pause for what stays without notifications. */
    static boolean batteryPaused(Context c)
    {
        int pauseAt = Prefs.lowBatPause(c);
        if (pauseAt <= 0) { return false; }
        try
        {
            Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b == null || b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) { return false; }
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, scale);
            return scale > 0 && level * 100 / scale < pauseAt;
        }
        catch (Exception e) { return false; }
    }

    static boolean canExactAlarms(Context c)
    {
        if (Build.VERSION.SDK_INT < 31) { return true; }
        try
        {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            return am != null && am.canScheduleExactAlarms();
        }
        catch (Throwable t) { return false; }
    }

    /** A clock that stays without notifications. Not over the phone's own
     *  always-on screen, which has a clock already. */
    static boolean clockAlwaysWanted(Context c, boolean stockAod, String clockMode)
    {
        return Prefs.clockAlways(c) && !Prefs.iconsOnly(c) && Prefs.enabled(c) && Prefs.aodLight(c)
                && Prefs.STYLE_ICONS.equals(Prefs.style(c)) && !stockAod
                && !Prefs.CLOCK_NONE.equals(clockMode);
    }

    /** The fingerprint symbol replaces the phone's own one, so it is only
     *  needed where the black field covers that. */
    static boolean fpSpotWanted(Context c, boolean stockAod)
    {
        return Prefs.fpSpot(c) && !Prefs.iconsOnly(c) && Prefs.enabled(c) && Prefs.aodLight(c)
                && Prefs.blackoutFull(c) && !stockAod;
    }

    /** The song the phone recognised. Like the fingerprint symbol: only where
     *  the black field covers the phone's own line. */
    static boolean nowPlayingWanted(Context c, boolean stockAod)
    {
        return Prefs.nowPlaying(c) && !Prefs.iconsOnly(c) && Prefs.enabled(c) && Prefs.aodLight(c)
                && Prefs.blackoutFull(c) && !stockAod;
    }

    /** The battery over the clock while charging. Not over the phone's own
     *  always-on screen: where its clock is cannot be known. */
    static boolean chargeWanted(Context c, boolean stockAod)
    {
        return Prefs.chargeAnim(c) && !Prefs.iconsOnly(c) && Prefs.enabled(c) && Prefs.aodLight(c)
                && !stockAod;
    }

    /** The next alarm under the clock. Not over the phone's own always-on
     *  screen, which shows it already. */
    static boolean nextAlarmWanted(Context c, boolean stockAod)
    {
        return Prefs.nextAlarm(c) && !Prefs.iconsOnly(c) && Prefs.enabled(c) && Prefs.aodLight(c)
                && !stockAod;
    }

    /** When the alarm to show now rings; 0 = none, or not yet. */
    static long nextAlarm(Context c, boolean stockAod)
    {
        if (!nextAlarmWanted(c, stockAod)) { return 0L; }
        long at = NextAlarm.at(c);
        return NextAlarm.near(at, System.currentTimeMillis(), Prefs.num(c, Prefs.NEXT_ALARM_HOURS)) ? at : 0L;
    }

    /** The battery on its charger. */
    static final class Charge
    {
        final int pct;
        /** Energy goes in: not when full, nor when the phone holds the level. */
        final boolean flowing;

        Charge(int pct, boolean flowing)
        {
            this.pct = pct;
            this.flowing = flowing;
        }

        boolean same(Charge o) { return o != null && o.pct == pct && o.flowing == flowing; }
    }

    /** Null when unplugged. */
    static Charge charge(Intent battery)
    {
        if (battery == null || battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0) { return null; }
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        if (scale <= 0 || level < 0) { return null; }
        int pct = Math.min(100, level * 100 / scale);
        return new Charge(pct, pct < 100 && battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                == BatteryManager.BATTERY_STATUS_CHARGING);
    }

    static Charge charge(Context c)
    {
        try { return charge(c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED))); }
        catch (Exception e) { return null; }
    }

    // ---- the preview --------------------------------------------------------

    /**
     * Put on the view what the screen would show if it went dark now.
     *
     * @param place  clock and icon height of the mode, which may be the one
     *               that is not selected
     * @param sample show made-up icons when there is nothing to show
     * @param chargeSample show a made-up battery when not charging
     * @return true when the made-up icons are used
     */
    static boolean preview(Context c, GlowRendererView v, boolean stockAod, AodModes.Place place,
                           List<NotificationItem> real, Map<String, Integer> appNumbers, boolean sample,
                           boolean chargeSample)
    {
        if (Prefs.iconsOnly(c)) { stockAod = false; }
        boolean on = Prefs.enabled(c);
        v.setGeometry(CutoutLocator.cameraRect(c), CutoutLocator.realSize(c));
        v.setBlackoutFull(Prefs.blackoutFull(c));
        v.setTransparentOff(stockAod);
        v.setBlackout(on || sample);   // switched off, the phone's own screen is all there is

        List<NotificationItem> items = new ArrayList<>(real);
        boolean sim = Prefs.simIcons(c);
        // asked once per view: finding the apps is too slow for every step of a drag
        if (v.simPkgs == null && (sim || sample)) { v.simPkgs = simPkgs(c); }
        if (sim) { items.addAll(SimAccounts.items(c)); items.addAll(simItems(c, v.simPkgs)); }
        boolean lit = on && Prefs.aodLight(c) && !items.isEmpty() && !quietNow(c)
                && (sim || overlayservice.burstPending || Prefs.relightRelock(c));
        boolean made = sample && !lit;
        if (made)
        {
            if (items.isEmpty()) { items.addAll(simItems(c, v.simPkgs)); }
            if (items.isEmpty())
            {
                NotificationItem own = new NotificationItem();
                own.pkg = c.getPackageName();
                own.key = "sample";
                own.color = Prefs.color(c);
                items.add(own);
            }
            lit = true;
        }

        v.configure(Prefs.style(c), Prefs.anim(c), items.isEmpty() ? Prefs.color(c) : items.get(0).color,
                Prefs.eco(c), Prefs.speedMs(c),
                Prefs.strokeDp(c) * c.getResources().getDisplayMetrics().density, Prefs.dotX(c));
        v.setElementVisibility(Prefs.visibility(c) / 100f);
        v.setIconVisibility(Prefs.iconVisibility(c) / 100f);
        ClockLayout clockCfg = ClockLayout.from(c);
        clockCfg.showTime = ClockMath.showTime(place.getClockMode());
        clockCfg.showDate = ClockMath.showDate(place.getClockMode());
        v.setClock(clockCfg);
        v.setPlaces(ItemPlaces.from(c));

        boolean clock = clockAlwaysWanted(c, stockAod, place.getClockMode());
        boolean fp = fpSpotWanted(c, stockAod);
        String song = nowPlayingWanted(c, stockAod) ? NowPlaying.current(System.currentTimeMillis()) : null;
        Charge charge = chargeWanted(c, stockAod) ? charge(c) : null;
        long alarm = nextAlarm(c, stockAod);
        if (!lit && (!canExactAlarms(c) || quietNow(c) || batteryPaused(c)))
        {
            clock = false;
            fp = false;
            song = null;
            charge = null;
            alarm = 0L;
        }
        if (charge == null && chargeSample && chargeWanted(c, stockAod)) { charge = new Charge(65, true); }
        if (song == null && sample && nowPlayingWanted(c, stockAod))
        {
            song = c.getString(R.string.ui_now_playing_sample);
        }
        if (alarm == 0L && sample && nextAlarmWanted(c, stockAod))
        {
            Calendar seven = Calendar.getInstance();
            seven.set(Calendar.HOUR_OF_DAY, 7);
            seven.set(Calendar.MINUTE, 0);
            alarm = seven.getTimeInMillis();
        }
        v.setCharge(charge);
        v.setNextAlarm(alarm);
        v.setNowPlaying(song, Prefs.nowPlayingY(c) / 1000f);
        v.setFingerprintSpot(fp, Prefs.fpSpotY(c) / 1000f);

        if (lit && Prefs.STYLE_ICONS.equals(Prefs.style(c)))
        {
            Icons s = icons(c, items, appNumbers, false);
            at(s.cfg, c, place);
            // the same made-up charger shows in the battery light
            if (s.batteryDot == 0 && chargeSample && Prefs.batteryLight(c)) { s.batteryDot = 0xFF00E676; }
            v.setBatteryDot(s.batteryDot);
            v.setIcons(s.list, s.counts, s.cfg);
            v.setClockAlone(clock);
        }
        else if (clock)
        {
            IconLayout cfg = IconLayout.from(c);
            at(cfg, c, place);
            v.showClockOnly(cfg);
        }
        else { v.clearIcons(); }

        if (lit || clock)
        {
            if (v.isRunning()) { v.refreshClock(); } else { v.start(); }
        }
        else if (v.isRunning()) { v.stop(); }
        return made;
    }

    private static void at(IconLayout cfg, Context c, AodModes.Place place)
    {
        cfg.yAnchor = place.getAnchor();
        cfg.offsetYPx = Math.round(place.getOffsetYDp() * c.getResources().getDisplayMetrics().density);
    }

    // ---- icons --------------------------------------------------------------

    /** The icons and counts for these notifications, one per app, newest first. */
    static Icons icons(Context c, List<NotificationItem> items, Map<String, Integer> appNumbers,
                       boolean testMode)
    {
        IconLayout cfg = IconLayout.from(c);
        cfg.overUi = testMode;

        // One entry per app, newest app first. Per app we track how many
        // notifications it has and what its own counter (Notification.number)
        // says; LinkedHashMap keeps the arrival order. A priority conversation
        // (option on) is an entry of its own, keyed "#<convo>", drawn with
        // the contact's avatar; groupPkg maps every entry to its package.
        java.util.LinkedHashMap<String, Integer> perApp = new java.util.LinkedHashMap<>();
        java.util.HashMap<String, String> groupPkg = new java.util.HashMap<>();
        java.util.LinkedHashMap<String, Integer> own = new java.util.LinkedHashMap<>();
        // newest notification per app: it decides which symbol is drawn
        java.util.LinkedHashMap<String, NotificationItem> first = new java.util.LinkedHashMap<>();
        int batteryDot = 0;
        boolean fromApp = Prefs.iconCountFromApp(c);
        boolean add = Prefs.iconCountAdd(c);
        if (testMode)
        {
            // "Test light" previews our own icon with a demo count of 2, so the
            // number under the icon can be checked without a second device.
            perApp.put(c.getPackageName(), 2);
            own.put(c.getPackageName(), 0);
        }
        else
        {
            for (NotificationItem n : items)
            {
                if (n.batteryEvent) { batteryDot = n.color; continue; }
                if (n.pkg == null || n.pkg.isEmpty()) { continue; }
                String g = n.convo != 0 ? "#" + n.convo : n.pkg;
                groupPkg.put(g, n.pkg);
                if (!first.containsKey(g)) { first.put(g, n); }
                Integer have = perApp.get(g);
                perApp.put(g, have == null ? 1 : have + 1);
                Integer num = own.get(g);
                int value = Math.max(0, n.number);
                if (num == null) { own.put(g, value); }
                else { own.put(g, IconMath.mergeOwn(num, value, add)); }
            }
        }
        // What the priority-conversation icons already show, per package: the
        // app-wide summary counter of that app counts them too.
        java.util.HashMap<String, Integer> convoShown = new java.util.HashMap<>();
        for (java.util.Map.Entry<String, Integer> e : perApp.entrySet())
        {
            if (!e.getKey().startsWith("#")) { continue; }
            String pkg = groupPkg.get(e.getKey());
            int n = IconMath.shownCount(e.getValue(), own.get(e.getKey()), 0, fromApp);
            Integer have = convoShown.get(pkg);
            convoShown.put(pkg, have == null ? n : have + n);
        }

        String tint = Prefs.iconTint(c);
        boolean notifIcons = Prefs.iconFromNotification(c);
        ArrayList<android.graphics.Bitmap> list = new ArrayList<>();
        ArrayList<Integer> counts = new ArrayList<>();
        StringBuilder numbers = new StringBuilder();
        StringBuilder symbols = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> e : perApp.entrySet())
        {
            String group = e.getKey();
            boolean convo = group.startsWith("#");
            String pkg = groupPkg.containsKey(group) ? groupPkg.get(group) : group;
            NotificationItem item = first.get(group);
            android.graphics.Bitmap b = null;
            if (convo && item != null)
            {
                b = AppIconCache.tinted(avatar(item), tint);
            }
            if (b == null && notifIcons && item != null && item.iconRes != 0)
            {
                int color = iconColorFor(c, pkg, item);
                b = AppIconCache.getNotificationIcon(c, pkg, item.iconRes, tint, cfg.sizePx, color);
                if (b != null)
                {
                    if (symbols.length() > 0) { symbols.append(','); }
                    symbols.append(pkg).append('=')
                            .append(String.format("#%08X", color));
                }
            }
            // no status-bar symbol (or it could not be loaded): the app icon
            if (b == null) { b = AppIconCache.get(c, pkg, tint, cfg.sizePx); }
            // no icon at all: a plain one, so the notification is not missed
            if (b == null) { b = AppIconCache.getDefault(c, tint, cfg.sizePx); }
            if (b != null)
            {
                list.add(b);
                counts.add(convo
                        ? IconMath.shownCount(e.getValue(), own.get(group), 0, fromApp)
                        : shownCount(appNumbers, pkg, e.getValue(), own.get(group), fromApp, convoShown.get(pkg)));
                if (numbers.length() > 0) { numbers.append(','); }
                numbers.append(convo ? "conv:" : "").append(e.getValue()).append('/').append(own.get(group));
            }
            if (list.size() >= cfg.maxIcons) { break; }
        }
        int[] nums = new int[counts.size()];
        for (int i = 0; i < nums.length; i++) { nums[i] = counts.get(i); }

        Icons out = new Icons();
        out.list = list;
        out.counts = nums;
        out.batteryDot = batteryDot;
        out.cfg = cfg;
        out.log = "icons: apps=" + perApp.size() + " drawn=" + list.size()
                + " tint=" + tint + " iconSrc=" + (notifIcons ? "notification" : "app")
                + " px=" + cfg.sizePx + " plate=" + cfg.plate
                + " shift=" + Prefs.iconShift(c) + " counts=" + counts
                + " src=" + (fromApp ? "app" : "notifications") + (add ? "+sum" : "+max")
                + " notif/own=[" + numbers + "] summary=" + appNumbers
                + (batteryDot != 0 ? String.format(" batteryDot=#%08X", batteryDot) : "")
                + (symbols.length() > 0 ? " symbolColors=[" + symbols + "]" : "")
                + " layout[" + cfg + "]";
        return out;
    }

    /**
     * The color to fill a status-bar symbol with, best guess first:
     *
     *  1. the color the user picked for that app (long press in the picker),
     *  2. Notification.color - the accent the app itself chose for its own
     *     notification icon, when it is a real color and not white/grey/black,
     *  3. the dominant color of that app's launcher icon (already resolved by
     *     the observer into NotificationItem.color), or the global color.
     */
    private static int iconColorFor(Context c, String pkg, NotificationItem item)
    {
        int override = Prefs.appColor(c, pkg);
        if (override != android.graphics.Color.TRANSPARENT) { return override; }
        if (item != null && usableAccent(item.accent)) { return item.accent; }
        return item != null ? item.color : Prefs.color(c);
    }

    /** An accent is only useful when it is opaque and actually colored. */
    private static boolean usableAccent(int color)
    {
        if (android.graphics.Color.alpha(color) < 250) { return false; }
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(color, hsv);
        return hsv[1] >= 0.15f && hsv[2] >= 0.12f;
    }

    /**
     * The number to print under one app's icon.
     *
     * In "notifications" mode it is simply how many notifications that app
     * has. In "app" mode the app's own counter (Notification.number, possibly
     * only published on its group summary) is used when it has one -- but never
     * less than the number of notifications, so an app that always writes 1
     * cannot hide the fact that three notifications are waiting. Apps that
     * publish nothing (0) fall back to the notification count.
     */
    private static int shownCount(Map<String, Integer> appNumbers, String pkg, int notifications, Integer ownCounter, boolean fromApp,
                           Integer inConversations)
    {
        Integer summary = appNumbers.get(pkg);
        int s = summary == null ? 0 : summary;
        // priority conversations of c app have their own icon and count
        if (inConversations != null) { s = Math.max(0, s - inConversations); }
        return IconMath.shownCount(notifications, ownCounter == null ? 0 : ownCounter, s, fromApp);
    }

    private static android.graphics.Bitmap avatar(NotificationItem item)
    {
        return SimAccounts.isFake(item) ? SimAccounts.avatar(item) : ConversationAvatars.get(item.convo);
    }

    // ---- simulation (test only) ----------------------------------------------

    /** A few fake notifications. They carry only a package, a key and demo numbers. */
    static List<NotificationItem> simItems(Context c) { return simItems(c, simPkgs(c)); }

    /** Apps of this phone to pretend a notification from. */
    private static List<String> simPkgs(Context c)
    {
        List<String> pkgs = new ArrayList<>();
        String[] preferred = {
                "com.whatsapp", "org.telegram.messenger", "com.google.android.gm",
                "com.google.android.apps.messaging", "com.instagram.android",
                "com.google.android.calendar", "com.google.android.youtube"};
        android.content.pm.PackageManager pm = c.getPackageManager();
        for (String p : preferred)
        {
            if (pm.getLaunchIntentForPackage(p) != null) { pkgs.add(p); }
        }
        if (pkgs.size() < 4)
        {
            try
            {
                Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(main, 0))
                {
                    String p = ri.activityInfo.packageName;
                    if (pkgs.size() >= 4) { break; }
                    if (!p.equals(c.getPackageName()) && !pkgs.contains(p)) { pkgs.add(p); }
                }
            }
            catch (Exception ignored) {}
        }
        return pkgs;
    }

    private static List<NotificationItem> simItems(Context c, List<String> pkgs)
    {
        List<NotificationItem> out = new ArrayList<>();
        int[] nums = {3, 1, 12, 2};
        long now = System.currentTimeMillis();
        for (int i = 0; i < pkgs.size() && i < 4; i++)
        {
            String p = pkgs.get(i);
            NotificationItem it = new NotificationItem();
            it.pkg = p;
            it.key = "sim|" + p;
            it.postTime = now - i * 60000L;
            it.number = nums[i];
            int own = Prefs.appColor(c, p);
            it.color = own != android.graphics.Color.TRANSPARENT ? own : Prefs.color(c);
            out.add(it);
        }
        Dbg.log("overlay", "simulation items: " + pkgs);
        return out;
    }
}
