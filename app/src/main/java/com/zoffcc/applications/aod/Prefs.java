package com.zoffcc.applications.aod;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

/**
 * Central settings store. Every component reads its configuration from here,
 * and the overlay service re-configures itself live on any change.
 */
public final class Prefs
{
    private Prefs() {}

    public static final String FILE = "aod_settings";

    // ---- master / modes -------------------------------------------------
    public static final String ENABLED = "enabled";                 // master switch
    public static final String AOD_LIGHT = "aod_light";             // light while screen off / AOD
    public static final String SCREEN_ON_LIGHT = "screen_on_light"; // light on the lock screen while locked
    public static final String DOUBLE_TAP_WAKE = "double_tap_wake";
    public static final String CLEAR_ON_UNLOCK = "clear_on_unlock"; // dismiss notifications on unlock
    public static final String RELIGHT_RELOCK = "relight_relock";   // light again after unlock + re-lock
    public static final String CANVAS_FALLBACK = "canvas_fallback"; // dim activity canvas, phones without AOD
    public static final String BLACKOUT_FULL = "blackout_full";     // also cover the bottom third
    public static final String SHOW_STOCK_AOD = "show_stock_aod";   // no black field: draw over the stock AOD
    public static final String ICONS_ONLY = "icons_only";           // nothing but the icons, on a full black field
    public static final String ICONS_TILE = "icons_tile_added";     // its Quick Settings tile is in the panel
    public static final String STAY_ON_TOP = "stay_on_top";         // re-raise over other apps' AOD overlays
    public static final String ACCESS_SEEN = "access_seen";         // service was enabled here once
    /** Test only: fake icons until switched off. Not in SettingsSchema, so
     *  it is never exported or imported. */
    public static final String SIM_ICONS = "sim_icons";
    /** Test only: X (Twitter) accounts the simulation shows as priority chats. */
    public static final String SIM_ACCOUNTS = "sim_accounts";

    // ---- appearance -----------------------------------------------------
    public static final String STYLE = "style";                     // ring | edge | dot | icons
    public static final String ANIM = "anim";                       // pulse | rotate | flash | steady
    public static final String ECO = "eco";                         // reduced frame rate
    public static final String COLOR = "color";
    public static final String AUTO_COLOR = "auto_color";           // derive color from the app icon
    public static final String BRIGHTNESS = "brightness";           // legacy own-brightness %, migrated to aod_visibility
    public static final String AOD_VISIBILITY = "aod_visibility";   // 0..100, fade of the always-on items
    public static final String AWAKE_PANEL = "awake_panel";         // dark field on an awake panel
    public static final String STROKE_DP = "stroke_dp";             // light thickness
    public static final String DOT_X = "dot_x";                     // 0..100 horizontal dot position

    // ---- timing ---------------------------------------------------------
    public static final String TIMEOUT_SEC = "timeout_sec";         // total light duration per burst
    public static final String INTERVAL = "interval";               // on/off cycling to save power
    public static final String INTERVAL_ON_SEC = "interval_on_sec";
    public static final String INTERVAL_OFF_SEC = "interval_off_sec";
    public static final String SPEED_MS = "speed_ms";               // animation cycle length

    // ---- suppression ----------------------------------------------------
    public static final String NIGHT = "night";
    public static final String NIGHT_START = "night_start";         // minutes since midnight
    public static final String NIGHT_END = "night_end";
    public static final String RESPECT_DND = "respect_dnd";
    public static final String HIDE_IN_FOCUS = "hide_in_focus";     // nothing shown while Focus mode pauses apps
    public static final String BATTERY_LIGHT = "battery_light";     // charging / full / low battery
    public static final String IGNORE_PERSISTENT = "ignore_persistent"; // legacy switch, migrated
    public static final String PERSISTENT_MODE = "persistent_mode";   // see PersistentPolicy
    public static final String PERSISTENT_APPS = "persistent_apps";   // always-allow package names
    public static final String TAKEOVER_LIMIT = "takeover_limit";     // see TakeoverGate

    // ---- app filter -----------------------------------------------------
    public static final String FILTER_MODE = "filter_mode";         // all | selected
    public static final String FILTER_APPS = "filter_apps";         // set of package names
    public static final String PRIORITY_ONLY_APPS = "priority_only_apps"; // show only priority conversations of these packages
    public static final String SEEN_PKGS = "seen_pkgs";             // packages that ever notified
    public static final String PICKER_FILTER = "picker_filter";      // all | selected | unselected
    public static final String APP_COLORS = "app_colors";           // "pkg=#AARRGGBB;..." overrides

    // ---- app icons on the always-on screen -------------------------------
    public static final String ICON_SOURCE = "icon_source";         // app | notification artwork
    public static final String ICON_TINT = "icon_tint";             // color | white | black
    public static final String ICON_SIZE_DP = "icon_size_dp";       // 5..96 dp, stepped
    public static final String ICON_PLATE = "icon_plate";           // rounded plate behind each icon
    public static final String ICON_PRIORITY_CONVO = "icon_priority_convo"; // own icon per priority conversation
    public static final String ICON_SHIFT = "icon_shift";           // slow drift against burn-in
    public static final String ICON_SHIFT_MIN = "icon_shift_min";   // 0 (= 30 s)|1|2|10|20 min, stepped
    public static final String ICON_VISIBILITY_OWN = "icon_visibility_own"; // icons ignore aod_visibility
    public static final String ICON_VISIBILITY = "icon_visibility"; // 0..100, their own fade then

    // ---- app icon position / layout ---------------------------------------
    public static final String ICON_CENTER_H = "icon_center_h";     // center the rows horizontally
    public static final String ICON_LAST_ROW_CENTER = "icon_last_row_center"; // center a shorter last row
    public static final String ICON_OFFSET_X_DP = "icon_offset_x_dp";  // -200..200 dp
    public static final String ICON_Y_ANCHOR = "icon_y_anchor";     // camera | top | bottom
    public static final String ICON_OFFSET_Y_DP = "icon_offset_y_dp";  // 0..800 dp from that anchor
    public static final String ICON_PER_ROW = "icon_per_row";       // 0 = as many as fit, 1..8
    public static final String ICON_GAP_DP = "icon_gap_dp";         // 0..64 dp between icons
    public static final String ICON_ROW_GAP_DP = "icon_row_gap_dp"; // 0..96 dp between rows
    public static final String ICON_MAX = "icon_max";               // 1..24 icons at most
    public static final String ICON_CLIP = "icon_clip";             // stay inside the black field
    public static final String LOW_BAT_PAUSE = "low_bat_pause";     // 0 = off, else draw nothing below N % when not plugged in
    public static final String ICON_MAX_AGE_H = "icon_max_age_h";   // 0 = off, else hide notifications older than N hours

    // ---- per-app notification count under the icon ------------------------
    public static final String ICON_COUNT = "icon_count";           // draw the number below the icon
    public static final String ICON_COUNT_ALWAYS = "icon_count_always"; // also draw a "1"
    public static final String ICON_COUNT_SIZE_DP = "icon_count_size_dp"; // 10..28 dp text
    public static final String ICON_COUNT_BADGE = "icon_count_badge";     // rounded badge behind it
    public static final String ICON_COUNT_SOURCE = "icon_count_source";   // notifications | app
    public static final String ICON_COUNT_ADD = "icon_count_add";         // add up several counters

    // ---- clock above the icons --------------------------------------------
    public static final String CLOCK_MODE = "clock_mode";           // none | time | time_date | date
    public static final String CLOCK_NONE = "none";
    public static final String CLOCK_TIME = "time";
    public static final String CLOCK_TIME_DATE = "time_date";
    public static final String CLOCK_DATE = "date";
    public static final String FP_SPOT = "fp_spot";                 // fingerprint symbol on the black field
    public static final String FP_SPOT_Y = "fp_spot_y";             // its center, per mille of the panel height
    public static final String NOW_PLAYING = "now_playing";         // the song the Pixel recognised, on the black field
    public static final String NOW_PLAYING_Y = "now_playing_y";     // its center, per mille of the panel height
    public static final String CLOCK_Y_DP = "clock_y_dp";           // top of the clock; 0 = it follows the icons
    // Places and sizes chosen on the layout page. x: from where the item sits
    // by itself. y = 0: it finds its own height.
    public static final String CLOCK_X_DP = "clock_x_dp";
    public static final String CHARGE_X_DP = "charge_x_dp";         // counts only with a height
    public static final String CHARGE_Y_DP = "charge_y_dp";         // top of the battery
    public static final String CHARGE_SIZE = "charge_size";         // percent
    public static final String NOW_PLAYING_X_DP = "now_playing_x_dp";
    public static final String NOW_PLAYING_SIZE = "now_playing_size";   // percent
    public static final String NEXT_ALARM = "next_alarm";           // the next alarm under the clock
    public static final String NEXT_ALARM_HOURS = "next_alarm_hours";   // only this long before it rings
    public static final String NEXT_ALARM_X_DP = "next_alarm_x_dp"; // from the middle, only with a height
    public static final String NEXT_ALARM_Y_DP = "next_alarm_y_dp"; // its top
    public static final String NEXT_ALARM_SIZE = "next_alarm_size"; // percent
    public static final String BATTERY_DOT_X_DP = "battery_dot_x_dp";   // from the middle, only with a height
    public static final String BATTERY_DOT_Y_DP = "battery_dot_y_dp";   // its center
    public static final String BATTERY_DOT_SIZE = "battery_dot_size";   // dp across; 0 = goes with the icons
    public static final String CHARGE_ANIM = "charge_anim";         // battery and balls over the clock while charging
    public static final String CLOCK_ALWAYS = "clock_always";       // clock stays without notifications
    public static final String CLOCK_FACE = "clock_face";           // text | chunky | round | bubble | outline | analog
    public static final String FACE_TEXT = "text";
    public static final String FACE_CHUNKY = "chunky";
    public static final String FACE_ROUND = "round";
    public static final String FACE_BUBBLE = "bubble";
    public static final String FACE_OUTLINE = "outline";
    public static final String FACE_ANALOG = "analog";
    public static final String CLOCK_FACE_SIZE_DP = "clock_face_size_dp";    // 80..480 dp, whole face
    public static final String CLOCK_FACE_WIDTH = "clock_face_width";        // 25..150, chunky digits
    public static final String CLOCK_TIME_SIZE_DP = "clock_time_size_dp";     // 8..100 dp text
    public static final String CLOCK_TIME_FONT = "clock_time_font";           // normal | light | ... | bundled assets/fonts
    public static final String CLOCK_TIME_ALIGN = "clock_time_align";         // left | center | right
    public static final String CLOCK_TIME_OFFSET_DP = "clock_time_offset_dp"; // 0..400 dp above the icons
    public static final String CLOCK_DATE_SIZE_DP = "clock_date_size_dp";
    public static final String CLOCK_DATE_FONT = "clock_date_font";
    public static final String CLOCK_DATE_ALIGN = "clock_date_align";
    public static final String CLOCK_DATE_OFFSET_DP = "clock_date_offset_dp";

    // ---- cutout calibration ----------------------------------------------
    public static final String CUTOUT_LEFT = "cutout_left";
    public static final String CUTOUT_TOP = "cutout_top";
    public static final String CUTOUT_RIGHT = "cutout_right";
    public static final String CUTOUT_BOTTOM = "cutout_bottom";
    public static final String CUTOUT_RES_W = "cutout_res_w";
    public static final String CUTOUT_RES_H = "cutout_res_h";
    public static final String CUTOUT_OFF_X = "cutout_off_x";       // manual fine tuning, px
    public static final String CUTOUT_OFF_Y = "cutout_off_y";
    public static final String CUTOUT_SCALE = "cutout_scale";       // percent, 100 = auto

    // ---- defaults --------------------------------------------------------
    public static final int DEFAULT_COLOR = 0xFF00E5FF;
    public static final String STYLE_RING = "ring";
    public static final String STYLE_EDGE = "edge";
    public static final String STYLE_DOT = "dot";
    public static final String STYLE_ICONS = "icons";               // app icons instead of a light
    public static final String ANIM_PULSE = "pulse";
    public static final String ANIM_ROTATE = "rotate";
    public static final String ANIM_FLASH = "flash";
    public static final String ANIM_STEADY = "steady";
    public static final String PICKER_ALL = "all";
    public static final String PICKER_SELECTED = "selected";
    public static final String PICKER_UNSELECTED = "unselected";
    public static final String ICON_SRC_APP = "app";
    public static final String ICON_SRC_NOTIFICATION = "notification";
    public static final String ICON_TINT_COLOR = "color";
    public static final String ICON_TINT_WHITE = "white";
    public static final String ICON_TINT_BLACK = "black";
    public static final String ICON_Y_CAMERA = "camera";
    public static final String ICON_Y_TOP = "top";
    public static final String ICON_Y_BOTTOM = "bottom";
    public static final String ICON_COUNT_SRC_NOTIFICATIONS = "notifications";
    public static final String ICON_COUNT_SRC_APP = "app";

    public static SharedPreferences get(Context c)
    {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** A number with the default of the table. */
    static int num(Context c, String key) { return get(c).getInt(key, SettingsSchema.defInt(key)); }

    public static boolean enabled(Context c) { return get(c).getBoolean(ENABLED, SettingsSchema.defBool(ENABLED)); }

    /** True once the accessibility service has been seen enabled on this
     *  device. Guards the automatic restore: a first install still asks. */
    public static boolean accessSeen(Context c) { return get(c).getBoolean(ACCESS_SEEN, false); }
    public static void markAccessSeen(Context c)
    {
        if (!accessSeen(c))
        {
            get(c).edit().putBoolean(ACCESS_SEEN, true).apply();
            Dbg.log("restore", "accessibility seen enabled: automatic restore armed");
        }
    }
    public static boolean aodLight(Context c) { return get(c).getBoolean(AOD_LIGHT, SettingsSchema.defBool(AOD_LIGHT)); }
    public static boolean screenOnLight(Context c) { return get(c).getBoolean(SCREEN_ON_LIGHT, SettingsSchema.defBool(SCREEN_ON_LIGHT)); }
    public static boolean doubleTapWake(Context c) { return get(c).getBoolean(DOUBLE_TAP_WAKE, SettingsSchema.defBool(DOUBLE_TAP_WAKE)); }
    public static boolean clearOnUnlock(Context c) { return get(c).getBoolean(CLEAR_ON_UNLOCK, SettingsSchema.defBool(CLEAR_ON_UNLOCK)); }
    public static boolean relightRelock(Context c) { return get(c).getBoolean(RELIGHT_RELOCK, SettingsSchema.defBool(RELIGHT_RELOCK)); }
    /** Opt-in only: the fallback canvas is an activity that turns the panel
     *  on, so it must never be used on a phone that has its own AOD. */
    public static boolean canvasFallback(Context c) { return get(c).getBoolean(CANVAS_FALLBACK, SettingsSchema.defBool(CANVAS_FALLBACK)); }
    /** On by default: the whole panel is covered. Switching it off leaves
     *  the bottom third exactly as the phone draws it. */
    public static boolean blackoutFull(Context c) { return iconsOnly(c) || get(c).getBoolean(BLACKOUT_FULL, SettingsSchema.defBool(BLACKOUT_FULL)); }
    /** Off by default. On: no clock and no fingerprint symbol, neither AoD's
     *  nor the phone's own (hence blackoutFull and showStockAod above and
     *  below). The settings it overrides keep their values. */
    public static boolean iconsOnly(Context c) { return get(c).getBoolean(ICONS_ONLY, SettingsSchema.defBool(ICONS_ONLY)); }
    /** Off by default. On: the screen-off overlay stays transparent, so the
     *  phone's own always-on clock shows and only the items are drawn on top. */
    public static boolean showStockAod(Context c) { return !iconsOnly(c) && get(c).getBoolean(SHOW_STOCK_AOD, SettingsSchema.defBool(SHOW_STOCK_AOD)); }
    /** Off by default. On (only in stock AOD mode): after the screen goes off
     *  and after each new notification, the window is added again so it sits
     *  above an AOD drawn by another app (e.g. Essentials) as an overlay. */
    public static boolean stayOnTop(Context c)
    {
        return get(c).getBoolean(SHOW_STOCK_AOD, SettingsSchema.defBool(SHOW_STOCK_AOD))
                && get(c).getBoolean(STAY_ON_TOP, SettingsSchema.defBool(STAY_ON_TOP));
    }

    public static String style(Context c) { return get(c).getString(STYLE, SettingsSchema.defString(STYLE)); }
    public static String anim(Context c) { return get(c).getString(ANIM, SettingsSchema.defString(ANIM)); }
    public static boolean eco(Context c) { return get(c).getBoolean(ECO, SettingsSchema.defBool(ECO)); }
    public static String simAccounts(Context c) { return get(c).getString(SIM_ACCOUNTS, ""); }
    public static boolean simIcons(Context c) { return get(c).getBoolean(SIM_ICONS, false); }
    public static int color(Context c) { return get(c).getInt(COLOR, SettingsSchema.defInt(COLOR)); }
    public static boolean autoColor(Context c) { return get(c).getBoolean(AUTO_COLOR, SettingsSchema.defBool(AUTO_COLOR)); }
    /**
     * Visibility of the always-on items (the light, icons and clock), 0..100
     * percent: 0 hides them completely, 100 draws them normally and leaves
     * the brightness to whatever the panel itself uses. The items are faded
     * while drawing, because a dozing panel pins its own fixed brightness
     * that apps cannot reliably change.
     *
     * Migrates the legacy own-brightness percentage once: the number the
     * user had dialled in carries over as the fade, so a dim setting stays
     * dim. An untouched store keeps no entry, so a later change of the
     * default still applies.
     */
    public static int visibility(Context c)
    {
        SharedPreferences p = get(c);
        if (p.contains(AOD_VISIBILITY))
        {
            return p.getInt(AOD_VISIBILITY, SettingsSchema.defInt(AOD_VISIBILITY));
        }
        if (p.contains(BRIGHTNESS))
        {
            int migrated = Math.max(0, Math.min(100, p.getInt(BRIGHTNESS, SettingsSchema.defInt(AOD_VISIBILITY))));
            p.edit().putInt(AOD_VISIBILITY, migrated).apply();
            return migrated;
        }
        return SettingsSchema.defInt(AOD_VISIBILITY);
    }

    /** Visibility of the app icons and their numbers, 0..100: their own value
     *  when that is switched on, otherwise the one of all items. The clock
     *  always follows {@link #visibility}. */
    public static int iconVisibility(Context c)
    {
        if (!get(c).getBoolean(ICON_VISIBILITY_OWN, SettingsSchema.defBool(ICON_VISIBILITY_OWN)))
        {
            return visibility(c);
        }
        return get(c).getInt(ICON_VISIBILITY, SettingsSchema.defInt(ICON_VISIBILITY));
    }

    /** On: while a light is showing, the dark field asks the display to stay
     *  awake instead of dozing, so it is shown at the phone's normal screen
     *  brightness (slider included) rather than the fixed always-on level.
     *  Costs more battery; the visibility fade works either way. */
    public static boolean awakePanel(Context c) { return get(c).getBoolean(AWAKE_PANEL, SettingsSchema.defBool(AWAKE_PANEL)); }
    public static int strokeDp(Context c) { return get(c).getInt(STROKE_DP, SettingsSchema.defInt(STROKE_DP)); }
    public static int dotX(Context c) { return get(c).getInt(DOT_X, SettingsSchema.defInt(DOT_X)); }

    /** Which artwork the icons style draws: the small symbol that app posts
     *  to the status bar (the default), or its launcher icon. */
    public static String iconSource(Context c) { return get(c).getString(ICON_SOURCE, SettingsSchema.defString(ICON_SOURCE)); }
    public static boolean iconFromNotification(Context c)
    { return ICON_SRC_NOTIFICATION.equals(iconSource(c)); }

    public static String iconTint(Context c) { return get(c).getString(ICON_TINT, SettingsSchema.defString(ICON_TINT)); }
    public static int iconSizeDp(Context c) { return get(c).getInt(ICON_SIZE_DP, SettingsSchema.defInt(ICON_SIZE_DP)); }
    public static boolean iconPriorityConvo(Context c) { return get(c).getBoolean(ICON_PRIORITY_CONVO, SettingsSchema.defBool(ICON_PRIORITY_CONVO)); }
    public static boolean iconPlate(Context c) { return get(c).getBoolean(ICON_PLATE, SettingsSchema.defBool(ICON_PLATE)); }
    public static boolean iconShift(Context c) { return get(c).getBoolean(ICON_SHIFT, SettingsSchema.defBool(ICON_SHIFT)); }
    public static int iconShiftMin(Context c) { return get(c).getInt(ICON_SHIFT_MIN, SettingsSchema.defInt(ICON_SHIFT_MIN)); }

    public static boolean iconCenterH(Context c) { return get(c).getBoolean(ICON_CENTER_H, SettingsSchema.defBool(ICON_CENTER_H)); }
    public static boolean iconLastRowCenter(Context c) { return get(c).getBoolean(ICON_LAST_ROW_CENTER, SettingsSchema.defBool(ICON_LAST_ROW_CENTER)); }
    public static int iconOffsetXDp(Context c) { return get(c).getInt(ICON_OFFSET_X_DP, SettingsSchema.defInt(ICON_OFFSET_X_DP)); }
    public static String iconYAnchor(Context c) { return get(c).getString(ICON_Y_ANCHOR, SettingsSchema.defString(ICON_Y_ANCHOR)); }
    public static int iconOffsetYDp(Context c) { return get(c).getInt(ICON_OFFSET_Y_DP, SettingsSchema.defInt(ICON_OFFSET_Y_DP)); }
    public static int iconPerRow(Context c) { return get(c).getInt(ICON_PER_ROW, SettingsSchema.defInt(ICON_PER_ROW)); }
    public static int iconGapDp(Context c) { return get(c).getInt(ICON_GAP_DP, SettingsSchema.defInt(ICON_GAP_DP)); }
    public static int iconRowGapDp(Context c) { return get(c).getInt(ICON_ROW_GAP_DP, SettingsSchema.defInt(ICON_ROW_GAP_DP)); }
    public static int iconMax(Context c) { return get(c).getInt(ICON_MAX, SettingsSchema.defInt(ICON_MAX)); }
    public static int lowBatPause(Context c) { return get(c).getInt(LOW_BAT_PAUSE, SettingsSchema.defInt(LOW_BAT_PAUSE)); }
    public static int iconMaxAgeH(Context c) { return get(c).getInt(ICON_MAX_AGE_H, SettingsSchema.defInt(ICON_MAX_AGE_H)); }
    public static boolean iconClip(Context c) { return get(c).getBoolean(ICON_CLIP, SettingsSchema.defBool(ICON_CLIP)); }

    public static boolean iconCount(Context c) { return get(c).getBoolean(ICON_COUNT, SettingsSchema.defBool(ICON_COUNT)); }
    public static boolean iconCountAlways(Context c) { return get(c).getBoolean(ICON_COUNT_ALWAYS, SettingsSchema.defBool(ICON_COUNT_ALWAYS)); }
    public static int iconCountSizeDp(Context c) { return get(c).getInt(ICON_COUNT_SIZE_DP, SettingsSchema.defInt(ICON_COUNT_SIZE_DP)); }
    public static boolean iconCountBadge(Context c) { return get(c).getBoolean(ICON_COUNT_BADGE, SettingsSchema.defBool(ICON_COUNT_BADGE)); }

    /**
     * What the number under an icon means: the notifications of that app, or
     * the counter the app itself publishes (Notification.number), which is
     * often a count of unread messages rather than of notifications.
     */
    public static String iconCountSource(Context c)
    { return get(c).getString(ICON_COUNT_SOURCE, SettingsSchema.defString(ICON_COUNT_SOURCE)); }
    public static boolean iconCountFromApp(Context c)
    { return ICON_COUNT_SRC_APP.equals(iconCountSource(c)); }
    /** Add the counters of several notifications instead of taking the highest. */
    public static boolean iconCountAdd(Context c) { return get(c).getBoolean(ICON_COUNT_ADD, SettingsSchema.defBool(ICON_COUNT_ADD)); }

    public static String clockMode(Context c) { return get(c).getString(CLOCK_MODE, SettingsSchema.defString(CLOCK_MODE)); }
    public static boolean fpSpot(Context c) { return get(c).getBoolean(FP_SPOT, SettingsSchema.defBool(FP_SPOT)); }
    public static boolean nowPlaying(Context c) { return get(c).getBoolean(NOW_PLAYING, SettingsSchema.defBool(NOW_PLAYING)); }
    public static boolean nextAlarm(Context c) { return get(c).getBoolean(NEXT_ALARM, SettingsSchema.defBool(NEXT_ALARM)); }
    public static boolean chargeAnim(Context c) { return get(c).getBoolean(CHARGE_ANIM, SettingsSchema.defBool(CHARGE_ANIM)); }
    public static int nowPlayingY(Context c) { return get(c).getInt(NOW_PLAYING_Y, SettingsSchema.defInt(NOW_PLAYING_Y)); }
    public static int fpSpotY(Context c) { return get(c).getInt(FP_SPOT_Y, SettingsSchema.defInt(FP_SPOT_Y)); }
    public static boolean clockAlways(Context c) { return get(c).getBoolean(CLOCK_ALWAYS, SettingsSchema.defBool(CLOCK_ALWAYS)); }
    public static String clockFace(Context c) { return get(c).getString(CLOCK_FACE, SettingsSchema.defString(CLOCK_FACE)); }
    public static int clockFaceSizeDp(Context c) { return get(c).getInt(CLOCK_FACE_SIZE_DP, SettingsSchema.defInt(CLOCK_FACE_SIZE_DP)); }
    public static int clockFaceWidth(Context c) { return get(c).getInt(CLOCK_FACE_WIDTH, SettingsSchema.defInt(CLOCK_FACE_WIDTH)); }
    public static int clockTimeSizeDp(Context c) { return get(c).getInt(CLOCK_TIME_SIZE_DP, SettingsSchema.defInt(CLOCK_TIME_SIZE_DP)); }
    public static String clockTimeFont(Context c) { return get(c).getString(CLOCK_TIME_FONT, SettingsSchema.defString(CLOCK_TIME_FONT)); }
    public static String clockTimeAlign(Context c) { return get(c).getString(CLOCK_TIME_ALIGN, SettingsSchema.defString(CLOCK_TIME_ALIGN)); }
    public static int clockTimeOffsetDp(Context c) { return get(c).getInt(CLOCK_TIME_OFFSET_DP, SettingsSchema.defInt(CLOCK_TIME_OFFSET_DP)); }
    public static int clockDateSizeDp(Context c) { return get(c).getInt(CLOCK_DATE_SIZE_DP, SettingsSchema.defInt(CLOCK_DATE_SIZE_DP)); }
    public static String clockDateFont(Context c) { return get(c).getString(CLOCK_DATE_FONT, SettingsSchema.defString(CLOCK_DATE_FONT)); }
    public static String clockDateAlign(Context c) { return get(c).getString(CLOCK_DATE_ALIGN, SettingsSchema.defString(CLOCK_DATE_ALIGN)); }
    public static int clockDateOffsetDp(Context c) { return get(c).getInt(CLOCK_DATE_OFFSET_DP, SettingsSchema.defInt(CLOCK_DATE_OFFSET_DP)); }

    /**
     * Height of the clock by itself, or 0 when it follows the icons.
     *
     * "Match the Pixel clock" once set only the height of the icons, so the
     * clock left its place as soon as those were moved. A clock that still
     * has that size and distance goes back to the Pixel's height, once.
     */
    public static int clockYDp(Context c)
    {
        SharedPreferences p = get(c);
        if (!p.contains(CLOCK_Y_DP) && FACE_CHUNKY.equals(clockFace(c)) && clockFaceSizeDp(c) == 275
                && clockFaceWidth(c) == 30 && clockTimeOffsetDp(c) == 61)
        {
            p.edit().putInt(CLOCK_Y_DP, PIXEL_CLOCK_Y_DP).apply();
            return PIXEL_CLOCK_Y_DP;
        }
        return p.getInt(CLOCK_Y_DP, SettingsSchema.defInt(CLOCK_Y_DP));
    }

    /** Measured on a Pixel 9. */
    public static final int PIXEL_CLOCK_Y_DP = 262;

    /** Position and spacing only: colors, size, plate and the count settings
     *  are deliberately left alone by "reset position". */
    public static void resetIconLayout(Context c)
    {
        get(c).edit()
                .remove(ICON_CENTER_H).remove(ICON_LAST_ROW_CENTER)
                .remove(ICON_OFFSET_X_DP).remove(ICON_Y_ANCHOR).remove(ICON_OFFSET_Y_DP)
                .remove(ICON_PER_ROW).remove(ICON_GAP_DP).remove(ICON_ROW_GAP_DP)
                .remove(ICON_MAX).remove(ICON_CLIP)
                .apply();
    }

    public static int timeoutSec(Context c) { return get(c).getInt(TIMEOUT_SEC, SettingsSchema.defInt(TIMEOUT_SEC)); }
    public static boolean interval(Context c) { return get(c).getBoolean(INTERVAL, SettingsSchema.defBool(INTERVAL)); }
    public static int intervalOnSec(Context c) { return get(c).getInt(INTERVAL_ON_SEC, SettingsSchema.defInt(INTERVAL_ON_SEC)); }
    public static int intervalOffSec(Context c) { return get(c).getInt(INTERVAL_OFF_SEC, SettingsSchema.defInt(INTERVAL_OFF_SEC)); }
    public static int speedMs(Context c) { return get(c).getInt(SPEED_MS, SettingsSchema.defInt(SPEED_MS)); }

    public static boolean night(Context c) { return get(c).getBoolean(NIGHT, SettingsSchema.defBool(NIGHT)); }
    public static int nightStart(Context c) { return get(c).getInt(NIGHT_START, SettingsSchema.defInt(NIGHT_START)); }
    public static int nightEnd(Context c) { return get(c).getInt(NIGHT_END, SettingsSchema.defInt(NIGHT_END)); }
    public static boolean takeoverLimit(Context c) { return get(c).getBoolean(TAKEOVER_LIMIT, SettingsSchema.defBool(TAKEOVER_LIMIT)); }
    public static boolean respectDnd(Context c) { return get(c).getBoolean(RESPECT_DND, SettingsSchema.defBool(RESPECT_DND)); }
    public static boolean hideInFocus(Context c) { return get(c).getBoolean(HIDE_IN_FOCUS, SettingsSchema.defBool(HIDE_IN_FOCUS)); }
    public static boolean batteryLight(Context c) { return get(c).getBoolean(BATTERY_LIGHT, SettingsSchema.defBool(BATTERY_LIGHT)); }
    /**
     * Persistent-notification policy. Migrates the old on/off switch once:
     * "ignore" becomes "allow calls and the apps you pick", because a phone
     * call is persistent too and used to be swallowed by that switch.
     */
    public static String persistentMode(Context c)
    {
        SharedPreferences p = get(c);
        String mode = p.getString(PERSISTENT_MODE, null);
        if (PersistentPolicy.valid(mode)) { return mode; }
        // nothing to migrate: an untouched store keeps no entry, so a later
        // change of the default still applies
        if (!p.contains(IGNORE_PERSISTENT)) { return SettingsSchema.defString(PERSISTENT_MODE); }
        String migrated = p.getBoolean(IGNORE_PERSISTENT, true)
                ? PersistentPolicy.CALLS_APPS : PersistentPolicy.ALL;
        p.edit().putString(PERSISTENT_MODE, migrated).apply();
        return migrated;
    }

    public static boolean ignorePersistent(Context c)
    {
        return !PersistentPolicy.ALL.equals(persistentMode(c));
    }

    /**
     * Copy of the always-allow list. On first use it is seeded with the
     * phone's default dialer: the AOSP dialer tags only its incoming call as
     * a call, so its ongoing call needs this list to be seen at all.
     */
    public static java.util.Set<String> persistentApps(Context c)
    {
        SharedPreferences p = get(c);
        java.util.Set<String> have = p.getStringSet(PERSISTENT_APPS, null);
        java.util.Set<String> out = new java.util.HashSet<>();
        if (have != null)
        {
            out.addAll(have);
            return out;
        }
        String dialer = defaultDialer(c);
        if (dialer != null && !dialer.isEmpty()) { out.add(dialer); }
        p.edit().putStringSet(PERSISTENT_APPS, new java.util.HashSet<>(out)).apply();
        return out;
    }

    public static boolean persistentAppListed(Context c, String pkg)
    {
        return pkg != null && persistentApps(c).contains(pkg);
    }

    public static void setPersistentApp(Context c, String pkg, boolean on)
    {
        if (pkg == null || pkg.isEmpty()) { return; }
        java.util.Set<String> next = persistentApps(c);
        if (on) { next.add(pkg); } else { next.remove(pkg); }
        get(c).edit().putStringSet(PERSISTENT_APPS, next).apply();
    }

    /** Package name of the default dialer, or null. No permission needed. */
    private static String defaultDialer(Context c)
    {
        try
        {
            android.telecom.TelecomManager tm =
                    (android.telecom.TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            if (tm != null)
            {
                String pkg = tm.getDefaultDialerPackage();
                if (pkg != null && !pkg.isEmpty()) { return pkg; }
            }
        }
        catch (Exception ignored) {}
        try
        {
            android.content.Intent dial = new android.content.Intent(android.content.Intent.ACTION_DIAL);
            android.content.pm.ResolveInfo ri = c.getPackageManager()
                    .resolveActivity(dial, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) { return ri.activityInfo.packageName; }
        }
        catch (Exception ignored) {}
        return null;
    }

    /** What the app picker lists: everything, or only the picked ones, or
     *  the ones not picked yet - useful to finish a long list. */
    public static String pickerFilter(Context c) { return get(c).getString(PICKER_FILTER, SettingsSchema.defString(PICKER_FILTER)); }

    public static boolean filterSelected(Context c) { return "selected".equals(get(c).getString(FILTER_MODE, SettingsSchema.defString(FILTER_MODE))); }

    /**
     * Remember that a package has posted a notification, so the app picker can
     * offer it even when it has no launcher icon (system helpers, download
     * services). Package names only - never any notification content.
     */
    public static void rememberSeenPackage(Context c, String pkg)
    {
        if (pkg == null || pkg.isEmpty()) { return; }
        SharedPreferences p = get(c);
        java.util.Set<String> have = p.getStringSet(SEEN_PKGS, null);
        if (have != null && have.contains(pkg)) { return; }
        java.util.Set<String> next = new java.util.HashSet<>();
        if (have != null) { next.addAll(have); }
        if (next.size() >= 400) { return; }   // bounded: this is a picker aid, not a history
        next.add(pkg);
        p.edit().putStringSet(SEEN_PKGS, next).apply();
    }

    /** Copy of the remembered package names; never the live preference set. */
    public static java.util.Set<String> seenPackages(Context c)
    {
        java.util.Set<String> have = get(c).getStringSet(SEEN_PKGS, null);
        java.util.Set<String> out = new java.util.HashSet<>();
        if (have != null) { out.addAll(have); }
        return out;
    }

    public static boolean appAllowed(Context c, String pkg)
    {
        if (!filterSelected(c)) { return true; }
        return get(c).getStringSet(FILTER_APPS, new java.util.HashSet<>()).contains(pkg);
    }

    /** Only the priority conversations of this app may light up. */
    public static boolean priorityOnly(Context c, String pkg)
    {
        return get(c).getStringSet(PRIORITY_ONLY_APPS, new java.util.HashSet<>()).contains(pkg);
    }

    /** Per-app color override, or {@link Color#TRANSPARENT} when none is stored. */
    public static int appColor(Context c, String pkg)
    {
        String all = get(c).getString(APP_COLORS, SettingsSchema.defString(APP_COLORS));
        for (String entry : all.split(";"))
        {
            int eq = entry.indexOf('=');
            if (eq > 0 && entry.substring(0, eq).equals(pkg))
            {
                try { return Color.parseColor(entry.substring(eq + 1)); }
                catch (Exception ignored) {}
            }
        }
        return Color.TRANSPARENT;
    }

    public static void setAppColor(Context c, String pkg, int color)
    {
        StringBuilder sb = new StringBuilder();
        String all = get(c).getString(APP_COLORS, SettingsSchema.defString(APP_COLORS));
        for (String entry : all.split(";"))
        {
            int eq = entry.indexOf('=');
            if (eq > 0 && !entry.substring(0, eq).equals(pkg) && !entry.isEmpty())
            {
                sb.append(entry).append(';');
            }
        }
        if (color != Color.TRANSPARENT)
        {
            sb.append(pkg).append('=').append(String.format("#%08X", color)).append(';');
        }
        get(c).edit().putString(APP_COLORS, sb.toString()).apply();
    }

    /** True when "now" falls inside the configured quiet window (handles midnight wrap). */
    public static boolean inNightWindow(Context c, int minuteOfDay)
    {
        if (!night(c)) { return false; }
        int s = nightStart(c);
        int e = nightEnd(c);
        if (s == e) { return false; }
        if (s < e) { return minuteOfDay >= s && minuteOfDay < e; }
        return minuteOfDay >= s || minuteOfDay < e;
    }
}
