package com.zoffcc.applications.aod;

import android.content.Context;
import android.graphics.Typeface;
import android.util.DisplayMetrics;

import java.util.HashMap;

/**
 * Everything the renderer needs to draw the clock above the icons, read
 * from the settings once per change -- the same pattern as IconLayout.
 *
 * The clock is only ever drawn while icons are visible: no notification,
 * no clock, the panel stays completely black. Sizes and distances are
 * stored in dp and converted here with the panel density.
 */
public final class ClockLayout
{
    public boolean showTime = false;
    public boolean showDate = false;
    /** Not drawn, but its room is kept: the icons stay where they are. */
    public boolean hidden = false;
    public float timeSizePx = 28f;
    public float dateSizePx = 16f;
    /** Prefs.FACE_*: the plain line of text or one of the large faces. */
    public String face = Prefs.FACE_TEXT;
    public float faceSizePx = 0f;
    public int faceWidth = 30;
    public String timeFont = "normal";
    public String dateFont = "normal";
    public String timeAlign = "center";
    public String dateAlign = "center";
    /** Top of the clock on the panel; 0 = right above the icons. */
    public float yPx = 0f;
    /** Moves both lines sideways from where their alignment puts them. */
    public float xPx = 0f;
    public float timeOffsetPx = 44f;
    public float dateOffsetPx = 16f;

    public static ClockLayout from(Context c)
    {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        float d = dm.density;
        ClockLayout l = new ClockLayout();
        String mode = Prefs.clockMode(c);
        l.showTime = ClockMath.showTime(mode);
        l.showDate = ClockMath.showDate(mode);
        l.hidden = Prefs.iconsOnly(c);
        // text follows the font scale like the counter numbers do
        l.timeSizePx = Math.max(8f, Prefs.clockTimeSizeDp(c) * dm.scaledDensity);
        l.dateSizePx = Math.max(8f, Prefs.clockDateSizeDp(c) * dm.scaledDensity);
        l.face = Prefs.clockFace(c);
        l.faceSizePx = Prefs.clockFaceSizeDp(c) * d;
        l.faceWidth = Prefs.clockFaceWidth(c);
        l.timeFont = Prefs.clockTimeFont(c);
        l.dateFont = Prefs.clockDateFont(c);
        l.timeAlign = Prefs.clockTimeAlign(c);
        l.dateAlign = Prefs.clockDateAlign(c);
        l.yPx = Prefs.clockYDp(c) * d;
        l.xPx = Prefs.num(c, Prefs.CLOCK_X_DP) * d;
        l.timeOffsetPx = Prefs.clockTimeOffsetDp(c) * d;
        l.dateOffsetPx = Prefs.clockDateOffsetDp(c) * d;
        return l;
    }

    /**
     * The built-in faces plus five free fonts bundled in assets/fonts
     * (licenses next to the files). Nothing is downloaded and no library
     * is added. An unknown key falls back to the normal system face.
     */
    public static Typeface typeface(Context c, String key)
    {
        String asset = assetFor(key);
        if (asset != null && c != null)
        {
            synchronized (ASSET_FACES)
            {
                Typeface t = ASSET_FACES.get(asset);
                if (t == null)
                {
                    try
                    {
                        t = Typeface.createFromAsset(c.getAssets(), asset);
                        ASSET_FACES.put(asset, t);
                    }
                    catch (Throwable ignored)
                    {
                        // missing or unreadable file: fall back to the system face
                    }
                }
                if (t != null) { return t; }
            }
        }
        return typeface(key);
    }

    /** Google Sans Flex, the Pixel's own text face, for the song. Letters it
     *  does not have come from the system fonts. */
    static Typeface songTypeface(Context c, int weight)
    {
        String key = "song" + weight;
        synchronized (ASSET_FACES)
        {
            Typeface t = ASSET_FACES.get(key);
            if (t == null)
            {
                try
                {
                    t = new Typeface.Builder(c.getAssets(), "fonts/google_sans_flex_text.ttf")
                            .setFontVariationSettings("'wght' " + weight)
                            .setWeight(weight).build();
                }
                catch (Throwable ignored) {}
                if (t == null) { return weight >= 700 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT; }
                ASSET_FACES.put(key, t);
            }
            return t;
        }
    }

    /** Asset path of a bundled font, or null for built-in/unknown keys. */
    public static String assetFor(String key)
    {
        if ("ubuntu_sans_mono".equals(key)) { return "fonts/ubuntu_sans_mono.ttf"; }
        if ("roboto_flex".equals(key)) { return "fonts/roboto_flex.ttf"; }
        if ("press_start_2p".equals(key)) { return "fonts/press_start_2p.ttf"; }
        if ("baloo_2".equals(key)) { return "fonts/baloo_2.ttf"; }
        if ("courgette".equals(key)) { return "fonts/courgette.ttf"; }
        return null;
    }

    private static final HashMap<String, Typeface> ASSET_FACES = new HashMap<>();

    /** The built-in Android faces; an unknown key gets the normal face. */
    public static Typeface typeface(String key)
    {
        if ("light".equals(key)) { return Typeface.create("sans-serif-light", Typeface.NORMAL); }
        if ("medium".equals(key)) { return Typeface.create("sans-serif-medium", Typeface.NORMAL); }
        if ("condensed".equals(key)) { return Typeface.create("sans-serif-condensed", Typeface.NORMAL); }
        if ("serif".equals(key)) { return Typeface.SERIF; }
        if ("monospace".equals(key)) { return Typeface.MONOSPACE; }
        return Typeface.DEFAULT;
    }
}
