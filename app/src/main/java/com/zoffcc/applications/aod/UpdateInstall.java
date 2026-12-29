package com.zoffcc.applications.aod;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Hands the downloaded APK to Android, which asks the user and refuses
 * another package name, another signing key and an older version. Also the
 * receiver of Android's answer. On success nothing comes back here: the app
 * is closed while it is being replaced.
 */
public class UpdateInstall extends BroadcastReceiver
{
    /** Runs on a worker thread. */
    static void install(Context c, File apk) throws IOException
    {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName());
        p.setSize(apk.length());
        int id = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(id))
        {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = s.openWrite("base.apk", 0, apk.length()))
            {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0)
                {
                    out.write(buf, 0, n);
                }
                s.fsync(out);
            }
            // mutable: Android adds the status to it
            int flags = PendingIntent.FLAG_UPDATE_CURRENT |
                    (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, UpdateInstall.class), flags)
                    .getIntentSender());
        }
        catch (IOException | RuntimeException e)
        {
            try
            {
                pi.abandonSession(id);
            }
            catch (RuntimeException ignored)
            {
                // already gone
            }
            throw e;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context context, Intent intent)
    {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        Intent confirm = null;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION)
        {
            confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
        }
        Updater.INSTANCE.onInstallStatus(context, status,
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), confirm);
    }
}
