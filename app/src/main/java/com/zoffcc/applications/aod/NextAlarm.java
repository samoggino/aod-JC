package com.zoffcc.applications.aod;

import android.app.AlarmManager;
import android.content.Context;

/** The next alarm of the phone's clock. Android tells its time to every app,
 *  without a permission; nothing else about it is asked for. */
final class NextAlarm
{
    private NextAlarm() {}

    private static final long HOUR_MS = 3600000L;

    /** When it rings, whatever app set it; 0 = no alarm. */
    static long at(Context c)
    {
        try
        {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            AlarmManager.AlarmClockInfo next = am == null ? null : am.getNextAlarmClock();
            return next == null ? 0L : next.getTriggerTime();
        }
        catch (Exception e) { return 0L; }
    }

    /** It rings within this many hours. */
    static boolean near(long at, long now, int hours)
    {
        return at > now && at - now <= hours * HOUR_MS;
    }

    /** How long until it has to come or go; 0 = never. */
    static long changeInMs(long at, long now, int hours)
    {
        if (at <= now) { return 0L; }
        long comes = at - hours * HOUR_MS;
        return (comes > now ? comes : at) - now;
    }
}
