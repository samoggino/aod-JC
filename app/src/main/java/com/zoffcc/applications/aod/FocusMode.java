package com.zoffcc.applications.aod;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;

import java.util.List;

/**
 * Detects Android's Focus mode (Digital Wellbeing) without root.
 *
 * Focus mode "pauses" the distracting apps: the system suspends their
 * packages (ApplicationInfo.FLAG_SUSPENDED) and broadcasts
 * ACTION_PACKAGES_SUSPENDED / ACTION_PACKAGES_UNSUSPENDED. There is no public
 * "Focus mode is on" flag, so "at least one launchable app is paused" is used
 * as the signal. A single app paused by hand (app timer, "Pause app") counts
 * too: the system cannot tell us who suspended a package.
 */
final class FocusMode
{
    private static final String TAG = Dbg.TAG_PREFIX + "FocusMode";

    private FocusMode() {}

    /** true when any app visible to us (the launcher apps) is currently paused */
    static boolean anyAppPaused(Context c)
    {
        try
        {
            PackageManager pm = c.getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
            for (ResolveInfo ri : list)
            {
                ApplicationInfo ai = ri.activityInfo == null ? null : ri.activityInfo.applicationInfo;
                if (ai != null && (ai.flags & ApplicationInfo.FLAG_SUSPENDED) != 0)
                {
                    Dbg.log("focus", "paused app: " + ai.packageName);
                    return true;
                }
            }
        }
        catch (Exception e) { Log.w(TAG, "scan: " + e); }
        return false;
    }
}
