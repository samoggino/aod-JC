package com.zoffcc.applications.aod;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;

/**
 * The large clock faces: hours above minutes in big digits, or a dial.
 * The digits come from one small variable font (Google Sans Flex, digits
 * only), so every face is just another width, weight and roundness of it.
 *
 * Used by the overlay and by the settings preview alike, so the preview
 * shows exactly what the always-on screen draws. A face is built once per
 * settings change; draw() only places the digits.
 */
public final class ClockFace
{
    private static final String FONT = "fonts/google_sans_flex_digits.ttf";
    private static final int FALLBACK_COLOR = 0xFFF2F2F2;

    private final String style;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] advance = new float[10];
    // chunky face: center of each digit's ink, relative to its text origin
    private final float[] inkX = new float[10];
    private final float[] inkY = new float[10];
    private float cell = 0f;
    private float digitH;
    private float tracking = 0f;
    private float rowGap = 0f;
    private float width;
    private float height;

    /**
     * @param style     one of the Prefs.FACE_* values except FACE_TEXT
     * @param heightPx  height of the whole face; reduced when the face would
     *                  be wider than maxWidthPx
     * @param widthAxis digit width of the chunky face, 25..150 (100 = normal)
     */
    public ClockFace(Context c, String style, float heightPx, int widthAxis, float maxWidthPx)
    {
        this.style = style;
        fill.setColor(accent(c));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        fill.setTypeface(typeface(c, axes(style, widthAxis)));
        layout(Math.max(8f, heightPx));
        if (width > maxWidthPx && maxWidthPx > 0f)
        {
            layout(height * maxWidthPx / width);
        }
        line.setTypeface(fill.getTypeface());
        line.setTextSize(fill.getTextSize());
    }

    /** True for the faces drawn here, false for the plain line of text. */
    public static boolean isFace(String style)
    {
        return Prefs.FACE_CHUNKY.equals(style) || Prefs.FACE_ROUND.equals(style)
                || Prefs.FACE_BUBBLE.equals(style) || Prefs.FACE_OUTLINE.equals(style)
                || Prefs.FACE_ANALOG.equals(style);
    }

    public float width() { return width; }

    public float height() { return height; }

    public void draw(Canvas canvas, float left, float top, int hour, int minute)
    {
        if (Prefs.FACE_ANALOG.equals(style))
        {
            drawDial(canvas, left + width / 2f, top + height / 2f, hour, minute);
            return;
        }
        drawRow(canvas, left, top + digitH, hour);
        drawRow(canvas, left, top + digitH + rowGap + digitH, minute);
    }

    // ---- look of each face --------------------------------------------------

    private static String axes(String style, int widthAxis)
    {
        if (Prefs.FACE_CHUNKY.equals(style))
        {
            return "'wght' 800, 'wdth' " + Math.max(25, Math.min(150, widthAxis)) + ", 'ROND' 100";
        }
        if (Prefs.FACE_BUBBLE.equals(style)) { return "'wght' 1000, 'wdth' 110, 'ROND' 100"; }
        if (Prefs.FACE_OUTLINE.equals(style)) { return "'wght' 700, 'wdth' 60, 'ROND' 100"; }
        if (Prefs.FACE_ANALOG.equals(style)) { return "'wght' 900, 'wdth' 90, 'ROND' 100"; }
        return "'wght' 600, 'wdth' 100, 'ROND' 100";
    }

    private void layout(float h)
    {
        height = h;
        if (Prefs.FACE_ANALOG.equals(style))
        {
            width = h;
            digitH = h * 0.30f;
        }
        else
        {
            float gap = Prefs.FACE_BUBBLE.equals(style) ? -0.05f
                    : Prefs.FACE_CHUNKY.equals(style) ? 0.08f : 0.16f;
            digitH = h / (2f + gap);
            rowGap = digitH * gap;
            tracking = Prefs.FACE_BUBBLE.equals(style) ? -0.09f * digitH : 0f;
        }
        RectF r = new RectF();
        fill.setTextSize(1000f);
        ink(0, r);
        float scale = digitH / Math.max(1f, r.height());
        float widestInk = 0f;
        for (int i = 0; i < 10; i++)
        {
            ink(i, r);
            inkX[i] = r.centerX() * scale;
            inkY[i] = r.centerY() * scale;
            widestInk = Math.max(widestInk, r.width() * scale);
        }
        cell = widestInk + 0.007f * digitH;
        fill.setTextSize(1000f * scale);
        float widest = 0f;
        for (int i = 0; i < 10; i++)
        {
            advance[i] = fill.measureText(Integer.toString(i));
            widest = Math.max(widest, advance[i]);
        }
        // the widest possible row, so the face keeps its place all day
        if (Prefs.FACE_CHUNKY.equals(style)) { width = 2f * cell; }
        else if (!Prefs.FACE_ANALOG.equals(style)) { width = 2f * widest + tracking; }
    }

    /** Exact outline bounds of a digit. Paint.getTextBounds is no use here:
     *  for large text it rounds to steps of 1/64 of the size. */
    private void ink(int digit, RectF out)
    {
        Path p = new Path();
        fill.getTextPath(Integer.toString(digit), 0, 1, 0f, 0f, p);
        p.computeBounds(out, true);
    }

    // ---- drawing ------------------------------------------------------------

    /** Two digits, centered in the face. */
    private void drawRow(Canvas canvas, float left, float baseline, int value)
    {
        int a = value / 10 % 10;
        int b = value % 10;
        if (Prefs.FACE_CHUNKY.equals(style))
        {
            // like the Pixel lock screen (measured on a Pixel 9): equal
            // cells, each digit centered in its cell by its own ink
            float cy = baseline - digitH / 2f;
            canvas.drawText(Integer.toString(a), left + cell / 2f - inkX[a], cy - inkY[a], fill);
            canvas.drawText(Integer.toString(b), left + cell * 1.5f - inkX[b], cy - inkY[b], fill);
            return;
        }
        float x = left + (width - advance[a] - tracking - advance[b]) / 2f;
        drawDigit(canvas, a, x, baseline);
        drawDigit(canvas, b, x + advance[a] + tracking, baseline);
    }

    private void drawDigit(Canvas canvas, int digit, float x, float baseline)
    {
        // round digits reach a little below the baseline; keep them inside
        float y = baseline - digitH * 0.012f;
        String s = Integer.toString(digit);
        if (Prefs.FACE_OUTLINE.equals(style))
        {
            line.setColor(fill.getColor());
            line.setStrokeWidth(digitH * 0.035f);
            canvas.drawText(s, x, y, line);
            return;
        }
        if (Prefs.FACE_BUBBLE.equals(style))
        {
            // each digit pushes the previous ones back with a dark rim
            line.setColor(Color.BLACK);
            line.setStrokeWidth(digitH * 0.09f);
            canvas.drawText(s, x, y, line);
        }
        canvas.drawText(s, x, y, fill);
    }

    private void drawDial(Canvas canvas, float cx, float cy, int hour, int minute)
    {
        float r = height / 2f;
        float ring = r - digitH / 2f;
        int[] marks = {12, 3, 6, 9};
        for (int i = 0; i < 4; i++)
        {
            String s = Integer.toString(marks[i]);
            float x = cx + ring * (i == 1 ? 1f : i == 3 ? -1f : 0f);
            float y = cy + ring * (i == 0 ? -1f : i == 2 ? 1f : 0f);
            canvas.drawText(s, x - fill.measureText(s) / 2f, y + digitH / 2f - digitH * 0.012f, fill);
        }
        float[] a = ClockMath.handAngles(hour, minute);
        // a dark rim lifts the hands off the numbers they cross
        hand(canvas, cx, cy, a[1], r * 0.78f, r * 0.05f);
        hand(canvas, cx, cy, a[0], r * 0.45f, r * 0.13f);
        canvas.drawCircle(cx, cy, r * 0.085f, fill);
    }

    private void hand(Canvas canvas, float cx, float cy, float degrees, float length, float thick)
    {
        double rad = Math.toRadians(degrees);
        float x = cx + (float) Math.sin(rad) * length;
        float y = cy - (float) Math.cos(rad) * length;
        line.setColor(Color.BLACK);
        line.setStrokeWidth(thick + height * 0.025f);
        canvas.drawLine(cx, cy, x, y, line);
        line.setColor(fill.getColor());
        line.setStrokeWidth(thick);
        canvas.drawLine(cx, cy, x, y, line);
    }

    // ---- resources ----------------------------------------------------------

    /** The light accent of the wallpaper colors, as the Pixel clock uses. */
    private static int accent(Context c)
    {
        if (Build.VERSION.SDK_INT >= 31)
        {
            try { return c.getColor(android.R.color.system_accent1_100); }
            catch (Exception ignored) {}
        }
        return FALLBACK_COLOR;
    }

    // one entry is enough for the overlay; the picker shows all five faces
    private static final java.util.HashMap<String, Typeface> FACES = new java.util.HashMap<>();

    private static Typeface typeface(Context c, String axes)
    {
        synchronized (FACES)
        {
            Typeface t = FACES.get(axes);
            if (t == null)
            {
                try
                {
                    t = new Typeface.Builder(c.getAssets(), FONT)
                            .setFontVariationSettings(axes).build();
                }
                catch (Exception ignored) {}
                if (t == null) { return Typeface.DEFAULT_BOLD; }
                // dragging the width slider makes a new one per step
                if (FACES.size() > 16) { FACES.clear(); }
                FACES.put(axes, t);
            }
            return t;
        }
    }
}
