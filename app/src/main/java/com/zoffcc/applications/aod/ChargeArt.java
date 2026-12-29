package com.zoffcc.applications.aod;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * The battery shown over the clock while the phone charges: filled up to its
 * level, with the number inside and small balls running into it from both
 * sides. A pure function of the time, so dropped frames never change its
 * speed. Nothing is allocated while drawing.
 */
final class ChargeArt
{
    static final float HEIGHT_DP = 28f;
    private static final float BODY_W_DP = 56f;
    /** Half the width without the balls, terminal included. */
    static final float BODY_HALF_DP = BODY_W_DP / 2f + 4f;
    private static final float REACH_DP = 84f;      // where the balls appear, from the battery's side
    private static final int BALLS = 6;             // on each side
    private static final long TRIP_MS = 2600L;
    private static final int GREEN = 0xFF00E676;
    private static final int AMBER = 0xFFFFB300;    // up to LOW_PCT
    private static final int LOW_PCT = 20;

    private final float d;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int pct = 0;
    private String label = "0";

    ChargeArt(float density)
    {
        d = density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f * d);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        text.setTextSize(15f * d);
    }

    // how far out the balls start on each side, in dp
    private float reachLeft = REACH_DP;
    private float reachRight = REACH_DP;

    /** Free room beside the body, in unscaled pixels: the balls start nearer
     *  when something is in their way, and stay away without any room. */
    void setRoom(float left, float right)
    {
        reachLeft = reach(left);
        reachRight = reach(right);
    }

    private float reach(float room)
    {
        float dp = Math.min(REACH_DP, room / d - 5f);
        return dp < 14f ? 0f : dp;
    }

    void setLevel(int percent)
    {
        pct = Math.max(0, Math.min(100, percent));
        label = Integer.toString(pct);
    }

    float height() { return HEIGHT_DP * d; }

    /** Half of the width, balls included. */
    float halfWidth() { return (BODY_W_DP / 2f + REACH_DP + 5f) * d; }

    /** How far a ball still is from the battery's side, 1 to 0: slow at
     *  first, then pulled in. */
    static float away(float phase) { return 1f - phase * phase; }

    /** Place of ball i on its way at this time, 0..1. */
    static float phase(int i, long timeMs)
    {
        // uneven gaps, so that they do not look like a conveyor belt
        float start = i / (float) BALLS + 0.05f * ((i * 7) % 3);
        return ((timeMs % TRIP_MS) / (float) TRIP_MS + start) % 1f;
    }

    /** Centered on cx, cy. Without balls it is a still image. */
    void draw(Canvas canvas, float cx, float cy, boolean balls, long timeMs)
    {
        int color = pct <= LOW_PCT ? AMBER : GREEN;
        float w = BODY_W_DP * d;
        float h = HEIGHT_DP * d;
        if (balls)
        {
            fill.setColor(color);
            drawBalls(canvas, cx, cy, -1, timeMs);
            drawBalls(canvas, cx, cy, 1, timeMs + TRIP_MS / (2 * BALLS));
        }

        // the terminal, then the body: it covers the balls that got inside
        float left = cx - w / 2f;
        float top = cy - h / 2f;
        fill.setColor(0xFFBDBDBD);
        r.set(left + w, cy - 5f * d, left + w + 4f * d, cy + 5f * d);
        canvas.drawRoundRect(r, 2f * d, 2f * d, fill);
        r.set(left, top, left + w, top + h);
        fill.setColor(0xFF000000);
        canvas.drawRoundRect(r, 8f * d, 8f * d, fill);

        float in = 4f * d;
        float full = w - 2f * in;
        float level = left + in + full * pct / 100f;
        int save = canvas.save();
        canvas.clipRect(left + in, top, level, top + h);
        fill.setColor(color);
        r.set(left + in, top + in, left + in + full, top + h - in);
        canvas.drawRoundRect(r, 5f * d, 5f * d, fill);
        canvas.restoreToCount(save);

        r.set(left + d, top + d, left + w - d, top + h - d);
        line.setColor(0xFFBDBDBD);
        canvas.drawRoundRect(r, 7f * d, 7f * d, line);

        // the number: dark over the filled part, light over the empty one
        float base = cy - (text.ascent() + text.descent()) / 2f;
        save = canvas.save();
        canvas.clipRect(left, top, level, top + h);
        text.setColor(0xFF000000);
        canvas.drawText(label, cx, base, text);
        canvas.restoreToCount(save);
        save = canvas.save();
        canvas.clipRect(level, top, left + w, top + h);
        text.setColor(0xFFFFFFFF);
        canvas.drawText(label, cx, base, text);
        canvas.restoreToCount(save);
    }

    private void drawBalls(Canvas canvas, float cx, float cy, int side, long timeMs)
    {
        float reach = side < 0 ? reachLeft : reachRight;
        if (reach <= 0f) { return; }
        for (int i = 0; i < BALLS; i++)
        {
            float p = phase(i, timeMs);
            float away = away(p);
            float radius = (2.2f + (i * 5) % 3) * d;
            // they start at different heights and meet at the middle
            float spread = ((i * 5) % 7 - 3) * 3.2f * d;
            // the last bit of the way is behind the body
            float x = cx + side * ((BODY_W_DP / 2f - 6f + reach * away) * d);
            float y = cy + spread * away;
            fill.setAlpha(Math.round(255 * Math.min(1f, p * 3f)));
            canvas.drawCircle(x, y, radius, fill);
        }
        fill.setAlpha(255);
    }
}
