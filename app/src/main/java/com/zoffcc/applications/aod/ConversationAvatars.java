package com.zoffcc.applications.aod;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import java.util.HashMap;
import java.util.Set;

/**
 * Avatars of priority conversations, for the "separate icon per priority
 * conversation" option. Kept in memory only, keyed by NotificationItem.convo:
 * never written to disk, never logged, never parcelled. An avatar is dropped
 * as soon as no notification of that conversation is left.
 */
public final class ConversationAvatars
{
    /** Raster size of a stored avatar: enough for the largest icon size. */
    public static final int PX = 192;

    private static final HashMap<Integer, Bitmap> MAP = new HashMap<>();

    private ConversationAvatars() {}

    public static synchronized void put(int convo, Bitmap avatar)
    {
        if (convo == 0) { return; }
        if (avatar == null) { MAP.remove(convo); }
        else { MAP.put(convo, avatar); }
    }

    public static synchronized Bitmap get(int convo)
    {
        return convo == 0 ? null : MAP.get(convo);
    }

    /** Forget every avatar whose conversation has no notification any more. */
    public static synchronized void retain(Set<Integer> live)
    {
        MAP.keySet().retainAll(live);
    }

    public static synchronized void clear()
    {
        MAP.clear();
    }

    /** Draw a drawable into a round PX x PX bitmap (center crop). */
    public static Bitmap round(Drawable d)
    {
        if (d == null) { return null; }
        int w = d.getIntrinsicWidth();
        int h = d.getIntrinsicHeight();
        if (w <= 0 || h <= 0) { w = PX; h = PX; }
        float scale = PX / (float) Math.min(w, h);
        int sw = Math.round(w * scale);
        int sh = Math.round(h * scale);
        Bitmap square = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(square);
        int left = (PX - sw) / 2;
        int top = (PX - sh) / 2;
        d.setBounds(left, top, left + sw, top + sh);
        d.draw(c);

        Bitmap out = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(out).drawCircle(PX / 2f, PX / 2f, PX / 2f, p);
        square.recycle();
        return out;
    }
}
