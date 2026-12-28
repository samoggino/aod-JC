package com.zoffcc.applications.aod;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

/** Where and when the renderer draws the fingerprint symbol. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FingerprintSpotTest
{
    private static final int W = 1080;
    private static final int H = 2424;

    private GlowRendererView view;

    @Before
    public void setUp()
    {
        Context c = ApplicationProvider.getApplicationContext();
        view = new GlowRendererView(c);
        view.configure(Prefs.STYLE_ICONS, Prefs.ANIM_STEADY, Color.RED, false, 1600, 12f, 50);
        view.setGeometry(new Rect(500, 40, 580, 120), new Point(W, H));
        view.setBlackoutFull(true);
        view.setBlackout(true);
        view.setFingerprintSpot(true, 0.730f);
    }

    /** Bounds of everything that is not black, or null for a black panel. */
    private Rect lit()
    {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        view.onDraw(new Canvas(b));
        int[] px = new int[W * H];
        b.getPixels(px, 0, W, 0, 0, W, H);
        Rect r = null;
        for (int i = 0; i < px.length; i++)
        {
            if ((px[i] & 0xFFFFFF) == 0) { continue; }
            if (r == null) { r = new Rect(i % W, i / W, i % W + 1, i / W + 1); }
            else { r.union(i % W, i / W, i % W + 1, i / W + 1); }
        }
        return r;
    }

    @Test
    public void sitsOverThePixelSensor()
    {
        Rect r = lit();
        assertNotNull(r);
        assertEquals(540, r.centerX(), 4);
        assertEquals(1770, r.centerY(), 4);
    }

    @Test
    public void followsTheBurnInMove()
    {
        Rect before = lit();
        view.setShift(5f, -5f);
        Rect after = lit();
        assertEquals(before.left + 5, after.left, 1);
        assertEquals(before.top - 5, after.top, 1);
    }

    @Test
    public void givesWayToIconsAndComesBack()
    {
        Bitmap icon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        icon.eraseColor(Color.GREEN);
        view.setIcons(Collections.singletonList(icon), new int[]{1}, new IconLayout());
        assertNull(lit());      // icons set but not started: nothing at all
        view.clearIcons();
        assertNotNull(lit());
    }

    @Test
    public void onlyOnTheBlackField()
    {
        view.setTransparentOff(true);
        assertNull(lit());      // over the stock AOD, which has its own
        view.setTransparentOff(false);
        view.setBlackout(false);
        assertNull(lit());      // screen on
        view.setBlackout(true);
        view.setFingerprintSpot(false, 0.730f);
        assertNull(lit());
    }

    @Test
    public void fadesWithTheVisibility()
    {
        view.setElementVisibility(0f);
        assertNull(lit());
    }
}
