package com.zoffcc.applications.aod;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Canvas renderer for the notification light. Draws one of three styles
 * (ring around the camera cutout, glowing screen edge, status-bar dot)
 * with one of four animations (pulse, rotate, flash, steady).
 *
 * Design notes:
 *  - the glow is faked with three layered strokes of increasing width and
 *    decreasing alpha; this stays fully hardware-accelerated (no blur mask).
 *  - the frame loop is time-based (elapsedRealtime), so frame drops never
 *    change the animation speed; "eco" mode caps the rate at ~15 fps.
 *  - a small burn-in offset is applied by the owner via {@link #setShift}.
 *  - no allocations happen inside onDraw.
 */
public class GlowRendererView extends View
{
    /** Reduced extent, used when "black out the whole display" is switched
     *  off: only this fraction of the display height (top) is covered and
     *  the bottom third is left untouched. The service always applies the
     *  setting through {@link #setBlackoutFull(boolean)}. */
    private static final float BLACKOUT_PARTIAL_FRACTION = 0.66f;
    private float blackoutFraction = 1f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackPaint = new Paint();
    private final Path edgePath = new Path();
    private final RectF edgeRect = new RectF();
    private final RectF ringRect = new RectF();

    private String style = Prefs.STYLE_RING;
    private String anim = Prefs.ANIM_PULSE;
    private int color = Prefs.DEFAULT_COLOR;
    private boolean eco = false;
    private int speedMs = 1600;
    private float strokePx = 12f;
    private int dotXPercent = 50;

    private Rect camera = new Rect();
    private int screenW = 1080;
    private int screenH = 2340;
    private float shiftX = 0f;
    private float shiftY = 0f;

    private boolean blackout = false;
    /** Screen off without the black field: the stock AOD stays visible. */
    private boolean transparentOff = false;
    /** Fade of the always-on items, 0..1 ("always-on visibility"). The black
     *  field itself is never faded: it must keep hiding the system AOD. */
    private float elementVisibility = 1f;
    private float iconVisibility = 1f;      // the app icons and their numbers
    private boolean running = false;
    private long startElapsed = 0L;
    private long lastFrame = 0L;
    private SweepGradient sweep;
    private int sweepColor = 0;
    private final android.graphics.Matrix sweepMatrix = new android.graphics.Matrix();

    // No message text is drawn here, or anywhere else in the app: the
    // renderer only ever sees app icons, numbers and -- when the user asks
    // for it -- the current time and date, the time of the next alarm and the
    // song of Now Playing. See
    // PRIVACY.md.

    // App icons: ready-made bitmaps, laid out once, blitted without any
    // animation. This is the "no LED, no blinking" style.
    private List<Bitmap> icons = null;
    private int[] iconCounts = null;
    private IconLayout iconCfg = new IconLayout();
    private int iconPx = 96;
    private int iconCols = 1;
    private int iconRows = 1;
    private int iconCount = 0;
    private float iconGap = 16f;
    private float iconRowGap = 16f;
    private float iconBadgeH = 0f;
    private float iconTop = 0f;
    private float clockBase = 0f;   // the clock hangs above this; iconTop unless the icons made room
    private float iconsBottom = 0f;
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint platePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint countPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float countAscent = 0f;
    private float countDescent = 0f;
    private final RectF iconRect = new RectF();
    private final RectF badgeRect = new RectF();
    // Battery state (charging / full / low) as a small dot under the icons;
    // 0 = no dot. Placed by layoutIcons, drawn with the icons.
    private int batteryDot = 0;
    private float dotCx = 0f;
    private float dotCy = 0f;
    private float dotR = 0f;
    private final Paint batteryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // The phone's own fingerprint symbol is hidden by the black field, so it
    // is drawn again over the sensor. The icons make room for it.
    public static final float FP_SIZE_DP = 42f;
    public static final float FP_GAP_DP = 6f;
    private boolean fpCovered = false;      // no room left beside the icons
    private android.graphics.drawable.Drawable fpIcon = null;
    private boolean fpSpot = false;
    private float fpCenterY = 0f;   // fraction of the panel height

    // The song the phone recognised, set like on the Pixel's lock screen
    // (measured there): song above artist, a note on the left. Each line is cut to the panel width when it
    // is set, moved off the icons and the fingerprint symbol when drawn.
    private static final float SONG_SP = 14f;
    private static final float SONG_LINE = 1.36f;   // line distance, times the text size
    private static final float SONG_CAP = 0.72f;    // height of a capital, times the text size
    private static final float SONG_ICON_W_DP = 21f;
    private static final float SONG_ICON_H_DP = 20f;
    private static final float SONG_ICON_GAP_DP = 15.5f;
    private String song = null;         // as given
    private String songLine = null;     // as drawn
    private String artistLine = null;
    private float songCenterY = 0f;     // fraction of the panel height
    private android.graphics.drawable.Drawable songIcon = null;
    private final Paint songPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint artistPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // The next alarm: a small bell clock and the time, in the font of the
    // date. It gives way to everything else, so it is placed when drawn.
    private static final float ALARM_SP = 16f;
    private static final float ALARM_CAP = 0.72f;   // height of a digit, times the text size
    private static final float ALARM_ICON_DP = 18f;
    private static final float ALARM_ICON_GAP_DP = 6f;
    private String alarmText = null;
    private android.graphics.drawable.Drawable alarmIcon = null;
    private final Paint alarmPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF alarmBox = new RectF();

    // The battery above the clock while charging, or null. The only thing
    // that moves next to the icons and the clock.
    private static final float CHARGE_GAP_DP = 14f;
    private static final long CHARGE_FRAME_MS = 33L;
    private AodScene.Charge charge = null;
    private ChargeArt chargeArt = null;
    private static final float CHARGE_MIN_SCALE = 0.5f;     // smaller is hard to read
    private float chargeTop = 0f;
    private float chargeCx = 0f;
    private float chargeScale = 1f;

    // Places and sizes chosen by hand on the layout page.
    private ItemPlaces places = new ItemPlaces();
    /** The previews keep their made-up apps here. */
    List<String> simPkgs = null;
    // What an item with a height of its own has to stay clear of. Reused, so
    // that drawing allocates nothing.
    private final RectF[] spots = {new RectF(), new RectF(), new RectF(),
            new RectF(), new RectF(), new RectF(), new RectF()};
    private int spotCount = 0;
    private final RectF songBox = new RectF();

    // Clock above the icons: pre-formatted strings, drawn only while icons
    // are visible, refreshed once per minute. An idle black panel gets no
    // timer and no redraws at all.
    private ClockLayout clockCfg = new ClockLayout();
    // One of the large faces instead of the line of text, or null.
    private ClockFace clockFace = null;
    private int faceHour = 0;
    private int faceMinute = 0;
    // The clock stays on screen even with no icon next to it.
    private boolean clockAlone = false;
    private String timeText = null;
    private String dateText = null;
    private final Paint timePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float timeAscent = 0f;
    private float timeDescent = 0f;
    private float dateAscent = 0f;
    private float dateDescent = 0f;

    public GlowRendererView(Context context)
    {
        super(context);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        blackPaint.setStyle(Paint.Style.FILL);
        blackPaint.setColor(Color.BLACK);
        countPaint.setColor(0xFFF2F2F2);
        countPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        countPaint.setTextSize(13f * getResources().getDisplayMetrics().scaledDensity);
        Paint.FontMetrics fm = countPaint.getFontMetrics();
        countAscent = -fm.ascent;
        countDescent = fm.descent;
        timePaint.setColor(0xFFF2F2F2);
        datePaint.setColor(0xFFF2F2F2);
        alarmPaint.setColor(0xFFF2F2F2);
        songPaint.setColor(0xFFF2F2F2);
        songPaint.setTextSize(SONG_SP * getResources().getDisplayMetrics().scaledDensity);
        artistPaint.setColor(0xFFF2F2F2);
        artistPaint.setTextSize(songPaint.getTextSize());
        songPaint.setLetterSpacing(0.016f);
        artistPaint.setLetterSpacing(0.016f);
    }

    // ---- configuration ----------------------------------------------------

    public void configure(String style, String anim, int color, boolean eco,
                          int speedMs, float strokePx, int dotXPercent)
    {
        this.style = style == null ? Prefs.STYLE_RING : style;
        this.anim = anim == null ? Prefs.ANIM_PULSE : anim;
        this.color = color;
        this.eco = eco;
        // A still image is drawn once and then sits unchanged in the window
        // surface: a GPU layer would cost memory and per-frame upkeep for
        // nothing. Only the styles that really animate get one.
        int layer = Prefs.STYLE_ICONS.equals(this.style) ? LAYER_TYPE_NONE : LAYER_TYPE_HARDWARE;
        if (getLayerType() != layer) { setLayerType(layer, null); }
        this.speedMs = Math.max(300, speedMs);
        this.strokePx = Math.max(2f, strokePx);
        this.dotXPercent = Math.max(0, Math.min(100, dotXPercent));
        this.sweep = null; // rebuild lazily with the new color
        invalidate();
    }

    public void setGeometry(Rect cameraRect, Point screenSize)
    {
        this.camera = new Rect(cameraRect);
        this.screenW = screenSize.x;
        this.screenH = screenSize.y;
        buildFace();   // its size is limited by the panel width
        rebuildPaths();
        layoutIcons();
        layoutSong();
        invalidate();
    }

    /** Places and sizes chosen by hand. */
    void setPlaces(ItemPlaces p)
    {
        places = p;
        layoutIcons();
        layoutSong();
        invalidate();
    }

    /** Burn-in protection: owner cycles a small translation over time. */
    public void setShift(float x, float y)
    {
        this.shiftX = x;
        this.shiftY = y;
        invalidate();
    }

    public void start()
    {
        running = true;
        startElapsed = SystemClock.elapsedRealtime();
        lastFrame = 0L;
        refreshClock();
        postInvalidateOnAnimation();
    }

    public void stop()
    {
        running = false;
        removeCallbacks(frameTick);
        refreshClock();
        invalidate();
    }

    public boolean isRunning() { return running; }

    /** Opaque black background (hides the system AOD clock). Drawn even
     *  when the animation is stopped, so an idle screen-off overlay is a
     *  static, near-zero-cost black field. */
    /** Extend the black field over the whole panel instead of the top part.
     *  Touches still pass through to the system either way: this only
     *  changes what is visible. */
    public void setBlackoutFull(boolean full)
    {
        float f = full ? 1f : BLACKOUT_PARTIAL_FRACTION;
        if (blackoutFraction != f)
        {
            blackoutFraction = f;
            layoutIcons();
            invalidate();
        }
    }

    /** Keep the screen-off overlay transparent: items are drawn straight
     *  over the phone's own always-on screen instead of over black. */
    public void setTransparentOff(boolean on)
    {
        if (transparentOff != on)
        {
            transparentOff = on;
            invalidate();
        }
    }

    public void setBlackout(boolean on)
    {
        if (blackout != on)
        {
            blackout = on;
            invalidate();
        }
    }

    /** How visible the items are drawn, 0..1: 0 hides them completely, 1 is
     *  the normal drawing at whatever brightness the panel itself uses. A
     *  dozing panel pins its own fixed brightness that apps cannot reliably
     *  change, so the items are faded here instead of requesting one. */
    public void setElementVisibility(float v)
    {
        v = Math.max(0f, Math.min(1f, v));
        if (elementVisibility != v)
        {
            elementVisibility = v;
            invalidate();
        }
    }

    /** The same fade for the app icons and their numbers only. */
    public void setIconVisibility(float v)
    {
        v = Math.max(0f, Math.min(1f, v));
        if (iconVisibility != v)
        {
            iconVisibility = v;
            invalidate();
        }
    }

    /**
     * Icons of the apps that currently have a notification, newest first,
     * together with how many notifications each of those apps has. Pass null
     * to clear them. The bitmaps are already tinted by the owner; this view
     * only decides where they go, following {@link IconLayout}.
     *
     * @param list   one bitmap per app, newest app first
     * @param counts notification count per app, same order as {@code list}
     * @param cfg    size, position, spacing and count settings
     */
    public void setIcons(List<Bitmap> list, int[] counts, IconLayout cfg)
    {
        int before = icons == null ? 0 : iconCount;
        this.icons = (list == null || list.isEmpty()) ? null : new ArrayList<>(list);
        this.iconCounts = counts;
        this.iconCfg = cfg == null ? new IconLayout() : cfg;
        this.iconPx = Math.max(24, iconCfg.sizePx);
        countPaint.setTextSize(Math.max(8f, iconCfg.countTextPx));
        Paint.FontMetrics fm = countPaint.getFontMetrics();
        countAscent = -fm.ascent;
        countDescent = fm.descent;
        layoutIcons();
        // newest first: icons that were not there before fade in briefly
        if (iconCount > before)
        {
            fadeCount = iconCount - before;
            fadeStart = SystemClock.elapsedRealtime();
        }
        refreshClock();
        invalidate();
    }

    // Fade-in of newly added icons: a few frames once per change, drawn while
    // the caller still holds its short draw lock; nothing runs afterwards.
    private static final long FADE_MS = 350L;
    private int fadeCount = 0;
    private long fadeStart = 0L;

    /** 0..255 alpha of icon i, or 255 when it is not fading. */
    private int fadeAlpha(int i)
    {
        if (i >= fadeCount) { return 255; }
        long t = SystemClock.elapsedRealtime() - fadeStart;
        if (t >= FADE_MS) { fadeCount = 0; return 255; }
        postInvalidateOnAnimation();
        return (int) (255 * Math.max(0L, t) / FADE_MS);
    }

    /** Color of the battery dot under the icons (charging, full, low), or 0
     *  for none. Only drawn in the icon style; call before setIcons. */
    public void setBatteryDot(int color)
    {
        batteryDot = color;
        batteryPaint.setColor(color);
    }

    /** Nothing to show: an idle screen must stay completely black. */
    public void clearIcons()
    {
        batteryDot = 0;
        clockAlone = false;
        icons = null;
        iconCounts = null;
        iconCount = 0;
        iconsBottom = 0f;
        refreshClock();
        invalidate();
    }

    /** Everything stays clear of the symbol. */
    private boolean fpRoom() { return fpSpot || places.fpRoom; }

    /** Show the fingerprint symbol, centered at this fraction of the height. */
    public void setFingerprintSpot(boolean on, float centerY)
    {
        if (fpSpot == on && fpCenterY == centerY) { return; }
        fpSpot = on;
        fpCenterY = centerY;
        layoutIcons();
        if (on && fpIcon == null)
        {
            fpIcon = getContext().getDrawable(R.drawable.ic_fingerprint);
        }
        invalidate();
    }

    /** Only on the black field, never next to an animated light. */
    private void drawFingerprintSpot(Canvas canvas)
    {
        if (!fpSpot || fpIcon == null || transparentOff || fpCovered) { return; }
        if (running && !Prefs.STYLE_ICONS.equals(style)) { return; }
        int half = Math.round(FP_SIZE_DP * getResources().getDisplayMetrics().density / 2f);
        int cx = Math.round(screenW / 2f + shiftX);
        int cy = Math.round(screenH * fpCenterY + shiftY);
        fpIcon.setBounds(cx - half, cy - half, cx + half, cy + half);
        fpIcon.setAlpha(Math.round(255 * elementVisibility));
        fpIcon.draw(canvas);
    }

    /** The battery on its charger, or null for none. */
    public void setCharge(AodScene.Charge c)
    {
        if (c == null ? charge == null : c.same(charge)) { return; }
        charge = c;
        if (c != null)
        {
            if (chargeArt == null) { chargeArt = new ChargeArt(getResources().getDisplayMetrics().density); }
            chargeArt.setLevel(c.pct);
        }
        removeCallbacks(chargeTick);
        layoutIcons();
        invalidate();
    }

    private final Runnable chargeTick = this::invalidate;

    /** Top of the highest clock line, or where it would be. */
    private float clockTop(float base, float density)
    {
        float margin = 16f * density;
        float top = base;
        if (clockCfg.showTime)
        {
            top = Math.min(top, ClockMath.topY(base, clockCfg.timeOffsetPx, timeH(), margin));
        }
        if (clockCfg.showDate)
        {
            top = Math.min(top, ClockMath.topY(base, clockCfg.dateOffsetPx, dateAscent + dateDescent, margin));
        }
        return top;
    }

    /** Bottom of the lowest clock line. */
    private float clockBottom(float base, float density)
    {
        float margin = 16f * density;
        float bottom = 0f;
        if (clockCfg.showTime)
        {
            bottom = ClockMath.topY(base, clockCfg.timeOffsetPx, timeH(), margin) + timeH();
        }
        if (clockCfg.showDate)
        {
            float h = dateAscent + dateDescent;
            bottom = Math.max(bottom, ClockMath.topY(base, clockCfg.dateOffsetPx, h, margin) + h);
        }
        return bottom;
    }

    /** Left edge of a clock line of this width. */
    private float clockX(float w, String align)
    {
        float margin = 16f * getResources().getDisplayMetrics().density;
        float x = ClockMath.alignX(screenW, margin, w, align) + clockCfg.xPx;
        return Math.max(margin, Math.min(x, Math.max(margin, screenW - margin - w)));
    }

    /** Left and right edge of the whole clock. */
    private void clockSpan(RectF out)
    {
        out.left = screenW;
        out.right = 0f;
        if (clockCfg.showTime)
        {
            float w = clockFace != null ? clockFace.width() : timePaint.measureText(timeText != null ? timeText : "00:00");
            out.left = clockX(w, clockCfg.timeAlign);
            out.right = out.left + w;
        }
        if (clockCfg.showDate)
        {
            float w = datePaint.measureText(dateText != null ? dateText : "Mon 00 Mon");
            float x = clockX(w, clockCfg.dateAlign);
            out.left = Math.min(out.left, x);
            out.right = Math.max(out.right, x + w);
        }
    }

    /**
     * Halfway between the camera and the clock, or where the clock would be,
     * so that the battery does not jump when it comes and goes. The clock and the icons
     * never move for it: with little room below the camera the battery gets
     * smaller, with less than that it goes beside the camera.
     */
    private void placeCharge(float base, float density)
    {
        if (charge == null) { return; }
        chargeArt.setRoom(screenW, screenW);
        float size = places.chargeSize;
        float full = ChargeArt.HEIGHT_DP * density * size;
        float below = clockTop(base, density);
        chargeCx = screenW / 2f;
        chargeScale = Math.min(1f, (below - camera.bottom) / (full + (CHARGE_GAP_DP + 8f) * density));
        if (chargeScale * size >= CHARGE_MIN_SCALE)
        {
            float middle = (camera.bottom + below - full * chargeScale) / 2f;
            chargeTop = Math.min(middle, below - (CHARGE_GAP_DP * density + full) * chargeScale);
        }
        else
        {
            // the wider side of the camera, balls included
            boolean right = screenW - camera.right >= camera.left;
            float side = right ? screenW - camera.right : camera.left;
            chargeScale = Math.max(0.1f, Math.min(1f, Math.min(below / (full + 8f * density),
                    side / (2f * chargeArt.halfWidth() * size + 16f * density))));
            chargeCx = right ? camera.right + side / 2f : side / 2f;
            chargeTop = Math.min(Math.max(0f, camera.exactCenterY() - full * chargeScale / 2f),
                    below - (full + 4f * density) * chargeScale);
        }
        chargeScale *= size;
        if (fpRoom())
        {
            float h = chargeH();
            float half = (FP_SIZE_DP / 2f + FP_GAP_DP) * density;
            float cy = screenH * fpCenterY;
            if (chargeTop < cy + half && chargeTop + h > cy - half) { chargeTop = cy - half - h; }
        }
    }

    // ---- items with a height of their own ------------------------------------

    private void addSpot(float left, float top, float right, float bottom, float gap)
    {
        spots[spotCount++].set(left - gap, top - gap, right + gap, bottom + gap);
    }

    /** What is in place before the battery light, the battery and the song,
     *  which are settled in this order. */
    private void collectSpots(float gap)
    {
        float density = getResources().getDisplayMetrics().density;
        spotCount = 0;
        addSpot(camera.left, camera.top, camera.right, camera.bottom, gap / 2f);
        if (fpRoom() && !fpCovered)
        {
            float half = FP_SIZE_DP / 2f * density;
            addSpot(screenW / 2f - half, screenH * fpCenterY - half,
                    screenW / 2f + half, screenH * fpCenterY + half, FP_GAP_DP * density);
        }
        if (!Prefs.STYLE_ICONS.equals(style)) { return; }
        // the clock counts even while it is away: nothing jumps when it comes
        if (clockCfg.showTime || clockCfg.showDate)
        {
            clockBox(songBox);
            addSpot(songBox.left, songBox.top, songBox.right, songBox.bottom, gap);
        }
        if (iconCount > 0)
        {
            iconsBox(songBox);
            addSpot(songBox.left, songBox.top, songBox.right, songBox.bottom, gap);
        }
    }

    /** The top nearest to the asked one where the item touches none of the
     *  collected spots, NaN when there is none on the panel. */
    private float settle(float top, float h, float left, float right, float margin)
    {
        float best = Float.NaN;
        for (int i = -1; i < 2 * spotCount; i++)
        {
            float t = i < 0 ? top : i % 2 == 0 ? spots[i / 2].top - h : spots[i / 2].bottom;
            if (i >= 0 && (t < margin || t + h > screenH - margin)) { continue; }
            if (!Float.isNaN(best) && Math.abs(best - top) <= Math.abs(t - top)) { continue; }
            boolean free = true;
            for (int k = 0; k < spotCount && free; k++)
            {
                RectF s = spots[k];
                // half a pixel of tolerance: t itself is the edge of a spot
                free = right <= s.left || left >= s.right || t >= s.bottom - 0.5f || t + h <= s.top + 0.5f;
            }
            if (free) { best = t; }
        }
        return best;
    }

    /** The battery light and the battery, clear of what is in place already. */
    private void placeOwn()
    {
        float density = getResources().getDisplayMetrics().density;
        // small: a battery squeezed over the clock must be able to stay there
        float gap = 1f * density;
        boolean dot = batteryDot != 0;
        boolean bat = charge != null && places.chargeY > 0f;
        if (!dot && charge == null) { return; }
        collectSpots(gap);
        if (dot)
        {
            // under the icons it only gives way to a clock right below them
            if (places.dotY > 0f)
            {
                dotCx = Math.max(dotR, Math.min(screenW - dotR, screenW / 2f + places.dotX));
                dotCy = places.dotY;
            }
            float top = settle(dotCy - dotR, 2f * dotR, dotCx - dotR, dotCx + dotR, 0f);
            if (!Float.isNaN(top)) { dotCy = top + dotR; }
        }
        if (batteryDot != 0) { addSpot(dotCx - dotR, dotCy - dotR, dotCx + dotR, dotCy + dotR, gap); }
        if (bat)
        {
            chargeScale = places.chargeSize;
            float half = ChargeArt.BODY_HALF_DP * density * chargeScale;
            chargeCx = Math.max(half, Math.min(screenW - half, screenW / 2f + places.chargeX));
            float top = settle(places.chargeY, chargeH(), chargeCx - half, chargeCx + half, 0f);
            chargeTop = Float.isNaN(top) ? places.chargeY : top;
            // the balls do not run over what is beside the battery
            float roomLeft = chargeCx - half;
            float roomRight = screenW - chargeCx - half;
            for (int i = 0; i < spotCount; i++)
            {
                RectF s = spots[i];
                if (s.bottom <= chargeTop || s.top >= chargeTop + chargeH()) { continue; }
                if (s.right <= chargeCx) { roomLeft = Math.min(roomLeft, chargeCx - half - s.right); }
                else if (s.left >= chargeCx) { roomRight = Math.min(roomRight, s.left - chargeCx - half); }
            }
            chargeArt.setRoom(roomLeft / chargeScale, roomRight / chargeScale);
        }
        else if (charge != null)
        {
            // halfway to the clock there may be icons that were put above it
            float half = ChargeArt.BODY_HALF_DP * density * chargeScale;
            float top = settle(chargeTop, chargeH(), chargeCx - half, chargeCx + half, 0f);
            if (!Float.isNaN(top)) { chargeTop = top; }
        }
    }

    // ---- for the layout page -------------------------------------------------

    static final int ITEM_CLOCK = 0;
    static final int ITEM_ICONS = 1;
    static final int ITEM_CHARGE = 2;
    static final int ITEM_SONG = 3;
    static final int ITEM_DOT = 4;
    static final int ITEM_ALARM = 5;

    private void clockBox(RectF out)
    {
        float density = getResources().getDisplayMetrics().density;
        clockSpan(out);
        out.top = clockTop(clockBase, density);
        out.bottom = clockBottom(clockBase, density);
    }

    private void iconsBox(RectF out)
    {
        float rowW = iconCols * iconPx + (iconCols - 1) * iconGap;
        float left = IconMath.rowStartX(screenW, rowW, rowW, iconCfg.centerH, false, iconCfg.lastRowCenter,
                iconCfg.offsetXPx, 16f * getResources().getDisplayMetrics().density);
        out.set(left, iconTop, left + rowW, iconsBottom);
    }

    /** Where an item is drawn, without the burn-in shift; false when it is
     *  not on the screen. */
    boolean itemBounds(int item, RectF out)
    {
        float density = getResources().getDisplayMetrics().density;
        boolean still = Prefs.STYLE_ICONS.equals(style);
        switch (item)
        {
            case ITEM_CLOCK:
                if (!running || !still || clockCfg.hidden || (iconCount <= 0 && !clockAlone)
                        || (!clockCfg.showTime && !clockCfg.showDate)) { return false; }
                clockBox(out);
                return true;
            case ITEM_ICONS:
                if (!running || !still || iconCount <= 0) { return false; }
                iconsBox(out);
                return true;
            case ITEM_CHARGE:
                if (charge == null || transparentOff || (running && !still)) { return false; }
                float half = ChargeArt.BODY_HALF_DP * density * chargeScale;
                out.set(chargeCx - half, chargeTop, chargeCx + half, chargeTop + chargeH());
                return true;
            case ITEM_SONG:
                if (songLine == null || transparentOff || (running && !still) || !placeSong()) { return false; }
                out.set(songBox);
                return true;
            case ITEM_ALARM:
                if (alarmText == null || transparentOff || (running && !still) || !placeAlarm()) { return false; }
                out.set(alarmBox);
                return true;
            case ITEM_DOT:
                if (!running || !still || batteryDot == 0) { return false; }
                out.set(dotCx - dotR, dotCy - dotR, dotCx + dotR, dotCy + dotR);
                return true;
            default:
                return false;
        }
    }

    /** The line the clock stands on, and the height of its own that puts it there. */
    float clockBasePx() { return clockBase; }

    float clockYFor(float base) { return base - clockAboveH(); }

    /**
     * The top nearest to the asked one where a clock covers neither the icons
     * nor the fingerprint symbol (nor the camera); NaN when it fits nowhere.
     */
    float freeClockTop(float top, RectF icons, boolean clearOfCamera)
    {
        float density = getResources().getDisplayMetrics().density;
        float gap = 4f * density;
        RectF clock = new RectF();
        clockSpan(clock);
        spotCount = 0;
        if (clearOfCamera) { addSpot(camera.left, camera.top, camera.right, camera.bottom, gap); }
        if (fpRoom())
        {
            float half = FP_SIZE_DP / 2f * density;
            addSpot(screenW / 2f - half, screenH * fpCenterY - half,
                    screenW / 2f + half, screenH * fpCenterY + half, FP_GAP_DP * density);
        }
        // side by side they would not stay: more icons take the whole width
        if (icons != null) { addSpot(0f, icons.top, screenW, icons.bottom, 0f); }
        return settle(top, clockAboveH(), clock.left, clock.right, 16f * density);
    }

    /** The vertical icon offset that puts the top of the icons here. */
    float iconOffsetFor(float top)
    {
        float density = getResources().getDisplayMetrics().density;
        if (Prefs.ICON_Y_BOTTOM.equals(iconCfg.yAnchor)) { return screenH - (iconsBottom - iconTop) - top; }
        float base = Prefs.ICON_Y_TOP.equals(iconCfg.yAnchor) ? 0f : cameraAnchor(density);
        return top - base - clockAboveH();
    }

    private float cameraAnchor(float density)
    {
        return Math.max(camera.bottom + 22f * density, screenH * 0.10f);
    }

    private float chargeH()
    {
        return ChargeArt.HEIGHT_DP * getResources().getDisplayMetrics().density * chargeScale;
    }

    /** Only on the black field, never next to an animated light. */
    private void drawCharge(Canvas canvas)
    {
        if (charge == null || transparentOff || elementVisibility <= 0f) { return; }
        if (running && !Prefs.STYLE_ICONS.equals(style)) { return; }
        float cx = chargeCx + shiftX;
        float cy = chargeTop + chargeH() / 2f + shiftY;
        float half = chargeArt.halfWidth();
        canvas.save();
        canvas.scale(chargeScale, chargeScale, cx, cy);
        int save = elementVisibility >= 1f ? canvas.save()
                : canvas.saveLayerAlpha(cx - half, cy - chargeArt.height(), cx + half, cy + chargeArt.height(),
                        Math.round(255 * elementVisibility));
        chargeArt.draw(canvas, cx, cy, charge.flowing, SystemClock.elapsedRealtime());
        canvas.restoreToCount(save);
        canvas.restore();
        if (charge.flowing)
        {
            removeCallbacks(chargeTick);
            postDelayed(chargeTick, eco ? 66L : CHARGE_FRAME_MS);
        }
    }

    /** Show the recognised song, centered at this fraction of the height, or
     *  nothing for null. */
    public void setNowPlaying(String text, float centerY)
    {
        if (java.util.Objects.equals(song, text) && songCenterY == centerY) { return; }
        song = text;
        songCenterY = centerY;
        if (text != null && songIcon == null)
        {
            songIcon = getContext().getDrawable(R.drawable.ic_music_note);
            songPaint.setTypeface(ClockLayout.songTypeface(getContext(), 800));
            artistPaint.setTypeface(ClockLayout.songTypeface(getContext(), 500));
        }
        layoutSong();
        invalidate();
    }

    private void layoutSong()
    {
        songLine = null;
        artistLine = null;
        if (song == null) { return; }
        songPaint.setTextSize(SONG_SP * places.songSize * getResources().getDisplayMetrics().scaledDensity);
        artistPaint.setTextSize(songPaint.getTextSize());
        String[] parts = SongText.split(getContext(), song);
        float room = screenW - (48f + (SONG_ICON_W_DP + SONG_ICON_GAP_DP) * places.songSize)
                * getResources().getDisplayMetrics().density;
        songLine = cut(parts[0], songPaint, room);
        if (parts[1] != null) { artistLine = cut(parts[1], artistPaint, room); }
    }

    private static String cut(String text, Paint p, float room)
    {
        if (p.measureText(text) <= room) { return text; }
        int fits = p.breakText(text, true, room - p.measureText("\u2026"), null);
        return text.substring(0, fits).trim() + "\u2026";
    }

    /** Height of the text alone. */
    private float songTextH()
    {
        return (SONG_CAP + (artistLine != null ? SONG_LINE : 0f)) * songPaint.getTextSize();
    }

    /** The battery light and the battery, for what is placed after them. */
    private void addOwnSpots(float gap)
    {
        if (running && batteryDot != 0)
        {
            addSpot(dotCx - dotR, dotCy - dotR, dotCx + dotR, dotCy + dotR, gap);
        }
        if (charge != null)
        {
            float half = chargeArt.halfWidth() * chargeScale;
            addSpot(chargeCx - half, chargeTop, chargeCx + half, chargeTop + chargeH(), gap);
        }
    }

    /** Puts songBox where the song goes, clear of everything else; false when
     *  there is no room. */
    private boolean placeSong()
    {
        float density = getResources().getDisplayMetrics().density;
        float d = density * places.songSize;
        float h = Math.max(songTextH(), SONG_ICON_H_DP * d);
        float w = songPaint.measureText(songLine);
        if (artistLine != null) { w = Math.max(w, artistPaint.measureText(artistLine)); }
        w += (SONG_ICON_W_DP + SONG_ICON_GAP_DP) * d;
        float edge = 8f * density;
        float gap = 8f * density;
        float x = Math.max(edge, Math.min((screenW - w) / 2f + places.songX, screenW - edge - w));
        collectSpots(gap);
        addOwnSpots(gap);
        float top = settle(screenH * songCenterY - h / 2f, h, x, x + w, 16f * density);
        if (Float.isNaN(top)) { return false; }
        songBox.set(x, top, x + w, top + h);
        return true;
    }

    /** Only on the black field, never next to an animated light. */
    private void drawSong(Canvas canvas)
    {
        if (songLine == null || songIcon == null || transparentOff || elementVisibility <= 0f) { return; }
        if (running && !Prefs.STYLE_ICONS.equals(style)) { return; }
        if (!placeSong()) { return; }
        float density = getResources().getDisplayMetrics().density * places.songSize;
        float size = songPaint.getTextSize();
        float textH = songTextH();
        float textX = (SONG_ICON_W_DP + SONG_ICON_GAP_DP) * density;
        float x = songBox.left + shiftX;
        float cy = songBox.centerY() + shiftY;
        int alpha = Math.round(255 * elementVisibility);
        int left = Math.round(x);
        int iconTopPx = Math.round(cy - SONG_ICON_H_DP * density / 2f);
        songIcon.setBounds(left, iconTopPx, left + Math.round(SONG_ICON_W_DP * density),
                iconTopPx + Math.round(SONG_ICON_H_DP * density));
        songIcon.setAlpha(alpha);
        songIcon.draw(canvas);
        float base = cy - textH / 2f + SONG_CAP * size;
        songPaint.setAlpha(alpha);
        canvas.drawText(songLine, x + textX, base, songPaint);
        if (artistLine != null)
        {
            artistPaint.setAlpha(alpha);
            canvas.drawText(artistLine, x + textX, base + SONG_LINE * size, artistPaint);
        }
    }

    /** Show when the next alarm rings, or nothing for 0. */
    public void setNextAlarm(long at)
    {
        String text = at <= 0L ? null
                : android.text.format.DateFormat.getTimeFormat(getContext()).format(new java.util.Date(at));
        if (java.util.Objects.equals(alarmText, text)) { return; }
        alarmText = text;
        if (text != null && alarmIcon == null)
        {
            alarmIcon = getContext().getDrawable(R.drawable.ic_next_alarm);
        }
        invalidate();
    }

    /**
     * Puts alarmBox where the next alarm goes: right under the clock, or under
     * the icons when those leave no room there. False when it fits nowhere.
     */
    private boolean placeAlarm()
    {
        float density = getResources().getDisplayMetrics().density;
        float d = density * places.alarmSize;
        alarmPaint.setTypeface(datePaint.getTypeface());
        alarmPaint.setTextSize(ALARM_SP * places.alarmSize * getResources().getDisplayMetrics().scaledDensity);
        float h = Math.max(ALARM_CAP * alarmPaint.getTextSize(), ALARM_ICON_DP * d);
        float w = (ALARM_ICON_DP + ALARM_ICON_GAP_DP) * d + alarmPaint.measureText(alarmText);
        float gap = 4f * density;
        float edge = 8f * density;
        boolean own = places.alarmY > 0f;
        float cx = screenW / 2f + places.alarmX;
        float asked = places.alarmY;
        if (!own)
        {
            boolean clock = clockCfg.showTime || clockCfg.showDate;
            clockBox(alarmBox);
            cx = clock ? alarmBox.centerX() : screenW / 2f;
            asked = clock ? alarmBox.bottom + gap : clockBase;
        }
        asked = Math.min(asked, screenH - edge - h);
        float x = Math.max(edge, Math.min(cx - w / 2f, screenW - edge - w));
        // first: it collects what is in its own way
        boolean song = songLine != null && placeSong();
        float songL = songBox.left;
        float songT = songBox.top;
        float songR = songBox.right;
        float songB = songBox.bottom;
        collectSpots(gap);      // uses songBox
        addOwnSpots(gap);
        if (song)
        {
            addSpot(songL, songT, songR, songB, gap);
        }
        float top = settle(asked, h, x, x + w, edge);
        if (!own && iconCount > 0 && !(top >= asked))
        {
            // above the clock would be nearer, but it belongs below
            float below = settle(Math.max(asked, iconsBottom + gap), h, x, x + w, edge);
            if (below >= asked) { top = below; }
        }
        if (Float.isNaN(top)) { return false; }
        alarmBox.set(x, top, x + w, top + h);
        return true;
    }

    /** Only on the black field, never next to an animated light. */
    private void drawNextAlarm(Canvas canvas)
    {
        if (alarmText == null || alarmIcon == null || transparentOff || elementVisibility <= 0f) { return; }
        if (running && !Prefs.STYLE_ICONS.equals(style)) { return; }
        if (!placeAlarm()) { return; }
        float density = getResources().getDisplayMetrics().density * places.alarmSize;
        int alpha = Math.round(255 * elementVisibility);
        int size = Math.round(ALARM_ICON_DP * density);
        int left = Math.round(alarmBox.left + shiftX);
        float cy = alarmBox.centerY() + shiftY;
        int top = Math.round(cy - size / 2f);
        alarmIcon.setBounds(left, top, left + size, top + size);
        alarmIcon.setAlpha(alpha);
        alarmIcon.draw(canvas);
        alarmPaint.setAlpha(alpha);
        canvas.drawText(alarmText, left + (ALARM_ICON_DP + ALARM_ICON_GAP_DP) * density,
                cy + ALARM_CAP * alarmPaint.getTextSize() / 2f, alarmPaint);
    }

    /** Draw the clock even while there is no icon. Reset by clearIcons. */
    public void setClockAlone(boolean on)
    {
        if (clockAlone == on) { return; }
        clockAlone = on;
        layoutIcons();
        refreshClock();
        invalidate();
    }

    /** The clock and nothing else, where it also sits above the icons. */
    public void showClockOnly(IconLayout cfg)
    {
        batteryDot = 0;
        clockAlone = true;
        setIcons(null, null, cfg);
        if (!running) { start(); }
    }

    /**
     * Clock configuration (mode, sizes, fonts, alignment, distances). The
     * texts are refreshed and the minute tick re-armed only while icons are
     * actually visible; otherwise this changes nothing on screen.
     */
    public void setClock(ClockLayout cfg)
    {
        this.clockCfg = cfg == null ? new ClockLayout() : cfg;
        timePaint.setTypeface(ClockLayout.typeface(getContext(), clockCfg.timeFont));
        timePaint.setTextSize(Math.max(8f, clockCfg.timeSizePx));
        datePaint.setTypeface(ClockLayout.typeface(getContext(), clockCfg.dateFont));
        datePaint.setTextSize(Math.max(8f, clockCfg.dateSizePx));
        Paint.FontMetrics fm = timePaint.getFontMetrics();
        timeAscent = -fm.ascent;
        timeDescent = fm.descent;
        fm = datePaint.getFontMetrics();
        dateAscent = -fm.ascent;
        dateDescent = fm.descent;
        buildFace();
        // the clock height changes where the icon block sits, so re-layout
        layoutIcons();
        refreshClock();
    }

    private void buildFace()
    {
        clockFace = null;
        if (!clockCfg.showTime || !ClockFace.isFace(clockCfg.face)) { return; }
        float margin = 16f * getResources().getDisplayMetrics().density;
        clockFace = new ClockFace(getContext(), clockCfg.face, clockCfg.faceSizePx,
                clockCfg.faceWidth, screenW - 2f * margin);
    }

    /** Height of the time, whichever way it is drawn. */
    private float timeH()
    {
        return clockFace != null ? clockFace.height() : timeAscent + timeDescent;
    }

    /**
     * Format the current time/date and redraw, but only while something is
     * on screen. The owner (the overlay service) decides WHEN this runs --
     * every minute for the time, once at midnight for a date-only clock --
     * through its alarm path, so the CPU is actually awake to push the frame
     * to a dozing panel. This method never schedules anything itself.
     */
    public void refreshClock()
    {
        if (clockCfg.hidden || !running || (icons == null && !clockAlone) || (!clockCfg.showTime && !clockCfg.showDate)) { return; }
        formatClockTexts();
        invalidate();
    }

    /** Runs on the minute tick, never inside onDraw: formatting allocates.
     *  The time follows the phone's 12/24-hour setting; the date is the
     *  locale's weekday-day-month order, without a year. */
    private void formatClockTexts()
    {
        android.content.Context c = getContext();
        java.util.Date now = new java.util.Date();
        if (clockCfg.showTime)
        {
            timeText = android.text.format.DateFormat.getTimeFormat(c).format(now);
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTime(now);
            faceHour = ClockMath.displayHour(cal.get(java.util.Calendar.HOUR_OF_DAY),
                    android.text.format.DateFormat.is24HourFormat(c));
            faceMinute = cal.get(java.util.Calendar.MINUTE);
        }
        if (clockCfg.showDate)
        {
            String pattern = android.text.format.DateFormat.getBestDateTimePattern(
                    java.util.Locale.getDefault(), "EEE d MMM");
            dateText = new java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(now);
        }
    }

    /** Time and date above the icon block, drifting with it against burn-in. */
    private void drawClock(Canvas canvas)
    {
        if (clockCfg.hidden || (iconCount <= 0 && !clockAlone)) { return; }
        float density = getResources().getDisplayMetrics().density;
        float margin = 16f * density;
        if (clockFace != null && timeText != null)
        {
            float x = clockX(clockFace.width(), clockCfg.timeAlign) + shiftX;
            float top = ClockMath.topY(clockBase + shiftY, clockCfg.timeOffsetPx, timeH(), margin);
            clockFace.draw(canvas, x, top, faceHour, faceMinute);
        }
        else if (clockCfg.showTime && timeText != null)
        {
            float tw = timePaint.measureText(timeText);
            float x = clockX(tw, clockCfg.timeAlign) + shiftX;
            float top = ClockMath.topY(clockBase + shiftY, clockCfg.timeOffsetPx,
                    timeAscent + timeDescent, margin);
            canvas.drawText(timeText, x, top + timeAscent, timePaint);
        }
        if (clockCfg.showDate && dateText != null)
        {
            float tw = datePaint.measureText(dateText);
            float x = clockX(tw, clockCfg.dateAlign) + shiftX;
            float top = ClockMath.topY(clockBase + shiftY, clockCfg.dateOffsetPx,
                    dateAscent + dateDescent, margin);
            canvas.drawText(dateText, x, top + dateAscent, datePaint);
        }
    }

    /**
     * Rows of icons, placed by the configured horizontal rule and vertical
     * anchor. Rows that would not fit are dropped rather than drawn over the
     * part of the screen that must stay untouched (unless the user turned
     * that guard off).
     */
    private void layoutIcons()
    {
        layoutBlock();
        placeOwn();
    }

    private void layoutBlock()
    {
        iconsBottom = 0f;
        iconCount = 0;
        fpCovered = false;
        float density = getResources().getDisplayMetrics().density;
        float margin = 16f * density;
        if (icons == null)
        {
            // nothing but the clock and/or the battery dot: both sit where
            // they would with one row of icons
            iconTop = clearOfClock(iconTopFor(clockAlone ? iconPx : 0f, density, clockAlone ? clockAboveH() : 0f),
                    clockAlone ? iconPx : 0f);
            // where it is, or would be
            clockBase = clockBaseFor(iconTopFor(iconPx, density, clockAboveH()), density);
            placeCharge(clockBase, density);
            if (batteryDot != 0) { placeBatteryDot(iconTop, 0f, density); }
            return;
        }

        iconGap = Math.max(0f, iconCfg.gapPx);
        iconRowGap = Math.max(0f, iconCfg.rowGapPx);
        // room for the number under the icon, so rows never overlap it
        iconBadgeH = iconCfg.count
                ? (countAscent + countDescent + 6f * density + (iconCfg.countBadge ? 6f * density : 0f))
                : 0f;
        float cellH = iconPx + iconBadgeH;

        float avail = screenW - 2f * margin;
        int cols = IconMath.columns(icons.size(), iconCfg.perRow, avail, iconPx, iconGap);
        int rows = IconMath.rows(icons.size(), cols);

        float blockH = rows * cellH + (rows - 1) * iconRowGap;
        // the shared vertical offset marks the top of the whole group: when
        // the clock is on, lower the icons so the top clock line lands there
        float clockAboveH = clockAboveH();
        float top = clearOfClock(iconTopFor(blockH, density, clockAboveH), blockH);
        float limit = (iconCfg.clipToBlackout ? screenH * blackoutFraction : screenH) - margin;
        int fit = IconMath.rowsThatFit(top, limit, cellH, iconRowGap);
        if (rows > fit)
        {
            rows = fit;
            blockH = rows * cellH + (rows - 1) * iconRowGap;
            top = clearOfClock(iconTopFor(blockH, density, clockAboveH), blockH);
        }

        iconCols = cols;
        iconRows = rows;
        iconCount = Math.min(icons.size(), rows * cols);
        clockBase = clockBaseFor(top, density);
        placeCharge(clockBase, density);
        if (fpRoom())
        {
            float rowW = Math.min(cols, icons.size()) * (iconPx + iconGap) - iconGap;
            float left = IconMath.rowStartX(screenW, rowW, rowW, iconCfg.centerH,
                    false, iconCfg.lastRowCenter, iconCfg.offsetXPx, margin);
            float half = (FP_SIZE_DP / 2f + FP_GAP_DP) * density;
            if (left < screenW / 2f + half && left + rowW > screenW / 2f - half)
            {
                float cy = screenH * fpCenterY;
                // with a clock above there is no room to move up, unless the
                // clock has a place of its own: then up to that
                float minTop = clockAboveH > 0f ? top : margin;
                float maxBottom = screenH - margin;
                if (clockOwnY())
                {
                    float clockY = ownClockTop();
                    if (top >= clockY + clockAboveH) { minTop = clockY + clockAboveH; }
                    else { minTop = margin; maxBottom = clockY; }
                }
                float free = IconMath.clearOf(top, blockH, cy - half, cy + half, minTop, maxBottom);
                if (Float.isNaN(free)) { fpCovered = true; }
                else { top = free; }
            }
        }
        iconTop = top;
        iconsBottom = top + blockH;
        if (batteryDot != 0)
        {
            float fullRowW = cols * iconPx + (cols - 1) * iconGap;
            placeBatteryDot(iconsBottom + 8f * density, fullRowW, density);
        }
    }

    /** The clock stays at a height of its own, whatever the icons do. */
    private boolean clockOwnY() { return clockCfg.yPx > 0f && clockAboveH() > 0f; }

    /** That height, or the nearest one that leaves the fingerprint symbol free. */
    private float ownClockTop()
    {
        if (!fpRoom()) { return clockCfg.yPx; }
        float density = getResources().getDisplayMetrics().density;
        float half = (FP_SIZE_DP / 2f + FP_GAP_DP) * density;
        clockSpan(songBox);
        if (songBox.right <= screenW / 2f - half || songBox.left >= screenW / 2f + half) { return clockCfg.yPx; }
        float cy = screenH * fpCenterY;
        float free = IconMath.clearOf(clockCfg.yPx, clockAboveH(), cy - half, cy + half,
                16f * density, screenH - 16f * density);
        return Float.isNaN(free) ? clockCfg.yPx : free;
    }

    /** Icons that would cover a clock with its own height go below it, or
     *  above it when they start higher than the clock or do not fit below. */
    private float clearOfClock(float top, float blockH)
    {
        if (!clockOwnY()) { return top; }
        float clockY = ownClockTop();
        float below = clockY + clockAboveH();
        if (top >= below || top + blockH <= clockY) { return top; }
        if ((top < clockY || below + blockH > screenH) && clockY >= blockH) { return clockY - blockH; }
        return Math.max(0f, Math.min(below, screenH - blockH));
    }

    /**
     * The line the clock stands on: from its own height, or the top of the
     * icons. With the icons low on the screen the latter would put a centered
     * clock on the fingerprint symbol: it stays above that.
     */
    private float clockBaseFor(float iconsTop, float density)
    {
        float above = clockAboveH();
        if (clockOwnY()) { return Math.min(screenH, ownClockTop() + above); }
        boolean centered = (clockCfg.showTime && "center".equals(clockCfg.timeAlign))
                || (clockCfg.showDate && "center".equals(clockCfg.dateAlign));
        if (!fpRoom() || above <= 0f || !centered) { return iconsTop; }
        float half = (FP_SIZE_DP / 2f + FP_GAP_DP) * density;
        float cy = screenH * fpCenterY;
        if (iconsTop <= cy - half || iconsTop - above >= cy + half) { return iconsTop; }
        float up = cy - half;
        return up - above >= camera.bottom + 8f * density ? up : iconsTop;
    }

    private float clockAboveH()
    {
        return ClockMath.aboveIconsH(
                clockCfg.showTime, clockCfg.timeOffsetPx, timeH(),
                clockCfg.showDate, clockCfg.dateOffsetPx, dateAscent + dateDescent);
    }

    /** Dot under a row of width rowW starting at top, centred on that row
     *  (or on the screen when the icons are centred). */
    private void placeBatteryDot(float top, float rowW, float density)
    {
        dotR = places.dotR > 0f ? places.dotR : Math.max(4f * density, iconPx * 0.09f);
        float start = IconMath.rowStartX(screenW, rowW, rowW, iconCfg.centerH,
                false, iconCfg.lastRowCenter, iconCfg.offsetXPx, 16f * density);
        dotCx = rowW > 0f || iconCfg.centerH ? start + rowW / 2f : start + dotR;
        // no room left under the icons: above them
        dotCy = top + 2f * dotR <= screenH || iconCount <= 0 ? Math.min(top + dotR, screenH - dotR)
                : iconTop - 8f * density - dotR;
    }

    /** Vertical start of the icon block. For the top and camera anchors the
     *  clock height is added, so the offset marks the top of the whole group
     *  (clock first, icons below); the bottom anchor measures to the last row. */
    private float iconTopFor(float blockH, float density, float clockAboveH)
    {
        float top;
        if (Prefs.ICON_Y_TOP.equals(iconCfg.yAnchor))
        {
            top = iconCfg.offsetYPx + clockAboveH;
        }
        else if (Prefs.ICON_Y_BOTTOM.equals(iconCfg.yAnchor))
        {
            top = screenH - iconCfg.offsetYPx - blockH;
        }
        else
        {
            top = cameraAnchor(density) + iconCfg.offsetYPx + clockAboveH;
        }
        // never let the block leave the panel, whatever offset was dialled in
        return Math.max(0f, Math.min(top, Math.max(0f, screenH - blockH)));
    }

    private void drawIcons(Canvas canvas)
    {
        float density = getResources().getDisplayMetrics().density;
        float corner = iconPx * 0.22f;
        float pad = iconCfg.plate || iconCfg.lightPlate ? iconPx * 0.10f : 0f;
        if (pad > 0f)
        {
            platePaint.setColor(iconCfg.lightPlate ? 0xFFE8E8E8 : 0xFF1C1C1E);
        }
        float fullRowW = iconCols * iconPx + (iconCols - 1) * iconGap;
        for (int i = 0; i < iconCount; i++)
        {
            Bitmap b = icons.get(i);
            if (b == null) { continue; }
            int row = i / iconCols;
            int col = i % iconCols;
            int inRow = Math.min(iconCols, iconCount - row * iconCols);
            float rowW = inRow * iconPx + (inRow - 1) * iconGap;

            boolean shortLast = row == iconRows - 1 && inRow < iconCols;
            // centred or left, then the offset, clamped so nothing leaves the panel
            float base = IconMath.rowStartX(screenW, rowW, fullRowW, iconCfg.centerH,
                    shortLast, iconCfg.lastRowCenter, iconCfg.offsetXPx, 16f * density);

            // whole pixels: a fractional start (centring, burn-in shift)
            // makes the bitmap filter blur the icon by half a pixel
            float x = Math.round(base + col * (iconPx + iconGap) + shiftX);
            float y = Math.round(iconTop + row * (iconPx + iconBadgeH + iconRowGap) + shiftY);
            if (pad > 0f)
            {
                iconRect.set(x - pad, y - pad, x + iconPx + pad, y + iconPx + pad);
                canvas.drawRoundRect(iconRect, corner + pad, corner + pad, platePaint);
            }
            iconRect.set(x, y, x + iconPx, y + iconPx);
            int alpha = fadeAlpha(i);
            if (alpha < 255) { iconPaint.setAlpha(alpha); }
            canvas.drawBitmap(b, null, iconRect, iconPaint);
            if (alpha < 255) { iconPaint.setAlpha(255); }

            if (iconCfg.count && iconCounts != null && i < iconCounts.length)
            {
                int n = iconCounts[i];
                if (n > 1 || (n == 1 && iconCfg.countAlways))
                {
                    drawCount(canvas, n, x + iconPx / 2f, y + iconPx, density);
                }
            }
        }
    }

    /** Icons and clock, each with its own visibility fade. The still image is
     *  redrawn only on burn-in moves and clock ticks, so the offscreen layers
     *  the fades need are rare and cheap; at 100% no layer is used at all,
     *  and at 0% nothing is drawn. */
    private void drawItems(Canvas canvas)
    {
        if (iconVisibility > 0f)
        {
            int save = fadeLayer(canvas, iconVisibility);
            drawIcons(canvas);
            canvas.restoreToCount(save);
        }
        if (elementVisibility > 0f)
        {
            int save = fadeLayer(canvas, elementVisibility);
            drawClock(canvas);
            drawBatteryDot(canvas);
            canvas.restoreToCount(save);
        }
    }

    private static int fadeLayer(Canvas canvas, float visibility)
    {
        return visibility >= 1f ? canvas.save()
                : canvas.saveLayerAlpha(null, Math.round(255 * visibility));
    }

    private void drawBatteryDot(Canvas canvas)
    {
        if (batteryDot == 0 || dotR <= 0f) { return; }
        canvas.drawCircle(dotCx + shiftX, dotCy + shiftY, dotR, batteryPaint);
    }

    /** The number of notifications of one app, centered under its icon. */
    private void drawCount(Canvas canvas, int n, float cx, float iconBottom, float density)
    {
        String s = n > 99 ? "99+" : Integer.toString(n);
        float tw = countPaint.measureText(s);
        float top = iconBottom + 3f * density;
        if (iconCfg.countBadge)
        {
            float padH = 7f * density;
            float padV = 3f * density;
            float h = countAscent + countDescent + 2f * padV;
            float w = Math.max(tw + 2f * padH, h);
            badgeRect.set(cx - w / 2f, top, cx + w / 2f, top + h);
            badgePaint.setColor(0xFF26262A);
            canvas.drawRoundRect(badgeRect, h / 2f, h / 2f, badgePaint);
            top += padV;
        }
        canvas.drawText(s, cx - tw / 2f, top + countAscent, countPaint);
    }

    private void rebuildPaths()
    {
        float inset = strokePx * 1.5f + 2f;
        edgeRect.set(inset, inset, screenW - inset, screenH - inset);
        float corner = Math.min(screenW, screenH) * 0.06f;
        edgePath.reset();
        edgePath.addRoundRect(edgeRect, corner, corner, Path.Direction.CW);
    }

    // ---- frame loop ---------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas)
    {
        if (blackout)
        {
            // Cover the whole panel by default, or only the top two thirds
            // when the user asks for it. Opaque black hides the system AOD clock
            // and widgets; on OLED these pixels are effectively off, so a
            // static blackout costs almost nothing.
            if (!transparentOff)
            {
                canvas.drawRect(0f, 0f, screenW, screenH * blackoutFraction, blackPaint);
            }
            drawFingerprintSpot(canvas);
            drawSong(canvas);
            drawNextAlarm(canvas);
            drawCharge(canvas);
            if (running && (icons != null || batteryDot != 0 || clockAlone)) { drawItems(canvas); }
        }
        else if (running && (icons != null || batteryDot != 0) && iconCfg.overUi)
        {
            // "Test light" while the app is on screen: show the icons as they
            // would look, without painting a black field over the UI
            drawItems(canvas);
        }
        if (!running) { return; }
        // App icons are a still image: no pulsing, no flashing, no frame loop.
        // The only redraws are the slow burn-in shifts driven by the owner.
        if (Prefs.STYLE_ICONS.equals(style)) { return; }

        long now = SystemClock.elapsedRealtime();
        if (eco && now - lastFrame < 66L)
        {
            // Sleep until the next allowed frame instead of asking for every
            // vsync and throwing the frames away.
            removeCallbacks(frameTick);
            postDelayed(frameTick, 66L - (now - lastFrame));
            return;
        }
        lastFrame = now;

        float t = ((now - startElapsed) % speedMs) / (float) speedMs; // 0..1 phase
        float alpha;
        switch (anim)
        {
            case Prefs.ANIM_FLASH:
                alpha = t < 0.55f ? 1f : 0f;
                break;
            case Prefs.ANIM_STEADY:
                alpha = 1f;
                break;
            case Prefs.ANIM_ROTATE:
                alpha = 1f;
                break;
            case Prefs.ANIM_PULSE:
            default:
                alpha = 0.30f + 0.70f * (0.5f + 0.5f * (float) Math.sin(t * 2 * Math.PI - Math.PI / 2));
                break;
        }

        // The visibility fade scales the animation alpha; at 0% nothing is
        // drawn at all, while the black field above stays fully opaque.
        alpha *= elementVisibility;

        if (alpha > 0.01f)
        {
            canvas.save();
            canvas.translate(shiftX, shiftY);
            if (Prefs.STYLE_EDGE.equals(style))
            {
                drawEdge(canvas, t, alpha);
            }
            else if (Prefs.STYLE_DOT.equals(style))
            {
                drawDot(canvas, alpha);
            }
            else
            {
                drawRing(canvas, t, alpha);
            }
            canvas.restore();
        }

        if (Prefs.ANIM_STEADY.equals(anim))
        {
            // steady needs only slow redraws (burn-in shift updates)
            postDelayedInvalidate();
        }
        else
        {
            postInvalidateOnAnimation();
        }
    }

    /** One reusable tick: a new Runnable per frame is needless garbage. */
    private final Runnable frameTick = new Runnable()
    {
        @Override
        public void run()
        {
            if (running) { invalidate(); }
        }
    };

    private void postDelayedInvalidate()
    {
        removeCallbacks(frameTick);
        postDelayed(frameTick, eco ? 250L : 100L);
    }

    // ---- styles -------------------------------------------------------------

    private void drawRing(Canvas canvas, float t, float alpha)
    {
        float pad = strokePx * 1.6f;
        ringRect.set(camera.left - pad, camera.top - pad, camera.right + pad, camera.bottom + pad);
        float radius = Math.min(ringRect.width(), ringRect.height()) / 2f;

        if (Prefs.ANIM_ROTATE.equals(anim))
        {
            ensureSweep();
            canvas.save();
            canvas.rotate(t * 360f, ringRect.centerX(), ringRect.centerY());
            paint.setShader(sweep);
            strokeGlow(canvas, ringRect, radius, alpha);
            paint.setShader(null);
            canvas.restore();
        }
        else
        {
            paint.setShader(null);
            strokeGlow(canvas, ringRect, radius, alpha);
        }
    }

    private void drawEdge(Canvas canvas, float t, float alpha)
    {
        if (Prefs.ANIM_ROTATE.equals(anim))
        {
            ensureSweep();
            canvas.save();
            canvas.rotate(t * 360f, screenW / 2f, screenH / 2f);
            paint.setShader(sweep);
            strokeGlowPath(canvas, alpha);
            paint.setShader(null);
            canvas.restore();
        }
        else
        {
            paint.setShader(null);
            strokeGlowPath(canvas, alpha);
        }
    }

    private void drawDot(Canvas canvas, float alpha)
    {
        float r = strokePx * 1.15f + 3f;
        float cx = screenW * dotXPercent / 100f;
        float cy = Math.max(r + 4f, screenH * 0.014f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        int base = Color.argb(Math.round(70 * alpha), Color.red(color), Color.green(color), Color.blue(color));
        paint.setColor(base);
        canvas.drawCircle(cx, cy, r * 2.1f, paint);
        paint.setColor(Color.argb(Math.round(140 * alpha), Color.red(color), Color.green(color), Color.blue(color)));
        canvas.drawCircle(cx, cy, r * 1.45f, paint);
        paint.setColor(Color.argb(Math.round(255 * alpha), Color.red(color), Color.green(color), Color.blue(color)));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
    }

    /** Three layered strokes = cheap glow, no software blur needed. */
    private void strokeGlow(Canvas canvas, RectF rect, float radius, float alpha)
    {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);

        paint.setStrokeWidth(strokePx * 3.2f);
        if (paint.getShader() == null) { paint.setColor(Color.argb(Math.round(46 * alpha), r, g, b)); }
        else { paint.setAlpha(Math.round(46 * alpha)); }
        canvas.drawRoundRect(rect, radius, radius, paint);

        paint.setStrokeWidth(strokePx * 1.9f);
        if (paint.getShader() == null) { paint.setColor(Color.argb(Math.round(110 * alpha), r, g, b)); }
        else { paint.setAlpha(Math.round(110 * alpha)); }
        canvas.drawRoundRect(rect, radius, radius, paint);

        paint.setStrokeWidth(strokePx);
        if (paint.getShader() == null) { paint.setColor(Color.argb(Math.round(255 * alpha), r, g, b)); }
        else { paint.setAlpha(Math.round(255 * alpha)); }
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setAlpha(255);
    }

    private void strokeGlowPath(Canvas canvas, float alpha)
    {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);

        paint.setStrokeWidth(strokePx * 3.2f);
        if (paint.getShader() == null) { paint.setColor(Color.argb(Math.round(40 * alpha), r, g, b)); }
        else { paint.setAlpha(Math.round(40 * alpha)); }
        canvas.drawPath(edgePath, paint);

        paint.setStrokeWidth(strokePx * 1.9f);
        if (paint.getShader() == null) { paint.setColor(Color.argb(Math.round(100 * alpha), r, g, b)); }
        else { paint.setAlpha(Math.round(100 * alpha)); }
        canvas.drawPath(edgePath, paint);

        paint.setStrokeWidth(strokePx);
        if (paint.getShader() == null) { paint.setColor(Color.argb(Math.round(255 * alpha), r, g, b)); }
        else { paint.setAlpha(Math.round(255 * alpha)); }
        canvas.drawPath(edgePath, paint);
        paint.setAlpha(255);
    }

    private void ensureSweep()
    {
        if (sweep == null || sweepColor != color)
        {
            sweepColor = color;
            int transparent = Color.argb(0, Color.red(color), Color.green(color), Color.blue(color));
            sweep = new SweepGradient(0f, 0f,
                    new int[]{transparent, color, color, transparent},
                    new float[]{0f, 0.35f, 0.65f, 1f});
        }
        // the gradient is centered on the view; translate it to the shape center
        if (Prefs.STYLE_EDGE.equals(style))
        {
            sweepMatrix.setTranslate(screenW / 2f, screenH / 2f);
        }
        else
        {
            sweepMatrix.setTranslate(camera.centerX(), camera.centerY());
        }
        sweep.setLocalMatrix(sweepMatrix);
    }
}
