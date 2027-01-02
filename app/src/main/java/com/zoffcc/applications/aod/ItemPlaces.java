package com.zoffcc.applications.aod;

import android.content.Context;

/** Places and sizes of the battery, the song, the next alarm and the battery light that were
 *  chosen by hand on the layout page, in pixels. The clock and the icons have
 *  theirs in ClockLayout and IconLayout. */
final class ItemPlaces
{
    /** Top of the battery; 0 = in its own place over the clock. */
    float chargeY = 0f;
    float chargeX = 0f;
    float chargeSize = 1f;
    float songX = 0f;
    float songSize = 1f;
    /** Top of the next alarm; 0 = under the clock. */
    float alarmY = 0f;
    float alarmX = 0f;
    float alarmSize = 1f;
    /** Center of the battery light; 0 = under the icons. */
    float dotY = 0f;
    float dotX = 0f;
    /** Radius; 0 = goes with the size of the icons. */
    float dotR = 0f;
    /** The fingerprint symbol is hidden for a while ("icons only"): its room
     *  is kept, so that nothing moves. */
    boolean fpRoom = false;

    static ItemPlaces from(Context c)
    {
        float d = c.getResources().getDisplayMetrics().density;
        ItemPlaces p = new ItemPlaces();
        p.chargeY = Prefs.num(c, Prefs.CHARGE_Y_DP) * d;
        p.chargeX = Prefs.num(c, Prefs.CHARGE_X_DP) * d;
        p.chargeSize = Prefs.num(c, Prefs.CHARGE_SIZE) / 100f;
        p.songX = Prefs.num(c, Prefs.NOW_PLAYING_X_DP) * d;
        p.songSize = Prefs.num(c, Prefs.NOW_PLAYING_SIZE) / 100f;
        p.alarmY = Prefs.num(c, Prefs.NEXT_ALARM_Y_DP) * d;
        p.alarmX = Prefs.num(c, Prefs.NEXT_ALARM_X_DP) * d;
        p.alarmSize = Prefs.num(c, Prefs.NEXT_ALARM_SIZE) / 100f;
        p.dotY = Prefs.num(c, Prefs.BATTERY_DOT_Y_DP) * d;
        p.dotX = Prefs.num(c, Prefs.BATTERY_DOT_X_DP) * d;
        p.dotR = Prefs.num(c, Prefs.BATTERY_DOT_SIZE) * d / 2f;
        // as stored: "icons only" overrides how these two are read
        p.fpRoom = Prefs.iconsOnly(c) && Prefs.fpSpot(c)
                && !Prefs.get(c).getBoolean(Prefs.SHOW_STOCK_AOD, SettingsSchema.defBool(Prefs.SHOW_STOCK_AOD))
                && Prefs.get(c).getBoolean(Prefs.BLACKOUT_FULL, SettingsSchema.defBool(Prefs.BLACKOUT_FULL));
        return p;
    }
}
