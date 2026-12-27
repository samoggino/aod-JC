package com.zoffcc.applications.aod;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The large clock faces, drawn for real on a host bitmap. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class ClockFaceTest
{
    static final String[] FACES = {Prefs.FACE_CHUNKY, Prefs.FACE_ROUND, Prefs.FACE_BUBBLE,
            Prefs.FACE_OUTLINE, Prefs.FACE_ANALOG};
    private static final int PAD = 40;

    private final Context c = ApplicationProvider.getApplicationContext();

    private static Bitmap render(ClockFace f, int hour, int minute)
    {
        Bitmap b = Bitmap.createBitmap((int) Math.ceil(f.width()) + 2 * PAD,
                (int) Math.ceil(f.height()) + 2 * PAD, Bitmap.Config.ARGB_8888);
        f.draw(new Canvas(b), PAD, PAD, hour, minute);
        return b;
    }

    /** Every face fills its box and never draws outside of it. */
    @Test
    public void facesStayInsideTheirBox()
    {
        for (String s : FACES)
        {
            ClockFace f = new ClockFace(c, s, 600f, 30, 1000f);
            assertEquals(s, 600f, f.height(), 0.5f);
            for (int t = 0; t < 24 * 60; t += 97)
            {
                Bitmap b = render(f, t / 60, t % 60);
                int top = -1;
                int bottom = -1;
                for (int y = 0; y < b.getHeight(); y++)
                {
                    for (int x = 0; x < b.getWidth(); x++)
                    {
                        // the black rim of the bubbles does not count
                        int p = b.getPixel(x, y);
                        if ((p >>> 24) < 128 || (p & 0xFFFFFF) == 0) { continue; }
                        assertTrue(s + " drew at x=" + x, x >= PAD - 6 && x <= PAD + f.width() + 6);
                        if (top < 0) { top = y; }
                        bottom = y;
                    }
                }
                assertTrue(s + " top " + top, top >= PAD - 14 && top <= PAD + 20);
                assertTrue(s + " bottom " + bottom, bottom <= PAD + 614 && bottom >= PAD + 575);
            }
        }
    }

    /** Pixel 9 lock screen at 420 dpi: digits 718 px tall, 351 px wide. */
    @Test
    public void chunkyMatchesThePixelClock()
    {
        ClockFace f = new ClockFace(c, Prefs.FACE_CHUNKY, 275f * 2.625f, 30, 5000f);
        assertEquals(718f, f.height(), 6f);
        android.graphics.Paint p = new android.graphics.Paint();
        p.setTypeface(new android.graphics.Typeface.Builder(c.getAssets(),
                "fonts/google_sans_flex_digits.ttf")
                .setFontVariationSettings("'wght' 800, 'wdth' 30, 'ROND' 100").build());
        p.setTextSize(1000f);
        StringBuilder dbg = new StringBuilder();
        for (int i = 0; i < 10; i++)
        {
            android.graphics.Rect r = new android.graphics.Rect();
            p.getTextBounds("" + i, 0, 1, r);
            dbg.append(i).append(r.toShortString()).append(p.measureText("" + i)).append(' ');
        }
        assertEquals(dbg.toString(), 356f, f.width(), 5f);
    }

    @Test
    public void aFaceTooWideForThePanelShrinks()
    {
        ClockFace f = new ClockFace(c, Prefs.FACE_CHUNKY, 1200f, 150, 700f);
        assertTrue(f.width() <= 701f);
        assertTrue(f.height() < 1200f);
    }

    @Test
    public void theWidthSettingChangesOnlyTheChunkyFace()
    {
        assertTrue(new ClockFace(c, Prefs.FACE_CHUNKY, 600f, 150, 5000f).width()
                > 1.5f * new ClockFace(c, Prefs.FACE_CHUNKY, 600f, 25, 5000f).width());
        assertEquals(new ClockFace(c, Prefs.FACE_ROUND, 600f, 25, 5000f).width(),
                new ClockFace(c, Prefs.FACE_ROUND, 600f, 150, 5000f).width(), 0.01f);
    }

    @Test
    public void handsAndHours()
    {
        assertArrayEquals(new float[]{90f, 0f}, ClockMath.handAngles(15, 0), 0.01f);
        assertArrayEquals(new float[]{15f, 180f}, ClockMath.handAngles(0, 30), 0.01f);
        assertEquals(0, ClockMath.displayHour(0, true));
        assertEquals(12, ClockMath.displayHour(0, false));
        assertEquals(8, ClockMath.displayHour(20, false));
        assertEquals(20, ClockMath.displayHour(20, true));
        assertTrue(ClockFace.isFace(Prefs.FACE_BUBBLE));
        assertFalse(ClockFace.isFace(Prefs.FACE_TEXT));
        assertFalse(ClockFace.isFace(null));
    }
}
