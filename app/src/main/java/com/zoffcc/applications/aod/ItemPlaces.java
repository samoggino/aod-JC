package com.zoffcc.applications.aod;

import android.content.Context;

/** Places and sizes of the battery, the song and the battery light that were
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
    /** Center of the battery light; 0 = under the icons. */
    float dotY = 0f;
    float dotX = 0f;
    /** Radius; 0 = goes with the size of the icons. */
    float dotR = 0f;

    static ItemPlaces from(Context c)
    {
        float d = c.getResources().getDisplayMetrics().density;
        ItemPlaces p = new ItemPlaces();
        p.chargeY = Prefs.num(c, Prefs.CHARGE_Y_DP) * d;
        p.chargeX = Prefs.num(c, Prefs.CHARGE_X_DP) * d;
        p.chargeSize = Prefs.num(c, Prefs.CHARGE_SIZE) / 100f;
        p.songX = Prefs.num(c, Prefs.NOW_PLAYING_X_DP) * d;
        p.songSize = Prefs.num(c, Prefs.NOW_PLAYING_SIZE) / 100f;
        p.dotY = Prefs.num(c, Prefs.BATTERY_DOT_Y_DP) * d;
        p.dotX = Prefs.num(c, Prefs.BATTERY_DOT_X_DP) * d;
        p.dotR = Prefs.num(c, Prefs.BATTERY_DOT_SIZE) * d / 2f;
        return p;
    }
}
