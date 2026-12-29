package com.zoffcc.applications.aod;

import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile for "icons only" (Prefs.ICONS_ONLY). It never switches
 *  AoD itself on or off: that is AodTileService. */
public class IconsOnlyTileService extends TileService
{
    @Override
    public void onTileAdded()
    {
        super.onTileAdded();
        Prefs.get(this).edit().putBoolean(Prefs.ICONS_TILE, true).apply();
    }

    @Override
    public void onTileRemoved()
    {
        super.onTileRemoved();
        Prefs.get(this).edit().putBoolean(Prefs.ICONS_TILE, false).apply();
    }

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
        boolean on = !Prefs.iconsOnly(this);
        Prefs.get(this).edit().putBoolean(Prefs.ICONS_ONLY, on).apply();
        Dbg.log("tile", "icons only -> " + on);
        refresh();
    }

    private void refresh()
    {
        Tile t = getQsTile();
        if (t == null) { return; }
        boolean on = Prefs.iconsOnly(this);
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(getString(R.string.ui_icons_only));
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_tile_icons));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        {
            t.setSubtitle(getString(!Prefs.enabled(this) ? R.string.ui_master_off
                    : on ? R.string.ui_tile_on : R.string.ui_tile_off));
        }
        t.updateTile();
    }
}
