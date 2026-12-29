package com.zoffcc.applications.aod;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * Quick Settings tile: one tap switches AoD on or off (the same master
 * switch as the main screen, Prefs.ENABLED).
 *
 * The accessibility service stays enabled either way (overlayservice only
 * takes its window down). Should it be missing when switching on, it is put
 * back when the adb grant allows it (AccessRestore); otherwise the app opens,
 * so the user can enable it.
 */
public class AodTileService extends TileService
{
    @Override
    public void onStartListening()
    {
        super.onStartListening();
        refresh();
    }

    @Override
    public void onClick()
    {
        super.onClick();
        boolean on = !Prefs.enabled(this);
        Prefs.get(this).edit().putBoolean(Prefs.ENABLED, on).apply();
        Dbg.log("tile", "master -> " + on);
        if (on)
        {
            AccessRestore.restore(this, "tile");
            if (!AccessRestore.isEnabled(this))
            {
                refresh();
                openApp();
                return;
            }
        }
        refresh();
    }

    private void refresh()
    {
        Tile t = getQsTile();
        if (t == null) { return; }
        boolean on = Prefs.enabled(this);
        boolean ready = AccessRestore.isEnabled(this);
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(getString(R.string.app_name));
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_tile));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        {
            t.setSubtitle(getString(!on ? R.string.ui_tile_off
                    : ready ? R.string.ui_tile_on : R.string.ui_tile_needs_access));
        }
        t.updateTile();
    }

    @SuppressWarnings("deprecation")
    private void openApp()
    {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try
        {
            if (Build.VERSION.SDK_INT >= 34)
            {
                // Android 14+: only the PendingIntent variant is allowed.
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, i,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            }
            else
            {
                startActivityAndCollapse(i);
            }
        }
        catch (Exception e)
        {
            Dbg.log("tile", "open app failed: " + e);
        }
    }
}
