package com.zoffcc.applications.aod;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

/**
 * Tells when the phone lies on its face, at next to no battery cost.
 *
 * The proximity sensor is a wake-up sensor: the CPU sleeps until something
 * covers or uncovers the screen. Only then is the accelerometer read, for a
 * moment, to tell a table from a pocket or a hand. Lifting or turning the
 * phone uncovers the proximity sensor, which ends the state at once.
 */
final class FaceDownDetector implements SensorEventListener
{
    interface Listener
    {
        void onFaceDownChanged(boolean faceDown);
    }

    /** The phone must be covered this long before its position is read. */
    private static final long SETTLE_MS = 2500L;
    /** Covered but not flat yet (still in the hand): look again, twice. */
    private static final long RETRY_MS = 5000L;
    private static final int RETRIES = 2;
    private static final long READ_TIMEOUT_MS = 1500L;
    private static final int READ_SAMPLES = 4;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final SensorManager sm;
    private final Sensor proximity;
    private final Sensor accelerometer;
    private final PowerManager.WakeLock lock;

    private boolean watching = false;
    private boolean near = false;
    private boolean reading = false;
    private boolean faceDown = false;
    private int samples = 0;
    private int retriesLeft = 0;

    FaceDownDetector(Context c, Listener listener)
    {
        this.listener = listener;
        sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        proximity = wakeUpProximity(sm);
        accelerometer = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aod:facedown");
        lock.setReferenceCounted(false);
    }

    private static Sensor wakeUpProximity(SensorManager sm)
    {
        return sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_PROXIMITY, true);
    }

    static boolean supported(Context c)
    {
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        return wakeUpProximity(sm) != null && sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
    }

    /** Many proximity sensors only report 0 or their maximum. */
    static boolean isNear(float distanceCm, float maxRangeCm)
    {
        return distanceCm < Math.min(maxRangeCm, 5f);
    }

    /** Gravity points out of the screen, give or take 40 degrees. */
    static boolean isFaceDown(float z)
    {
        return z <= -7.5f;
    }

    boolean isFaceDown() { return faceDown; }

    void setWatching(boolean on)
    {
        if (on) { start(); }
        else { stop(); }
    }

    private void start()
    {
        if (watching || proximity == null || accelerometer == null) { return; }
        // the sensor reports its current state right after this
        watching = sm.registerListener(this, proximity, SensorManager.SENSOR_DELAY_NORMAL, h);
        Dbg.log("overlay", "face down: watching=" + watching);
    }

    /** Stop and forget the state, without telling the listener. */
    void stop()
    {
        if (!watching) { return; }
        cancelCheck();
        sm.unregisterListener(this);
        watching = false;
        near = false;
        faceDown = false;
        Dbg.log("overlay", "face down: watching=false");
    }

    /** The CPU is awake anyway: a phone that was covered in a pocket or hand
     *  may lie on its face by now. */
    void recheck()
    {
        if (near && !faceDown && !lock.isHeld()) { scheduleCheck(0L, 0); }
    }

    private void scheduleCheck(long delayMs, int retries)
    {
        cancelCheck();
        retriesLeft = retries;
        lock.acquire(delayMs + READ_TIMEOUT_MS + 1000L);
        h.postDelayed(readPosition, delayMs);
    }

    private void cancelCheck()
    {
        h.removeCallbacks(readPosition);
        endReading();
        if (lock.isHeld()) { lock.release(); }
    }

    private void endReading()
    {
        h.removeCallbacks(readTimeout);
        if (reading) { sm.unregisterListener(this, accelerometer); }
        reading = false;
    }

    private final Runnable readPosition = new Runnable()
    {
        @Override
        public void run()
        {
            samples = 0;
            reading = sm.registerListener(FaceDownDetector.this, accelerometer,
                    SensorManager.SENSOR_DELAY_UI, h);
            h.postDelayed(readTimeout, READ_TIMEOUT_MS);
        }
    };

    private final Runnable readTimeout = () -> finishReading(false);

    private void finishReading(boolean down)
    {
        endReading();
        Dbg.log("overlay", "face down: covered, faceDown=" + down + " retriesLeft=" + retriesLeft);
        if (down)
        {
            faceDown = true;
            listener.onFaceDownChanged(true);
        }
        else if (retriesLeft > 0)
        {
            scheduleCheck(RETRY_MS, retriesLeft - 1);
            return;
        }
        cancelCheck();
    }

    @Override
    public void onSensorChanged(SensorEvent event)
    {
        if (!watching) { return; }
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER)
        {
            if (!reading) { return; }
            if (!isFaceDown(event.values[2])) { finishReading(false); }
            else if (++samples >= READ_SAMPLES) { finishReading(true); }
            return;
        }
        boolean now = isNear(event.values[0], proximity.getMaximumRange());
        if (now == near) { return; }
        near = now;
        if (near)
        {
            scheduleCheck(SETTLE_MS, RETRIES);
            return;
        }
        cancelCheck();
        if (faceDown)
        {
            faceDown = false;
            listener.onFaceDownChanged(false);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
