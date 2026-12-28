package com.zoffcc.applications.aod;

/**
 * The burn-in move interval is a choice between five fixed steps rather than
 * a free number: 30 seconds, 1, 2, 10 or 20 minutes. The shipped default, 10
 * minutes, is one of the steps -- a default is a starting point, not a minimum.
 *
 * The setting is stored in whole minutes, so 30 seconds is stored as 0: saved
 * settings and backups keep their meaning.
 *
 * Shorter intervals spread the pixel load more evenly but wake the phone a
 * little more often; longer ones save a few wake-ups. The slider position is
 * the index into this table, so every position is a snap point and the thumb
 * cannot land between two values.
 */
public final class ShiftMinutes
{
    private ShiftMinutes() {}

    /** The stored value of the 30 second step. */
    public static final int HALF_MINUTE = 0;

    /** 30 seconds, then 1, 2, 10, 20 minutes */
    public static final int[] STEPS_MIN = {HALF_MINUTE, 1, 2, 10, 20};

    public static int count()
    {
        return STEPS_MIN.length;
    }

    public static int clampIndex(int index)
    {
        return Math.max(0, Math.min(STEPS_MIN.length - 1, index));
    }

    public static int min(int index)
    {
        return STEPS_MIN[clampIndex(index)];
    }

    /** The real interval behind a stored value. */
    public static long millis(int minutes)
    {
        return minutes <= HALF_MINUTE ? 30000L : minutes * 60000L;
    }

    /**
     * Closest step to a stored interval. An import can carry an off-grid
     * value; the settings screen shows the nearest step instead. Ties settle
     * on the lower step, exactly like the icon size.
     */
    public static int nearestIndex(int minutes)
    {
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < STEPS_MIN.length; i++)
        {
            long distance = Math.abs((long) STEPS_MIN[i] - (long) minutes);
            if (distance < bestDistance)
            {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }
}
